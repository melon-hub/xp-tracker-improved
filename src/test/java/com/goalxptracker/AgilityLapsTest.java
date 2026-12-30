package com.goalxptracker;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.JLabel;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import static net.runelite.api.Skill.AGILITY;
import static net.runelite.api.Skill.FISHING;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.util.QuantityFormatter;
import static org.junit.Assert.*;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/** On RuneLite's Agility courses, the actions are laps. */
public class AgilityLapsTest
{
	private static final WorldPoint LUMBRIDGE = new WorldPoint(3222, 3218, 0);
	private static final WorldPoint SEPULCHRE = new WorldPoint(2272, 5984, 2);
	private static final WorldPoint CANIFIS_MIDDLE = new WorldPoint(3487, 3499, 2);
	private static final WorldPoint CANIFIS_END = new WorldPoint(3510, 3485, 0);
	private static final WorldPoint SEERS_END = new WorldPoint(2704, 3464, 0);
	private static final int START = 1_000_000;
	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.settings.clear();
		tracker.settings.put("canvasStat1", "ACTIONS_LEFT");
		tracker.settings.put("canvasStat2", "ACTIONS_HOUR");
		tracker.settings.put("xpPanelLabel1", "ACTIONS_LEFT");
		tracker.settings.put("xpPanelLabel2", "ACTIONS_HOUR");
		tracker.settings.put("xpPanelLabel3", "ACTIONS_DONE");
		tracker.xp.put(AGILITY, START);
		tracker.xp.put(FISHING, START);
		tracker.launch().login().pass(1000);
		tracker.typeTarget(AGILITY, "1100000");
	}

	private void drop(WorldPoint at, int xp, int seconds)
	{
		tracker.pass(seconds * 1000L);
		tracker.location = at;
		tracker.gain(AGILITY, xp);
	}

	/** 240 XP in a minute. */
	private void canifis(int laps)
	{
		for (int i = 0; i < laps; i++)
		{
			drop(CANIFIS_MIDDLE, 20, 15);
			drop(CANIFIS_MIDDLE, 45, 25);
			drop(CANIFIS_END, 175, 20);
		}
	}

	private List<String> side(Skill skill)
	{
		return tracker.row(skill).getStats().stream().limit(3).map(stat -> ((JLabel) stat).getText().replaceAll("<[^>]*>", "")).collect(Collectors.toList());
	}

	private CanvasRow row()
	{
		return tracker.canvasRows().stream().filter(row -> row.getSkill() == AGILITY).findFirst().orElseThrow(AssertionError::new);
	}

	private void canvas(String first, String second)
	{
		assertEquals(first, row().getStat(XpPanelLabel.ACTIONS_LEFT, true));
		assertEquals(second, row().getStat(XpPanelLabel.ACTIONS_HOUR, true));
	}

	private String hover()
	{
		final XpTrackerConfig config = Mockito.mock(XpTrackerConfig.class, Mockito.CALLS_REAL_METHODS);
		Mockito.when(config.canvasStat2()).thenReturn(XpPanelLabel.ACTIONS_HOUR);
		return row().getDetails(config).stream().map(line -> line[0] + " " + line[1]).collect(Collectors.joining(", "));
	}

	/** Every word on the canvas. */
	private String drawn()
	{
		final List<String> words = new ArrayList<>();
		tracker.nextFrame();
		tracker.canvasBoxOverlay.render(noting(new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB).createGraphics(), words));
		tracker.drawCanvas(Color.GRAY, (overlay, graphics) -> noting(graphics, words));
		return String.join(" ", words);
	}

	private static Graphics2D noting(Graphics2D graphics, List<String> words)
	{
		return Mockito.mock(Graphics2D.class, Mockito.withSettings().stubOnly().defaultAnswer(i ->
		{
			// Once, for its shadow
			if (i.getMethod().getName().equals("drawString") && i.getArgument(0) instanceof String && Color.BLACK.equals(graphics.getColor()))
			{
				words.add(i.getArgument(0));
			}
			return i.getMethod().invoke(graphics, i.getArguments());
		}));
	}

	private static int laps(int xpLeft, double lapXp)
	{
		return (int) Math.ceil(xpLeft / lapXp);
	}

	@Test
	public void actionsUntilTheFirstLapIsDone() throws Exception
	{
		drop(CANIFIS_MIDDLE, 20, 15);
		assertEquals(List.of("Actions: 4999", "Actions/hr: 60", "Actions Done: 1"), side(AGILITY));
		canvas("4999 acts", "60 acts/hr");
		drop(CANIFIS_END, 220, 45);
		assertEquals(List.of("Laps Left: 416", "Laps/hr: N/A", "Laps Done: 1"), side(AGILITY));
		canvas("416 laps left", "");
		canifis(1);
		assertEquals(List.of("Laps Left: 415", "Laps/hr: 60", "Laps Done: 2"), side(AGILITY));
		canvas("415 laps left", "60 laps/hr");
	}

	/** RuneLite's lap box only counts down at the end of a lap. */
	@Test
	public void lapsLeftGoesDownMidLapButNeverUp() throws Exception
	{
		canifis(3);
		int before = Integer.MAX_VALUE;
		for (int i = 0; i < 10; i++)
		{
			for (int xp : new int[]{20, 45, 175})
			{
				drop(xp == 175 ? CANIFIS_END : CANIFIS_MIDDLE, xp, 20);
				final int left = row().getActionsLeft();
				assertEquals(laps(1_100_000 - tracker.xp.get(AGILITY), 240), left);
				assertTrue(left <= before);
				before = left;
			}
			assertEquals(4 + i, row().getActionsDone());
		}
	}

	@Test
	public void followsTheTargetAndThenTheNextLevel() throws Exception
	{
		canifis(2);
		tracker.typeTarget(AGILITY, "2m");
		assertEquals(laps(2_000_000 - tracker.xp.get(AGILITY), 240), row().getActionsLeft());
		tracker.choose(AGILITY, "Clear target");
		tracker.choose(AGILITY, "Add to canvas");
		canifis(1);
		final int xp = tracker.xp.get(AGILITY);
		assertEquals(laps(Experience.getXpForLevel(Experience.getLevelForXp(xp) + 1) - xp, 240), row().getActionsLeft());
	}

	@Test
	public void anotherCourseStartsAgain() throws Exception
	{
		canifis(5);
		drop(new WorldPoint(2729, 3488, 3), 45, 120);
		assertFalse(row().isLaps());
		drop(SEERS_END, 525, 40);
		assertEquals(List.of("Laps Left: " + laps(1_100_000 - tracker.xp.get(AGILITY), 570), "Laps/hr: N/A", "Laps Done: 1"), side(AGILITY));
	}

	@Test
	public void anywhereElseItsActionsAgain() throws Exception
	{
		for (WorldPoint elsewhere : new WorldPoint[]{SEPULCHRE, LUMBRIDGE})
		{
			canifis(2);
			assertTrue(row().isLaps());
			drop(elsewhere, 100, 60);
			assertFalse(row().isLaps());
			assertTrue(side(AGILITY).toString(), side(AGILITY).get(0).startsWith("Actions: "));
			assertTrue(side(AGILITY).toString(), side(AGILITY).get(2).startsWith("Actions Done: "));
		}
	}

	/** The wiki has the doorway at the top at 3045, 4696. */
	@Test
	public void topOfThePyramidIsStillTheCourse() throws Exception
	{
		final WorldPoint end = new WorldPoint(3364, 2830, 0);
		drop(end, 722, 60);
		final double lapXp = 722 + Math.min(300 + 8 * Experience.getLevelForXp(tracker.xp.get(AGILITY)), 1000);
		assertEquals(laps(1_100_000 - tracker.xp.get(AGILITY), lapXp), row().getActionsLeft());
		drop(new WorldPoint(3045, 4696, 3), 56, 60);
		assertTrue(row().isLaps());
	}

	@Test
	public void diaryGivesMoreXpALap() throws Exception
	{
		final WorldPoint end = new WorldPoint(3363, 2998, 0);
		drop(end, 890, 60);
		assertEquals(laps(1_100_000 - tracker.xp.get(AGILITY), 890), row().getActionsLeft());
		tracker.varbits.put(VarbitID.DESERT_DIARY_HARD_COMPLETE, 1);
		drop(end, 1016, 60);
		assertEquals(laps(1_100_000 - tracker.xp.get(AGILITY), 1016), row().getActionsLeft());
	}

	@Test
	public void colossalWyrmCountsItsObstacles() throws Exception
	{
		final VarbitChanged done = new VarbitChanged();
		done.setVarbitId(VarbitID.VARLAMORE_WYRM_AGILITY_ADVANCED_PROGRESS);
		done.setValue(5);
		drop(new WorldPoint(1645, 2932, 1), 100, 60);
		tracker.plugin.onVarbitChanged(done);
		assertFalse(row().isLaps());
		done.setValue(6);
		tracker.plugin.onVarbitChanged(done);
		drop(new WorldPoint(1645, 2932, 0), 900, 1);
		assertEquals(laps(1_100_000 - tracker.xp.get(AGILITY), 1053.6), row().getActionsLeft());
		assertEquals(1, row().getActionsDone());
	}

	/** Like XP/hr, and RuneLite's lap box starts again after 5 minutes without a lap. */
	@Test
	public void breaksAndResetsDontSlowLapsPerHour() throws Exception
	{
		canifis(3);
		canvas("414 laps left", "60 laps/hr");
		drop(CANIFIS_END, 240, 360);
		assertEquals("60 laps/hr", row().getStat(XpPanelLabel.ACTIONS_HOUR, true));
		tracker.panelMenu(AGILITY, "Reset XP/hr");
		assertEquals("", row().getStat(XpPanelLabel.ACTIONS_HOUR, true));
		canifis(2);
		assertEquals("60 laps/hr", row().getStat(XpPanelLabel.ACTIONS_HOUR, true));
		assertEquals(6, row().getActionsDone());
		tracker.hop();
		tracker.pass(1000);
		canifis(1);
		assertEquals(7, row().getActionsDone());
		tracker.panelMenu(AGILITY, "Reset");
		canifis(1);
		assertEquals(1, row().getActionsDone());
	}

	@Test
	public void sameWordsInEveryStyle() throws Exception
	{
		canifis(2);
		for (CanvasBox box : CanvasBox.values())
		{
			tracker.pickCanvasBox(box);
			final String shown = drawn();
			assertTrue(box + ": " + shown, shown.contains(box == CanvasBox.CLASSIC ? "Laps Left: 415" : "415 laps left"));
			assertFalse(box + ": " + shown, shown.contains(" acts") || shown.contains("Act"));
		}
		assertTrue(hover(), hover().endsWith("Laps to 74 400, Laps to 1.1M 415, Laps per hour 60"));
		assertTrue(tracker.row(AGILITY).getProgressBar().getToolTipText().startsWith("<html>2 Laps done<br/>60 Laps/hr"));
	}

	/** The same rule as the times above them. */
	@Test
	public void hoverAlsoCountsToTheNextLevelWhenThatsFirst() throws Exception
	{
		tracker.typeTarget(AGILITY, "80");
		canifis(2);
		final int xp = tracker.xp.get(AGILITY);
		final int to74 = laps(Experience.getXpForLevel(74) - xp, 240);
		final int to80 = laps(Experience.getXpForLevel(80) - xp, 240);
		assertTrue(hover(), hover().endsWith("Laps to 74 " + to74 + ", Laps to 80 " + QuantityFormatter.formatNumber(to80) + ", Laps per hour 60"));
		tracker.typeTarget(AGILITY, "1.2m");
		assertTrue(hover(), hover().contains("Laps to 74 " + to74 + ", Laps to 1.2M " + laps(1_200_000 - xp, 240)));
		tracker.typeTarget(AGILITY, "74");
		assertTrue(hover(), hover().contains("Laps left " + to74 + ",") && !hover().contains("Laps to"));
		drop(SEPULCHRE, 100, 60);
		tracker.typeTarget(AGILITY, "80");
		assertTrue(hover(), hover().contains("Actions left ") && !hover().contains("Laps"));
	}

	@Test
	public void lastLapIsOneLap() throws Exception
	{
		canifis(1);
		tracker.typeTarget(AGILITY, "" + (tracker.xp.get(AGILITY) + 240));
		assertEquals("1 lap left", row().getStat(XpPanelLabel.ACTIONS_LEFT, true));
		// When there's no room for all of it, it still says left
		assertEquals("1 left", row().getStat(XpPanelLabel.ACTIONS_LEFT, false));
	}

	@Test
	public void otherSkillsKeepTheirActions() throws Exception
	{
		canifis(2);
		tracker.gain(FISHING, 100);
		assertTrue(side(FISHING).toString(), side(FISHING).get(0).startsWith("Actions: "));
	}
}
