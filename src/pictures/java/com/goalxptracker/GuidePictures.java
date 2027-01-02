package com.goalxptracker;

import java.awt.BasicStroke;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.util.Text;

/**
 * The guide's pictures with numbered steps. The plugin and RuneLite draw their own parts. The game's menu and chatbox are drawn
 * here, as its art isn't ours to share, with the words the plugin gives them.
 */
class GuidePictures
{
	private static final Color STEP = new Color(255, 152, 31);
	private static final Color BACKGROUND = new Color(17, 17, 17);
	private static final Color MENU_COLOR = new Color(93, 84, 71);
	private static final Skill SKILL = Skill.STRENGTH;
	private static final Skill[] ROW = {SKILL, Skill.AGILITY, Skill.SMITHING};
	private static final Skill[] IDLE = {SKILL, Skill.FISHING, Skill.MINING};
	private static final int[] LEVELS = {77, 58, 55};

	// Before zooming
	private static final int STEP_WIDTH = 180;
	private static final int STEP_HEIGHT = 172;
	private static final int LABEL_WIDTH = 132;
	/** Around each name. */
	private static final int LABEL_GAP = 9;
	private static final int LINE = 15;
	private static final int CONTENT = 48;
	private static final int MENU = CONTENT + 32;

	private final Pictures pictures;

	GuidePictures(Pictures pictures)
	{
		this.pictures = pictures;
	}

	void draw() throws Exception
	{
		firstTarget();
		trackerTab();
		settingsTab();
		idle();
	}

	/** The three steps in a row, and under each other for phones. */
	private void firstTarget() throws Exception
	{
		final ReplicaTracker tracker = Pictures.asInstalled();
		for (int i = 0; i < ROW.length; i++)
		{
			tracker.xp.put(ROW[i], Experience.getXpForLevel(LEVELS[i]));
		}
		tracker.launch().login().pass(1000);

		// The game puts its own option first and the ones from plugins under it, the last one added on top
		final List<String> options = new ArrayList<>(tracker.rightClick(SKILL));
		Collections.reverse(options);
		options.add(0, "View <col=ff981f>" + SKILL.getName() + "</col> guide");
		options.add("Cancel");
		final int setTarget = IntStream.range(0, options.size()).filter(i -> options.get(i).startsWith("Set target ")).findFirst().getAsInt();
		final Point choice = new Point(106, menuRow(setTarget) + 6);
		final BufferedImage choose = step(1, "Right-click a skill", "and pick Set target", g ->
		{
			skills(g);
			menu(g, options, choice);
			mouse(g, choice);
		});

		tracker.click(SKILL, "Set target");
		final BufferedImage type = step(2, "Type a level, like 80,", "and press Enter", g -> prompt(g, tracker.promptText, "80", true));
		if (!tracker.answer("80"))
		{
			throw new IllegalStateException("80 wasn't accepted");
		}
		tracker.pass(1000);
		for (int minute = 0; minute < 100; minute++)
		{
			tracker.gain(SKILL, 803);
			tracker.pass(60_000);
		}
		tracker.gain(SKILL, 803);
		final BufferedImage done = step(3, "The skill shows on", "your game screen", g -> box(g, tracker));
		pictures.save("set-target", together(STEP_WIDTH, 0, choose, type, done), 3);
		pictures.save("set-target-phone", together(0, STEP_HEIGHT, choose, type, done), 3);
	}

	/** With a line between them. */
	private static BufferedImage together(int across, int down, BufferedImage... steps)
	{
		final BufferedImage image = new BufferedImage(STEP_WIDTH + across * (steps.length - 1), STEP_HEIGHT + down * (steps.length - 1), BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = image.createGraphics();
		graphics.setColor(new Color(68, 68, 68));
		for (int i = 0; i < steps.length; i++)
		{
			graphics.drawImage(steps[i], across * i, down * i, null);
			if (i > 0)
			{
				graphics.fillRect(across * i, down * i, across > 0 ? 1 : STEP_WIDTH, down > 0 ? 1 : STEP_HEIGHT);
			}
		}
		graphics.dispose();
		return image;
	}

	/** As few lines as fit, without one word on its own. */
	private static List<String> evenly(String words, FontMetrics font)
	{
		List<String> lines = wrap(words, font, LABEL_WIDTH);
		for (int width = LABEL_WIDTH; wrap(words, font, width).size() == lines.size() && width > LABEL_WIDTH / 3; width -= 4)
		{
			lines = wrap(words, font, width);
		}
		return lines;
	}

	private static List<String> wrap(String words, FontMetrics font, int width)
	{
		final List<String> lines = new ArrayList<>();
		String line = "";
		for (String word : words.split(" "))
		{
			// The prompt starts with which skill it's for
			if (line.endsWith(":") || !line.isEmpty() && font.stringWidth(line + " " + word) > width)
			{
				lines.add(line);
				line = word;
			}
			else
			{
				line = (line + " " + word).trim();
			}
		}
		lines.add(line);
		return lines;
	}

	private static BufferedImage step(int number, String first, String second, Consumer<Graphics2D> content)
	{
		final BufferedImage image = new BufferedImage(STEP_WIDTH, STEP_HEIGHT, BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = graphics(image);
		graphics.setColor(BACKGROUND);
		graphics.fillRect(0, 0, STEP_WIDTH, STEP_HEIGHT);
		number(graphics, number, 18, 23);
		text(graphics, first, 34, 20, FontManager.getRunescapeBoldFont(), Color.WHITE);
		text(graphics, second, 34, 36, FontManager.getRunescapeBoldFont(), Color.WHITE);
		content.accept(graphics);
		graphics.dispose();
		return image;
	}

	/** The row of the skills tab that the skill is in. */
	private static void skills(Graphics2D graphics)
	{
		final SkillIconManager icons = new SkillIconManager();
		for (int i = 0; i < ROW.length; i++)
		{
			final Rectangle at = new Rectangle(6 + 56 * i, CONTENT, 56, 28);
			graphics.setColor(new Color(74, 69, 61));
			graphics.fill3DRect(at.x, at.y, at.width, at.height, true);
			final BufferedImage icon = icons.getSkillImage(ROW[i]);
			graphics.drawImage(icon, at.x + 15 - icon.getWidth() / 2, at.y + (at.height - icon.getHeight()) / 2, null);
			text(graphics, String.valueOf(LEVELS[i]), at.x + 29, at.y + 14, FontManager.getRunescapeSmallFont(), Color.YELLOW);
			text(graphics, String.valueOf(LEVELS[i]), at.x + 41, at.y + 25, FontManager.getRunescapeSmallFont(), Color.YELLOW);
		}
		outline(graphics, new Rectangle(6, CONTENT, 56, 28));
	}

	private static int menuRow(int i)
	{
		return MENU + 19 + 15 * i;
	}

	private static void menu(Graphics2D graphics, List<String> options, Point mouse)
	{
		graphics.setFont(FontManager.getRunescapeBoldFont());
		final int width = options.stream().mapToInt(o -> graphics.getFontMetrics().stringWidth(Text.removeTags(o))).max().getAsInt() + 8;
		final int x = STEP_WIDTH - width - 6;
		if (x < 0)
		{
			throw new IllegalStateException("too wide: " + options);
		}
		final int height = 22 + 15 * options.size();
		graphics.setColor(MENU_COLOR);
		graphics.fillRect(x, MENU, width, height);
		graphics.setColor(Color.BLACK);
		graphics.fillRect(x + 1, MENU + 1, width - 2, 16);
		graphics.drawRect(x + 1, MENU + 18, width - 3, height - 20);
		graphics.setColor(MENU_COLOR);
		graphics.drawString("Choose Option", x + 4, MENU + 14);
		for (int i = 0; i < options.size(); i++)
		{
			final boolean hovered = mouse.y >= menuRow(i) && mouse.y < menuRow(i + 1);
			int partX = x + 4;
			// The skill's name is the part in <col>
			for (String part : options.get(i).split("(?=<col)|</col>"))
			{
				final String words = Text.removeTags(part);
				text(graphics, words, partX, menuRow(i) + 12, FontManager.getRunescapeBoldFont(), part.startsWith("<col") ? STEP : hovered ? Color.YELLOW : Color.WHITE);
				partX += graphics.getFontMetrics().stringWidth(words);
			}
		}
	}

	private static void prompt(Graphics2D graphics, String prompt, String typed, boolean cursor)
	{
		final int top = CONTENT + 10;
		graphics.setColor(new Color(201, 185, 151));
		graphics.fillRect(6, top, STEP_WIDTH - 12, 90);
		graphics.setColor(new Color(92, 78, 54));
		graphics.drawRect(6, top, STEP_WIDTH - 13, 89);
		graphics.setFont(FontManager.getRunescapeBoldFont());
		final FontMetrics font = graphics.getFontMetrics();
		int y = top + 20;
		graphics.setColor(new Color(128, 0, 0));
		for (String line : wrap(prompt, font, STEP_WIDTH - 34))
		{
			graphics.drawString(line, (STEP_WIDTH - font.stringWidth(line)) / 2, y);
			y += LINE;
		}
		graphics.setColor(Color.BLACK);
		graphics.drawString(typed, (STEP_WIDTH - font.stringWidth(typed)) / 2, top + 76);
		if (cursor)
		{
			graphics.fillRect((STEP_WIDTH + font.stringWidth(typed)) / 2 + 1, top + 64, 1, 13);
		}
	}

	private static void box(Graphics2D graphics, ReplicaTracker tracker)
	{
		final Dimension[] size = new Dimension[1];
		final BufferedImage image = Pictures.picture(g -> size[0] = tracker.canvasBoxOverlay.render(g));
		graphics.drawImage(image.getSubimage(8, 8, size[0].width, size[0].height), (STEP_WIDTH - size[0].width) / 2, CONTENT + 30, null);
	}

	private static void text(Graphics2D graphics, String words, int x, int y, Font font, Color color)
	{
		graphics.setFont(font);
		graphics.setColor(Color.BLACK);
		graphics.drawString(words, x + 1, y + 1);
		graphics.setColor(color);
		graphics.drawString(words, x, y);
	}

	private static Graphics2D graphics(BufferedImage image)
	{
		final Graphics2D graphics = image.createGraphics();
		graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		return graphics;
	}

	/** The Tracker tab, with a name for each part. */
	private void trackerTab() throws Exception
	{
		final ReplicaTracker tracker = Pictures.asInstalled();
		tracker.xp.put(Skill.STRENGTH, 1_741_800);
		tracker.xp.put(Skill.HITPOINTS, 1_423_900);
		tracker.xp.put(Skill.SLAYER, 846_000);
		tracker.launch().login().pass(1000);
		tracker.typeTarget(Skill.STRENGTH, "80");
		for (int minute = 0; minute < 60; minute++)
		{
			tracker.gain(Skill.STRENGTH, 803);
			tracker.gain(Skill.HITPOINTS, 268);
			tracker.gain(Skill.SLAYER, 200);
			tracker.pass(60_000);
		}
		tracker.row(Skill.SLAYER).changeCompactView(true);
		tracker.drawPanel(true);
		final PluginPanel sidebar = tracker.sidebarPanel();
		final XpInfoBox row = tracker.row(Skill.STRENGTH);
		final Component cog = Pictures.find(row, RowButtons.COG);
		SwingUtilities.invokeAndWait(() -> cog.getParent().setVisible(true));
		final int height = 252;
		final BufferedImage panel = component(sidebar, PluginPanel.PANEL_WIDTH, height);
		final List<Label> labels = new ArrayList<>();
		labels.add(new Label("Switch to your settings", at(Pictures.find(sidebar, "Settings"), sidebar, 0.9, 0.5)));
		labels.add(new Label("Total for all skills", at(tracker.shrinkAll().getParent(), sidebar, 0.8, 0.4)));
		labels.add(new Label("This skill's four stats", at(row, sidebar, 0.97, 0.3)));
		labels.add(new Label("Set this skill's target or bar colour", at(cog, sidebar, 0.5, 1.1)));
		labels.add(new Label("This skill's progress to its target", at(row, sidebar, 0.7, 0.93)));
		labels.add(new Label("Click a skill to shrink or expand it", at(tracker.row(Skill.SLAYER), sidebar, 0.98, 0.5)));
		pictures.save("side-panel", labelled(panel, labels));
	}

	/** The Settings tab from top to bottom with every section open, in three pictures. */
	private void settingsTab() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		final SettingsPanel panel = window.panel;
		SwingUtilities.invokeAndWait(() ->
		{
			for (Component section : panel.getComponents())
			{
				final Component contents = section instanceof Container && ((Container) section).getComponentCount() == 2 ? ((Container) section).getComponent(1) : null;
				if (contents != null && !contents.isVisible())
				{
					((AbstractButton) ((Container) section).getComponent(0)).doClick();
				}
			}
			// So there's something to undo
			((AbstractButton) Pictures.find(panel, "Time left")).doClick();
		});
		final BufferedImage tab = Pictures.window(window);
		part("settings-canvas", tab, panel, "Canvas", "Side panel",
			new Label("Choose a style", spot(panel, "canvasBox", 0.97, 0.5)),
			new Label("Click a stat in the preview to change it", spot(panel, "screen", 0.87, 0.22)),
			new Label("Choose how many skills show at once", spot(panel, "skillsToShow", 0.8, 0.5)),
			new Label("Also show skills that don't have a target", spot(panel, "showTrainedSkills", 0.97, 0.5)),
			new Label("Leave your combat skills out of that", spot(panel, "hideCombatSkills", 0.97, 0.5)),
			new Label("Get a notification when you reach a target", spot(panel, "notifyTarget", 0.97, 0.5)));
		part("settings-side", tab, panel, "Side panel", "Progress bars",
			new Label("Undo a preset you tried", spot(panel, "Actions", 0.93, -0.6)),
			new Label("Pick a preset to change the stats and bar text", spot(panel, "Actions", 0.95, 0.5)),
			new Label("Change one stat for all skills", spot(panel, "side", 0.97, 0.18)),
			new Label("Change the middle text on all bars", spot(panel, "side", 0.72, 0.68)));
		part("settings-bars", tab, panel, "Progress bars", null,
			new Label("Default bar colour, unless a skill has its own", spot(panel, "defaultBarColor", 0.97, 0.4)),
			new Label("Hide a skill after this long without XP", spot(panel, "hideAfter", 0.8, 0.5)),
			new Label("Pause a skill after this long without XP", spot(panel, "pauseSkillAfter", 0.8, 0.5)),
			new Label("Keep your XP gained and XP/hr when you close RuneLite", spot(panel, "saveState", 0.97, 0.5)),
			new Label("Reset every setting, but keep your targets", spot(panel, "Reset all settings", 0.95, 0.5)),
			new Label("Report a bug or share an idea", spot(panel, "Suggest an idea", 0.95, 0.5)));
	}

	/** One section's heading down to the next one's, or to the end. */
	private void part(String name, BufferedImage tab, SettingsPanel panel, String from, String to, Label... labels) throws Exception
	{
		final int top = spot(panel, from, 0, 0).y;
		final int bottom = to == null ? tab.getHeight() : spot(panel, to, 0, 0).y - 8;
		for (Label label : labels)
		{
			label.at.y -= top;
		}
		pictures.save(name, labelled(tab.getSubimage(0, top, tab.getWidth(), bottom - top), List.of(labels)));
	}

	private static Point spot(SettingsPanel panel, String name, double across, double down)
	{
		return at(Pictures.find(panel, name), panel, across, down);
	}

	/** One skill being trained, one that's idle and one that's paused. */
	private void idle() throws Exception
	{
		final ReplicaTracker tracker = Pictures.asInstalled();
		for (Skill skill : IDLE)
		{
			tracker.xp.put(skill, Experience.getXpForLevel(75) + 9000);
		}
		tracker.launch().login().pass(1000);
		for (Skill skill : IDLE)
		{
			tracker.typeTarget(skill, "80");
		}
		for (int minute = 0; minute < 64; minute++)
		{
			for (Skill skill : IDLE)
			{
				if (skill == IDLE[0] || minute < 60)
				{
					tracker.gain(skill, 803);
				}
			}
			tracker.pass(60_000);
		}
		tracker.gain(IDLE[0], 803);
		tracker.plugin.pauseSkill(IDLE[2], true);
		tracker.pass(1000);
		final BufferedImage box = Pictures.picture(g -> tracker.canvasBoxOverlay.render(g));
		final BufferedImage image = new BufferedImage(box.getWidth(), box.getHeight() + 24, BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = image.createGraphics();
		graphics.setColor(BACKGROUND);
		graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
		graphics.drawImage(box, 0, 12, null);
		graphics.dispose();
		pictures.save("idle", labelled(image, List.of(
			new Label("You're training this one", new Point(box.getWidth() - 8, 30)),
			new Label("Idle: no XP for a while", new Point(box.getWidth() - 8, 65)),
			new Label("Paused: the clock is stopped until your next XP", new Point(box.getWidth() - 8, 82)))));
	}

	private static Point at(Component part, Component in, double across, double down)
	{
		return SwingUtilities.convertPoint(part, (int) (part.getWidth() * across), (int) (part.getHeight() * down), in);
	}

	private static BufferedImage component(JComponent component, int width, int height) throws Exception
	{
		final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		SwingUtilities.invokeAndWait(() ->
		{
			// Off screen, some of it is only drawn once Swing thinks it's showing
			component.addNotify();
			// Labels only know their height once they have a width
			for (int pass = 0; pass < 3; pass++)
			{
				component.setSize(width, height);
				Pictures.layOut((Container) component);
			}
			final Graphics2D graphics = image.createGraphics();
			graphics.setColor(ColorScheme.DARK_GRAY_COLOR);
			graphics.fillRect(0, 0, width, height);
			component.printAll(graphics);
			graphics.dispose();
		});
		return image;
	}

	private static class Label
	{
		private final String words;
		private final Point at;

		private Label(String words, Point at)
		{
			this.words = words;
			this.at = at;
		}
	}

	/** The names in a column on the right, each with a line to its part. */
	private static BufferedImage labelled(BufferedImage image, List<Label> labels)
	{
		final int x = image.getWidth() + 19;
		final int[] middles = middles(labels);
		final int last = labels.size() - 1;
		final int height = Math.max(image.getHeight(), middles[last] + half(labels.get(last)) + LABEL_GAP);
		final BufferedImage labelled = new BufferedImage(x + 14 + LABEL_WIDTH + LABEL_GAP, height, BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = graphics(labelled);
		graphics.setColor(BACKGROUND);
		graphics.fillRect(0, 0, labelled.getWidth(), labelled.getHeight());
		graphics.drawImage(image, 0, 0, null);
		for (int i = 0; i < labels.size(); i++)
		{
			final Label label = labels.get(i);
			final List<String> lines = evenly(label.words, graphics.getFontMetrics(FontManager.getRunescapeFont()));
			final int y = middles[i];
			graphics.setColor(STEP);
			graphics.fillOval(label.at.x - 3, label.at.y - 3, 6, 6);
			graphics.drawLine(label.at.x, label.at.y, x, y);
			number(graphics, i + 1, x, y);
			for (int line = 0; line < lines.size(); line++)
			{
				text(graphics, lines.get(line), x + 14, y + 6 + LINE * line - LINE * (lines.size() - 1) / 2, FontManager.getRunescapeFont(), Color.WHITE);
			}
		}
		graphics.dispose();
		return labelled;
	}

	/** Beside their parts, or lower where the one above needs the room. */
	private static int[] middles(List<Label> labels)
	{
		final int[] middles = new int[labels.size()];
		int bottom = 0;
		for (int i = 0; i < middles.length; i++)
		{
			final int half = half(labels.get(i));
			middles[i] = Math.max(bottom + LABEL_GAP + half, labels.get(i).at.y);
			bottom = middles[i] + half;
		}
		return middles;
	}

	private static int half(Label label)
	{
		final FontMetrics font = new Canvas().getFontMetrics(FontManager.getRunescapeFont());
		return Math.max(10, evenly(label.words, font).size() * LINE / 2);
	}

	private static void number(Graphics2D graphics, int number, int x, int y)
	{
		graphics.setColor(STEP);
		graphics.fillOval(x - 9, y - 9, 18, 18);
		graphics.setFont(FontManager.getRunescapeBoldFont());
		graphics.setColor(Color.BLACK);
		final String words = String.valueOf(number);
		graphics.drawString(words, x - graphics.getFontMetrics().stringWidth(words) / 2, y + 6);
	}

	private static void outline(Graphics2D graphics, Rectangle around)
	{
		graphics.setColor(STEP);
		graphics.setStroke(new BasicStroke(2));
		graphics.drawRect(around.x, around.y, around.width, around.height);
		graphics.setStroke(new BasicStroke(1));
	}

	private static void mouse(Graphics2D graphics, Point at)
	{
		final Polygon arrow = new Polygon(new int[]{0, 0, 4, 7, 10, 7, 12}, new int[]{0, 16, 12, 19, 17, 11, 11}, 7);
		arrow.translate(at.x, at.y);
		graphics.setColor(Color.WHITE);
		graphics.fillPolygon(arrow);
		graphics.setColor(Color.BLACK);
		graphics.drawPolygon(arrow);
	}
}
