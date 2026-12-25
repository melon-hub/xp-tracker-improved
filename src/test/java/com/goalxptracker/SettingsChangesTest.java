package com.goalxptracker;

import java.awt.Component;
import java.awt.Container;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractButton;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import javax.swing.JButton;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.BeforeClass;
import org.junit.Test;
import org.mockito.Mockito;
import static com.goalxptracker.ReplicaTracker.find;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.FISHING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * What a changed setting or profile does to what is on screen, and the smallest and largest values that can be typed.
 */
public class SettingsChangesTest
{
	private static final String GROUP = "goal-xp-tracker";

	@BeforeClass
	public static void lookAndFeel() throws Exception
	{
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
	}

	@Test
	public void anotherProfileStartsWithResetDisarmedAndItsOwnSections() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		final ConfigManager configManager = window.configManager;
		click(window, "Pausing and saving");
		click(window, "Reset all settings");

		// What the other profile has saved
		configManager.setConfiguration(GROUP, "settingsSections", "bars");
		configManager.setConfiguration(GROUP, "saveState", false);
		SwingUtilities.invokeAndWait(window.panel::profileChanged);
		flush();

		assertEquals("Reset all settings", ((JButton) named(window.panel, "Reset all settings")).getText());
		assertFalse(named(window.panel, "pauseSkillAfter").getParent().getParent().isVisible());
		assertTrue(named(window.panel, "intermediateLevelMarkers").getParent().getParent().isVisible());
		click(window, "Reset all settings");
		assertEquals("one click resets nothing", "false", configManager.getConfiguration(GROUP, "saveState"));
		click(window, "Reset all settings");
		assertEquals("true", configManager.getConfiguration(GROUP, "saveState"));
	}

	@Test
	public void anotherSettingChangingKeepsAHalfTypedNumber() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		final JSpinner spinner = (JSpinner) named(window.panel, "pauseSkillAfter");
		final JFormattedTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
		SwingUtilities.invokeAndWait(() -> field.setText("12"));
		window.configManager.setConfiguration(GROUP, "xpPanelLabel1", "ACTIONS_DONE");
		flush();
		assertEquals("12", field.getText());

		// But a change to this setting itself wins
		window.configManager.setConfiguration(GROUP, "pauseSkillAfter", 9);
		flush();
		assertEquals("9 mins", field.getText());
	}

	/** Going to another tab and back, or closing the side panel and opening it again. */
	@Test
	public void leavingTheSettingsDropsWhatIsHalfDone() throws Exception
	{
		final ReplicaTracker tracker = trained();
		SwingUtilities.invokeAndWait(tracker.plugin::openSettings);
		flush();
		SwingUtilities.invokeAndWait(tracker.sidebarPanel()::onActivate);
		for (Runnable back : new Runnable[]{
			() -> tracker.sidebarPanel().onActivate(),
			() ->
			{
				ReplicaTracker.press(named(tracker.sidebarPanel(), "Tracker"));
				ReplicaTracker.press(named(tracker.sidebarPanel(), "Settings"));
			}})
		{
			SwingUtilities.invokeAndWait(() ->
			{
				((JSpinner.DefaultEditor) ((JSpinner) named(tracker.sidebarPanel(), "pauseSkillAfter")).getEditor()).getTextField().setText("7");
				((JButton) named(tracker.sidebarPanel(), "Reset all settings")).doClick();
				assertEquals("Click again to confirm", ((JButton) named(tracker.sidebarPanel(), "Reset all settings")).getText());
			});
			back.run();
			SwingUtilities.invokeAndWait(() ->
			{
				assertEquals("Off", ((JSpinner.DefaultEditor) ((JSpinner) named(tracker.sidebarPanel(), "pauseSkillAfter")).getEditor()).getTextField().getText());
				assertEquals("Reset all settings", ((JButton) named(tracker.sidebarPanel(), "Reset all settings")).getText());
			});
		}
	}

	private static ReplicaTracker trained() throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.xp.put(ATTACK, 496_254);
		tracker.xp.put(FISHING, 496_254);
		tracker.launch().login().pass(1000);
		tracker.gain(ATTACK, 1_000);
		tracker.gain(FISHING, 1_000);
		tracker.pass(1000);
		tracker.gain(FISHING, 1_000);
		tracker.pass(1000);
		return tracker;
	}

	private static int position(ReplicaTracker tracker, Skill skill)
	{
		flush();
		final XpInfoBox row = tracker.row(skill);
		return row.getParent().getComponentZOrder(row);
	}

	@Test
	public void changedSettingsReachActivePausedAndCombatRowsWithoutAGain() throws Exception
	{
		final ReplicaTracker tracker = trained();
		tracker.panelMenu(FISHING, "Pause");
		final int attack = position(tracker, ATTACK);
		final int fishing = position(tracker, FISHING);
		assertNotEquals(attack, fishing);

		// The words on the bars and the level markers are only painted
		BufferedImage before = tracker.drawPanel(true);
		tracker.configChanged("progressBarLabel", "TIME_TO_LEVEL");
		assertFalse(same(before, tracker.drawPanel(true)));
		assertEquals(attack, position(tracker, ATTACK));
		assertEquals(fishing, position(tracker, FISHING));
		assertTrue("still paused", tracker.panelMenuItems(FISHING).contains("Unpause"));

		tracker.typeTarget(ATTACK, "75");
		before = tracker.drawPanel(true);
		tracker.settings.put("showIntermediateLevels", true);
		tracker.configChanged("intermediateLevelMarkers", "true");
		assertFalse(same(before, tracker.drawPanel(true)));
	}

	@Test
	public void presetAndUndoReachTheRows() throws Exception
	{
		final ReplicaTracker tracker = trained();
		final XpInfoBox row = tracker.row(ATTACK);
		final String mine = stats(row);
		tracker.configured.put("xpPanelLabel1", "XP_GAINED");
		assertFalse(mine, mine.contains("TTL: "));
		// As the sidebar button and its Settings tab do
		SwingUtilities.invokeAndWait(tracker.plugin::openSettings);
		flush();
		final SettingsPanel panel = tracker.page(SettingsPanel.class);
		SwingUtilities.invokeAndWait(((JButton) named(panel, "Time left"))::doClick);
		assertTrue(stats(row).contains("TTL: "));

		final JButton undo = (JButton) all(panel).stream().filter(c -> c instanceof JButton && "Undo".equals(((JButton) c).getText())).findFirst().get();
		SwingUtilities.invokeAndWait(undo::doClick);
		assertEquals(mine, stats(row));
	}

	@Test
	public void manyChangesAtOnceRefreshTheSettingsPanelOnce() throws Exception
	{
		final ReplicaTracker tracker = trained();
		SwingUtilities.invokeAndWait(tracker.plugin::openSettings);
		flush();
		final AtomicInteger refreshes = countRefreshes(tracker.page(SettingsPanel.class));
		SwingUtilities.invokeAndWait(() ->
		{
			for (String key : SettingsPanel.LOOKS)
			{
				tracker.configChanged(key, "XP_GAINED");
			}
		});
		flush();
		assertEquals(1, refreshes.get());

		tracker.configChanged("canvasBox", "CLASSIC");
		flush();
		assertEquals("a later change still shows", 2, refreshes.get());
	}

	@Test
	public void replacingAllSkillColoursRefreshesTheSettingsPanelOnce() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		final AtomicInteger refreshes = countRefreshes(window.panel);
		window.configManager.setConfiguration(GROUP, "barColor_FISHING", "#ECCC48");
		flush();
		assertEquals(1, refreshes.getAndSet(0));

		SwingUtilities.invokeAndWait(() -> window.plugin.saveBarColorForAll("#ECCC48"));
		flush();
		for (Skill skill : Skill.values())
		{
			assertEquals("#ECCC48", window.configManager.getConfiguration(GROUP, "barColor_" + skill.name()));
		}
		assertEquals(1, refreshes.getAndSet(0));

		SwingUtilities.invokeAndWait(() -> window.plugin.saveBarColorForAll("#ECCC48"));
		flush();
		assertEquals("nothing changed the second time", 0, refreshes.get());
	}

	@Test
	public void aSettingChangedDuringARefreshStillShows() throws Exception
	{
		final SettingsWindow window = new SettingsWindow();
		final JButton slimBars = (JButton) named(window.panel, "Slim bars");
		final JSpinner spinner = (JSpinner) named(window.panel, "pauseSkillAfter");
		// The numbers are filled in before the pictures are drawn, so this comes too late for the refresh it happens in.
		slimBars.addPropertyChangeListener("icon", e -> window.configManager.setConfiguration(GROUP, "pauseSkillAfter", 9));
		window.configManager.setConfiguration(GROUP, "canvasBox", "CLASSIC");
		flush();
		assertEquals(9, spinner.getValue());
	}

	/** Every refresh draws a new picture for each canvas style button. */
	static AtomicInteger countRefreshes(SettingsPanel panel)
	{
		final AtomicInteger refreshes = new AtomicInteger();
		named(panel, "Slim bars").addPropertyChangeListener("icon", e -> refreshes.incrementAndGet());
		return refreshes;
	}

	private static String stats(XpInfoBox row) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> { });
		return row.getStats().stream().map(s -> ((JLabel) s).getText()).collect(Collectors.joining("\n"));
	}

	private static final int LEVEL_66 = 496_254;

	@Test
	public void theChatboxPromptSaysWhatIsWrong() throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.xp.put(ATTACK, LEVEL_66);
		tracker.launch().login().pass(1000);
		tracker.choose(ATTACK, "Set target");
		final String asked = tracker.promptText;
		for (String typed : new String[]{"99.5", ".5m", "1,00"})
		{
			assertFalse(tracker.answer(typed));
			assertNotEquals(typed, asked, tracker.promptText);
			assertEquals("Attack target: Can't read that. Try a level or 2.5m XP", tracker.promptText);
		}
		for (String typed : new String[]{"400k", String.valueOf(LEVEL_66)})
		{
			assertFalse(tracker.answer(typed));
			assertEquals("Attack target: You're past that, you're level 66", tracker.promptText);
		}
		assertTrue("a space before the m is fine", tracker.answer("2.5 m"));
	}

	@Test
	public void thePopupSaysWhatIsWrongAndKeepsWhatWasTyped() throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.xp.put(ATTACK, LEVEL_66);
		tracker.launch().login().pass(1000);
		tracker.gain(ATTACK, 1);
		for (String typed : new String[]{"99.5", ".5m", "1,00"})
		{
			final TargetPopup popup = tracker.laidOutPopup(ATTACK);
			final JTextField input = enter(popup, typed);
			final Component refusal = all(popup).stream()
				.filter(c -> c instanceof JLabel && "Can't read that. Try a level or 2.5m XP".equals(((JLabel) c).getText())).findFirst().get();
			final int room = refusal.getParent().getWidth();
			assertTrue(refusal.getPreferredSize().width + " in " + room, refusal.getPreferredSize().width <= room);
			assertEquals(typed, input.getText());
			assertTrue(input.isEditable());
		}
	}

	@Test
	public void targetsAtTheTopEnd() throws Exception
	{
		final ReplicaTracker maxed = new ReplicaTracker();
		maxed.xp.put(ATTACK, Experience.getXpForLevel(126));
		maxed.launch().login().pass(1000);
		maxed.choose(ATTACK, "Set target");
		assertFalse(maxed.answer("2.5M"));
		assertEquals("Attack target: You're past that, you're level 126", maxed.promptText);

		final ReplicaTracker last = new ReplicaTracker();
		last.xp.put(ATTACK, 199_999_999);
		last.launch().login().pass(1000);
		assertTrue(last.typeTarget(ATTACK, "200M"));
	}

	@Test
	public void theLargestPauseTimeDoesNotPauseAtOnce()
	{
		for (int minutes : new int[]{35_791, 35_792, Integer.MAX_VALUE})
		{
			final XpPauseState state = new XpPauseState();
			state.tickXp(ATTACK, 100, minutes);
			state.tickXp(ATTACK, 100, minutes);
			state.tickOverall(100, minutes);
			state.tickOverall(100, minutes);
			assertFalse(minutes + " minutes", state.isPaused(ATTACK));
			assertFalse(minutes + " minutes", state.isOverallPaused());
		}
	}

	@Test
	public void theLargestResetTimeDoesNotResetAtOnce()
	{
		for (int minutes : new int[]{35_791, 35_792, Integer.MAX_VALUE})
		{
			final XpTrackerConfig config = Mockito.mock(XpTrackerConfig.class);
			Mockito.when(config.resetSkillRateAfter()).thenReturn(minutes);
			final XpState state = new XpState();
			setConfig(state, config);
			state.updateSkill(ATTACK, 1_000, -1, -1);
			state.updateSkill(ATTACK, 2_000, -1, -1);
			state.tick(ATTACK, 60_000);
			assertTrue(minutes + " minutes", state.getSkillSnapshot(ATTACK).getXpPerHour() > 0);
		}
	}

	private static void setConfig(XpState state, XpTrackerConfig config)
	{
		try
		{
			final java.lang.reflect.Field field = XpState.class.getDeclaredField("xpTrackerConfig");
			field.setAccessible(true);
			field.set(state, config);
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	private static JTextField enter(TargetPopup popup, String typed)
	{
		final JTextField input = (JTextField) find(popup, "target");
		input.setText(typed);
		input.postActionEvent();
		return input;
	}

	private static boolean same(BufferedImage a, BufferedImage b)
	{
		if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight())
		{
			return false;
		}
		for (int x = 0; x < a.getWidth(); x++)
		{
			for (int y = 0; y < a.getHeight(); y++)
			{
				if (a.getRGB(x, y) != b.getRGB(x, y))
				{
					return false;
				}
			}
		}
		return true;
	}

	private static List<Component> all(Component in)
	{
		final List<Component> found = new ArrayList<>();
		found.add(in);
		if (in instanceof Container)
		{
			for (Component child : ((Container) in).getComponents())
			{
				found.addAll(all(child));
			}
		}
		return found;
	}

	private static Component named(Component in, String name)
	{
		return all(in).stream().filter(c -> name.equals(c.getName())).findFirst()
			.orElseThrow(() -> new AssertionError("No " + name));
	}

	private static void click(SettingsWindow window, String name) throws Exception
	{
		SwingUtilities.invokeAndWait(((AbstractButton) named(window.panel, name))::doClick);
		flush();
	}

	private static void flush()
	{
		try
		{
			for (int i = 0; i < 3; i++)
			{
				SwingUtilities.invokeAndWait(() ->
				{
				});
			}
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
	}
}
