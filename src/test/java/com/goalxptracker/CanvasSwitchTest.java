package com.goalxptracker;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.FISHING;
import static net.runelite.api.Skill.HITPOINTS;
import static net.runelite.api.Skill.SLAYER;
import static net.runelite.api.Skill.STRENGTH;
import net.runelite.api.WorldType;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

public class CanvasSwitchTest
{
	private static final int MINUTE = 60_000;
	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.settings.put("canvasBox", "ONE_BOX");
		for (Skill skill : new Skill[]{ATTACK, STRENGTH, HITPOINTS, SLAYER, FISHING})
		{
			tracker.xp.put(skill, 738_627);
		}
		tracker.launch().login().pass(1000);
	}

	/** Picks it and lets the game draw a frame. */
	private void pick(CanvasBox box)
	{
		tracker.pickCanvasBox(box);
		draw();
	}

	private void draw()
	{
		tracker.canvasBoxOverlay.render(new BufferedImage(200, 400, BufferedImage.TYPE_INT_ARGB).createGraphics());
	}

	private List<Skill> shown()
	{
		return tracker.canvasRows().stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	@Test
	public void resetAllTakesClassicBoxesOffUntilTrained()
	{
		pick(CanvasBox.CLASSIC);
		tracker.choose(FISHING, "Add to canvas");
		pick(CanvasBox.ONE_BOX);
		tracker.gain(FISHING, 10);
		tracker.pass(1000);
		tracker.plugin.resetAndInitState();
		assertTrue(shown().isEmpty());
		pick(CanvasBox.CLASSIC);
		assertFalse("taken off by Reset all", tracker.onCanvas(FISHING));
		pick(CanvasBox.ONE_BOX);
		tracker.gain(FISHING, 10);
		pick(CanvasBox.CLASSIC);
		assertTrue("added and never removed", tracker.onCanvas(FISHING));
	}

	@Test
	public void resetTakesClassicBoxOffUntilTrained()
	{
		pick(CanvasBox.CLASSIC);
		tracker.choose(FISHING, "Add to canvas");
		pick(CanvasBox.ONE_BOX);
		tracker.gain(FISHING, 10);
		tracker.pass(1000);
		tracker.panelMenu(FISHING, "Reset");
		pick(CanvasBox.CLASSIC);
		assertFalse("taken off by Reset", tracker.onCanvas(FISHING));
		pick(CanvasBox.ONE_BOX);
		tracker.gain(FISHING, 10);
		pick(CanvasBox.CLASSIC);
		assertTrue("added and never removed", tracker.onCanvas(FISHING));
	}

	@Test
	public void removedThenResetAllDoesntComeBackInClassic()
	{
		pick(CanvasBox.CLASSIC);
		tracker.choose(FISHING, "Add to canvas");
		pick(CanvasBox.SLIM_BARS);
		tracker.choose(FISHING, "Remove from canvas");
		assertFalse("removed", shown().contains(FISHING));
		pick(CanvasBox.CLASSIC);
		assertFalse("removed", tracker.onCanvas(FISHING));
		pick(CanvasBox.SLIM_BARS);
		tracker.plugin.resetAndInitState();
		tracker.gain(FISHING, 10);
		pick(CanvasBox.CLASSIC);
		assertFalse("removed, then only trained", tracker.onCanvas(FISHING));
	}

	@Test
	public void anotherAccountDoesntGetTheFirstOnesClassicBoxes()
	{
		pick(CanvasBox.CLASSIC);
		tracker.choose(FISHING, "Add to canvas");
		pick(CanvasBox.ONE_BOX);
		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.pass(1000);
		tracker.gain(FISHING, 10);
		pick(CanvasBox.CLASSIC);
		assertFalse("this account only trained it", tracker.onCanvas(FISHING));
	}

	@Test
	public void sidePanelAddedClassicBoxSurvivesTryingAnotherStyleWithOptionOff()
	{
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		pick(CanvasBox.CLASSIC);
		tracker.gain(FISHING, 10);
		tracker.pass(1000);
		tracker.panelMenu(FISHING, "Add to canvas");
		assertTrue(tracker.onCanvas(FISHING));
		pick(CanvasBox.ONE_BOX);
		pick(CanvasBox.CLASSIC);
		assertTrue("added by hand and never removed", tracker.onCanvas(FISHING));
	}

	@Test
	public void classicBoxesSurviveTurningOptionOffAndTryingAnotherStyle()
	{
		pick(CanvasBox.CLASSIC);
		tracker.choose(FISHING, "Add to canvas");
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		tracker.configChanged("skillTabOverlayMenuOptions", "false");
		assertTrue(tracker.onCanvas(FISHING));
		pick(CanvasBox.ONE_BOX);
		pick(CanvasBox.CLASSIC);
		assertTrue(tracker.onCanvas(FISHING));
	}

	@Test
	public void optionTurnedBackOnInClassicBringsBoxes()
	{
		tracker.choose(FISHING, "Add to canvas");
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		tracker.configChanged("skillTabOverlayMenuOptions", "false");
		pick(CanvasBox.CLASSIC);
		tracker.settings.put("skillTabOverlayMenuOptions", true);
		tracker.configChanged("skillTabOverlayMenuOptions", "true");
		assertTrue(tracker.onCanvas(FISHING));
	}

	@Test
	public void classicBoxOfAFinishedTargetSurvivesALookAtOneBox()
	{
		pick(CanvasBox.CLASSIC);
		tracker.typeTarget(FISHING, "71");
		tracker.gain(FISHING, 100_000);
		tracker.pass(11 * MINUTE);
		tracker.gain(ATTACK, 10);
		assertTrue(tracker.onCanvas(FISHING));
		pick(CanvasBox.ONE_BOX);
		pick(CanvasBox.CLASSIC);
		assertTrue("it had a Classic box a moment ago", tracker.onCanvas(FISHING));
	}

	@Test
	public void clearingATargetRemovesItsClassicBoxUnlessItWasAdded()
	{
		pick(CanvasBox.CLASSIC);
		tracker.typeTarget(FISHING, "75");
		tracker.choose(FISHING, "Clear target");
		assertFalse(tracker.onCanvas(FISHING));
		tracker.typeTarget(FISHING, "75");
		pick(CanvasBox.SLIM_BARS);
		tracker.choose(FISHING, "Clear target");
		pick(CanvasBox.CLASSIC);
		assertFalse("cleared in Slim bars", tracker.onCanvas(FISHING));
		tracker.choose(FISHING, "Add to canvas");
		tracker.typeTarget(FISHING, "75");
		tracker.choose(FISHING, "Clear target");
		assertTrue("added", tracker.onCanvas(FISHING));
	}

	@Test
	public void changingATargetKeepsTheOrderOfClassicBoxes()
	{
		pick(CanvasBox.CLASSIC);
		tracker.typeTarget(FISHING, "75");
		tracker.typeTarget(ATTACK, "75");
		final List<Skill> order = boxes();
		tracker.typeTarget(FISHING, "80");
		assertEquals(order, boxes());
	}

	private List<Skill> boxes()
	{
		return tracker.overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).map(o -> ((XpInfoBoxOverlay) o).getSkill()).collect(Collectors.toList());
	}

	@Test
	public void justReachedTargetGetsAClassicBox()
	{
		tracker.typeTarget(FISHING, "71");
		tracker.gain(FISHING, 100_000);
		pick(CanvasBox.CLASSIC);
		assertTrue("One box says 71 reached!", tracker.onCanvas(FISHING));
	}

	/** Logged out, RuneLite has no RuneScape profile and so no saved targets. The pretend game keeps it, so that's done here. */
	@Test
	public void pickingClassicLoggedOutKeepsTargets()
	{
		tracker.typeTarget(FISHING, "75");
		tracker.logout();
		final java.util.Map<String, String> saved = new java.util.LinkedHashMap<>(tracker.saved);
		tracker.saved.clear();
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		tracker.saved.putAll(saved);
		tracker.login().pass(1000);
		assertTrue("still on One box", shown().contains(FISHING));
		assertTrue("it has a target", tracker.onCanvas(FISHING));
	}

	@Test
	public void everyOrderAgrees()
	{
		final CanvasBox[] all = CanvasBox.values();
		for (int i = 0; i < 729; i++)
		{
			tracker.plugin.resetAndInitState();
			tracker.pickCanvasBox(CanvasBox.ONE_BOX);
			tracker.choose(STRENGTH, "Add to canvas");
			tracker.typeTarget(SLAYER, "75");
			tracker.gain(HITPOINTS, 10);
			tracker.gain(ATTACK, 10);
			if (i == 0)
			{
				tracker.choose(ATTACK, "Remove from canvas");
			}
			tracker.plugin.pauseSkill(STRENGTH, i % 2 == 0);
			for (int n = i, step = 0; step < 6; step++, n /= 3)
			{
				final CanvasBox box = all[n % 3];
				pick(box);
				tracker.pass(4 * MINUTE);
				tracker.gain(ATTACK, 10);
				final String at = i + " step " + step + " " + box;
				final boolean classic = box == CanvasBox.CLASSIC;
				for (Skill skill : new Skill[]{STRENGTH, SLAYER})
				{
					assertEquals(at, classic, tracker.onCanvas(skill));
					assertTrue(at, shown().contains(skill) && tracker.plugin.hasOverlay(skill));
				}
				assertFalse(at, tracker.onCanvas(HITPOINTS) || tracker.onCanvas(ATTACK) || shown().contains(ATTACK));
				assertEquals(at, !classic, tracker.plugin.hasOverlay(HITPOINTS));
				assertEquals(at, classic ? 2 : 0, tracker.overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).count());
			}
		}
	}

	@Test
	public void removedInAnyStyleStaysGoneInTheOthers()
	{
		for (CanvasBox in : CanvasBox.values())
		{
			tracker.plugin.resetAndInitState();
			pick(CanvasBox.CLASSIC);
			tracker.typeTarget(FISHING, "75");
			pick(in);
			tracker.gain(FISHING, 10);
			tracker.choose(FISHING, "Remove from canvas");
			for (CanvasBox to : new CanvasBox[]{CanvasBox.SLIM_BARS, CanvasBox.CLASSIC, CanvasBox.ONE_BOX, CanvasBox.CLASSIC})
			{
				pick(to);
				tracker.gain(FISHING, 10);
				assertFalse(in + " " + to, tracker.onCanvas(FISHING) || shown().contains(FISHING));
			}
			tracker.choose(FISHING, "Add to canvas");
			assertTrue(tracker.onCanvas(FISHING));
			pick(CanvasBox.ONE_BOX);
			assertTrue(shown().contains(FISHING));
		}
	}

	@Test
	public void classicBoxesComeBackAtLogin() throws Exception
	{
		pick(CanvasBox.CLASSIC);
		tracker.typeTarget(FISHING, "75");
		tracker.choose(STRENGTH, "Add to canvas");
		tracker.gain(FISHING, 20);
		tracker.gain(STRENGTH, 20);
		tracker.restart();
		tracker.pass(1000);
		assertTrue("not trained yet", tracker.onCanvas(FISHING) && tracker.onCanvas(STRENGTH));
		tracker.gain(FISHING, 10);
		tracker.gain(STRENGTH, 10);
		tracker.gain(FISHING, 10);
		assertEquals("one box each", 2,
			tracker.overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).count());
		assertTrue(tracker.onCanvas(FISHING));

		tracker.choose(FISHING, "Remove from canvas");
		tracker.gain(FISHING, 10);
		tracker.hop();
		tracker.gain(FISHING, 10);
		assertFalse("removed by hand", tracker.onCanvas(FISHING));
	}

	@Test
	public void savedTargetsClassicBoxComesBackAfterOffAndOnAndAnotherAccount() throws Exception
	{
		pick(CanvasBox.CLASSIC);
		tracker.typeTarget(FISHING, "75");
		tracker.toggleOffAndOn();
		tracker.gain(FISHING, 10);
		assertTrue(tracker.onCanvas(FISHING));
		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.gain(FISHING, 10);
		assertFalse("this account has no target", tracker.onCanvas(FISHING));
		tracker.switchTo(1, WorldType.MEMBERS);
		tracker.gain(FISHING, 10);
		assertTrue(tracker.onCanvas(FISHING));
	}

	/** With no menu to remove it, it'd be stuck there. */
	@Test
	public void savedTargetGetsNoClassicBoxWithOptionOff() throws Exception
	{
		pick(CanvasBox.CLASSIC);
		tracker.typeTarget(FISHING, "75");
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		tracker.restart();
		tracker.gain(FISHING, 10);
		assertFalse(tracker.onCanvas(FISHING));
	}

	@Test
	public void settingATargetGetsNoClassicBoxWithOptionOff()
	{
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		pick(CanvasBox.CLASSIC);
		tracker.typeTarget(FISHING, "75");
		assertFalse(tracker.onCanvas(FISHING));
	}

	/** The side panel can still add and remove it. */
	@Test
	public void addedInOneBoxHasAClassicBoxWithOptionOff()
	{
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		tracker.gain(FISHING, 10);
		tracker.gain(ATTACK, 10);
		tracker.pass(11 * MINUTE);
		tracker.gain(ATTACK, 10);
		assertFalse("left by itself", shown().contains(FISHING));
		tracker.panelMenu(FISHING, "Add to canvas");
		pick(CanvasBox.CLASSIC);
		assertTrue(tracker.onCanvas(FISHING));
	}

	@Test
	public void menuDoesWhatItSaidWhenItOpened()
	{
		tracker.rightClick(FISHING);
		tracker.gain(FISHING, 20);
		tracker.click(FISHING, "Add to canvas");
		assertTrue("added", shown().contains(FISHING));

		tracker.rightClick(FISHING);
		tracker.pass(1000);
		tracker.panelMenu(FISHING, "Remove from canvas");
		tracker.click(FISHING, "Remove from canvas");
		assertFalse("removed", shown().contains(FISHING));
	}
}
