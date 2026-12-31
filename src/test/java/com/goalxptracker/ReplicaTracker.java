package com.goalxptracker;

import com.goalxptracker.compare.Tracker;
import com.google.inject.Injector;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.StatChanged;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.ui.overlay.components.LayoutableRenderableEntity;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import org.mockito.Mockito;

/**
 * This plugin.
 */
public class ReplicaTracker extends Tracker
{
	GoalXpTrackerPlugin plugin;
	private boolean sinceReset;

	ReplicaTracker()
	{
		// As RuneLite's are to start with. Ours start different on purpose.
		settings.put("canvasBox", CanvasBox.CLASSIC.name());
		settings.put("canvasStat1", XpPanelLabel.XP_GAINED.name());
		settings.put("canvasStat2", XpPanelLabel.XP_HOUR.name());
		settings.put("xpPanelLabel4", XpPanelLabel.ACTIONS_LEFT.name());
		settings.put("showIntermediateLevels", false);
		settings.put("showTrainedSkills", true);
		settings.put("hideAfter", 0);
		settings.put("resetSkillRateAfter", 0);
	}

	/** With XP/hr worked out as RuneLite does, to compare everything else. RecentRateTest checks ours. */
	static ReplicaTracker sinceReset()
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.sinceReset = true;
		return tracker;
	}

	private static class SinceReset extends XpState
	{
		@Override
		XpStateSingle create(Skill skill, long startXp)
		{
			return new XpStateSingle(startXp);
		}
	}

	/** As when it's picked on the settings screen. */
	void pickCanvasBox(CanvasBox box)
	{
		settings.put("canvasBox", box.name());
		final ConfigChanged event = new ConfigChanged();
		event.setGroup(GoalXpTrackerPlugin.CONFIG_GROUP);
		event.setKey("canvasBox");
		plugin.onConfigChanged(event);
	}

	List<CanvasRow> canvasRows()
	{
		return plugin.getCanvasRows();
	}

	/** Whether its Classic box is there and drawn. */
	@Override
	public boolean onCanvas(Skill skill)
	{
		return super.onCanvas(skill) && !plugin.isStopped(skill);
	}

	/** What the tooltip says with the mouse on this skill's Classic box. */
	@Override
	protected void nextFrame()
	{
		if (settings.get("canvasBox") != CanvasBox.CLASSIC.name())
		{
			plugin.fitCanvasRows(plugin.getCanvasRows());
		}
	}

	String classicHover(Skill skill) throws ReflectiveOperationException
	{
		final Field field = GoalXpTrackerPlugin.class.getDeclaredField("tooltipManager");
		field.setAccessible(true);
		final TooltipManager tooltips = (TooltipManager) field.get(plugin);
		tooltips.clear();
		overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay && ((XpInfoBoxOverlay) o).getSkill() == skill).findFirst().get().onMouseOver();
		final Graphics2D real = new BufferedImage(300, 300, BufferedImage.TYPE_INT_ARGB).createGraphics();
		final List<String> words = new ArrayList<>();
		final Graphics2D spy = Mockito.mock(Graphics2D.class, Mockito.withSettings().defaultAnswer(i ->
		{
			if (i.getMethod().getName().equals("drawString"))
			{
				words.add(i.getArgument(0).toString());
			}
			return i.getMethod().invoke(real, i.getArguments());
		}));
		((LayoutableRenderableEntity) tooltips.getTooltips().get(0).getComponent()).render(spy);
		return words.toString();
	}

	@Override
	protected Class<?> configClass()
	{
		return XpTrackerConfig.class;
	}

	@Override
	protected Class<?> xpClientClass()
	{
		return null;
	}

	@Override
	protected void create(Injector injector)
	{
		plugin = (sinceReset ? injector.createChildInjector(b -> b.bind(XpState.class).to(SinceReset.class)) : injector)
			.getInstance(GoalXpTrackerPlugin.class);
	}

	@Override
	protected void startUp() throws Exception
	{
		plugin.startUp();
	}

	@Override
	protected void shutDown() throws Exception
	{
		plugin.shutDown();
	}

	@Override
	protected void send(Object event)
	{
		if (event instanceof StatChanged)
		{
			plugin.onStatChanged((StatChanged) event);
		}
		else if (event instanceof GameTick)
		{
			plugin.onGameTick((GameTick) event);
		}
		else if (event instanceof GameStateChanged)
		{
			plugin.onGameStateChanged((GameStateChanged) event);
		}
		else if (event instanceof RuneScapeProfileChanged)
		{
			plugin.onRuneScapeProfileChanged((RuneScapeProfileChanged) event);
		}
		else if (event instanceof ClientShutdown)
		{
			plugin.onClientShutdown((ClientShutdown) event);
		}
		else if (event instanceof ConfigChanged)
		{
			plugin.onConfigChanged((ConfigChanged) event);
		}
		else
		{
			plugin.onMenuEntryAdded((MenuEntryAdded) event);
		}
	}

	@Override
	protected void tickSkillTimes()
	{
		plugin.tickSkillTimes();
	}

	@Override
	protected void tickStateSave()
	{
		plugin.tickStateSave();
	}

	@Override
	protected void moved(Skill skill, int position)
	{
		plugin.updateSkillOrderState(skill, position);
	}

	@Override
	protected Skill skillOf(Component box)
	{
		return ((XpInfoBox) box).getSkill();
	}

	@Override
	public JComponent panel()
	{
		return page(XpPanel.class);
	}

	/** What's on one of the sidebar panel's tabs, or null when it isn't the one shown. */
	<P extends Component> P page(Class<P> type)
	{
		return find(sidebarPanel(), type);
	}

	XpInfoBox row(Skill skill)
	{
		return (XpInfoBox) box(skill);
	}

	/** What the cog and "Set target" in the side panel open. PanelWindowTest really clicks those. */
	TargetPopup popup(Skill skill)
	{
		return row(skill).createTargetPopup();
	}

	/** The popup at the size it opens at, with everything in its place, so what fits can be measured. */
	TargetPopup laidOutPopup(Skill skill)
	{
		drawPanel(); // The popup is as wide as its row
		TargetPopup popup = popup(skill);
		popup.setSize(popup.getPreferredSize());
		layOut(popup);
		return popup;
	}

	static <P extends Component> P find(Component in, Class<P> type)
	{
		if (type.isInstance(in))
		{
			return type.cast(in);
		}
		if (in instanceof Container)
		{
			for (Component child : ((Container) in).getComponents())
			{
				P found = find(child, type);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** The part with this name, or null. */
	static Component find(Component in, String name)
	{
		if (name.equals(in.getName()))
		{
			return in;
		}
		if (in instanceof Container)
		{
			for (Component child : ((Container) in).getComponents())
			{
				Component found = find(child, name);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}

	/** Presses the left mouse button on something, or clicks it when it's a button. */
	static void press(Component c)
	{
		if (c instanceof JButton)
		{
			((JButton) c).doClick(0);
			return;
		}
		mouse(c, MouseEvent.MOUSE_PRESSED, 1, 1);
		flush();
	}

	static void mouse(Component c, int event, int x, int y)
	{
		c.dispatchEvent(new MouseEvent(c, event, 0, 0, x, y, 1, false, event == MouseEvent.MOUSE_PRESSED ? MouseEvent.BUTTON1 : MouseEvent.NOBUTTON));
	}

	/** Drags a row to the top or bottom of the others with the mouse. {@code beforeRelease} runs with the button still down. */
	void dragWithMouse(Skill skill, boolean toTop, Runnable beforeRelease) throws Exception
	{
		drawPanel(); // Gives the rows their places
		final Component row = ((Container) row(skill)).getComponent(0);
		SwingUtilities.invokeAndWait(() ->
		{
			final Container rows = boxes();
			final int from = SwingUtilities.convertPoint(row, 0, 5, rows).y;
			final int to = toTop ? 0 : rows.getHeight();
			drag(row, rows, MouseEvent.MOUSE_PRESSED, from);
			for (int y = from; Math.abs(y - to) > 3; y += toTop ? -3 : 3)
			{
				drag(row, rows, MouseEvent.MOUSE_DRAGGED, y);
				rows.doLayout();
			}
			beforeRelease.run();
			drag(row, rows, MouseEvent.MOUSE_RELEASED, to);
		});
	}

	private static void drag(Component row, Container rows, int event, int y)
	{
		final int x = 50;
		final java.awt.Point at = row.getParent().getParent() == null ? new java.awt.Point(x, y) : SwingUtilities.convertPoint(rows, x, y, row);
		row.dispatchEvent(new MouseEvent(row, event, 0, MouseEvent.BUTTON1_DOWN_MASK, at.x, at.y, 1, false, MouseEvent.BUTTON1));
	}

	JLabel shrinkAll()
	{
		return (JLabel) find(panel(), "shrinkAll");
	}

	/** Gives RuneLite's rows the columns ours have. */
	public static void spreadStats(Container in)
	{
		for (Component child : in.getComponents())
		{
			if (child instanceof Container)
			{
				spreadStats((Container) child);
			}
		}
		if (in.getLayout() instanceof DynamicGridLayout && in.getComponentCount() == 4)
		{
			in.setLayout(new XpInfoBox.StatsLayout());
		}
	}

	/** Everything but the button RuneLite's doesn't have. */
	BufferedImage drawPanelWithoutShrinkAll()
	{
		flush();
		BufferedImage image = drawPanel();
		JLabel button = shrinkAll();
		Rectangle at = SwingUtilities.convertRectangle(button.getParent(), button.getBounds(), panel());
		Graphics2D graphics = image.createGraphics();
		graphics.setColor(ColorScheme.DARKER_GRAY_COLOR);
		graphics.fill(at);
		graphics.dispose();
		return image;
	}

	@Override
	protected String snapshot(Skill skill)
	{
		// Without the numbers RuneLite's doesn't have
		return plugin.getSkillSnapshot(skill).toString().replaceAll("rateXp=\\d+, rateSeconds=\\d+, lapXp=[\\d.]+, sessionXpPerHour=\\d+, ", "");
	}

	@Override
	protected String originalItem(String item)
	{
		switch (item)
		{
			case "Set target":
			case "Change target":
			case "Clear target":
				return null;
			case "Reset other skills":
				return "Reset others";
			case "Reset XP/hr":
				return "Reset/hr";
			default:
				return item;
		}
	}
}
