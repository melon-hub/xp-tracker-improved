package com.goalxptracker;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Notification;
import net.runelite.client.ui.laf.RuneLiteLAF;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.FISHING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.BeforeClass;
import org.junit.Test;

public class SettingsPagesTest
{
	private static final String GROUP = "goal-xp-tracker";

	@BeforeClass
	public static void look() throws Exception
	{
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
	}

	private static ReplicaTracker tracker(CanvasBox box) throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.settings.remove("canvasBox");
		tracker.configured.put("canvasBox", box.name());
		tracker.xp.put(ATTACK, 496_254);
		tracker.xp.put(FISHING, 496_254);
		return tracker;
	}

	@Test
	public void tickingDontTrack99RemovesThe99s() throws Exception
	{
		final ReplicaTracker tracker = tracker(CanvasBox.ONE_BOX);
		tracker.xp.put(ATTACK, 14_000_000);
		tracker.launch().login().pass(1000);
		tracker.gain(ATTACK, 100);
		tracker.gain(FISHING, 100);
		assertEquals(2, tracker.canvasRows().size());
		tracker.settings.put("hideMaxed", true);
		tracker.configChanged("hideMaxed", "true");
		tracker.pass(1000, 60_000, 60_000);
		settle();
		assertEquals("side panel", List.of(FISHING), tracker.skillsInPanel());
		assertEquals("on screen", 1, tracker.canvasRows().size());
	}

	@Test
	public void classicBoxFromTheSidePanelSurvivesAnotherStyle() throws Exception
	{
		final ReplicaTracker tracker = tracker(CanvasBox.CLASSIC);
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		tracker.launch().login().pass(1000);
		tracker.gain(FISHING, 100);
		tracker.panelMenu(FISHING, "Add to canvas");
		assertTrue("there to start with", tracker.onCanvas(FISHING));
		tracker.configChanged("canvasBox", "ONE_BOX");
		tracker.configChanged("canvasBox", "CLASSIC");
		assertTrue("back on Classic", tracker.onCanvas(FISHING));
	}

	@Test
	public void tickingSkillsTabOptionOnClassicShowsTheTargetsBox() throws Exception
	{
		final ReplicaTracker tracker = tracker(CanvasBox.ONE_BOX);
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		tracker.launch().login().pass(1000);
		tracker.gain(FISHING, 100);
		tracker.typeTarget(FISHING, "75");
		tracker.configChanged("canvasBox", "CLASSIC");
		tracker.settings.put("skillTabOverlayMenuOptions", true);
		tracker.configChanged("skillTabOverlayMenuOptions", "true");
		final boolean now = tracker.onCanvas(FISHING);
		tracker.configChanged("canvasBox", "ONE_BOX");
		tracker.configChanged("canvasBox", "CLASSIC");
		assertTrue(tracker.onCanvas(FISHING));
		assertTrue("the same settings showed no box a moment ago", now);
	}

	@Test
	public void undoIsHiddenWhenYoureBackWhereYouStarted() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		window.configManager.setConfiguration(GROUP, "progressBarLabel", "TIME_TO_LEVEL");
		window.configManager.setConfiguration(GROUP, "xpPanelLabel1", "TIME_TO_LEVEL");
		window.configManager.setConfiguration(GROUP, "xpPanelLabel4", "ACTIONS_LEFT");
		settle();
		final List<String> before = saved(window);
		click(window, "XP rates");
		click(window, "Time left");
		assertEquals(before, saved(window));
		final JButton undo = undo(window);
		SwingUtilities.invokeAndWait(() -> assertFalse("Undo would do nothing", undo.isVisible()));
	}

	@Test
	public void theTwoResetsAgreeAboutBarColours() throws Exception
	{
		final List<String> left = new ArrayList<>();
		for (boolean ours : new boolean[]{true, false})
		{
			final SettingsWindow window = new SettingsWindow();
			final ConfigManager cm = window.configManager;
			cm.setConfiguration(GROUP, "barColor_ATTACK", "METALS");
			settle();
			if (ours)
			{
				click(window, "Reset all settings");
				click(window, "Reset all settings");
			}
			else
			{
				// What RuneLite's page does after its question
				final GoalXpTrackerPlugin plugin = new GoalXpTrackerPlugin();
				for (String each : new String[]{"configManager", "xpTrackerConfig"})
				{
					final java.lang.reflect.Field field = GoalXpTrackerPlugin.class.getDeclaredField(each);
					field.setAccessible(true);
					field.set(plugin, each.equals("configManager") ? cm : cm.getConfig(XpTrackerConfig.class));
				}
				SwingUtilities.invokeAndWait(() ->
				{
					cm.setDefaultConfiguration(cm.getConfig(XpTrackerConfig.class), true);
					plugin.resetConfiguration();
				});
			}
			left.add(String.valueOf(cm.getConfiguration(GROUP, "barColor_ATTACK")));
		}
		assertEquals("ours, then RuneLite's", left.get(0), left.get(1));
	}

	@Test
	public void labelsReachRowsAtTheLoginScreenAndNothingSticks() throws Exception
	{
		final ReplicaTracker tracker = tracker(CanvasBox.ONE_BOX);
		tracker.settings.remove("xpPanelLabel4");
		tracker.launch().login().pass(1000);
		tracker.gain(FISHING, 100);
		tracker.logout();
		for (String label : new String[]{"NOTHING", "XP_LEFT", "NOTHING", "TIME_TO_LEVEL"})
		{
			for (int i = 1; i <= 4; i++)
			{
				tracker.configChanged("xpPanelLabel" + i, label);
			}
			tracker.pass(1000);
			settle();
			for (JComponent stat : tracker.row(FISHING).getStats())
			{
				assertEquals(label, label.equals("NOTHING"), ((javax.swing.JLabel) stat).getText().isEmpty());
			}
		}
	}

	@Test
	public void bothCanvasStatsAreClickableInEveryStyle() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		for (CanvasBox box : CanvasBox.values())
		{
			click(window, box.getName());
			for (XpPanelLabel first : XpPanelLabel.values())
			{
				for (XpPanelLabel second : XpPanelLabel.values())
				{
					statsAreClickable(window, box, first, second);
				}
			}
		}
	}

	private void statsAreClickable(SettingsWindow window, CanvasBox box, XpPanelLabel... lines) throws Exception
	{
		window.configManager.setConfiguration(GROUP, "canvasStat1", lines[0]);
		window.configManager.setConfiguration(GROUP, "canvasStat2", lines[1]);
		draw(window, "screen");
		final Component a = named(window.panel, "canvasStat1");
		final Component b = named(window.panel, "canvasStat2");
		// An empty one beside a stat in the middle of a slim bar has the least room
		final int width = box == CanvasBox.SLIM_BARS ? 20 : box == CanvasBox.ONE_BOX ? 30 : 40;
		assertTrue(box + " " + Arrays.toString(lines) + " " + a.getBounds() + " " + b.getBounds(), a.getHeight() >= 10 && b.getHeight() >= 10
			&& a.getWidth() >= width && b.getWidth() >= width && !a.getBounds().intersects(b.getBounds()));
		assertTrue(a.getParent().contains(b.getX() + b.getWidth(), b.getY()));
	}

	@Test
	public void halfTypedLimitSurvivesClassicAndBackAndOutsideChangeWins() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		final JSpinner spinner = (JSpinner) named(window.panel, "skillsToShow");
		final JFormattedTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
		SwingUtilities.invokeAndWait(() -> field.setText("2"));
		click(window, "Classic");
		assertEquals("0", window.configManager.getConfiguration(GROUP, "skillsToShow"));
		window.configManager.setConfiguration(GROUP, "skillsToShow", 5);
		settle();
		click(window, "One box");
		assertEquals("5", field.getText());
		assertTrue(spinner.getParent().isVisible());
	}

	@Test
	public void resetPutsEveryControlBack() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		final int[] before = draw(window, "side");
		final int[] screen = draw(window, "screen");
		click(window, "Classic");
		click(window, "Actions");
		click(window, "Heat up");
		window.configManager.setConfiguration(GROUP, "notifyTarget", Notification.ON.withOverride(true).withVolume(37));
		window.configManager.setConfiguration(GROUP, "skillsToShow", 1);
		settle();
		click(window, "Reset all settings");
		click(window, "Reset all settings");
		assertTrue(Arrays.equals(before, draw(window, "side")));
		assertTrue(Arrays.equals(screen, draw(window, "screen")));
		assertFalse(((AbstractButton) named(window.panel, "notifyTarget")).isSelected());
		SwingUtilities.invokeAndWait(() -> assertFalse(undo(window).isVisible()));
	}

	@Test
	public void resetFromEitherPageReachesTheTracker() throws Exception
	{
		final ReplicaTracker tracker = tracker(CanvasBox.CLASSIC);
		tracker.launch().login().pass(1000);
		tracker.gain(FISHING, 100);
		tracker.choose(FISHING, "Add to canvas");
		final BufferedImage before = tracker.drawPanel(true);
		tracker.configChanged("defaultBarColor", "METALS");
		tracker.configChanged("progressBarLabel", "TIME_TO_LEVEL");
		assertFalse(same(before, tracker.drawPanel(true)));
		tracker.configChanged("defaultBarColor", "RUNELITE");
		tracker.configChanged("progressBarLabel", "PERCENTAGE");
		tracker.configChanged("canvasBox", "ONE_BOX");
		assertTrue(same(before, tracker.drawPanel(true)));
		assertFalse(tracker.onCanvas(FISHING) && tracker.overlays.size() > 0);
		assertEquals(1, tracker.canvasRows().size());
	}

	private static boolean same(BufferedImage a, BufferedImage b)
	{
		return Arrays.equals(a.getRGB(0, 0, a.getWidth(), a.getHeight(), null, 0, a.getWidth()), b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth()));
	}

	private static List<String> saved(SettingsWindow window)
	{
		final List<String> values = new ArrayList<>();
		SettingsPanel.LOOKS.forEach(key -> values.add(window.configManager.getConfiguration(GROUP, key)));
		return values;
	}

	private static JButton undo(SettingsWindow window)
	{
		final List<Component> all = new ArrayList<>();
		collect(window.panel, all);
		return (JButton) all.stream().filter(c -> c instanceof JButton && "Undo".equals(((JButton) c).getText())).findFirst().get();
	}

	private static void click(SettingsWindow window, String name) throws Exception
	{
		SwingUtilities.invokeAndWait(((AbstractButton) named(window.panel, name))::doClick);
		settle();
	}

	private static Component named(Container in, String name)
	{
		final List<Component> all = new ArrayList<>();
		collect(in, all);
		return all.stream().filter(c -> name.equals(c.getName())).findFirst().get();
	}

	private static void collect(Container in, List<Component> all)
	{
		for (Component c : in.getComponents())
		{
			all.add(c);
			if (c instanceof Container)
			{
				collect((Container) c, all);
			}
		}
	}

	private static void settle() throws Exception
	{
		for (int i = 0; i < 4; i++)
		{
			SwingUtilities.invokeAndWait(() -> { });
		}
	}

	private static int[] draw(SettingsWindow window, String name) throws Exception
	{
		settle();
		final Container part = (Container) named(window.panel, name);
		final int[][] pixels = new int[1][];
		SwingUtilities.invokeAndWait(() ->
		{
			final Dimension size = new Dimension(215, part.getPreferredSize().height);
			part.setSize(size);
			for (int i = 0; i < 3; i++)
			{
				layout(part);
			}
			final BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
			part.paint(image.createGraphics());
			pixels[0] = image.getRGB(0, 0, size.width, size.height, null, 0, size.width);
		});
		return pixels[0];
	}

	private static void layout(Container in)
	{
		in.doLayout();
		for (Component c : in.getComponents())
		{
			if (c instanceof Container)
			{
				layout((Container) c);
			}
		}
	}
}
