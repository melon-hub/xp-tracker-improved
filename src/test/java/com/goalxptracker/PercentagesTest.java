package com.goalxptracker;

import com.goalxptracker.compare.Tracker;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import static net.runelite.api.Skill.ATTACK;
import net.runelite.client.plugins.xptracker.OriginalTracker;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * The side panel loses no hundredth to rounding, the Classic box rounds as RuneLite's does, and no target says 100% early.
 */
public class PercentagesTest
{
	private static ReplicaTracker loggedIn(int xp) throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.xp.put(ATTACK, xp);
		tracker.launch().login().pass(1000);
		return tracker;
	}

	private static ReplicaTracker towards(int start, int end, int gained) throws Exception
	{
		final ReplicaTracker tracker = loggedIn(start);
		assertTrue(tracker.typeTarget(ATTACK, String.valueOf(end)));
		tracker.gain(ATTACK, gained);
		return tracker;
	}

	private static String words(Component in) throws Exception
	{
		SwingUtilities.invokeAndWait(() -> { });
		final StringBuilder out = new StringBuilder();
		if (in instanceof JLabel)
		{
			out.append(((JLabel) in).getText()).append('\n');
		}
		if (in instanceof Container)
		{
			for (Component child : ((Container) in).getComponents())
			{
				out.append(words(child));
			}
		}
		return out.toString();
	}

	@Test
	public void sidePanelDoesNotLoseAHundredthOfATarget() throws Exception
	{
		final ReplicaTracker tracker = towards(600_000, 600_100, 57);
		final String shown = words(tracker.row(ATTACK).getProgressBar());
		assertTrue(shown, shown.contains("57.00%\n"));
	}

	@Test
	public void oneBoxDoesNotLoseAPercentOfATarget() throws Exception
	{
		assertEquals("57%", towards(600_000, 600_100, 57).canvasRows().get(0).getPercent());
	}

	@Test
	public void hoverBoxDoesNotLoseAHundredth()
	{
		assertEquals("69.00%", TargetHoverOverlay.percent(TargetHoverOverlay.progress(new Target(0, 100), 69)));
		assertEquals("99.99%", TargetHoverOverlay.percent(TargetHoverOverlay.progress(new Target(0, 200_000_000), 199_999_999)));
	}

	@Test
	public void classicBoxNeverSaysATargetIsReachedEarly() throws Exception
	{
		final ReplicaTracker tracker = towards(600_000, 700_000, 99_999);
		final List<String> box = ReplicaTracker.words(tracker.overlays.get(0));
		assertTrue(box.toString(), box.contains("99.9%"));
		final String panel = words(tracker.row(ATTACK).getProgressBar());
		assertTrue(panel, panel.contains("99.99%\n"));
		tracker.gain(ATTACK, 1);
		assertTrue(ReplicaTracker.words(tracker.overlays.get(0)).contains("100.0%"));
	}

	@Test
	public void classicBoxSaysWhatRuneLiteDoesInAnyColour() throws Exception
	{
		final int[][] cases = {
			{1_000_000, 1_100_000, 350},
			{1_000_000, 1_100_000, 5_600},
			{496_254, 498_254, 1_225},
			{Experience.getXpForLevel(80), Experience.getXpForLevel(81), 11_578},
		};
		for (int[] c : cases)
		{
			for (int gained = c[2] - 1; gained <= c[2] + 1; gained++)
			{
				final Tracker original = new OriginalTracker();
				original.xp.put(ATTACK, c[0]);
				original.launch().login().pass(1000);
				original.inGameGoal(ATTACK, c[0], c[1]);
				original.choose(ATTACK, "Add to canvas");
				original.gain(ATTACK, gained);
				final Set<String> expected = percentages(original);
				final ReplicaTracker tracker = towards(c[0], c[1], gained);
				final String what = c[0] + " to " + c[1] + ", " + gained + " gained";
				assertEquals(what, 1, expected.size());
				assertEquals(what, expected, percentages(tracker));
				tracker.plugin.saveBarColor(ATTACK, BarColor.save(Color.YELLOW));
				assertTrue(tracker.plugin.getBarColor(ATTACK, 0).isDarkText());
				assertEquals(what + ", dark text", expected, percentages(tracker));
			}
		}
	}

	/** Each different percentage on the canvas. With dark text it's written more than once, and all have to agree. */
	private static Set<String> percentages(Tracker tracker)
	{
		return tracker.canvasWords().stream().filter(word -> word.endsWith("%")).collect(Collectors.toSet());
	}

	/** RuneLite's own says 56.99% here. */
	@Test
	public void sidePanelDoesNotLoseAHundredthOfAnInGameGoal() throws Exception
	{
		final ReplicaTracker tracker = loggedIn(600_000);
		tracker.inGameGoal(ATTACK, 600_000, 600_100);
		tracker.gain(ATTACK, 57);
		final String shown = words(tracker.row(ATTACK).getProgressBar());
		assertTrue(shown, shown.contains("57.00%\n"));
	}

	@Test
	public void levelsAreMarkedStrictlyBetweenTheEnds()
	{
		assertEquals("[37]", marks(700_000, 800_000).toString());
		assertEquals("[]", marks(Experience.getXpForLevel(69), Experience.getXpForLevel(70)).toString());
		final int from = Experience.getXpForLevel(125);
		final List<Integer> toMax = marks(from, Experience.MAX_SKILL_XP);
		assertEquals("level 126", 1, toMax.size());
	}

	private static List<Integer> marks(int start, int end)
	{
		final XpTrackerConfig config = Mockito.mock(XpTrackerConfig.class);
		Mockito.when(config.showIntermediateLevels()).thenReturn(true);
		final XpStateSingle state = new XpStateSingle(start);
		state.updateGoals(start, start, end);
		return XpInfoBox.intermediateLevels(config, state.snapshot());
	}
}
