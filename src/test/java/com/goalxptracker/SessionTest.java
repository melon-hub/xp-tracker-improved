package com.goalxptracker;

import com.goalxptracker.compare.Tracker;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.COOKING;
import static net.runelite.api.Skill.MAGIC;
import static net.runelite.api.Skill.FISHING;
import static net.runelite.api.Skill.MINING;
import static net.runelite.api.Skill.STRENGTH;
import net.runelite.api.WorldType;
import net.runelite.client.config.Notification;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import org.junit.After;
import org.junit.Test;
import org.mockito.Mockito;

public class SessionTest
{
	private static final int LEVEL_70 = 737_627;
	private static final int MINUTE = 60_000;
	private ReplicaTracker tracker = new ReplicaTracker();

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	private void start(CanvasBox box) throws Exception
	{
		tracker.settings.put("canvasBox", box.name());
		play(tracker);
	}

	private static void play(Tracker t) throws Exception
	{
		for (Skill s : new Skill[]{ATTACK, STRENGTH, FISHING, MINING})
		{
			t.xp.put(s, LEVEL_70 + 1000);
		}
		t.launch().login().pass(1000);
	}

	private CanvasRow row(Skill skill)
	{
		return tracker.canvasRows().stream().filter(r -> r.getSkill() == skill).findFirst().orElseThrow(AssertionError::new);
	}

	private List<Skill> drawn(int most)
	{
		tracker.settings.put("skillsToShow", most);
		return tracker.plugin.fitCanvasRows(tracker.canvasRows()).stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	@Test
	public void classicBoxFromTheLastAccountStaysBehind() throws Exception
	{
		start(CanvasBox.CLASSIC);
		tracker.choose(FISHING, "Add to canvas");
		tracker.pickCanvasBox(CanvasBox.ONE_BOX);
		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.gain(FISHING, 10);
		tracker.gain(ATTACK, 10);
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		assertFalse(tracker.onCanvas(ATTACK));
		assertFalse("only added on the other account", tracker.onCanvas(FISHING));
	}

	@Test
	public void classicBoxStaysGoneAfterResetAll() throws Exception
	{
		start(CanvasBox.CLASSIC);
		tracker.gain(FISHING, 10);
		tracker.choose(FISHING, "Add to canvas");
		tracker.pickCanvasBox(CanvasBox.ONE_BOX);
		tracker.panelMenu(null, "Reset All");
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		tracker.gain(FISHING, 10);
		assertFalse("Classic's boxes only come back for a target", tracker.onCanvas(FISHING));
	}

	@Test
	public void skillFromLastSessionGoesIdle() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 50_000);
		tracker.pass(10 * MINUTE);
		tracker.restart();
		tracker.choose(ATTACK, "Add to canvas");
		tracker.pass(60 * MINUTE);
		assertTrue("an hour without XP says " + row(ATTACK).getStatus(), row(ATTACK).isResting());
	}

	@Test
	public void theSkillYouTrainGoesAheadOfOneFromLastSession() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 50_000);
		tracker.pass(10 * MINUTE);
		tracker.restart();
		tracker.typeTarget(ATTACK, "80");
		tracker.pass(10 * MINUTE);
		tracker.gain(FISHING, 100);
		tracker.pass(1000);
		assertEquals(row(ATTACK).getStatus() + " / " + row(FISHING).getStatus(), Arrays.asList(FISHING), drawn(1));
	}

	/** The same without a restart, to show what's expected. */
	@Test
	public void controlSameSessionGoesIdle() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 50_000);
		tracker.pass(10 * MINUTE);
		tracker.typeTarget(ATTACK, "80");
		tracker.pass(10 * MINUTE);
		tracker.gain(FISHING, 100);
		tracker.pass(1000);
		assertTrue(row(ATTACK).isResting());
		assertEquals(Arrays.asList(FISHING), drawn(1));
	}

	private static void order(Tracker t) throws Exception
	{
		t.settings.put("prioritizeRecentXpSkills", true);
		play(t);
		t.gain(ATTACK, 10);
		t.gain(FISHING, 10);
		t.gain(MINING, 10);
		t.pass(1000);
		List<Skill> before = t.skillsInPanel();
		t.restart();
		t.pass(1000);
		assertEquals(before, t.skillsInPanel());
	}

	/** Combat trains two at once. They'd keep swapping if every XP drop moved one up. */
	@Test
	public void trainingTwoAtOnceDoesNotSwapThem() throws Exception
	{
		tracker.settings.put("prioritizeRecentXpSkills", true);
		play(tracker);
		tracker.gain(MINING, 10);
		for (int i = 0; i < 10; i++)
		{
			tracker.gain(FISHING, 10);
			tracker.gain(ATTACK, 10);
			assertEquals(Arrays.asList(ATTACK, FISHING, MINING), tracker.skillsInPanel());
			tracker.pass(2 * MINUTE);
		}
		// It moves up when it's trained again after being idle
		tracker.pass(3 * MINUTE);
		tracker.gain(MINING, 10);
		assertEquals(Arrays.asList(MINING, ATTACK, FISHING), tracker.skillsInPanel());
	}

	/** Two skills with about the same XP/hr don't keep swapping on the canvas either. */
	@Test
	public void closeTogetherStaysPutOnTheCanvas() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 10_000);
		tracker.gain(FISHING, 10_800);
		assertEquals(Arrays.asList(ATTACK, FISHING), drawn(0));
		// Clearly ahead, so it goes above once
		tracker.gain(FISHING, 400);
		assertEquals(Arrays.asList(FISHING, ATTACK), drawn(0));
		// From 1.12 times down to 1.08 and back, on every drop
		int attack = 10_000;
		int fishing = 11_200;
		for (int i = 0; i < 20; i++)
		{
			final int up = (int) (i % 2 == 0 ? fishing / 1.08 - attack : attack * 1.12 - fishing);
			tracker.gain(i % 2 == 0 ? ATTACK : FISHING, up);
			attack += i % 2 == 0 ? up : 0;
			fishing += i % 2 == 0 ? 0 : up;
			assertEquals("drop " + i, Arrays.asList(FISHING, ATTACK), drawn(0));
		}
	}

	@Test
	public void draggingSticksWhileTraining() throws Exception
	{
		for (boolean onTop : new boolean[]{false, true})
		{
			tracker = new ReplicaTracker();
			tracker.settings.put("prioritizeRecentXpSkills", onTop);
			play(tracker);
			tracker.gain(ATTACK, 10);
			tracker.gain(FISHING, 10);
			tracker.gain(MINING, 10);
			final Skill last = tracker.skillsInPanel().get(2);
			tracker.drag(last, 0);
			final List<Skill> dragged = tracker.skillsInPanel();
			assertEquals(last, dragged.get(0));
			for (Skill skill : dragged)
			{
				tracker.gain(skill, 10);
				tracker.pass(1000);
			}
			assertEquals(dragged, tracker.skillsInPanel());
			tracker.restart();
			tracker.pass(1000);
			assertEquals("saved too", dragged, tracker.skillsInPanel());
		}
	}

	/** RuneLite's keeps a hidden place for a skill whose row was reset, so its order after a restart isn't the one on screen. */
	@Test
	public void theOrderOnScreenIsTheOneYouGetBack() throws Exception
	{
		play(tracker);
		tracker.gain(ATTACK, 10);
		tracker.gain(FISHING, 10);
		tracker.gain(MINING, 10);
		tracker.panelMenu(ATTACK, "Reset");
		tracker.drag(FISHING, 1);
		assertEquals(Arrays.asList(MINING, FISHING), tracker.skillsInPanel());
		tracker.restart();
		tracker.pass(1000);
		assertEquals(Arrays.asList(MINING, FISHING), tracker.skillsInPanel());
		tracker.gain(ATTACK, 10);
		tracker.panelMenu(MINING, "Reset");
		tracker.gain(MINING, 10);
		assertEquals(Arrays.asList(FISHING, ATTACK, MINING), tracker.skillsInPanel());
		tracker.restart();
		tracker.pass(1000);
		assertEquals(Arrays.asList(FISHING, ATTACK, MINING), tracker.skillsInPanel());
	}

	/** Resetting starts it over, so the next XP is the start of training again. */
	@Test
	public void aResetSkillGoesOnTopAgain() throws Exception
	{
		tracker.settings.put("prioritizeRecentXpSkills", true);
		play(tracker);
		tracker.gain(MINING, 10);
		tracker.gain(FISHING, 10);
		tracker.panelMenu(MINING, "Reset");
		tracker.gain(MINING, 10);
		assertEquals(Arrays.asList(MINING, FISHING), tracker.skillsInPanel());
		tracker.panelMenu(null, "Reset All");
		tracker.gain(FISHING, 10);
		tracker.gain(MINING, 10);
		assertEquals(Arrays.asList(MINING, FISHING), tracker.skillsInPanel());
		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.gain(FISHING, 10);
		tracker.gain(MINING, 10);
		assertEquals("another account", Arrays.asList(MINING, FISHING), tracker.skillsInPanel());
	}

	@Test
	public void firstSkillTrainedAfterARestartGoesOnTop() throws Exception
	{
		tracker.settings.put("prioritizeRecentXpSkills", true);
		play(tracker);
		tracker.gain(MINING, 10);
		tracker.gain(FISHING, 10);
		tracker.restart();
		tracker.pass(1000);
		assertEquals(Arrays.asList(FISHING, MINING), tracker.skillsInPanel());
		tracker.gain(MINING, 10);
		assertEquals(Arrays.asList(MINING, FISHING), tracker.skillsInPanel());
	}

	/** With idle turned off, it still takes a few minutes without XP to count as starting again. */
	@Test
	public void startingAgainWithIdleOff() throws Exception
	{
		tracker.settings.put("prioritizeRecentXpSkills", true);
		tracker.settings.put("idleAfter", 0);
		play(tracker);
		tracker.gain(ATTACK, 10);
		tracker.gain(FISHING, 10);
		tracker.pass(2 * MINUTE);
		tracker.gain(ATTACK, 10);
		assertEquals(Arrays.asList(FISHING, ATTACK), tracker.skillsInPanel());
		tracker.pass(3 * MINUTE);
		tracker.gain(ATTACK, 10);
		assertEquals(Arrays.asList(ATTACK, FISHING), tracker.skillsInPanel());
	}

	@Test
	public void sidePanelOrderAfterRestart() throws Exception
	{
		order(tracker);
	}

	@Test
	public void reachedExactlyIsGoneAnHourLater() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.xp.put(ATTACK, 199_999_000);
		tracker.hop();
		tracker.typeTarget(ATTACK, "200m");
		tracker.setXp(ATTACK, 200_000_000);
		tracker.pass(60 * MINUTE);
		tracker.logout();
		tracker.login();
		tracker.gain(FISHING, 100);
		tracker.pass(1000);
		assertNull(tracker.plugin.getTarget(ATTACK));
		assertEquals(Arrays.asList(FISHING), drawn(0));
	}

	@Test
	public void leagueAndBackKeepsEachItsOwn() throws Exception
	{
		tracker.settings.put("notifyTarget", Notification.ON);
		start(CanvasBox.ONE_BOX);
		tracker.typeTarget(ATTACK, "75");
		tracker.gain(ATTACK, 777);
		tracker.pass(1000);
		tracker.xp.put(ATTACK, 0);
		tracker.hopTo(WorldType.SEASONAL);
		assertTrue(tracker.canvasRows().isEmpty());
		tracker.gain(ATTACK, 5_000_000);
		assertFalse(row(ATTACK).isReached());
		tracker.xp.put(ATTACK, LEVEL_70 + 1777);
		tracker.hopTo(WorldType.MEMBERS);
		assertTrue(tracker.read(ATTACK).contains("xpGainedInSession=777,"));
		tracker.gain(ATTACK, 1);
		assertEquals("75", row(ATTACK).getGoalLabel());
		assertTrue(tracker.notified.isEmpty());
	}

	@Test
	public void offAndOnAndOtherAccountNeverNotify() throws Exception
	{
		tracker.settings.put("notifyTarget", Notification.ON);
		start(CanvasBox.CLASSIC);
		tracker.typeTarget(ATTACK, "75");
		tracker.shutDown();
		tracker.xp.put(ATTACK, 2_000_000);
		tracker.startUp();
		tracker.send(new net.runelite.api.events.GameTick());
		tracker.send(new net.runelite.api.events.GameTick());
		tracker.gain(ATTACK, 10);
		tracker.typeTarget(ATTACK, "90");
		tracker.xp.put(ATTACK, 6_000_000);
		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.gain(ATTACK, 10);
		assertTrue(tracker.notified.toString(), tracker.notified.isEmpty());
		assertTrue(tracker.overlays.isEmpty());
	}

	@Test
	public void removedAndAddedStayThroughAHopAndRelog() throws Exception
	{
		start(CanvasBox.SLIM_BARS);
		tracker.gain(ATTACK, 10);
		tracker.choose(ATTACK, "Remove from canvas");
		tracker.choose(FISHING, "Add to canvas");
		tracker.hop();
		tracker.logout();
		tracker.login();
		tracker.gain(ATTACK, 10);
		assertEquals(Arrays.asList(FISHING), drawn(0));
	}

	private void gained(String what, int xp)
	{
		assertTrue(what + " " + tracker.read(ATTACK), tracker.read(ATTACK).contains("xpGainedInSession=" + xp + ","));
	}

	/** RuneLite changes the profile a moment before the other account's XP is there. */
	@Test
	public void savingDuringAnAccountSwitchKeepsBothSessions() throws Exception
	{
		for (int other : new int[]{700_000, 900_000})
		{
			tracker = new ReplicaTracker();
			start(CanvasBox.ONE_BOX);
			tracker.gain(ATTACK, 420);
			tracker.changeProfile(2, WorldType.MEMBERS);
			tracker.xp.put(ATTACK, other);
			tracker.login();
			tracker.gain(ATTACK, 80);
			tracker.changeProfile(1, WorldType.MEMBERS);
			tracker.xp.put(ATTACK, LEVEL_70 + 1420);
			tracker.login();
			gained("back on the first", 420);

			tracker.changeProfile(2, WorldType.MEMBERS);
			tracker.autosave();
			tracker.xp.put(ATTACK, other + 80);
			tracker.login();
			gained("other account at " + other, 80);
			tracker.autosave();
			tracker.restart();
			gained("after a restart", 80);
			tracker.changeProfile(1, WorldType.MEMBERS);
			tracker.autosave();
			tracker.xp.put(ATTACK, LEVEL_70 + 1420);
			tracker.login();
			gained("first account", 420);
			tracker.hop();
			gained("a normal hop", 420);
		}
	}

	@Test
	public void resetAllDuringASaveStaysReset() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 420);
		tracker.delayClientThread = true;
		tracker.whileSaving = () -> tracker.panelMenu(null, "Reset All");
		tracker.autosave();
		tracker.runClientThread();
		assertFalse(tracker.saved.toString(), tracker.saved.toString().contains("420"));
	}

	@Test
	public void nothingIsSavedWithSavingOff() throws Exception
	{
		tracker.settings.put("saveState", false);
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 100);
		tracker.autosave();
		assertEquals("every minute", Map.of(), tracker.saved);
		tracker.toggleOffAndOn();
		assertEquals("turned off", Map.of(), tracker.saved);
		tracker.gain(ATTACK, 100);
		tracker.switchTo(2, WorldType.MEMBERS);
		assertEquals("another account", Map.of(), tracker.saved);
		tracker.gain(ATTACK, 100);
		tracker.restart();
		assertEquals("closed", Map.of(), tracker.saved);

		tracker.settings.put("saveState", true);
		tracker.gain(ATTACK, 100);
		tracker.restart();
		gained("saving again", 100);
	}

	private void closeAndTurnSavingOnBeforeLogin() throws Exception
	{
		tracker.logout();
		tracker.send(new net.runelite.client.events.ClientShutdown());
		tracker.launch();
		tracker.settings.put("saveState", true);
		tracker.login();
	}

	@Test
	public void aSessionFromBeforeSavingWasTurnedOffStaysGone() throws Exception
	{
		for (String reset : new String[]{"Reset", "nothing", "Reset others", "Reset All"})
		{
			tracker = new ReplicaTracker();
			start(CanvasBox.ONE_BOX);
			tracker.typeTarget(ATTACK, "75");
			tracker.gain(ATTACK, 100);
			tracker.autosave();
			assertTrue(tracker.saved.toString(), tracker.saved.toString().contains(".state="));

			tracker.settings.put("saveState", false);
			tracker.tick();
			if (reset.equals("Reset others"))
			{
				tracker.plugin.resetOtherSkillState(FISHING);
			}
			else if (!reset.equals("nothing"))
			{
				tracker.panelMenu(reset.equals("Reset") ? ATTACK : null, reset);
			}
			tracker.gain(ATTACK, 25);
			closeAndTurnSavingOnBeforeLogin();
			gained(reset, 0);
			tracker.gain(ATTACK, 1);
			gained(reset, 1);
			assertEquals("the target stays", "75", row(ATTACK).getGoalLabel());
		}
	}

	@Test
	public void turningSavingOffOnTheLoginScreenKeepsWhatWasPlayedWithItOn() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 100);
		tracker.autosave();
		tracker.logout();
		tracker.settings.put("saveState", false);
		tracker.switchTo(2, WorldType.MEMBERS);
		closeAndTurnSavingOnBeforeLogin();
		tracker.switchTo(1, WorldType.MEMBERS);
		gained("played with saving on", 100);
	}

	@Test
	public void playingWithSavingOffLeavesOtherAccountsSaved() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 100);
		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.gain(ATTACK, 200);
		tracker.autosave();
		tracker.settings.put("saveState", false);
		tracker.tick();
		tracker.autosave();
		closeAndTurnSavingOnBeforeLogin();
		gained("played with saving off", 0);
		tracker.switchTo(1, WorldType.MEMBERS);
		gained("not played with saving off", 100);
	}

	@Test
	public void turningSavingOffAndOnAgainWhilePlayingLosesNothing() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 100);
		tracker.autosave();
		tracker.settings.put("saveState", false);
		tracker.tick();
		tracker.autosave();
		tracker.autosave();
		tracker.gain(ATTACK, 25);
		tracker.settings.put("saveState", true);
		tracker.restart();
		gained("on again before closing", 125);
	}

	@Test
	public void loggingOutPausesOnlyWithTheSettingOn() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 10);
		tracker.logout();
		tracker.pass(1000);
		assertTrue(tracker.panelMenuItems(ATTACK).contains("Unpause"));
		tracker.login();
		tracker.gain(ATTACK, 10);
		tracker.settings.put("pauseOnLogout", false);
		tracker.logout();
		tracker.pass(1000);
		assertFalse(tracker.panelMenuItems(ATTACK).contains("Unpause"));
	}

	/** RuneLite makes a new account's profile when it first saves something for it. */
	@Test
	public void newAccountIsSavedOnceItHasAProfile() throws Exception
	{
		tracker.noProfile = true;
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 50);
		tracker.autosave();
		assertTrue(tracker.saved.toString(), tracker.saved.isEmpty());
		tracker.createProfile();
		tracker.gain(ATTACK, 5);
		gained("goes on", 55);
		tracker.restart();
		gained("after a restart", 55);
	}

	@Test
	public void newAccountsXpDoesNotGoToTheNextOne() throws Exception
	{
		tracker.noProfile = true;
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 50);
		tracker.changeProfile(2, WorldType.MEMBERS);
		tracker.autosave();
		assertTrue(tracker.saved.toString(), tracker.saved.isEmpty());
		tracker.login();
		gained("the next one", 0);
	}

	/** These have profiles of their own, though they aren't one of XP Tracker's kinds of world. */
	@Test
	public void betaAndSpeedrunningWorldsStartClean() throws Exception
	{
		for (WorldType world : new WorldType[]{WorldType.BETA_WORLD, WorldType.QUEST_SPEEDRUNNING})
		{
			for (WorldType with : new WorldType[]{world, WorldType.NOSAVE_MODE})
			{
				tracker = new ReplicaTracker();
				start(CanvasBox.ONE_BOX);
				tracker.gain(ATTACK, 100);
				final TargetPopup popup = tracker.popup(ATTACK);
				tracker.delayClientThread = true;
				ReplicaTracker.press(ReplicaTracker.find(popup, "99"));
				tracker.delayClientThread = false;
				tracker.hopTo(world, with);
				tracker.runClientThread();
				assertFalse(world + " " + tracker.saved, tracker.saved.toString().contains("target_ATTACK"));
				gained(world.toString(), 0);
				tracker.gain(ATTACK, 7);
				tracker.hopTo(WorldType.MEMBERS);
				gained("back from " + world, 100);
			}
		}
	}

	/** Turned off and on before the next save, a minute away. */
	@Test
	public void turningOffKeepsAResetAndNewXp() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 100);
		tracker.autosave();
		tracker.gain(ATTACK, 200);
		tracker.toggleOffAndOn();
		gained("not saved yet", 300);
		tracker.panelMenu(ATTACK, "Reset");
		tracker.toggleOffAndOn();
		gained("reset", 0);
		tracker.gain(ATTACK, 200);
		tracker.toggleOffAndOn();
		gained("reset, then trained", 200);
	}

	@Test
	public void turningOffCleansUpWhenTheSaveFails() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 100);
		tracker.whileSaving = () ->
		{
			throw new IllegalStateException("can't save");
		};
		try
		{
			tracker.plugin.shutDown();
			fail("the save works");
		}
		catch (IllegalStateException e)
		{
			assertTrue(tracker.sidebar.isEmpty());
			assertTrue(tracker.overlays.isEmpty());
		}
	}

	@Test
	public void lostXpWhileClosedLeavesNoRow() throws Exception
	{
		start(CanvasBox.ONE_BOX);
		tracker.gain(ATTACK, 100);
		tracker.gain(MINING, 100);
		tracker.logout();
		tracker.send(new net.runelite.client.events.ClientShutdown());
		tracker.xp.put(ATTACK, LEVEL_70);
		tracker.launch();
		tracker.login();
		assertEquals(Arrays.asList(), tracker.skillsInPanel());
		assertTrue(tracker.saved.toString(), tracker.saved.isEmpty());
		tracker.gain(FISHING, 10);
		assertEquals(Arrays.asList(FISHING), tracker.skillsInPanel());
	}

	/** The order on screen, through the listener RuneLite's rows call, is the one that comes back. */
	@Test
	public void draggingWithTheMouseSurvivesARestart() throws Exception
	{
		play(tracker);
		tracker.gain(ATTACK, 10);
		tracker.gain(FISHING, 10);
		tracker.gain(MINING, 10);
		tracker.dragWithMouse(MINING, true, () ->
		{
		});
		assertEquals(Arrays.asList(MINING, ATTACK, FISHING), tracker.skillsInPanel());
		tracker.dragWithMouse(ATTACK, false, () ->
		{
		});
		assertEquals(Arrays.asList(MINING, FISHING, ATTACK), tracker.skillsInPanel());
		tracker.restart();
		tracker.pass(1000);
		assertEquals(Arrays.asList(MINING, FISHING, ATTACK), tracker.skillsInPanel());
	}

	@Test
	public void lettingGoOfARowThatWasResetDoesNothing() throws Exception
	{
		play(tracker);
		tracker.gain(ATTACK, 10);
		tracker.gain(FISHING, 10);
		tracker.gain(MINING, 10);
		tracker.dragWithMouse(ATTACK, false, () -> tracker.plugin.resetSkillState(ATTACK));
		assertEquals(Arrays.asList(FISHING, MINING), tracker.skillsInPanel());
		// A row of ours that's still on screen when its skill isn't tracked, and one below it
		tracker.plugin.updateSkillOrderState(ATTACK, 1);
		tracker.plugin.updateSkillOrderState(FISHING, 2);
		tracker.restart();
		assertEquals(Arrays.asList(FISHING, MINING), tracker.skillsInPanel());
	}

	/** Such as in the mobile app. The skills in the side panel leave it out, so their total does too. */
	@Test
	public void totalLeavesOutXpGainedWhileAway() throws Exception
	{
		for (boolean closed : new boolean[]{true, false})
		{
			final ReplicaTracker tracker = new ReplicaTracker();
			tracker.launch().login().pass(1000);
			tracker.gain(ATTACK, 500);
			tracker.gain(MAGIC, 300);
			tracker.panelMenu(MAGIC, "Reset");
			tracker.autosave();
			tracker.logout();
			if (closed)
			{
				tracker.launch();
			}
			for (Skill skill : new Skill[]{ATTACK, MAGIC, COOKING})
			{
				tracker.xp.merge(skill, 100_000, Integer::sum);
			}
			tracker.login().pass(1000);
			assertEquals("Gained: 800", total(tracker));
			tracker.gain(ATTACK, 20);
			tracker.gain(COOKING, 30);
			assertEquals("closed: " + closed, "Gained: 850", total(tracker));
		}
	}

	static String total(ReplicaTracker tracker) throws Exception
	{
		final String[] found = {null};
		javax.swing.SwingUtilities.invokeAndWait(() -> findTotal(tracker.panel(), found));
		return found[0];
	}

	private static void findTotal(java.awt.Container in, String[] found)
	{
		for (java.awt.Component child : in.getComponents())
		{
			final String text = child instanceof javax.swing.JLabel ? ((javax.swing.JLabel) child).getText() : null;
			if (text != null && text.contains("Gained: ") && found[0] == null)
			{
				found[0] = text.replaceAll("<[^>]*>", "");
			}
			if (child instanceof java.awt.Container)
			{
				findTotal((java.awt.Container) child, found);
			}
		}
	}
}
