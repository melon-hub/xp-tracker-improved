package com.goalxptracker;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageTypeSpecifier;
import javax.imageio.ImageWriter;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageOutputStream;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.ui.overlay.components.LayoutableRenderableEntity;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.mockito.Mockito;

/**
 * Draws the pictures for the README from the plugin itself, playing the pretend game the tests use.
 * Run pictures.py for the whole set. It runs this and Gallery, draws the hover and turns the GIFs into WebP.
 */
public class Pictures
{
	private static final Color BACKGROUND = ColorScheme.DARK_GRAY_COLOR;
	private static final int MARGIN = 8;
	private static final int ZOOM = 2;
	// Before zooming
	private static final int BOX_WIDTH = 224;
	private static final int BOX_HEIGHT = 168;
	private static final int STILL_WIDTH = 240;
	private static final int STILL_HEIGHT = 188;
	private static final int FRAME_MILLIS = 1600;

	private final File folder;
	private final ReplicaTracker tracker = asInstalled();

	private Pictures(File folder)
	{
		this.folder = folder;
	}

	public static void main(String[] args) throws Exception
	{
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
		final File folder = new File(args[0]);
		folder.mkdirs();
		final Pictures pictures = new Pictures(folder);
		pictures.canvasBoxes();
		pictures.targets();
		pictures.presets();
		pictures.settings();
		new GuidePictures(pictures).draw();
		System.exit(0);
	}

	/** With the plugin's own settings, or the pictures show something players don't get. The tests start with RuneLite's. */
	static ReplicaTracker asInstalled()
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.settings.clear();
		return tracker;
	}

	/** An hour of Slayer with a Strength target. The player added the other two skills, as the README says under the picture. */
	private void canvasBoxes() throws Exception
	{
		tracker.xp.put(Skill.STRENGTH, Experience.getXpForLevel(77));
		tracker.xp.put(Skill.HITPOINTS, 1_423_900);
		tracker.xp.put(Skill.SLAYER, 846_000);
		tracker.launch().login().pass(1000);
		tracker.typeTarget(Skill.STRENGTH, "80");
		// More of the way there by the time the session starts
		tracker.logout();
		tracker.xp.put(Skill.STRENGTH, 1_741_800);
		tracker.launch().login().pass(1000);
		for (int minute = 0; minute < 60; minute++)
		{
			tracker.gain(Skill.STRENGTH, 803);
			tracker.gain(Skill.HITPOINTS, 268);
			tracker.gain(Skill.SLAYER, 200);
			tracker.pass(60_000);
		}
		tracker.gain(Skill.STRENGTH, 1);
		tracker.gain(Skill.HITPOINTS, 1);
		tracker.gain(Skill.SLAYER, 1);

		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		final BufferedImage classic = tracker.drawCanvas(BACKGROUND);
		// Without the empty space above the first one and under the last
		save("classic", tile(classic.getSubimage(0, 3, classic.getWidth(), Math.min(BOX_HEIGHT, classic.getHeight() - 3)), BOX_WIDTH, BOX_HEIGHT));
		tracker.pickCanvasBox(CanvasBox.ONE_BOX);

		tracker.choose(Skill.HITPOINTS, "Add to canvas");
		tracker.choose(Skill.SLAYER, "Add to canvas");
		final BufferedImage oneBox = box();
		save("one-box", tile(oneBox, BOX_WIDTH, BOX_HEIGHT));
		final List<BufferedImage> frames = new ArrayList<>();
		frames.add(stack(0, oneBox, details()));
		frames.add(oneBox);

		tracker.pickCanvasBox(CanvasBox.SLIM_BARS);
		save("slim-bars", tile(box(), BOX_WIDTH, BOX_HEIGHT));
		tracker.pickCanvasBox(CanvasBox.ONE_BOX);

		tracker.pass(4 * 60_000);
		frames.add(box());
		tracker.setXp(Skill.STRENGTH, Experience.getXpForLevel(80) + 20);
		tracker.gain(Skill.HITPOINTS, 1);
		tracker.gain(Skill.SLAYER, 1);
		frames.add(box());
		gif("boxes", 210, 231, frames);
	}

	private BufferedImage box()
	{
		return picture(graphics -> tracker.canvasBoxOverlay.render(graphics));
	}

	private BufferedImage details() throws Exception
	{
		final Client client = Mockito.mock(Client.class);
		Mockito.when(client.getMouseCanvasPosition()).thenReturn(new Point(20, 10));
		final TooltipManager tooltips = new TooltipManager();
		final XpTrackerConfig config = Mockito.mock(XpTrackerConfig.class, Mockito.CALLS_REAL_METHODS);
		final CanvasBoxOverlay overlay = new CanvasBoxOverlay(tracker.plugin, config, client, new SkillIconManager(), tooltips)
		{
			@Override
			List<CanvasRow> getRows()
			{
				return tracker.canvasRows();
			}
		};
		return picture(graphics ->
		{
			overlay.render(new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB).createGraphics());
			tooltips.clear();
			overlay.onMouseOver();
			final LayoutableRenderableEntity box = tooltips.getTooltips().get(0).getComponent();
			graphics.setFont(FontManager.getRunescapeFont());
			box.setPreferredLocation(new java.awt.Point(0, 0));
			return box.render(graphics);
		});
	}

	interface Drawing
	{
		Dimension draw(Graphics2D graphics);
	}

	/** Just as big as what's drawn, with a margin. */
	static BufferedImage picture(Drawing drawing)
	{
		Dimension size = new Dimension(300, 300);
		BufferedImage image = null;
		// RuneLite draws every frame, and a box only settles into place after its first
		for (int frame = 0; frame < 3; frame++)
		{
			image = new BufferedImage(size.width + MARGIN * 2, size.height + MARGIN * 2, BufferedImage.TYPE_INT_RGB);
			final Graphics2D graphics = image.createGraphics();
			graphics.setColor(BACKGROUND);
			graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
			graphics.translate(MARGIN, MARGIN);
			size = drawing.draw(graphics);
			graphics.dispose();
		}
		return image;
	}

	/** The cog, the popup it opens, and the bar colours in it. */
	private void targets() throws Exception
	{
		final ReplicaTracker skills = asInstalled();
		skills.xp.put(Skill.STRENGTH, Experience.getXpForLevel(77));
		skills.xp.put(Skill.HITPOINTS, Experience.getXpForLevel(76));
		skills.xp.put(Skill.SLAYER, 760_000);
		skills.launch().login().pass(1000);
		skills.typeTarget(Skill.STRENGTH, "80");
		// More of the way there by the time the session starts
		skills.logout();
		skills.xp.put(Skill.STRENGTH, 1_741_800);
		skills.launch().login().pass(1000);
		for (int minute = 0; minute < 60; minute++)
		{
			skills.gain(Skill.STRENGTH, 803);
			skills.gain(Skill.HITPOINTS, 268);
			skills.gain(Skill.SLAYER, 800);
			skills.pass(60_000);
		}
		final XpInfoBox row = skills.row(Skill.STRENGTH);
		final Component buttons = find(row, RowButtons.COG).getParent();

		// Shrunk, so the whole popup fits
		row.changeCompactView(true);
		skills.drawPanel(true);
		final int top = SwingUtilities.convertPoint(row.getComponent(0), 0, 0, skills.panel()).y;

		final List<BufferedImage> frames = new ArrayList<>();
		buttons.setVisible(true);
		frames.add(below(top, skills.drawPanel(true)));
		buttons.setVisible(false);
		frames.add(below(top, withPopup(skills, row)));
		ReplicaTracker.press(find(row.createTargetPopup(), "Metals"));
		frames.add(below(top, withPopup(skills, row)));
		ReplicaTracker.press(find(row.createTargetPopup(), "Replace all skill colours"));
		frames.add(below(top, skills.drawPanel(true)));
		gif("targets", 282, 310, frames);
	}

	private static BufferedImage below(int top, BufferedImage image)
	{
		return image.getSubimage(0, top, image.getWidth(), image.getHeight() - top);
	}

	/** Each preset on the side panel's own bar, further along each time. */
	private void presets() throws Exception
	{
		final XpStateSingle state = new XpStateSingle(Experience.getXpForLevel(77));
		state.updateGoals(state.getCurrentXp(), Experience.getXpForLevel(77), Experience.getXpForLevel(80));
		final XpTrackerConfig config = Mockito.mock(XpTrackerConfig.class);
		Mockito.when(config.showIntermediateLevels()).thenReturn(true);
		for (DefaultBarColor preset : DefaultBarColor.values())
		{
			if (preset == DefaultBarColor.RUNELITE)
			{
				continue;
			}
			final BufferedImage[] bars = new BufferedImage[5];
			for (int i = 0; i < bars.length; i++)
			{
				final int percent = 10 + 20 * i;
				final int bar = i;
				SwingUtilities.invokeAndWait(() ->
				{
					final LevelMarkerPanelBar drawn = new LevelMarkerPanelBar();
					drawn.setMaximumValue(100);
					drawn.setBackground(BarColor.EMPTY);
					drawn.setForeground(BarColor.of(Skill.STRENGTH, preset.name(), percent / 100d));
					drawn.setValue(percent);
					drawn.setLeftLabel("Lvl. 77");
					drawn.setCenterLabel(percent + ".00%");
					drawn.setRightLabel("Lvl. 80");
					drawn.setPositions(XpInfoBox.intermediateLevels(config, state.snapshot()));
					// Off screen, its text is only drawn once Swing thinks it's showing
					drawn.addNotify();
					drawn.setSize(199, drawn.getPreferredSize().height);
					layOut(drawn);
					bars[bar] = new BufferedImage(drawn.getWidth(), drawn.getHeight(), BufferedImage.TYPE_INT_RGB);
					drawn.printAll(bars[bar].createGraphics());
				});
			}
			save(preset.toString().toLowerCase().replace(' ', '-'), tile(stack(13, bars), STILL_WIDTH, STILL_HEIGHT));
		}
	}

	private static BufferedImage withPopup(ReplicaTracker skills, XpInfoBox row) throws Exception
	{
		final BufferedImage panel = skills.drawPanel(true);
		final BufferedImage[] image = new BufferedImage[1];
		SwingUtilities.invokeAndWait(() ->
		{
			final TargetPopup popup = row.createTargetPopup();
			popup.setSize(popup.getPreferredSize());
			layOut(popup);
			layOut(popup);
			final java.awt.Point at = SwingUtilities.convertPoint(row, 0, row.getHeight(), skills.panel());
			image[0] = new BufferedImage(panel.getWidth(), Math.max(panel.getHeight(), at.y + popup.getHeight() + MARGIN), BufferedImage.TYPE_INT_RGB);
			final Graphics2D graphics = image[0].createGraphics();
			graphics.setColor(ColorScheme.DARK_GRAY_COLOR);
			graphics.fillRect(0, 0, image[0].getWidth(), image[0].getHeight());
			graphics.drawImage(panel, 0, 0, null);
			graphics.translate(at.x, at.y);
			popup.printAll(graphics);
			graphics.dispose();
		});
		return image[0];
	}

	private void settings() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		window(window);
		final Component screenHeading = find(window.panel, "Canvas");
		final Component screen = find(window.panel, "screen");
		final Component sideHeading = find(window.panel, "Side panel");
		final Component side = find(window.panel, "side");

		final List<BufferedImage> frames = new ArrayList<>();
		for (String click : new String[]{"Slim bars", "Classic", "Time left", "XP rates", "Actions"})
		{
			SwingUtilities.invokeAndWait(((AbstractButton) find(window.panel, click))::doClick);
			final BufferedImage image = window(window);
			if (click.equals("Slim bars") || click.equals("Classic"))
			{
				frames.add(part(window, image, screenHeading, screen));
				continue;
			}
			final BufferedImage part = part(window, image, sideHeading, side);
			frames.add(part);
			save(click.toLowerCase().replace(' ', '-'), tile(part, STILL_WIDTH, STILL_HEIGHT));
		}
		gif("settings", 250, 275, frames);
	}

	/** Everything from one component down to another. */
	private static BufferedImage part(SettingsWindow window, BufferedImage image, Component from, Component to)
	{
		final int top = SwingUtilities.convertPoint(from, 0, 0, window.panel).y;
		final int bottom = SwingUtilities.convertPoint(to, 0, to.getHeight(), window.panel).y;
		return image.getSubimage(0, top, image.getWidth(), bottom - top);
	}

	static BufferedImage window(SettingsWindow window) throws Exception
	{
		// Let the changes that were queued finish: the event, the row, then the tooltip
		for (int i = 0; i < 3; i++)
		{
			SwingUtilities.invokeAndWait(() ->
			{
			});
		}
		final BufferedImage[] image = new BufferedImage[1];
		SwingUtilities.invokeAndWait(() ->
		{
			final JComponent panel = window.panel;
			// Off screen, the bar's text is only drawn once Swing thinks it's showing
			window.panel.getWrappedPanel().addNotify();
			// Labels only know their height once they have a width
			for (int pass = 0; pass < 3; pass++)
			{
				panel.setSize(PluginPanel.PANEL_WIDTH + PluginPanel.SCROLLBAR_WIDTH, panel.getPreferredSize().height);
				layOut(panel);
			}
			image[0] = new BufferedImage(panel.getWidth(), panel.getHeight(), BufferedImage.TYPE_INT_RGB);
			final Graphics2D graphics = image[0].createGraphics();
			panel.printAll(graphics);
			graphics.dispose();
		});
		return image[0];
	}

	static void layOut(Container container)
	{
		container.doLayout();
		for (Component child : container.getComponents())
		{
			if (child instanceof Container)
			{
				layOut((Container) child);
			}
		}
	}

	static Component find(Container parent, String name)
	{
		for (Component child : parent.getComponents())
		{
			final Component found = name.equals(child.getName()) ? child : child instanceof Container ? find((Container) child, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private static BufferedImage stack(int gap, BufferedImage... images)
	{
		int height = -gap;
		int width = 0;
		for (BufferedImage image : images)
		{
			height += image.getHeight() + gap;
			width = Math.max(width, image.getWidth());
		}
		final BufferedImage stacked = blank(width, height);
		int y = 0;
		for (BufferedImage image : images)
		{
			stacked.getGraphics().drawImage(image, 0, y, null);
			y += image.getHeight() + gap;
		}
		return stacked;
	}

	/** In the middle of a picture this size, so the ones beside each other in the README line up. */
	private static BufferedImage tile(BufferedImage image, int width, int height)
	{
		if (image.getHeight() > height)
		{
			throw new IllegalStateException("cut off: " + image.getHeight() + " in " + height);
		}
		final BufferedImage tile = blank(width, height);
		tile.getGraphics().drawImage(image, (width - image.getWidth()) / 2, (height - image.getHeight()) / 2, null);
		return tile;
	}

	private static BufferedImage blank(int width, int height)
	{
		final BufferedImage blank = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = blank.createGraphics();
		graphics.setColor(BACKGROUND);
		graphics.fillRect(0, 0, width, height);
		return blank;
	}

	/** Whole pixels, so the game's small letters stay sharp. */
	private static BufferedImage zoom(BufferedImage image, int width, int height, int by)
	{
		final BufferedImage zoomed = blank(width * by, height * by);
		final Graphics2D graphics = zoomed.createGraphics();
		graphics.drawImage(image, 0, 0, image.getWidth() * by, image.getHeight() * by, null);
		graphics.dispose();
		return zoomed;
	}

	void save(String name, BufferedImage image) throws Exception
	{
		save(name, image, ZOOM);
	}

	void save(String name, BufferedImage image, int zoom) throws Exception
	{
		ImageIO.write(zoom(image, image.getWidth(), image.getHeight(), zoom), "png", new File(folder, name + ".png"));
	}

	private void gif(String name, int width, int height, List<BufferedImage> frames) throws Exception
	{
		final File file = new File(folder, name + ".gif");
		file.delete();
		final ImageWriter writer = ImageIO.getImageWritersByFormatName("gif").next();
		try (ImageOutputStream out = ImageIO.createImageOutputStream(file))
		{
			writer.setOutput(out);
			writer.prepareWriteSequence(null);
			for (BufferedImage frame : frames)
			{
				if (frame.getHeight() > height)
				{
					throw new IllegalStateException(name + " is cut off: " + frame.getHeight() + " in " + height);
				}
				final BufferedImage placed = blank(width, height);
				placed.getGraphics().drawImage(frame, (width - frame.getWidth()) / 2, 0, null);
				final BufferedImage zoomed = zoom(placed, width, height, ZOOM);
				final IIOMetadata data = writer.getDefaultImageMetadata(new ImageTypeSpecifier(zoomed), null);
				final String format = data.getNativeMetadataFormatName();
				final IIOMetadataNode root = (IIOMetadataNode) data.getAsTree(format);
				final IIOMetadataNode timing = (IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
				timing.setAttribute("delayTime", String.valueOf(FRAME_MILLIS / 10));
				timing.setAttribute("disposalMethod", "none");
				final IIOMetadataNode loop = new IIOMetadataNode("ApplicationExtension");
				loop.setAttribute("applicationID", "NETSCAPE");
				loop.setAttribute("authenticationCode", "2.0");
				loop.setUserObject(new byte[]{1, 0, 0});
				final IIOMetadataNode extensions = new IIOMetadataNode("ApplicationExtensions");
				extensions.appendChild(loop);
				root.appendChild(extensions);
				data.setFromTree(format, root);
				writer.writeToSequence(new IIOImage(zoomed, null, data), null);
			}
			writer.endWriteSequence();
		}
		writer.dispose();
	}
}
