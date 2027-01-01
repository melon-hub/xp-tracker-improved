package com.goalxptracker;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.bytebuddy.ByteBuddy;
import net.bytebuddy.implementation.InvocationHandlerAdapter;
import static net.bytebuddy.matcher.ElementMatchers.isDeclaredBy;
import static net.bytebuddy.matcher.ElementMatchers.isPublic;
import static net.bytebuddy.matcher.ElementMatchers.not;
import net.runelite.api.Experience;
import net.runelite.api.MenuEntry;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.FISHING;
import static net.runelite.api.Skill.HITPOINTS;
import static net.runelite.api.Skill.SLAYER;
import static net.runelite.api.Skill.STRENGTH;
import net.runelite.api.WorldType;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import net.runelite.client.ui.overlay.components.LayoutableRenderableEntity;
import net.runelite.client.ui.overlay.components.PanelComponent;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * The canvas boxes RuneLite doesn't have, played through the pretend game.
 */
public class CanvasBoxTest
{
	private static final int LEVEL_70 = 737_627;
	private static final int LEVEL_75 = 1_210_421;
	private static final int MINUTE = 60_000;

	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.settings.put("canvasBox", "ONE_BOX");
		pickStats(XpPanelLabel.XP_HOUR, XpPanelLabel.TIME_TO_LEVEL);
		for (Skill skill : new Skill[]{ATTACK, STRENGTH, HITPOINTS, SLAYER, FISHING})
		{
			tracker.xp.put(skill, LEVEL_70 + 1000);
		}
		tracker.launch().login().pass(1000);
	}

	private List<Skill> shown()
	{
		return tracker.canvasRows().stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	private CanvasRow row(Skill skill)
	{
		return tracker.canvasRows().stream().filter(r -> r.getSkill() == skill).findFirst().orElseThrow(() -> new AssertionError(skill + " isn't shown"));
	}

	private void pickStats(XpPanelLabel first, XpPanelLabel second)
	{
		tracker.settings.put("canvasStat1", first.name());
		tracker.settings.put("canvasStat2", second.name());
	}

	/** With the two stats that are picked now. */
	private XpTrackerConfig config()
	{
		final XpTrackerConfig config = Mockito.mock(XpTrackerConfig.class, Mockito.CALLS_REAL_METHODS);
		Mockito.when(config.canvasStat1()).thenReturn(XpPanelLabel.valueOf((String) tracker.settings.get("canvasStat1")));
		Mockito.when(config.canvasStat2()).thenReturn(XpPanelLabel.valueOf((String) tracker.settings.get("canvasStat2")));
		return config;
	}

	private Dimension draw()
	{
		return tracker.canvasBoxOverlay.render(new BufferedImage(200, 400, BufferedImage.TYPE_INT_ARGB).createGraphics());
	}

	@Test
	public void skillsShowUpWhenTrainedAndKeepTheirOrder()
	{
		assertNull("nothing on screen yet", draw());
		tracker.gain(STRENGTH, 40);
		tracker.gain(HITPOINTS, 13);
		tracker.gain(SLAYER, 100);
		tracker.gain(STRENGTH, 40);
		assertEquals(Arrays.asList(STRENGTH, HITPOINTS, SLAYER), shown());
		assertFalse(draw() == null);
	}

	/** What's on screen with room for this many, from top to bottom. */
	private List<Skill> fitted(int most)
	{
		tracker.settings.put("skillsToShow", most);
		return tracker.plugin.fitCanvasRows(tracker.canvasRows()).stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	@Test
	public void highestXpAnHourIsOnTop()
	{
		tracker.gain(HITPOINTS, 13);
		tracker.gain(STRENGTH, 40);
		tracker.gain(SLAYER, 20);
		assertEquals(Arrays.asList(STRENGTH, SLAYER, HITPOINTS), fitted(0));
		assertEquals(Arrays.asList(STRENGTH, SLAYER), fitted(2));
		// Unless it has a target
		tracker.typeTarget(HITPOINTS, "75");
		assertEquals(Arrays.asList(HITPOINTS, STRENGTH, SLAYER), fitted(0));
		assertEquals(fitted(0), fitted(24));
	}

	/** However fast it was. One that's only been given a target hasn't started. */
	@Test
	public void theOnesYoureTrainingAreAboveTheRest()
	{
		tracker.gain(FISHING, 50_000);
		tracker.typeTarget(SLAYER, "75");
		tracker.pass(4 * MINUTE);
		tracker.gain(HITPOINTS, 13);
		assertEquals(Arrays.asList(HITPOINTS, FISHING, SLAYER), fitted(0));
		assertEquals(Arrays.asList(HITPOINTS), fitted(1));
		tracker.gain(FISHING, 10);
		assertEquals(Arrays.asList(FISHING), fitted(1));
	}

	@Test
	public void twoCloseTogetherDontKeepSwapping()
	{
		tracker.gain(ATTACK, 1000);
		tracker.gain(STRENGTH, 1000);
		final List<Skill> first = fitted(0);
		for (int i = 0; i < 30; i++)
		{
			// One is ahead, then the other, by less than a tenth
			tracker.gain(i % 2 == 0 ? STRENGTH : ATTACK, i == 0 ? 40 : 80);
			assertEquals(first, fitted(0));
			assertEquals(first.subList(0, 1), fitted(1));
		}
		final Skill below = first.get(1);
		tracker.gain(below, 1000);
		assertEquals(below, fitted(0).get(0));
	}

	@Test
	public void theOrderIsRightForAnyXp()
	{
		final Skill[] skills = {ATTACK, STRENGTH, HITPOINTS, SLAYER, FISHING};
		final Random random = new Random(7);
		for (int i = 0; i < 200; i++)
		{
			tracker.gain(skills[random.nextInt(skills.length)], 1 + random.nextInt(400));
			// All trained together. Moving up after a switch is in CanvasRulesTest
			tracker.pass(random.nextInt(1500));
			tracker.settings.put("skillsToShow", 0);
			final List<CanvasRow> rows = tracker.plugin.fitCanvasRows(tracker.canvasRows());
			assertEquals(rows.size(), tracker.canvasRows().size());
			for (int a = 0; a < rows.size(); a++)
			{
				for (int b = a + 1; b < rows.size(); b++)
				{
					final CanvasRow above = rows.get(a);
					final CanvasRow below = rows.get(b);
					assertFalse("idle above one being trained", above.isResting() && !below.isResting());
					assertTrue(above + " above " + below, above.isResting() != below.isResting() || above.getXpPerHour() * 1.1 >= below.getXpPerHour());
				}
			}
		}
	}

	@Test
	public void aTargetJustReachedKeepsItsSpotWhileItsTrained()
	{
		tracker.typeTarget(STRENGTH, "71");
		tracker.gain(STRENGTH, 200_000);
		tracker.gain(ATTACK, 900_000);
		assertEquals(Arrays.asList(STRENGTH, ATTACK), fitted(0));
		assertEquals(Arrays.asList(STRENGTH), fitted(1));
		tracker.pass(11 * MINUTE);
		tracker.gain(ATTACK, 40);
		assertEquals(Arrays.asList(ATTACK), fitted(1));
	}

	@Test
	public void onlyShowsAsManyAsYouPick()
	{
		tracker.gain(ATTACK, 40);
		tracker.gain(STRENGTH, 40);
		tracker.gain(HITPOINTS, 13);
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			tracker.pickCanvasBox(box);
			tracker.settings.put("skillsToShow", 0);
			final int all = draw().height;
			tracker.settings.put("skillsToShow", 1);
			assertFalse("nothing about the others", ReplicaTracker.words(tracker.canvasBoxOverlay).stream().anyMatch(w -> w.contains("more")));
			final int one = draw().height;
			assertTrue(one + " of " + all, one < all);
			assertEquals(fitted(1).get(0), ((CanvasBoxOverlay) tracker.canvasBoxOverlay).rowAt(one - 3).getSkill());
		}
	}

	@Test
	public void numbersAreTheTrackersOwn()
	{
		tracker.typeTarget(ATTACK, "75");
		tracker.gain(ATTACK, 4000);
		tracker.pass(600_000);
		tracker.gain(ATTACK, 1000);
		final CanvasRow row = row(ATTACK);
		final String shown = tracker.read(ATTACK);
		assertTrue(shown, shown.contains("xpPerHour=" + row.getXpPerHour() + ","));
		assertTrue(shown, shown.contains("xpGainedInSession=" + row.getXpGained() + ","));
		assertTrue(shown, shown.contains("actionsRemainingToGoal=" + row.getActionsLeft() + ","));
		assertEquals(LEVEL_70 + 6000, row.getXp());
		assertEquals(LEVEL_70 + 1000, row.getStartXp());
		assertEquals(LEVEL_75, row.getGoalXp());
		// 1,000 XP in 10 minutes, as the first drop only starts the clock, with 466,794 left
		assertEquals("6000/hr", row.getStatus());
		assertEquals("3d 5h", row.getTimeLeft());
		// 5,000 of 471,794
		assertEquals("1.0%", row.getPercent());
	}

	@Test
	public void xpTargetsSayTheirXp()
	{
		tracker.gain(ATTACK, 10);
		for (String[] c : new String[][]{{"2.5m", "2.5M"}, {"10m", "10M"}, {"750k", "750K"}, {"2,512,345", "2.51M"}, {"13,070,000", "13M"}, {"13.5m", "13.5M"}, {"185,295,813", "185M"}, {"850,900", "850K"}, {"100m", "100M"}, {"760,500", "760K"}, {"75", "75"}, {"200m", "200M"}})
		{
			tracker.choose(ATTACK, tracker.rightClick(ATTACK).stream().anyMatch(o -> o.startsWith("Set")) ? "Set target" : "Change target");
			assertTrue(tracker.answer(c[0]));
			assertEquals(c[1], row(ATTACK).getGoalLabel());
			for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
			{
				tracker.pickCanvasBox(box);
				assertTrue(box + c[1], ReplicaTracker.words(tracker.canvasBoxOverlay).contains(c[1]));
			}
			tracker.pickCanvasBox(CanvasBox.CLASSIC);
			assertTrue("classic " + c[1], ReplicaTracker.words(tracker.overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).findFirst().get()).contains(c[1]));
			final String right = c[1].equals("75") ? "Lvl. 75" : c[1];
			assertTrue("side panel " + c[1], tracker.panelText().contains(right));
		}
	}

	@Test
	public void onlyTargetsAndInGameGoalsCountAsGoals()
	{
		tracker.gain(ATTACK, 10);
		assertFalse(row(ATTACK).isGoal());
		tracker.inGameGoal(ATTACK, LEVEL_70, LEVEL_75);
		tracker.gain(ATTACK, 10);
		assertTrue(row(ATTACK).isGoal());

		tracker.typeTarget(STRENGTH, "71");
		assertTrue(row(STRENGTH).isGoal());
		tracker.choose(STRENGTH, "Clear target");
		assertFalse(row(STRENGTH).isGoal());
	}

	@Test
	public void targetsGetTheFullBarOnTop()
	{
		tracker.gain(STRENGTH, 40);
		final int alone = draw().height;
		tracker.gain(HITPOINTS, 13);
		final int two = draw().height;
		assertTrue("Hitpoints is the slim one", two - alone < alone);
		tracker.typeTarget(HITPOINTS, "75");
		draw();
		// Strength is faster, but it has no target
		assertEquals(HITPOINTS, ((CanvasBoxOverlay) tracker.canvasBoxOverlay).rowAt(0).getSkill());
		assertEquals(STRENGTH, ((CanvasBoxOverlay) tracker.canvasBoxOverlay).rowAt(two - 10).getSkill());
		assertEquals("Strength gave its full bar up", two, draw().height);
	}

	@Test
	public void fastestHitpointsStillHasTheShortLine()
	{
		tracker.gain(STRENGTH, 13);
		tracker.gain(HITPOINTS, 40);
		final int height = draw().height;
		final CanvasBoxOverlay box = (CanvasBoxOverlay) tracker.canvasBoxOverlay;
		assertEquals(HITPOINTS, box.rowAt(5).getSkill());
		assertEquals("Strength has the bigger half", STRENGTH, box.rowAt(height / 2).getSkill());
	}

	@Test
	public void aHundredDaysLeftIsOnlyDays()
	{
		tracker.gain(STRENGTH, 1);
		tracker.pass(3_600_000);
		// One XP an hour
		tracker.typeTarget(STRENGTH, Integer.toString(tracker.xp.get(STRENGTH) + 2400));
		assertEquals("100d", row(STRENGTH).getTimeLeft());
		tracker.typeTarget(STRENGTH, Integer.toString(tracker.xp.get(STRENGTH) + 2399));
		assertEquals("99d 23h", row(STRENGTH).getTimeLeft());
	}

	@Test
	public void addedByHandShowsTheNextLevelBeforeAnyXp()
	{
		tracker.choose(FISHING, "Add to canvas");
		final CanvasRow row = row(FISHING);
		assertEquals(LEVEL_70, row.getStartXp());
		assertEquals("71", row.getGoalLabel());
		assertEquals(70, row.getLevel());
		assertEquals("\u221e", row.getTimeLeft());
		assertFalse(row.isGoal());
		assertFalse(row.isResting());
		draw();
	}

	@Test
	public void removedStaysGoneUntilAddedAgain()
	{
		tracker.gain(ATTACK, 10);
		tracker.gain(STRENGTH, 10);
		tracker.choose(ATTACK, "Remove from canvas");
		tracker.gain(ATTACK, 10);
		assertEquals(Arrays.asList(STRENGTH), shown());
		tracker.choose(ATTACK, "Add to canvas");
		assertEquals(Arrays.asList(STRENGTH, ATTACK), shown());
	}

	@Test
	public void sidePanelMenuAddsAndRemovesToo()
	{
		tracker.gain(ATTACK, 10);
		tracker.pass(1000);
		tracker.panelMenu(ATTACK, "Remove from canvas");
		assertTrue(shown().isEmpty());
		tracker.panelMenu(ATTACK, "Add to canvas");
		assertEquals(Arrays.asList(ATTACK), shown());
	}

	@Test
	public void resetSkillsComeBackWithTheirNextXp()
	{
		tracker.gain(ATTACK, 10);
		tracker.pass(1000);
		tracker.panelMenu(ATTACK, "Reset");
		assertTrue(shown().isEmpty());
		tracker.gain(ATTACK, 10);
		assertEquals(Arrays.asList(ATTACK), shown());
	}

	@Test
	public void idleAfterAsLongAsYouPick()
	{
		tracker.gain(ATTACK, 10);
		tracker.pass(5 * MINUTE);
		tracker.settings.put("idleAfter", 6);
		assertFalse(row(ATTACK).isResting());
		tracker.settings.put("idleAfter", 1);
		assertEquals("Idle 5m", row(ATTACK).getStatus());
		tracker.settings.put("idleAfter", 0);
		assertFalse("never", row(ATTACK).isResting());
		tracker.panelMenu(ATTACK, "Pause");
		assertEquals("Paused", row(ATTACK).getStatus());
	}

	@Test
	public void saysHowLongItsBeenIdle()
	{
		tracker.gain(ATTACK, 10);
		tracker.pass(3 * MINUTE - 1000);
		assertFalse(row(ATTACK).isResting());
		tracker.pass(1000);
		assertEquals("Idle 3m", row(ATTACK).getStatus());
		tracker.pass(2 * MINUTE);
		assertEquals("Idle 5m", row(ATTACK).getStatus());
		tracker.pass(3 * 60 * MINUTE);
		assertEquals("Idle 3h", row(ATTACK).getStatus());
		tracker.gain(ATTACK, 10);
		assertFalse(row(ATTACK).isResting());
	}

	@Test
	public void pausedIsShown()
	{
		tracker.gain(ATTACK, 10);
		tracker.pass(1000);
		tracker.panelMenu(ATTACK, "Pause");
		assertEquals("Paused", row(ATTACK).getStatus());
		assertTrue(row(ATTACK).isResting());
	}

	@Test
	public void sideSkillsLeaveOnceAnotherIsTrainedButNotWhileYoureAway()
	{
		tracker.typeTarget(FISHING, "75");
		tracker.gain(ATTACK, 10);
		tracker.pass(60 * MINUTE);
		assertEquals("away for an hour", Arrays.asList(FISHING, ATTACK), shown());
		tracker.gain(STRENGTH, 10);
		assertEquals(Arrays.asList(FISHING, STRENGTH), shown());
	}

	@Test
	public void reachedTargetStaysUpForAWhile()
	{
		tracker.typeTarget(ATTACK, "75");
		tracker.setXp(ATTACK, LEVEL_75);
		assertEquals("75 reached!", row(ATTACK).getStatus());
		tracker.gain(ATTACK, 50);
		CanvasRow row = row(ATTACK);
		assertEquals("75 reached!", row.getStatus());
		assertEquals("100%", row.getPercent());
		assertEquals("70", String.valueOf(row.getStartLevel()));
		tracker.pass(11 * MINUTE);
		row = row(ATTACK);
		assertFalse(row.isReached());
		assertEquals("76", row.getGoalLabel());
	}

	@Test
	public void newTargetReplacesAReachedOne()
	{
		tracker.typeTarget(ATTACK, "1m");
		tracker.setXp(ATTACK, 1_000_050);
		assertEquals("1M reached!", row(ATTACK).getStatus());
		tracker.typeTarget(ATTACK, "75");
		assertFalse(row(ATTACK).isReached());
		assertEquals("75", row(ATTACK).getGoalLabel());
	}

	@Test
	public void switchingBoxesKeepsWhatsShown()
	{
		tracker.gain(ATTACK, 10);
		tracker.gain(STRENGTH, 10);
		tracker.pickCanvasBox(CanvasBox.SLIM_BARS);
		assertEquals(Arrays.asList(ATTACK, STRENGTH), shown());
		assertFalse(draw() == null);

		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		assertNull("only the classic boxes now", draw());
		assertFalse("only trained", tracker.onCanvas(ATTACK) || tracker.onCanvas(STRENGTH));
		tracker.choose(ATTACK, "Add to canvas");
		assertTrue(tracker.onCanvas(ATTACK));
		tracker.choose(ATTACK, "Remove from canvas");
		assertFalse(tracker.onCanvas(ATTACK));

		tracker.pickCanvasBox(CanvasBox.ONE_BOX);
		assertFalse(tracker.onCanvas(STRENGTH));
		assertEquals("removed in the classic look, so still gone", Arrays.asList(STRENGTH), shown());

		tracker.pass(11 * MINUTE);
		tracker.gain(FISHING, 10);
		assertEquals("switching doesn't pin it", Arrays.asList(FISHING), shown());
	}

	@Test
	public void clearedTargetsCanLeaveButAddedOnesStay()
	{
		tracker.typeTarget(FISHING, "75");
		tracker.gain(FISHING, 10);
		tracker.choose(FISHING, "Clear target");
		tracker.choose(ATTACK, "Add to canvas");
		tracker.typeTarget(ATTACK, "71");
		tracker.setXp(ATTACK, LEVEL_75);
		assertTrue(row(ATTACK).isReached());
		tracker.pass(11 * MINUTE);
		tracker.gain(STRENGTH, 10);
		assertEquals(Arrays.asList(ATTACK, STRENGTH), shown());
	}

	@Test
	public void levelsFromElsewhereArentReachedTargets() throws Exception
	{
		tracker.gain(ATTACK, 10);
		tracker.logout();
		tracker.xp.put(ATTACK, LEVEL_75);
		tracker.login();
		final CanvasRow row = row(ATTACK);
		assertFalse(row.isReached());
		assertFalse(row.isGoal());
		assertEquals("76", row.getGoalLabel());
		assertEquals("0%", row.getPercent());
	}

	@Test
	public void anotherAccountOrTurningItOffEmptiesIt() throws Exception
	{
		tracker.gain(ATTACK, 10);
		tracker.switchTo(2, WorldType.MEMBERS);
		assertTrue(shown().isEmpty());
		tracker.gain(ATTACK, 10);
		tracker.toggleOffAndOn();
		assertTrue(shown().isEmpty());
	}

	@Test
	public void hiddenMaxedSkillsDontShow()
	{
		tracker.settings.put("hideMaxed", true);
		tracker.setXp(ATTACK, 14_000_000);
		assertTrue(shown().isEmpty());
	}

	@Test
	public void menuIsAboutTheSkillUnderTheMouse()
	{
		tracker.gain(ATTACK, 10);
		tracker.gain(STRENGTH, 10);
		hover(5);
		assertEquals(Arrays.asList("Set target Attack", "Pause Attack", "Remove from canvas Attack"), boxMenu());
		hover(45);
		assertEquals(Arrays.asList("Set target Strength", "Pause Strength", "Remove from canvas Strength"), boxMenu());
		tracker.typeTarget(STRENGTH, "99");
		hover(5);
		assertEquals(Arrays.asList("Remove from canvas Strength", "Pause Strength", "Change target Strength"), boxMenu().stream().sorted(Comparator.reverseOrder()).collect(Collectors.toList()));
		tracker.choose(STRENGTH, "Clear target");
		hover(5);
		assertEquals("says it's a new one again", 3, boxMenu().size());
		assertTrue(boxMenu().contains("Set target Strength"));
	}

	@Test
	public void pausingFromTheMenuStopsTheClockUntilTheNextXp() throws Exception
	{
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			tracker.pickCanvasBox(box);
			for (int i = 0; i < 30; i++)
			{
				tracker.pass(10_000);
				tracker.gain(ATTACK, 100);
			}
			tracker.pass(1000);
			hover(5);
			clickMenu("Pause");
			assertTrue(row(ATTACK).isPaused());
			hover(5);
			assertEquals(Arrays.asList("Set target Attack", "Remove from canvas Attack"), boxMenu());
			final long before = row(ATTACK).getRateSeconds();
			for (int i = 0; i < 8; i++)
			{
				tracker.pass(60_000);
			}
			tracker.gain(ATTACK, 100);
			tracker.pass(1000);
			assertFalse(row(ATTACK).isPaused());
			assertEquals("the 8 minutes didn't count", before, row(ATTACK).getRateSeconds(), 2);
			hover(5);
			assertEquals(Arrays.asList("Set target Attack", "Pause Attack", "Remove from canvas Attack"), boxMenu());
		}
	}

	/** RuneLite runs this when the option is clicked. */
	@SuppressWarnings("unchecked")
	private void clickMenu(String option) throws ReflectiveOperationException
	{
		final Field callback = OverlayMenuEntry.class.getDeclaredField("callback");
		callback.setAccessible(true);
		((Consumer<MenuEntry>) callback.get(tracker.canvasBoxOverlay.getMenuEntries().stream().filter(e -> e.getOption().equals(option)).findFirst().get())).accept(null);
	}

	private void hover(int y)
	{
		draw();
		tracker.mouse = new net.runelite.api.Point(20, y);
		tracker.canvasBoxOverlay.onMouseOver();
	}

	private List<String> boxMenu()
	{
		return tracker.canvasBoxOverlay.getMenuEntries().stream().filter(e -> !e.getOption().equals("Configure"))
			.map((OverlayMenuEntry e) -> e.getOption() + " " + e.getTarget()).collect(Collectors.toList());
	}

	@Test
	public void detailsCountToTheNextLevelAndTheTarget()
	{
		tracker.typeTarget(ATTACK, "75");
		tracker.gain(ATTACK, 5000);
		tracker.pass(600_000);
		final List<String> details = row(ATTACK).getDetails(config()).stream().map(l -> l[0] + " " + l[1]).collect(Collectors.toList());
		assertEquals(Arrays.asList("Level 71 in 2h 21m", "Level 75 in 15h 33m", "XP left 466,794", "XP gained 5,000", "XP/hr 30,000", "Session XP/hr 30,000"), details);
	}

	private void trainSlowly(int drop, int seconds)
	{
		tracker.typeTarget(ATTACK, String.valueOf(LEVEL_70 + 1000 + drop + 100));
		tracker.gain(ATTACK, drop);
		tracker.settings.put("idleAfter", 0);
		for (int minute = 0; minute < seconds / 60; minute++)
		{
			tracker.pass(MINUTE);
		}
		tracker.pass(seconds % 60 * 1000);
	}

	/** Rounded XP an hour is half an hour off with 14 XP in 3,630 seconds. */
	@Test
	public void slowTrainingHasTheSameTimeLeftEverywhere()
	{
		trainSlowly(14, 3630);
		assertTrue(tracker.read(ATTACK), tracker.read(ATTACK).contains("timeTillGoalShort=7h 12m"));
		assertEquals("7h 12m", row(ATTACK).getTimeLeft());
		assertTrue(hoverLines(ATTACK).toString(), hoverLines(ATTACK).contains("738,741 XP in 7h 12m"));
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			assertTrue(box.name(), said(box).contains("7h 12m"));
		}
	}

	@Test
	public void lessThanOneXpAnHourStillHasATimeLeft()
	{
		trainSlowly(1, 90 * 60);
		assertEquals(0, row(ATTACK).getXpPerHour());
		assertTrue(tracker.read(ATTACK), tracker.read(ATTACK).contains("timeTillGoalShort=150h 00m"));
		assertEquals("6d 6h", row(ATTACK).getTimeLeft());
	}

	/** RuneLite's keeps the old time on the bar and in its hover until the next XP. */
	@Test
	public void resettingTheRateResetsTheTimeOnTheSidePanelsBar()
	{
		tracker.settings.put("progressBarLabel", "TIME_TO_LEVEL");
		for (Skill reset : new Skill[]{FISHING, null})
		{
			tracker.gain(FISHING, 5000);
			tracker.pass(MINUTE);
			assertFalse(tracker.panelText(), tracker.panelText().contains("\u221e"));
			tracker.panelMenu(reset, reset == null ? "Reset All/hr" : "Reset XP/hr");
			final String text = tracker.panelText();
			assertTrue(text, text.contains("\n\u221e\n") && text.contains("\u221e till goal lvl"));
		}
	}

	/** After XP is lost there's no goal to redraw the bar with until the next XP. */
	@Test
	public void resettingTheRateAfterLosingXpKeepsTheBar()
	{
		tracker.gain(FISHING, 5000);
		tracker.pass(MINUTE);
		tracker.setXp(FISHING, LEVEL_70);
		tracker.panelMenu(FISHING, "Reset XP/hr");
		assertFalse(tracker.panelText(), tracker.panelText().contains("\u221e%"));
	}

	/** What the hover says about a skill, line by line. */
	private List<String> hoverLines(Skill skill)
	{
		return row(skill).getDetails(config()).stream().map(l -> l[0] + " " + l[1]).collect(Collectors.toList());
	}

	@Test
	public void hoverSaysExactlyHowMuchXpTheTargetIs()
	{
		tracker.gain(FISHING, 10);
		for (String[] c : new String[][]{{"1000001", "1,000,001 XP in", "1M"}, {"2,512,345", "2,512,345 XP in", "2.51M"}, {"2.5m", "2.5M XP in", "2.5M"}, {"75", "Level 75 in", "75"}, {"200m", "200M XP in", "200M"}})
		{
			tracker.typeTarget(FISHING, c[0]);
			assertTrue(hoverLines(FISHING).toString(), hoverLines(FISHING).get(1).startsWith(c[1]));
			assertEquals("still short in the box", c[2], row(FISHING).getGoalLabel());
		}
	}

	@Test
	public void hoverHasTheActionsYouPickedForTheBox()
	{
		tracker.gain(ATTACK, 50);
		tracker.gain(FISHING, 50);
		tracker.gain(FISHING, 50);
		tracker.choose(SLAYER, "Add to canvas");
		tracker.pass(MINUTE);
		assertFalse("not picked", hoverLines(FISHING).stream().anyMatch(l -> l.startsWith("Actions done") || l.startsWith("Actions per hour")));
		pickStats(XpPanelLabel.ACTIONS_DONE, XpPanelLabel.ACTIONS_HOUR);
		assertTrue(hoverLines(FISHING).toString(), hoverLines(FISHING).containsAll(Arrays.asList("Actions done 2", "Actions per hour 120")));
		assertFalse("combat", hoverLines(ATTACK).stream().anyMatch(l -> l.startsWith("Actions")));
		assertFalse("none yet", hoverLines(SLAYER).stream().anyMatch(l -> l.startsWith("Actions")));
		pickStats(XpPanelLabel.ACTIONS_DONE, XpPanelLabel.ACTIONS_DONE);
		assertEquals("only once", 1, hoverLines(FISHING).stream().filter(l -> l.startsWith("Actions done")).count());
		assertFalse(hoverLines(FISHING).stream().anyMatch(l -> l.startsWith("Actions per hour")));
	}

	/** A line that doesn't fit is broken in two by RuneLite. */
	@Test
	public void theLongestHoverFitsItsWidth() throws Exception
	{
		pickStats(XpPanelLabel.ACTIONS_DONE, XpPanelLabel.ACTIONS_HOUR);
		for (int gained : new int[]{84_000, 1})
		{
			// 99 days and some hours, or thousands of days
			final CanvasRow row = new CanvasRow(FISHING, 0, 0, 199_999_999, true, false, false, 0, false, 84_000, 84_000, 188_888_888,
				8_888_888, 8_888_888, 888_888, 0, gained, gained == 1 ? 4 : 3_600);
			final PanelComponent box = new PanelComponent();
			Dimension size = null;
			for (int frame = 0; frame < 2; frame++)
			{
				words.clear();
				texts.clear();
				final Graphics2D graphics = notingWords();
				// RuneLite's own choice for tooltips
				graphics.setFont(FontManager.getRunescapeSmallFont());
				size = ((LayoutableRenderableEntity) CanvasBoxOverlay.details(box, row, config()).getComponent()).render(graphics);
			}
			assertTrue(texts.toString(), texts.contains("199,999,999 XP in") && texts.contains("Actions per hour"));
			assertEquals(texts.toString(), 1 + 2 * row.getDetails(config()).size(), texts.size());
			for (int i = 1; i < words.size(); i += 2)
			{
				final int[] left = words.get(i);
				final int[] right = words.get(i + 1);
				assertEquals(left[0], right[0]);
				assertTrue(texts.get(i) + " touches " + texts.get(i + 1), left[2] + 2 < right[1]);
				assertTrue(texts.get(i + 1) + " leaves " + size, right[2] < size.width);
			}
		}
	}

	@Test
	public void actionsLeftOnlyWhereTheSidePanelHasThem()
	{
		for (Skill skill : new Skill[]{ATTACK, HITPOINTS, FISHING, SLAYER})
		{
			tracker.gain(skill, 50);
			tracker.pass(1000);
			final boolean counted = row(skill).getDetails(config()).stream().anyMatch(l -> l[0].equals("Actions left"));
			assertEquals(skill.getName(), skill == FISHING || skill == SLAYER, counted);
		}
	}

	private List<String> said(CanvasBox box)
	{
		tracker.pickCanvasBox(box);
		return ReplicaTracker.words(tracker.canvasBoxOverlay);
	}

	@Test
	public void showsTheTwoStatsYouPick()
	{
		tracker.typeTarget(FISHING, "75");
		tracker.gain(FISHING, 4000);
		tracker.pass(600_000);
		tracker.gain(FISHING, 1000);
		// 1,000 XP in 10 minutes, as the first drop only starts the clock, with 466,794 left and 2 actions done
		final String[] texts = {"3d 5h", "+5000 XP", "6000/hr", "30K/hr avg", "466.7K left", "127 acts", "6 acts/hr", "2 done", ""};
		assertEquals(XpPanelLabel.values().length, texts.length);
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			for (XpPanelLabel first : XpPanelLabel.values())
			{
				for (XpPanelLabel second : XpPanelLabel.values())
				{
					pickStats(first, second);
					final List<String> stats = Arrays.asList(texts[first.ordinal()], texts[second.ordinal()]).stream().filter(t -> !t.isEmpty()).distinct().collect(Collectors.toList());
					// With the average, a long stat beside it loses its word. The average never looks the same as XP/hr
					final List<String> said = said(box).stream().map(w -> w.equals("avg 30K") ? "30K/hr avg" : first == XpPanelLabel.SESSION_HOUR && w.equals("466.7K") ? "466.7K left" : w).distinct().collect(Collectors.toList());
					assertTrue(box + " " + stats + " " + said, Collections.indexOfSubList(said, stats) >= 0);
					// Besides these two, the level (with its outline in One box), both ends of the bar and how far along it is
					assertEquals(box + " " + said, stats.size(), said.stream().filter(Arrays.asList(texts)::contains).count());
				}
			}
		}
	}

	@Test
	public void actionsAreBlankForCombatSkillsAndUntilOneIsSeen()
	{
		pickStats(XpPanelLabel.ACTIONS_LEFT, XpPanelLabel.ACTIONS_DONE);
		tracker.gain(ATTACK, 50);
		tracker.choose(FISHING, "Add to canvas");
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			final List<String> said = said(box);
			assertFalse(said.toString(), said.stream().anyMatch(w -> w.contains("acts") || w.contains("done") || w.contains("N/A")));
		}
		tracker.gain(FISHING, 50);
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			assertEquals(1, said(box).stream().filter(w -> w.contains("acts")).count());
			assertEquals(1, said(box).stream().filter(w -> w.contains("done")).count());
		}
	}

	@Test
	public void idlePausedAndReachedTakeTheFirstSpotWhateverIsPicked()
	{
		tracker.typeTarget(ATTACK, "75");
		tracker.gain(ATTACK, 5000);
		for (XpPanelLabel first : XpPanelLabel.values())
		{
			pickStats(first, XpPanelLabel.XP_GAINED);
			tracker.settings.put("idleAfter", 3);
			tracker.pass(4 * MINUTE);
			for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
			{
				final List<String> said = said(box);
				assertTrue(first + " " + said, said.contains("Idle 4m") && said.contains("+5000 XP"));
			}
			tracker.settings.put("idleAfter", 0);
			tracker.gain(ATTACK, 0);
			tracker.panelMenu(ATTACK, "Pause");
			assertTrue(said(CanvasBox.SLIM_BARS).contains("Paused"));
			tracker.panelMenu(ATTACK, "Unpause");
			// Back to the start, with the same XP gained
			tracker.panelMenu(ATTACK, "Reset");
			tracker.gain(ATTACK, 5000);
		}
		tracker.setXp(ATTACK, LEVEL_75);
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			final List<String> said = said(box);
			assertTrue(said.toString(), said.contains("75 reached!") && said.stream().noneMatch(w -> w.contains("XP")));
		}
	}

	/** Only the time is until a level: "72 in 3h 46m". */
	@Test
	public void smallRowsOnlySayTheLevelBeforeATime()
	{
		tracker.gain(STRENGTH, 40);
		tracker.gain(HITPOINTS, 13);
		for (XpPanelLabel second : XpPanelLabel.values())
		{
			pickStats(XpPanelLabel.XP_HOUR, second);
			assertEquals(second.name(), second == XpPanelLabel.TIME_TO_LEVEL, said(CanvasBox.ONE_BOX).contains("71 in "));
		}
	}

	@Test
	public void aStatOnItsOwnIsInTheMiddleOfASlimBar()
	{
		tracker.gain(FISHING, 5000);
		tracker.pickCanvasBox(CanvasBox.SLIM_BARS);
		final CanvasBoxOverlay overlay = (CanvasBoxOverlay) tracker.canvasBoxOverlay;
		for (int spot = 0; spot < 2; spot++)
		{
			pickStats(spot == 0 ? XpPanelLabel.XP_LEFT : XpPanelLabel.NOTHING, spot == 1 ? XpPanelLabel.XP_LEFT : XpPanelLabel.NOTHING);
			draw();
			final Rectangle text = overlay.getStatSpots()[spot];
			assertTrue(overlay.getStatSpots()[1 - spot].isEmpty());
			assertEquals(overlay.getStatRoom().getCenterX(), text.getCenterX(), 1);
		}
	}

	/** Draws thousands of rows, from fresh accounts to 200M, with every two stats, and checks that no words touch or leave the box. */
	@Test
	public void wordsNeverRunTogether() throws Exception
	{
		final CanvasBox[] drawn = new CanvasBox[1];
		final XpPanelLabel[] stats = new XpPanelLabel[2];
		// Not a mock: this asks it millions of times, and Mockito looks up the caller of every call
		final XpTrackerConfig config = new XpTrackerConfig()
		{
			@Override
			public CanvasBox canvasBox()
			{
				return drawn[0];
			}

			@Override
			public boolean showCurrentLevel()
			{
				return true;
			}

			@Override
			public XpPanelLabel canvasStat1()
			{
				return stats[0];
			}

			@Override
			public XpPanelLabel canvasStat2()
			{
				return stats[1];
			}
		};
		final List<CanvasRow> rows = new ArrayList<>();
		final CanvasBoxOverlay overlay = new CanvasBoxOverlay(tracker.plugin, config, null, new SkillIconManager(), new TooltipManager())
		{
			@Override
			List<CanvasRow> getRows()
			{
				return new ArrayList<>(rows);
			}
		};

		final Graphics2D graphics = notingWords();
		final Random random = new Random(1);
		final int[] rates = {0, 7, 999, 9_999, 88_888, 888_888, 8_888_888, 88_888_888};
		final long[] idles = {0, 5 * MINUTE, 59 * MINUTE, 99L * 60 * MINUTE};
		final int[] amounts = {0, 9_999, 88_888, 888_888, 8_888_888, 188_888_888};
		final int labels = XpPanelLabel.values().length;
		for (int i = 0; i < 200 * labels * labels; i++)
		{
			stats[0] = XpPanelLabel.values()[i % labels];
			stats[1] = XpPanelLabel.values()[i / labels % labels];
			final int level = 1 + random.nextInt(126);
			final int xp = Experience.getXpForLevel(level) + random.nextInt(50);
			final boolean goal = random.nextBoolean();
			final int end = !goal ? (level == 126 ? Experience.MAX_SKILL_XP : Experience.getXpForLevel(level + 1))
				: random.nextInt(4) == 0 ? Experience.MAX_SKILL_XP : xp + 1 + random.nextInt(Experience.MAX_SKILL_XP - xp);
			final boolean reached = goal && random.nextInt(4) == 0;
			rows.clear();
			final int rate = rates[random.nextInt(rates.length)];
			final int slayerRate = rates[random.nextInt(rates.length)];
			// A lamp for 140,000 XP in the first minute gives an average of 8 million
			rows.add(new CanvasRow(FISHING, reached ? end : xp, Experience.getXpForLevel(level), end, goal, reached, random.nextInt(8) == 0,
				idles[random.nextInt(idles.length)], random.nextInt(8) == 0, rate, Math.min(rate, 8_888_888), amounts[random.nextInt(amounts.length)],
				// 200M XP is 1.8 million of the shortest laps
				Math.min(amounts[random.nextInt(amounts.length)], level % 2 == 0 ? 1_800_000 : Integer.MAX_VALUE), amounts[random.nextInt(amounts.length)], amounts[random.nextInt(3)], level % 2 == 0 ? 110.5 : 0, rate == 0 ? random.nextInt(2) : rate, rate == 0 ? 88_888 : 3600));
			rows.add(new CanvasRow(SLAYER, xp, Experience.getXpForLevel(level), end, false, false, false, 0, false, slayerRate, Math.min(slayerRate, 8_888_888), amounts[random.nextInt(amounts.length)],
				amounts[random.nextInt(amounts.length)], amounts[random.nextInt(amounts.length)], amounts[random.nextInt(3)], 0, slayerRate == 0 ? random.nextInt(2) : slayerRate, slayerRate == 0 ? 88_888 : 3600));
			for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
			{
				drawn[0] = box;
				checkWords(overlay, graphics, box + " " + Arrays.toString(stats) + " " + rows);
			}
		}
	}

	/** A line at each level on the way, where there's room, in a colour that shows on the part of the bar it's on. */
	@Test
	public void levelLinesAreAtTheLevelsAndCanBeSeen()
	{
		tracker.typeTarget(STRENGTH, "90");
		final int start = tracker.xp.get(STRENGTH);
		tracker.gain(STRENGTH, 2_000_000);
		final int end = Experience.getXpForLevel(90);
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			tracker.pickCanvasBox(box);
			tracker.settings.put("showIntermediateLevels", false);
			final BufferedImage without = picture();
			tracker.settings.put("showIntermediateLevels", true);
			final BufferedImage with = picture();
			int y = 0;
			while (linesOn(with, without, y).isEmpty())
			{
				y++;
			}
			final List<Integer> lines = linesOn(with, without, y);

			int left = lines.get(0);
			final int filled = without.getRGB(left, y);
			while (without.getRGB(left - 1, y) == filled)
			{
				left--;
			}
			int edge = left;
			while (without.getRGB(edge, y) == filled)
			{
				edge++;
			}
			final int empty = without.getRGB(edge, y);
			int right = edge;
			while (without.getRGB(right, y) == empty)
			{
				right++;
			}

			final List<Integer> expected = new ArrayList<>();
			int last = 0;
			for (int level = 71; level < 90; level++)
			{
				final int x = (int) ((long) (right - left) * (Experience.getXpForLevel(level) - start) / (end - start));
				if (x - last >= 5 && left + x != edge)
				{
					expected.add(left + x);
					last = x;
				}
			}
			assertEquals(box.toString(), expected, lines);
			assertTrue("some on each side", lines.get(0) < edge && lines.get(lines.size() - 1) > edge);
			for (int x : lines)
			{
				final Color behind = new Color(x < edge ? filled : empty);
				assertTrue(box + " at " + x, BarColor.contrast(new Color(with.getRGB(x, y)), behind) >= 2);
			}
		}
	}

	private BufferedImage picture()
	{
		final BufferedImage image = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
		tracker.canvasBoxOverlay.render(image.createGraphics());
		return image;
	}

	private static List<Integer> linesOn(BufferedImage with, BufferedImage without, int y)
	{
		return IntStream.range(0, with.getWidth()).filter(x -> with.getRGB(x, y) != without.getRGB(x, y)).boxed().collect(Collectors.toList());
	}

	/** Whichever style it is, hovering a skill says the same. */
	@Test
	public void classicHasTheSameHover() throws Exception
	{
		final Field field = GoalXpTrackerPlugin.class.getDeclaredField("tooltipManager");
		field.setAccessible(true);
		final TooltipManager tooltips = (TooltipManager) field.get(tracker.plugin);
		tracker.typeTarget(FISHING, "75");
		tracker.gain(FISHING, 5000);
		tracker.pass(MINUTE);
		draw();
		tracker.mouse = new Point(20, 10);
		tracker.canvasBoxOverlay.onMouseOver();
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		final Overlay classic = tracker.overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).findFirst().get();
		classic.onMouseOver();
		assertEquals(2, tooltips.getTooltips().size());
		final List<List<String>> said = new ArrayList<>();
		for (Tooltip tooltip : tooltips.getTooltips())
		{
			texts.clear();
			((LayoutableRenderableEntity) tooltip.getComponent()).render(notingWords());
			said.add(new ArrayList<>(texts));
		}
		assertTrue(said.get(0).toString(), said.get(0).toString().contains("Level 75 in"));
		assertEquals(said.get(0), said.get(1));
	}

	/** Drawn as the game does, with a new tooltip every frame: the box has to be around its text. */
	@Test
	public void hoverHasItsBoxAroundTheText() throws Exception
	{
		final Field field = GoalXpTrackerPlugin.class.getDeclaredField("tooltipManager");
		field.setAccessible(true);
		final TooltipManager tooltips = (TooltipManager) field.get(tracker.plugin);
		tracker.typeTarget(FISHING, "75");
		tracker.gain(FISHING, 5000);
		tracker.pass(MINUTE);
		tracker.mouse = new Point(20, 10);
		for (CanvasBox box : CanvasBox.values())
		{
			tracker.pickCanvasBox(box);
			Dimension size = null;
			for (int frame = 0; frame < 3; frame++)
			{
				draw();
				tooltips.clear();
				(box == CanvasBox.CLASSIC ? tracker.overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).findFirst().get()
					: tracker.canvasBoxOverlay).onMouseOver();
				words.clear();
				size = ((LayoutableRenderableEntity) tooltips.getTooltips().get(0).getComponent()).render(notingWords());
			}
			assertTrue(box + " " + size, words.size() > 8);
			for (int[] word : words)
			{
				assertTrue(box + " " + size, word[0] <= size.height && word[2] <= size.width);
			}
		}
	}

	private final List<int[]> words = new ArrayList<>();
	private final List<String> texts = new ArrayList<>();

	/** Draws for real, and notes where each word went. Not a mock, because Mockito looks up the caller of every call. */
	private Graphics2D notingWords() throws ReflectiveOperationException
	{
		final Graphics2D real = new BufferedImage(200, 100, BufferedImage.TYPE_INT_ARGB).createGraphics();
		final Constructor<? extends Graphics2D> noting = new ByteBuddy().subclass(Graphics2D.class)
			.method(isPublic().and(not(isDeclaredBy(Object.class)))).intercept(InvocationHandlerAdapter.of((self, method, arguments) ->
			{
				if (method.getName().equals("drawString") && arguments[0] instanceof String && Color.BLACK.equals(real.getColor()))
				{
					// The shadow, which every word has once, one pixel right and down
					final int x = ((Number) arguments[1]).intValue() - 1;
					words.add(new int[]{((Number) arguments[2]).intValue(), x, x + real.getFontMetrics().stringWidth((String) arguments[0])});
					texts.add((String) arguments[0]);
				}
				return method.invoke(real, arguments);
			}))
			.make().load(getClass().getClassLoader()).getLoaded().getDeclaredConstructor();
		noting.setAccessible(true);
		return noting.newInstance();
	}

	private void checkWords(CanvasBoxOverlay overlay, Graphics2D graphics, String what)
	{
		words.clear();
		texts.clear();
		final Dimension size = overlay.render(graphics);

		assertFalse("nothing written", words.isEmpty());
		// The level on an icon has its outline instead, and nothing beside it
		for (int a = 0; a < words.size(); a++)
		{
			final int[] word = words.get(a);
			assertTrue(texts.get(a) + " leaves " + what, word[1] >= 0 && word[2] < size.width);
			for (int b = 0; b < a; b++)
			{
				final int[] other = words.get(b);
				assertFalse(texts.get(a) + " touches " + texts.get(b) + " in " + what,
					word[0] == other[0] && !texts.get(a).equals(texts.get(b)) && word[1] < other[2] && other[1] < word[2]);
			}
		}
	}

	@Test
	public void emptyListIsFine()
	{
		assertEquals(Collections.emptyList(), tracker.canvasRows());
	}

	@Test
	public void pickingClassicWithCanvasOptionsOffAddsNoBoxes()
	{
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		tracker.gain(ATTACK, 10);
		tracker.typeTarget(STRENGTH, "75");
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		assertFalse("same rule as when a target is set: no classic box while its options are off",
			tracker.onCanvas(ATTACK) || tracker.onCanvas(STRENGTH));
	}

	/** One box and Slim bars also show what's just being trained, Classic never does. */
	@Test
	public void classicOnlyGetsSkillsYouAskedFor() throws Exception
	{
		for (int session = 0; session < 2; session++)
		{
			tracker.gain(ATTACK, 10);
			tracker.gain(HITPOINTS, 10);
			if (session == 0)
			{
				tracker.choose(STRENGTH, "Add to canvas");
			}
			tracker.typeTarget(FISHING, "75");
			for (CanvasBox before : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS, CanvasBox.ONE_BOX})
			{
				tracker.pickCanvasBox(before);
				assertTrue(shown().containsAll(Arrays.asList(ATTACK, HITPOINTS, STRENGTH, FISHING)));
				tracker.pickCanvasBox(CanvasBox.CLASSIC);
				assertFalse("after " + before, tracker.onCanvas(ATTACK) || tracker.onCanvas(HITPOINTS));
				assertTrue("after " + before, tracker.onCanvas(STRENGTH) && tracker.onCanvas(FISHING));
				tracker.gain(ATTACK, 10);
				assertFalse(tracker.onCanvas(ATTACK));
			}
			tracker.pickCanvasBox(CanvasBox.ONE_BOX);
			tracker.choose(FISHING, "Clear target");
			tracker.restart();
			tracker.login().pass(1000);
		}
	}

	@Test
	public void tryingAnotherBoxAndComingBackKeepsClassicAsItWas()
	{
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		tracker.choose(FISHING, "Add to canvas");
		tracker.gain(ATTACK, 10);
		assertFalse("Classic only shows what's added by hand", tracker.onCanvas(ATTACK));
		// The three buttons on the settings screen
		tracker.pickCanvasBox(CanvasBox.ONE_BOX);
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		assertTrue(tracker.onCanvas(FISHING));
		assertFalse("Attack was never added", tracker.onCanvas(ATTACK));
	}

	@Test
	public void removedStaysGoneAfterResettingIt()
	{
		tracker.gain(ATTACK, 10);
		tracker.gain(HITPOINTS, 10);
		tracker.pass(1000);
		tracker.choose(HITPOINTS, "Remove from canvas");
		tracker.panelMenu(HITPOINTS, "Reset");
		tracker.gain(HITPOINTS, 10);
		assertEquals(Arrays.asList(ATTACK), shown());
	}

	@Test
	public void removedStaysGoneAfterResettingTheOthers()
	{
		tracker.gain(ATTACK, 10);
		tracker.gain(HITPOINTS, 10);
		tracker.pass(1000);
		tracker.choose(HITPOINTS, "Remove from canvas");
		tracker.panelMenu(ATTACK, "Reset other skills");
		tracker.gain(HITPOINTS, 10);
		tracker.gain(ATTACK, 10);
		assertEquals(Arrays.asList(ATTACK), shown());
	}

	@Test
	public void drawsInTheFirstTicksAfterTurningOn() throws Exception
	{
		tracker.plugin.shutDown();
		tracker.plugin.startUp();
		// Before the two game ticks that read the XP
		tracker.choose(ATTACK, "Add to canvas");
		draw();
	}

	@Test
	public void boxMenuOffersNoTargetAt200m()
	{
		tracker.setXp(ATTACK, Experience.MAX_SKILL_XP);
		assertEquals(Arrays.asList(ATTACK), shown());
		hover(5);
		assertFalse("the skills tab and side panel don't offer it either", boxMenu().contains("Set target Attack"));
	}

	/** Resource packs change it. Classic gets it from RuneLite. */
	@Test
	public void followsRuneLitesOverlayColor()
	{
		tracker.gain(STRENGTH, 40);
		for (Color color : new Color[]{new Color(140, 20, 20), new Color(0, 36, 35)})
		{
			Mockito.when(tracker.runeLiteConfig.overlayBackgroundColor()).thenReturn(color);
			for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
			{
				tracker.pickCanvasBox(box);
				final BufferedImage image = new BufferedImage(200, 400, BufferedImage.TYPE_INT_ARGB);
				tracker.canvasBoxOverlay.render(image.createGraphics());
				// Just inside the edge, where there's only background
				assertEquals(box.toString(), color, new Color(image.getRGB(3, 3), true));
			}
		}
	}
}
