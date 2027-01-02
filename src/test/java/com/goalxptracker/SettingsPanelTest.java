package com.goalxptracker;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.File;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Notification;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.util.LinkBrowser;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

public class SettingsPanelTest
{
	private static final List<String> OTHERS = List.of("canvasStat1", "canvasStat2", "intermediateLevelMarkers");
	/** Everything picked on the previews themselves. */
	private static final List<String> PARTS = Stream.concat(SettingsPanel.LOOKS.stream(), OTHERS.stream().limit(2)).collect(Collectors.toList());

	private static final String GROUP = "goal-xp-tracker";

	private SettingsWindow window;
	private ConfigManager configManager;

	@Before
	public void open() throws Exception
	{
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
		window = new SettingsWindow();
		configManager = window.configManager;
	}

	/** Fails when a setting is added without a place on this panel. */
	@Test
	public void everySettingHasOneControl()
	{
		for (ConfigItemDescriptor item : items())
		{
			// Any other type needs a new kind of control
			final Class<?> type = (Class<?>) item.getType();
			assertTrue(item.name(), type.isEnum() || List.of(boolean.class, int.class, Notification.class, Color.class).contains(type));
			// Opens this panel, so it's only on RuneLite's page
			assertEquals(item.name(), item.key().equals("openVisualSettings") ? 0 : 1, find(window.panel, Component.class).stream().filter(c -> item.key().equals(c.getName())).count());
		}
	}

	@Test
	public void settingsChoicesSayWhatTheyAreAndWhichIsPicked() throws Exception
	{
		final List<SettingsChoice> choices = find(window.panel, SettingsChoice.class);
		assertEquals(7, choices.size());
		for (SettingsChoice choice : choices)
		{
			final String name = configManager.getConfigDescriptor(configManager.getConfig(XpTrackerConfig.class)).getItems().stream()
				.filter(i -> i.key().equals(choice.getName())).findFirst().get().name();
			assertEquals(name, choice.getAccessibleContext().getAccessibleName());
			assertTrue(name, choice.getToolTipText().replace("<html>", "").startsWith(name + ": click to change"));
			int picked = 0;
			for (Component item : choice.menu().getComponents())
			{
				assertTrue(item instanceof JRadioButtonMenuItem);
				picked += ((JRadioButtonMenuItem) item).isSelected() ? 1 : 0;
			}
			assertEquals(name, 1, picked);
		}
	}

	@Test
	public void canvasBoxIsPickedWithOneClickAndShownStraightAway() throws Exception
	{
		final XpTrackerConfig config = configManager.getConfig(XpTrackerConfig.class);
		assertEquals(CanvasBox.ONE_BOX, config.canvasBox());
		final Set<List<Integer>> looks = new HashSet<>();
		for (CanvasBox box : CanvasBox.values())
		{
			click(box.getName());
			assertEquals(box, config.canvasBox());
			looks.add(canvas());
		}
		assertEquals(3, looks.size());
	}

	/** Or the scroll bar jumps while you're choosing. */
	@Test
	public void choosingNeverMovesThePage() throws Exception
	{
		preview();
		final int height = window.panel.getPreferredSize().height;
		// Coming back to it is no different
		SwingUtilities.invokeAndWait(window.panel::onActivate);
		preview();
		assertEquals(height, window.panel.getPreferredSize().height);
		for (String name : new String[]{"Slim bars", "Classic", "One box", "Metals", "intermediateLevelMarkers", "currentLevelOnIcon", "Time left", "XP rates", "Undo", "Actions"})
		{
			if (name.equals("Undo"))
			{
				SwingUtilities.invokeAndWait(undo()::doClick);
			}
			else
			{
				click(name);
			}
			preview();
			assertEquals(name, height, window.panel.getPreferredSize().height);
		}
	}

	/** Every pair that fits side by side in the tracker itself. RuneLite wraps the rest too. */
	@Test
	public void statsFitInTheirBoxes() throws Exception
	{
		final int tracker = PluginPanel.PANEL_WIDTH - 2 * PluginPanel.BORDER_OFFSET - 35 - 4;
		final int[] fitted = new int[1];
		for (XpPanelLabel left : XpPanelLabel.values())
		{
			for (XpPanelLabel right : XpPanelLabel.values())
			{
				for (int i = 1; i <= 4; i++)
				{
					configManager.setConfiguration(GROUP, "xpPanelLabel" + i, i % 2 == 1 ? left : right);
				}
				preview();
				SwingUtilities.invokeAndWait(() ->
				{
					window.panel.setSize(PluginPanel.PANEL_WIDTH, 1200);
					layout(window.panel);
					layout(window.panel);
					final List<JComponent> stats = find(window.panel, XpInfoBox.class).get(0).getStats();
					final int text = stats.subList(0, 2).stream().mapToInt(s -> s.getPreferredSize().width - s.getInsets().left - s.getInsets().right).sum();
					if (text <= tracker)
					{
						fitted[0]++;
						stats.forEach(s -> assertTrue(left + ", " + right + ": needs " + s.getPreferredSize().width + ", has " + s.getWidth(), s.getWidth() >= s.getPreferredSize().width));
					}
				});
			}
		}
		assertTrue(fitted[0] + " pairs", fitted[0] > XpPanelLabel.values().length);
	}

	@Test
	public void timesOnTheBarAreNeverCutOff() throws Exception
	{
		for (XpProgressBarLabel label : XpProgressBarLabel.values())
		{
			configManager.setConfiguration(GROUP, "progressBarLabel", label);
			preview();
			fits(find(window.panel, XpInfoBox.class).get(0));

			// The tracker's own bar is narrower
			final ReplicaTracker tracker = new ReplicaTracker();
			tracker.settings.put("progressBarLabel", label.name());
			tracker.xp.put(Skill.FISHING, 5_000_000);
			tracker.launch().login().pass(1000);
			tracker.typeTarget(Skill.FISHING, "99");
			tracker.gain(Skill.FISHING, 900);
			// At first over 10 hours, then days
			for (int minutes : new int[]{6, 60, 600})
			{
				tracker.pass(minutes * 60_000);
				tracker.gain(Skill.FISHING, 5000);
				tracker.drawPanel();
				fits(tracker.row(Skill.FISHING));
			}
		}
	}

	/** What each says for this many seconds to go. */
	@Test
	public void timesReadTheSameWayEverywhere()
	{
		final Object[][] times = {
			{0, "0m 00s", "0m 00s"}, {59, "0m 59s", "0m 59s"}, {2352, "39m 12s", "39m 12s"}, {3599, "59m 59s", "59m 59s"},
			{3600, "1h 00m", "1h 00m"}, {86_399, "23h 59m", "23h 59m"}, {86_400, "1d 0h 00m", "24h 00m"},
			{357_120, "4d 3h 12m", "99h 12m"}, {36_000_000, "416d 16h 00m", "10000h 00m"}};
		for (Object[] time : times)
		{
			// One XP a second
			final XpStateSingle state = new XpStateSingle(0);
			state.update(3600);
			state.setSkillTime(3_600_000);
			state.updateGoals(3600, 0, 3600 + (int) time[0]);
			final XpSnapshotSingle snapshot = state.snapshot();
			assertEquals(time[1], snapshot.getTimeTillGoal());
			assertEquals(time[2], snapshot.getTimeTillGoalHours());
			assertEquals(time[2], snapshot.getTimeTillGoalShort());
		}
	}

	@Test
	public void defaultsPlayersStartWith()
	{
		final XpTrackerConfig config = configManager.getConfig(XpTrackerConfig.class);
		assertFalse(config.prioritizeRecentXpSkills());
		assertTrue(config.showIntermediateLevels());
		assertEquals(XpPanelLabel.TIME_TO_LEVEL, config.xpPanelLabel4());
		assertEquals(CanvasBox.ONE_BOX, config.canvasBox());
		assertEquals(0, config.skillsToShow());
		assertTrue(config.showCurrentLevel());
		assertTrue(config.matchResourcePack());
		assertEquals(XpPanelLabel.XP_HOUR, config.canvasStat1());
		assertEquals(XpPanelLabel.TIME_TO_LEVEL, config.canvasStat2());
		assertTrue(config.skillTabOverlayMenuOptions());
		assertFalse(config.notifyTarget().isEnabled());
		assertEquals(DefaultBarColor.RUNELITE, config.defaultBarColor());
		assertTrue(config.pauseOnLogout());
		assertEquals(0, config.pauseSkillAfter());
		assertEquals(10, config.hideAfter());
		assertEquals(10, config.resetSkillRateAfter());
		assertEquals(3, config.idleAfter());
		assertTrue(config.saveState());
		assertFalse(config.hideMaxed());
	}

	/** 5M to 200M at 10K an hour, in the side panel's own rows. */
	@Test
	public void veryLongTimesAreNotCutOff() throws Exception
	{
		for (XpProgressBarLabel label : XpProgressBarLabel.values())
		{
			final ReplicaTracker tracker = new ReplicaTracker();
			tracker.settings.put("progressBarLabel", label.name());
			for (int i = 1; i <= 4; i++)
			{
				tracker.settings.put("xpPanelLabel" + i, "TIME_TO_LEVEL");
			}
			tracker.xp.put(Skill.FISHING, 5_000_000);
			tracker.launch().login().pass(1000);
			tracker.typeTarget(Skill.FISHING, "200m");
			tracker.gain(Skill.FISHING, 10);
			for (int i = 0; i < 60; i++)
			{
				tracker.pass(60_000);
				tracker.gain(Skill.FISHING, 170);
			}
			assertTrue(tracker.panelText(), tracker.panelText().matches("(?s).*19\\d\\d\\dh \\d\\dm.*"));
			tracker.drawPanel();
			fits(tracker.row(Skill.FISHING));
			for (JLabel text : find(tracker.row(Skill.FISHING), JLabel.class))
			{
				assertTrue(text.getText() + " has " + text.getWidth(), text.getText() == null || text.getText().isEmpty() || text.getWidth() >= text.getPreferredSize().width);
			}
		}
	}

	private static void fits(XpInfoBox row)
	{
		for (Component text : row.getProgressBar().getComponents())
		{
			assertTrue(((JLabel) text).getText(), text.getWidth() >= text.getPreferredSize().width);
		}
	}

	/** Empty ones take no room in the tracker, and can still be clicked on the settings screen. */
	@Test
	public void nothingIsTidyInTheTrackerAndStillClickable() throws Exception
	{
		final String[][] looks = {
			{"XP_GAINED", "XP_LEFT", "XP_HOUR", "NOTHING"},
			{"XP_GAINED", "NOTHING", "XP_HOUR", "NOTHING"},
			{"XP_GAINED", "XP_LEFT", "NOTHING", "NOTHING"},
			{"NOTHING", "NOTHING", "XP_HOUR", "NOTHING"},
			{"NOTHING", "NOTHING", "NOTHING", "NOTHING"}};
		preview();
		final int height = window.panel.getPreferredSize().height;
		for (String[] look : looks)
		{
			final ReplicaTracker tracker = new ReplicaTracker();
			for (int i = 0; i < 4; i++)
			{
				configManager.setConfiguration(GROUP, "xpPanelLabel" + (i + 1), look[i]);
				tracker.settings.put("xpPanelLabel" + (i + 1), look[i]);
			}
			preview();
			assertEquals("nothing moves", height, window.panel.getPreferredSize().height);
			tracker.launch().login().pass(1000);
			tracker.gain(Skill.FISHING, 900);
			tracker.drawPanel();
			final List<JComponent> stats = tracker.row(Skill.FISHING).getStats();
			SwingUtilities.invokeAndWait(() ->
			{
				window.panel.setSize(PluginPanel.PANEL_WIDTH, 1200);
				layout(window.panel);
				layout(window.panel);
				for (int i = 0; i < 4; i++)
				{
					final Component box = control("xpPanelLabel" + (i + 1));
					assertTrue(box.getBounds().toString(), box.getWidth() >= 40 && box.getHeight() >= 12);
					assertEquals(look[i].equals("NOTHING"), ((JLabel) stats.get(i)).getText().isEmpty());
				}
			});
			if (look[2].equals("NOTHING") && !look[0].equals("NOTHING"))
			{
				final Container all = stats.get(0).getParent();
				final int middle = stats.get(0).getY() + stats.get(0).getHeight() / 2;
				assertTrue("one line is beside the middle of the icon", Math.abs(middle - all.getHeight() / 2) <= 3);
			}
		}
	}

	/** The skill in the preview isn't a combat one, so it doesn't show it. */
	@Test
	public void saysActionsAreBlankForCombatSkills() throws Exception
	{
		for (String label : new String[]{"ACTIONS_LEFT", "XP_LEFT", "ACTIONS_HOUR", "NOTHING"})
		{
			configManager.setConfiguration(GROUP, "xpPanelLabel4", label);
			preview();
			final boolean actions = label.startsWith("ACTIONS");
			assertEquals(label, actions, find(window.panel, JLabel.class).stream().anyMatch(l -> "No actions for melee, Ranged or HP".equals(l.getText())));
			assertEquals(label, actions, ((JComponent) control("xpPanelLabel4")).getToolTipText().contains("blank"));
			// Classic has them for every skill
			configManager.setConfiguration(GROUP, "canvasStat1", label);
			for (CanvasBox box : CanvasBox.values())
			{
				click(box.getName());
				preview();
				assertEquals(label + " " + box, actions && box != CanvasBox.CLASSIC, ((JComponent) control("canvasStat1")).getToolTipText().contains("blank"));
			}
		}
	}

	@Test
	public void barColourShowsInEveryPreviewAndIsMarked() throws Exception
	{
		final Set<List<Integer>> looks = new HashSet<>();
		for (DefaultBarColor color : DefaultBarColor.values())
		{
			click(color.toString());
			assertEquals(color, configManager.getConfig(XpTrackerConfig.class).defaultBarColor());
			looks.add(canvas());
		}
		assertEquals(DefaultBarColor.values().length, looks.size());
	}

	@Test
	public void previewShowsAsManySkillsAsTypedAndClassicHasNoLimit() throws Exception
	{
		final JSpinner spinner = (JSpinner) control("skillsToShow");
		final JFormattedTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
		assertEquals("All", field.getText());
		preview();
		final int height = window.panel.getPreferredSize().height;
		for (String box : new String[]{"One box", "Slim bars"})
		{
			click(box);
			final Set<List<Integer>> looks = new HashSet<>();
			for (String typed : new String[]{"1", "2", "all"})
			{
				SwingUtilities.invokeAndWait(() ->
				{
					field.setText(typed);
					try
					{
						field.commitEdit();
					}
					catch (ParseException e)
					{
						throw new AssertionError(e);
					}
				});
				looks.add(canvas());
				assertEquals(typed.equals("all") ? "0" : typed, configManager.getConfiguration(GROUP, "skillsToShow"));
				assertEquals("nothing moves", height, window.panel.getPreferredSize().height);
			}
			assertEquals(box, 3, looks.size());
			assertTrue(spinner.isEnabled());
		}
		click("Classic");
		canvas();
		assertFalse("it does nothing for Classic", spinner.isEnabled());
		assertEquals("nothing moves", height, window.panel.getPreferredSize().height);
	}

	/** Closed to start with, so the header is the only place that shows the colour in use. */
	@Test
	public void barColourHeaderShowsThePickedOne() throws Exception
	{
		final JButton header = (JButton) control("Progress bars");
		assertFalse(control("defaultBarColor").getParent().isVisible());
		final Set<List<Integer>> looks = new HashSet<>();
		for (DefaultBarColor color : DefaultBarColor.values())
		{
			click(color.toString());
			SwingUtilities.invokeAndWait(() ->
			{
				header.setSize(213, header.getPreferredSize().height);
				header.doLayout();
				final BufferedImage image = new BufferedImage(213, header.getHeight(), BufferedImage.TYPE_INT_RGB);
				header.paint(image.createGraphics());
				looks.add(Arrays.stream(image.getRGB(0, 0, 213, image.getHeight(), null, 0, 213)).boxed().collect(Collectors.toList()));
			});
		}
		assertEquals(DefaultBarColor.values().length, looks.size());
	}

	@Test
	public void bothTickBoxesChangeEveryCanvasBox() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			click(box.getName());
			for (String key : new String[]{"intermediateLevelMarkers", "currentLevelOnIcon"})
			{
				final List<Integer> before = canvas();
				click(key);
				assertFalse(box + " " + key, before.equals(canvas()));
			}
		}
	}

	/** Picks every choice in every list as a player would and looks at the preview's pixels, with nothing tracked or logged in. */
	@Test
	public void previewFollowsEveryChoice() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			click(box.getName());
			for (String key : OTHERS.subList(0, 2))
			{
				final Set<List<Integer>> looks = new HashSet<>();
				for (int i = 0; i < XpPanelLabel.values().length; i++)
				{
					pick(key, i);
					looks.add(canvas());
				}
				assertEquals(box + " " + key, XpPanelLabel.values().length, looks.size());
			}
		}
		for (String key : Stream.concat(PARTS.stream(), Stream.of("intermediateLevelMarkers")).collect(Collectors.toList()))
		{
			final Set<List<Integer>> looks = new HashSet<>();
			if (key.equals("intermediateLevelMarkers"))
			{
				looks.add(preview());
				click(key);
				looks.add(preview());
				assertEquals(key, 2, looks.size());
				continue;
			}

			final int choices = ((SettingsChoice) control(key)).menu().getComponentCount();
			for (int i = 0; i < choices; i++)
			{
				pick(key, i);
				looks.add(preview());
			}
			assertEquals(key, choices, looks.size());
		}
	}

	@Test
	public void levelMarkersShowOnTheCanvasBoxToo() throws Exception
	{
		final List<Integer> before = canvas();
		click("intermediateLevelMarkers");
		assertFalse(before.equals(canvas()));
	}

	@Test
	public void currentLevelCanBeSwitchedOff() throws Exception
	{
		assertTrue("on to start with", ((JCheckBox) control("currentLevelOnIcon")).isSelected());
		final List<Integer> before = canvas();
		click("currentLevelOnIcon");
		assertFalse(before.equals(canvas()));
	}

	@Test
	public void eachPartChangesItsOwnSetting() throws Exception
	{
		for (String key : PARTS)
		{
			final List<String> before = saved(PARTS);
			pick(key, 2);
			pick(key, 0);
			final List<String> after = saved(PARTS);
			for (int i = 0; i < before.size(); i++)
			{
				if (!PARTS.get(i).equals(key))
				{
					assertEquals(before.get(i), after.get(i));
				}
			}
			assertEquals(key.startsWith("progress") ? "PERCENTAGE" : "TIME_TO_LEVEL", configManager.getConfiguration(GROUP, key));
		}
	}

	@Test
	public void undoNeverBringsBackAnotherProfilesLook() throws Exception
	{
		click("Actions");
		assertTrue(undo().isVisible());
		SwingUtilities.invokeAndWait(window.panel::profileChanged);
		assertFalse(undo().isVisible());
	}

	@Test
	public void quickLooksChangeOnlyTheLookAndCanBeUndone() throws Exception
	{
		configManager.setConfiguration(GROUP, "pauseSkillAfter", 7);
		pick("xpPanelLabel1", 6);
		final List<String> mine = look();
		final List<String> others = saved(OTHERS);
		final Set<List<String>> looks = new HashSet<>();
		for (String name : new String[]{"Time left", "XP rates", "Actions"})
		{
			click(name);
			looks.add(look());
			// Every value is one RuneLite can read back
			final XpTrackerConfig config = configManager.getConfig(XpTrackerConfig.class);
			assertEquals(look().get(0), config.xpPanelLabel1().name());
			assertEquals(look().get(3), config.xpPanelLabel4().name());
			assertEquals(look().get(4), config.progressBarLabel().name());
			assertEquals("only the side panel changes", others, saved(OTHERS));
		}
		assertEquals(3, looks.size());
		assertEquals("7", configManager.getConfiguration(GROUP, "pauseSkillAfter"));

		final JButton undo = undo();
		assertTrue(undo.isVisible());
		SwingUtilities.invokeAndWait(undo::doClick);
		assertEquals(mine, look());
		assertFalse(undo.isVisible());
	}

	/** Which words belong to which setting, so two can't be swapped. */
	@Test
	public void everySettingHasItsOwnWords() throws Exception
	{
		final Map<String, String> names = Map.of(
			"notifyTarget", "Notify at target",
			"logoutPausing", "Pause on logout",
			"pauseSkillAfter", "Pause if idle for",
			"resetSkillRateAfter", "Reset XP/hr if idle",
			"idleAfter", "Show as idle after",
			"hideAfter", "Hide if idle for",
			"saveState", "Save between sessions",
			"prioritizeRecentXpSkills", "Recently trained on top",
			"hideMaxed", "Don't track level 99 skills",
			"skillTabOverlayMenuOptions", "Skills tab: Add to canvas");
		names.forEach((key, name) -> assertTrue(key, find(control(key).getParent(), JLabel.class).stream().anyMatch(l -> name.equals(l.getText().replaceAll("<html>|<br>.*", "")))));

		final Map<String, String> choices = Map.of(
			"TIME_TO_LEVEL", "Time left (TTL)", "XP_GAINED", "XP gained", "XP_HOUR", "XP per hour", "SESSION_HOUR", "Session XP per hour", "XP_LEFT", "XP left",
			"ACTIONS_LEFT", "Actions left", "ACTIONS_HOUR", "Actions per hour", "ACTIONS_DONE", "Actions done", "NOTHING", "Nothing");
		for (int i = 0; i < choices.size(); i++)
		{
			pick("xpPanelLabel1", i);
			final Component[] items = ((SettingsChoice) control("xpPanelLabel1")).menu().getComponents();
			final Component picked = items[i];
			assertEquals(choices.get(configManager.getConfiguration(GROUP, "xpPanelLabel1")), ((AbstractButton) picked).getText());
			for (Component other : items)
			{
				assertEquals("only the picked one stands out", other == picked, other.getForeground().equals(ColorScheme.BRAND_ORANGE));
			}
		}
	}

	@Test
	public void presetsShowWhatTheySayAndThePickedOneStandsOut() throws Exception
	{
		final Map<String, List<String>> presets = Map.of(
			"Time left", List.of("TIME_TO_LEVEL", "XP_LEFT", "XP_HOUR", "ACTIONS_LEFT", "TIME_TO_LEVEL"),
			"XP rates", List.of("XP_HOUR", "XP_GAINED", "ACTIONS_HOUR", "ACTIONS_DONE", "PERCENTAGE"),
			"Actions", List.of("ACTIONS_LEFT", "ACTIONS_HOUR", "ACTIONS_DONE", "TIME_TO_LEVEL", "PERCENTAGE"));
		for (String name : presets.keySet())
		{
			click(name);
			assertEquals(name, presets.get(name), look());
			for (String other : presets.keySet())
			{
				assertEquals(other.equals(name), control(other).getForeground().equals(ColorScheme.BRAND_ORANGE));
			}
		}
	}

	@Test
	public void closingASectionLeavesTheOthersOpen() throws Exception
	{
		final Icon closed = ((JButton) control("Idle and logout")).getIcon();
		click("Idle and logout");
		assertFalse("the arrow turns", closed.equals(((JButton) control("Idle and logout")).getIcon()));
		click("Progress bars");
		click("Progress bars");
		assertEquals("gameScreen,sidePanel,pausing", configManager.getConfiguration(GROUP, "settingsSections"));
		click("Canvas");
		click("Side panel");
		click("Idle and logout");
		assertEquals("all closed is remembered too", "", configManager.getConfiguration(GROUP, "settingsSections"));
		SwingUtilities.invokeAndWait(window.panel::onActivate);
		assertFalse(control("canvasBox").getParent().isVisible());
	}

	@Test
	public void feedbackButtonsOpenTheirForm() throws Exception
	{
		try (MockedStatic<LinkBrowser> browser = Mockito.mockStatic(LinkBrowser.class))
		{
			for (String[] link : new String[][]{{"Report a bug", "bug.yml"}, {"Suggest an idea", "idea.yml"}})
			{
				final JButton button = (JButton) control(link[0]);
				// On this thread, as that's the one the browser is replaced on
				button.doClick(0);
				browser.verify(() -> LinkBrowser.browse("https://github.com/melon-hub/xp-tracker-improved/issues/new?template=" + link[1]));
				assertTrue("there's no " + link[1], new File(".github/ISSUE_TEMPLATE", link[1]).isFile());
			}
			browser.verifyNoMoreInteractions();
		}
	}

	@Test
	public void resetGoesBackIfYouChangeYourMind() throws Exception
	{
		final JButton reset = (JButton) control("Reset all settings");
		click("Reset all settings");
		assertEquals("Click again to confirm", reset.getText());
		Thread.sleep(4500);
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals("Reset all settings", reset.getText());
	}

	@Test
	public void reopeningCancelsAHalfMadeReset() throws Exception
	{
		click("saveState");
		click("Reset all settings");
		SwingUtilities.invokeAndWait(window.panel::onActivate);
		assertEquals("Reset all settings", ((JButton) control("Reset all settings")).getText());
		click("Reset all settings");
		assertEquals("one click resets nothing", "false", configManager.getConfiguration(GROUP, "saveState"));
	}

	@Test
	public void resetNeedsTwoClicksAndKeepsTargets() throws Exception
	{
		configManager.setConfiguration(GROUP, "target_FISHING", "kept");
		pick("xpPanelLabel1", XpPanelLabel.ACTIONS_DONE.ordinal());
		click("saveState");

		click("Reset all settings");
		assertEquals("ACTIONS_DONE", configManager.getConfiguration(GROUP, "xpPanelLabel1"));
		click("Reset all settings");
		assertEquals("XP_GAINED", configManager.getConfiguration(GROUP, "xpPanelLabel1"));
		assertEquals("true", configManager.getConfiguration(GROUP, "saveState"));
		assertEquals("kept", configManager.getConfiguration(GROUP, "target_FISHING"));
		assertTrue(((JCheckBox) control("saveState")).isSelected());
	}

	@Test
	public void emptyBarColourIsPickedAndResetOnOurScreen() throws Exception
	{
		final XpTrackerConfig config = configManager.getConfig(XpTrackerConfig.class);
		click("Progress bars");
		final List<Integer> before = preview();
		final int height = window.panel.getPreferredSize().height;
		final int[] standard = look(control("Default empty bar colour"));
		final int[] custom = look(control("emptyBarColor"));
		final int[] small = look(((Container) control("Progress bars")).getComponent(0));
		click("emptyBarColor");
		assertEquals(SettingsWindow.PICKED, config.emptyBarColor());
		assertFalse(before.equals(preview()));
		assertFalse("Default isn't the picked one now", Arrays.equals(standard, look(control("Default empty bar colour"))));
		assertFalse("Custom shows the colour", Arrays.equals(custom, look(control("emptyBarColor"))));
		assertFalse("so does the small bar", Arrays.equals(small, look(((Container) control("Progress bars")).getComponent(0))));
		assertEquals("nothing moves", height, window.panel.getPreferredSize().height);
		click("Default empty bar colour");
		assertEquals(before, preview());
		assertArrayEquals(standard, look(control("Default empty bar colour")));
		assertArrayEquals(custom, look(control("emptyBarColor")));
		assertArrayEquals(small, look(((Container) control("Progress bars")).getComponent(0)));

		click("emptyBarColor");
		click("Reset all settings");
		click("Reset all settings");
		assertEquals(before, preview());
	}

	@Test
	public void sectionsStayOpen() throws Exception
	{
		assertFalse(control("pauseSkillAfter").getParent().getParent().isVisible());
		click("Idle and logout");
		SwingUtilities.invokeAndWait(window.panel::onActivate);
		assertTrue(control("pauseSkillAfter").getParent().getParent().isVisible());
		assertFalse(control("intermediateLevelMarkers").getParent().getParent().isVisible());

		click("Idle and logout");
		SwingUtilities.invokeAndWait(window.panel::onActivate);
		assertFalse(control("pauseSkillAfter").getParent().getParent().isVisible());
	}

	/** Such as a section's name on screen instead of its key. */
	@Test
	public void unknownSavedSectionsOpenTheUsualOnes() throws Exception
	{
		for (String saved : new String[]{"Idle and logout", "pausing,gone"})
		{
			configManager.setConfiguration(GROUP, "settingsSections", saved);
			SwingUtilities.invokeAndWait(window.panel::profileChanged);
			assertTrue(control("canvasBox").getParent().isVisible());
			assertFalse(control("pauseSkillAfter").getParent().getParent().isVisible());
			click("Idle and logout");
			assertEquals("gameScreen,sidePanel,pausing", configManager.getConfiguration(GROUP, "settingsSections"));
		}
	}

	@Test
	public void noMinutesReadsAsOff() throws Exception
	{
		final JSpinner spinner = (JSpinner) control("pauseSkillAfter");
		final JFormattedTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
		assertEquals("Off", field.getText());
		for (String[] typed : new String[][]{{"5", "5 mins"}, {"12 mins", "12 mins"}, {"off", "Off"}, {"0", "Off"}})
		{
			SwingUtilities.invokeAndWait(() ->
			{
				field.setText(typed[0]);
				try
				{
					spinner.commitEdit();
				}
				catch (ParseException e)
				{
					throw new AssertionError(e);
				}
				// As when leaving the box
				field.setValue(spinner.getValue());
			});
			// The refresh that follows the change rewrites the box, so look once it has finished
			SwingUtilities.invokeAndWait(() -> assertEquals(typed[1], field.getText()));
		}
		assertEquals("0", configManager.getConfiguration(GROUP, "pauseSkillAfter"));
	}

	/** At RuneLite's side panel width, with every section open. */
	@Test
	public void noWordingIsCutOff() throws Exception
	{
		for (String section : new String[]{"Progress bars", "Idle and logout"})
		{
			click(section);
		}
		preview();
		SwingUtilities.invokeAndWait(() ->
		{
			window.panel.setSize(PluginPanel.PANEL_WIDTH, 1200);
			layout(window.panel);
			layout(window.panel);
			for (JComponent part : find(window.panel, JComponent.class))
			{
				if (part instanceof JFormattedTextField)
				{
					final String text = "1000 mins";
					final int needed = part.getFontMetrics(part.getFont()).stringWidth(text) + part.getInsets().left + part.getInsets().right;
					assertTrue(text + " needs " + needed + ", has " + part.getWidth(), part.getWidth() >= needed);
				}
				if (part instanceof JLabel || part instanceof AbstractButton && !(part instanceof SettingsChoice))
				{
					final String text = part instanceof JLabel ? ((JLabel) part).getText() : ((AbstractButton) part).getText();
					final int needed = part.getPreferredSize().width;
					assertTrue(text + " needs " + needed + ", has " + part.getWidth(), !part.isVisible() || !part.getParent().isVisible() || part.getWidth() >= needed);
				}
			}
		});
	}

	@Test
	public void impossibleMinutesAreRefused() throws Exception
	{
		final JSpinner spinner = (JSpinner) control("pauseSkillAfter");
		final JFormattedTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
		for (String typed : new String[]{"3000000000", "-5", "soon", ""})
		{
			SwingUtilities.invokeAndWait(() ->
			{
				field.setText(typed);
				assertThrows(ParseException.class, () ->
				{
					spinner.commitEdit();
					return null;
				});
			});
		}
		assertEquals("0", configManager.getConfiguration(GROUP, "pauseSkillAfter"));
	}

	@Test
	public void undoGoesOnceTheLookIsChangedAgain() throws Exception
	{
		click("Time left");
		assertTrue(undo().isVisible());
		configManager.setConfiguration(GROUP, "xpPanelLabel1", "ACTIONS_DONE");
		preview();
		assertFalse(undo().isVisible());
	}

	@Test
	public void openPanelFollowsOutsideChanges() throws Exception
	{
		configManager.setConfiguration(GROUP, "saveState", false);
		configManager.setConfiguration(GROUP, "pauseSkillAfter", 9);
		preview();
		assertFalse(((JCheckBox) control("saveState")).isSelected());
		assertEquals(9, ((JSpinner) control("pauseSkillAfter")).getValue());
	}

	@Test
	public void halfTypedMinutesAreNotSavedOnReopening() throws Exception
	{
		final JFormattedTextField field = ((JSpinner.DefaultEditor) ((JSpinner) control("pauseSkillAfter")).getEditor()).getTextField();
		SwingUtilities.invokeAndWait(() ->
		{
			field.setText("7");
			window.panel.onActivate();
			assertEquals("Off", field.getText());
		});
		assertEquals("0", configManager.getConfiguration(GROUP, "pauseSkillAfter"));
	}

	/** RuneLite's own page has to do without the preview, so each setting is in a group and says what it does. */
	@Test
	public void runeLitesPageHasEverySettingInAGroupWithTheSameWords() throws Exception
	{
		final XpTrackerConfig config = configManager.getConfig(XpTrackerConfig.class);
		final List<String> sections = configManager.getConfigDescriptor(config).getSections().stream().map(s -> s.key()).collect(Collectors.toList());
		assertEquals(List.of("gameScreen", "sidePanel", "bars", "pausing"), sections);
		assertEquals("everything about being idle is together",
			List.of("idleAfter", "hideAfter", "pauseSkillAfter", "resetSkillRateAfter", "logoutPausing", "saveState", "hideMaxed"),
			items().stream().filter(i -> i.getItem().section().equals("pausing")).map(ConfigItemDescriptor::key).collect(Collectors.toList()));
		final Set<String> names = new HashSet<>();
		for (ConfigItemDescriptor item : items())
		{
			// The one that opens our screen is above the groups
			assertEquals(item.name(), !item.key().equals("openVisualSettings"), sections.contains(item.getItem().section()));
			assertTrue(item.name(), item.getItem().description().isEmpty() || item.getItem().description().endsWith("."));
			assertTrue("two called " + item.name(), names.add(item.name()));
		}
		for (JCheckBox box : find(window.panel, JCheckBox.class))
		{
			final String name = items().stream().filter(i -> i.key().equals(box.getName())).findFirst().get().name();
			assertTrue(name, box.getText().isEmpty() || box.getText().equals(name));
		}
		// Everything a preset or a click on the preview changes is there too
		assertTrue(items().stream().map(ConfigItemDescriptor::key).collect(Collectors.toList()).containsAll(PARTS));
	}

	@Test
	public void otherControlsChangeTheRealSetting() throws Exception
	{
		final XpTrackerConfig config = configManager.getConfig(XpTrackerConfig.class);
		SwingUtilities.invokeAndWait(() -> ((JSpinner) control("pauseSkillAfter")).setValue(5));
		SwingUtilities.invokeAndWait(() -> ((JSpinner) control("resetSkillRateAfter")).setValue(6));
		assertEquals(5, config.pauseSkillAfter());
		assertEquals(6, config.resetSkillRateAfter());
		for (String key : new String[]{"logoutPausing", "saveState", "prioritizeRecentXpSkills", "hideMaxed", "skillTabOverlayMenuOptions"})
		{
			final String before = configManager.getConfiguration(GROUP, key);
			click(key);
			assertFalse(before.equals(configManager.getConfiguration(GROUP, key)));
		}
	}

	@Test
	public void showsChangesMadeOnRuneLitesPage() throws Exception
	{
		final List<Integer> before = preview();
		configManager.setConfiguration(GROUP, "xpPanelLabel1", "ACTIONS_DONE");
		configManager.setConfiguration(GROUP, "intermediateLevelMarkers", true);
		assertFalse(before.equals(preview()));
		assertTrue(((JCheckBox) control("intermediateLevelMarkers")).isSelected());
	}

	/** The row's own clicks and menu would reset or collapse the real skill. */
	@Test
	public void clicksNeverReachTheRowItself() throws Exception
	{
		preview();
		final Set<String> reached = new HashSet<>();
		for (String name : new String[]{"screen", "side"})
		{
			final Component part = control(name);
			for (int x = 0; x < part.getWidth(); x += 3)
			{
				for (int y = 0; y < part.getHeight(); y += 3)
				{
					final Component under = SwingUtilities.getDeepestComponentAt(part, x, y);
					assertFalse(under instanceof XpInfoBox || SwingUtilities.getAncestorOfClass(XpInfoBox.class, under) != null);
					reached.add(under.getName());
				}
			}
		}
		assertTrue(reached.containsAll(PARTS));
	}

	private JButton undo()
	{
		return find(window.panel, JButton.class).stream().filter(b -> "Undo".equals(b.getText())).findFirst().get();
	}

	private static void assertThrows(Class<? extends Exception> type, Callable<?> action)
	{
		try
		{
			action.call();
		}
		catch (Exception e)
		{
			assertTrue(type.isInstance(e));
			return;
		}
		throw new AssertionError("Nothing thrown");
	}

	private List<String> look()
	{
		return saved(SettingsPanel.LOOKS);
	}

	private List<String> saved(List<String> keys)
	{
		return keys.stream().map(key -> configManager.getConfiguration(GROUP, key)).collect(Collectors.toList());
	}

	private void click(String name) throws Exception
	{
		SwingUtilities.invokeAndWait(((AbstractButton) control(name))::doClick);
	}

	private void pick(String key, int choice) throws Exception
	{
		SwingUtilities.invokeAndWait(((AbstractButton) ((SettingsChoice) control(key)).menu().getComponent(choice))::doClick);
	}

	private List<Integer> canvas() throws Exception
	{
		return preview("screen");
	}

	private List<ConfigItemDescriptor> items()
	{
		return new ArrayList<>(configManager.getConfigDescriptor(configManager.getConfig(XpTrackerConfig.class)).getItems());
	}

	private static int[] look(Component part) throws Exception
	{
		final BufferedImage image = new BufferedImage(70, 20, BufferedImage.TYPE_INT_RGB);
		SwingUtilities.invokeAndWait(() ->
		{
			part.setSize(70, 20);
			part.paint(image.createGraphics());
		});
		return image.getRGB(0, 0, 70, 20, null, 0, 70);
	}

	private Component control(String key)
	{
		return find(window.panel, Component.class).stream().filter(c -> key.equals(c.getName())).findFirst()
			.orElseThrow(() -> new AssertionError("No control for " + key));
	}

	private static <T> List<T> find(Container parent, Class<T> type)
	{
		final List<T> found = new ArrayList<>();
		for (Component child : parent.getComponents())
		{
			if (type.isInstance(child))
			{
				found.add(type.cast(child));
			}
			if (child instanceof Container)
			{
				found.addAll(find((Container) child, type));
			}
		}
		return found;
	}

	private List<Integer> preview() throws Exception
	{
		return preview("screen", "side");
	}

	private List<Integer> preview(String... parts) throws Exception
	{
		// Let the changes that were queued finish: the event, then the row
		for (int i = 0; i < 3; i++)
		{
			SwingUtilities.invokeAndWait(() ->
			{
			});
		}
		final List<Integer> pixels = new ArrayList<>();
		for (String name : parts)
		{
			final Container part = (Container) control(name);
			SwingUtilities.invokeAndWait(() ->
			{
				final Dimension size = new Dimension(215, part.getPreferredSize().height);
				part.setSize(size);
				// Twice, as labels only know their height once they have a width
				layout(part);
				layout(part);
				final BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
				part.paint(image.createGraphics());
				for (int pixel : image.getRGB(0, 0, size.width, size.height, null, 0, size.width))
				{
					pixels.add(pixel);
				}
			});
		}
		return pixels;
	}

	private static void layout(Container container)
	{
		container.doLayout();
		for (Component child : container.getComponents())
		{
			if (child instanceof Container)
			{
				layout((Container) child);
			}
		}
	}
}
