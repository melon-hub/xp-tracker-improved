package com.goalxptracker;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import net.runelite.api.Skill;
import org.mockito.Mockito;
import com.goalxptracker.compare.FakeClock;
import static net.runelite.api.Skill.FARMING;
import static net.runelite.api.Skill.HUNTER;
import static net.runelite.api.Skill.MAGIC;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** XP/hr starts again when you come back after a break, and the session's carries on. */
public class AfterABreakTest
{
	private static final int MINUTE = 60_000;
	/** High Level Alchemy: 65 XP every 3 seconds. */
	private static final int ALCHING = 78_000;
	private ReplicaTracker tracker;

	@Before
	public void logIn() throws Exception
	{
		tracker = new ReplicaTracker();
		tracker.settings.remove("resetSkillRateAfter");
		tracker.settings.remove("hideAfter");
		for (Skill skill : new Skill[]{MAGIC, HUNTER, FARMING})
		{
			tracker.xp.put(skill, 1_000_000);
		}
		tracker.launch().login().pass(1000);
	}

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	private void alch(int casts)
	{
		for (int i = 0; i < casts; i++)
		{
			tracker.gain(MAGIC, 65);
			tracker.pass(3000);
		}
	}

	/** Without XP, but with everything else the game does. */
	private void away(int minutes)
	{
		for (int i = 0; i < minutes; i++)
		{
			tracker.pass(MINUTE);
			tracker.tick();
		}
	}

	private void run(Skill skill, int drops, int xp)
	{
		for (int i = 0; i < drops; i++)
		{
			tracker.gain(skill, xp);
			tracker.pass(20_000);
		}
	}

	private int perHour(Skill skill)
	{
		return tracker.plugin.getSkillSnapshot(skill).getXpPerHour();
	}

	private int session(Skill skill)
	{
		return tracker.plugin.getSkillSnapshot(skill).getSessionXpPerHour();
	}

	@Test
	public void startsAgainWhenYouAreBack()
	{
		// Slower before the break, so it's clear which one it shows
		for (int i = 0; i < 200; i++)
		{
			tracker.gain(MAGIC, 65);
			tracker.pass(9000);
		}
		final int before = perHour(MAGIC);
		assertEquals(ALCHING / 3, before, 300);
		away(40);
		assertEquals("it stays while you're away", before, perHour(MAGIC));
		alch(25);
		assertEquals("a minute after coming back", ALCHING, perHour(MAGIC), ALCHING / 20);
	}

	@Test
	public void aShortBreakDoesntStartItAgain()
	{
		alch(400);
		away(9);
		alch(25);
		assertTrue("" + perHour(MAGIC), perHour(MAGIC) < ALCHING * 0.8);
	}

	@Test
	public void theSessionCarriesOn()
	{
		alch(400);
		away(40);
		alch(400);
		// 800 casts in 80 minutes
		assertEquals(800 * 65 * 60 / 80, session(MAGIC), 100);
		assertEquals(800 * 65, tracker.plugin.getSkillSnapshot(MAGIC).getXpGainedInSession());
		tracker.panelMenu(MAGIC, "Reset XP/hr");
		assertEquals("only Reset clears it", 800 * 65 * 60 / 80, session(MAGIC), 100);
		tracker.panelMenu(MAGIC, "Reset");
		assertEquals(0, session(MAGIC));
	}

	@Test
	public void timeLoggedOutIsABreakButNotPartOfTheSession() throws Exception
	{
		for (boolean restart : new boolean[]{false, true})
		{
			logIn();
			for (int i = 0; i < 200; i++)
			{
				tracker.gain(MAGIC, 65);
				tracker.pass(9000);
			}
			if (restart)
			{
				tracker.autosave();
				tracker.logout();
				tracker.send(new net.runelite.client.events.ClientShutdown());
				FakeClock.set(FakeClock.now() + 40 * MINUTE);
				tracker.launch();
			}
			else
			{
				tracker.logout();
				tracker.pass(40 * MINUTE);
			}
			tracker.login();
			tracker.pass(1000, 1000);
			final int before = session(MAGIC);
			assertEquals(ALCHING / 3, before, 300);
			alch(25);
			assertEquals("restarted: " + restart, ALCHING, perHour(MAGIC), ALCHING / 20);
			assertTrue(session(MAGIC) < ALCHING / 2);
		}
	}

	/** Only a walk starts the count again, not a few minutes at the login screen or paused by hand. */
	@Test
	public void loggingOutOrPausingWhileComingBackDoesntDelayIt() throws Exception
	{
		for (boolean logout : new boolean[]{false, true})
		{
			logIn();
			for (int i = 0; i < 200; i++)
			{
				tracker.gain(MAGIC, 65);
				tracker.pass(9000);
			}
			away(40);
			alch(7);
			if (logout)
			{
				tracker.logout();
				tracker.pass(3 * MINUTE);
				tracker.login();
				tracker.pass(1000, 1000);
			}
			else
			{
				tracker.panelMenu(MAGIC, "Pause");
				away(3);
			}
			alch(15);
			assertEquals("logged out: " + logout, ALCHING, perHour(MAGIC), ALCHING / 10);
		}
	}

	@Test
	public void aQuickRestartKeepsIt() throws Exception
	{
		alch(400);
		tracker.autosave();
		tracker.restart();
		tracker.pass(2000);
		assertEquals(ALCHING, perHour(MAGIC), 800);
		alch(1);
		assertEquals(ALCHING, perHour(MAGIC), 800);
	}

	/** 4 bird houses every 50 minutes. Starting again would show the few seconds they take as over 100K an hour, every run. */
	@Test
	public void birdHousesAndFarmingDontStartAgain() throws Exception
	{
		for (int run = 0; run < 5; run++)
		{
			run(HUNTER, 4, 1020);
			for (int herb = 0; herb < 15; herb++)
			{
				tracker.gain(FARMING, 100);
				tracker.pass(10_000);
			}
			away(47);
			if (run == 2)
			{
				tracker.autosave();
				tracker.restart();
				tracker.pass(2000);
			}
		}
		run(HUNTER, 4, 1020);
		assertTrue("Hunter " + perHour(HUNTER), perHour(HUNTER) < 20_000);
		tracker.gain(FARMING, 100);
		assertTrue("Farming " + perHour(FARMING), perHour(FARMING) < 3000);
	}

	/** A teleport and a quest reward while you're busy with something else. */
	@Test
	public void oneDropDuringABreakIsntComingBack()
	{
		for (int xp : new int[]{35, 20_000})
		{
			alch(400);
			away(30);
			tracker.gain(MAGIC, xp);
			tracker.pass(3000);
			assertTrue(xp + " XP: " + perHour(MAGIC), perHour(MAGIC) > ALCHING / 2 && perHour(MAGIC) < ALCHING * 1.1);
			away(30);
			alch(25);
			assertEquals(xp + " XP", ALCHING, perHour(MAGIC), ALCHING / 20);
		}
	}

	/** A teleport or a lamp first, and then a walk or no walk at all. */
	@Test
	public void theFirstDropBackCanBeSomethingElse()
	{
		for (int xp : new int[]{35, 20_000})
		{
			for (int walk : new int[]{2, 6, 8})
			{
				alch(400);
				away(30);
				tracker.gain(MAGIC, xp);
				away(walk);
				alch(25);
				assertEquals(xp + " XP, then " + walk + " minutes", ALCHING, perHour(MAGIC), ALCHING / 20);
			}
		}
	}

	@Test
	public void aLampInTheFirstCastsBackIsLeftOut()
	{
		alch(400);
		away(30);
		alch(3);
		tracker.gain(MAGIC, 20_000);
		alch(25);
		assertEquals(ALCHING, perHour(MAGIC), ALCHING / 10);
	}

	/** A drop a minute, so ten of them would take a while. */
	@Test
	public void slowTrainingStartsAgainWithinMinutes()
	{
		for (int i = 0; i < 60; i++)
		{
			tracker.gain(HUNTER, 200);
			tracker.pass(MINUTE);
		}
		away(30);
		for (int i = 0; i < 7; i++)
		{
			tracker.gain(HUNTER, 500);
			tracker.pass(MINUTE);
		}
		assertEquals(30_000, perHour(HUNTER), 100);
	}

	@Test
	public void theBiggestDropFits()
	{
		tracker.gain(MAGIC, 199_000_000);
		assertEquals(Integer.MAX_VALUE, session(MAGIC));
	}

	/** Pausing says you're coming back, and a paused skill's XP/hr stays the same. */
	@Test
	public void aPausedSkillKeepsItsXpPerHour()
	{
		alch(400);
		tracker.panelMenu(MAGIC, "Pause");
		away(40);
		tracker.gain(MAGIC, 65);
		tracker.pass(3000);
		assertEquals(ALCHING, perHour(MAGIC), 800);
	}

	/** You click Unpause when you're back, instead of letting your next XP do it. */
	@Test
	public void clickingUnpauseKeepsItToo() throws Exception
	{
		for (int pause : new int[]{0, 5})
		{
			for (boolean all : new boolean[]{false, true})
			{
				logIn();
				tracker.settings.put("pauseSkillAfter", pause);
				slowly(200);
				final int before = perHour(MAGIC);
				tracker.panelMenu(all ? null : MAGIC, all ? "Pause All" : "Pause");
				away(40);
				tracker.panelMenu(all ? null : MAGIC, all ? "Unpause All" : "Unpause");
				tracker.pass(1000, 1000);
				alch(25);
				assertEquals("pause " + pause + ", all " + all, before, perHour(MAGIC), before * 0.2);
			}
		}
	}

	/** One that paused by itself wasn't kept on purpose, so that's a break. */
	@Test
	public void clickingUnpauseAfterABreakStartsAgain()
	{
		tracker.settings.put("pauseSkillAfter", 3);
		slowly(200);
		away(40);
		tracker.panelMenu(MAGIC, "Unpause");
		tracker.pass(1000, 1000);
		alch(25);
		assertEquals(ALCHING, perHour(MAGIC), ALCHING / 20);
	}

	/** Paused by hand and by itself, in either order. */
	@Test
	public void pausedBothWaysKeepsItToo() throws Exception
	{
		for (int first : new int[]{0, 6})
		{
			logIn();
			tracker.settings.put("pauseSkillAfter", 5);
			slowly(200);
			away(first);
			tracker.panelMenu(null, "Pause All");
			away(40 - first);
			alch(25);
			assertTrue(first + ": " + perHour(MAGIC), perHour(MAGIC) < ALCHING / 2);
		}
	}

	private void slowly(int casts)
	{
		for (int i = 0; i < casts; i++)
		{
			tracker.gain(MAGIC, 65);
			tracker.pass(9000);
		}
	}

	/** A quest's reward or a lamp, and a few minutes later you start training that skill. The minutes in between aren't training. */
	@Test
	public void aRewardBeforeYouStartDoesntSlowItDown() throws Exception
	{
		for (int pause : new int[]{0, 3})
		{
			for (int lamps : new int[]{1, 4})
			{
				for (int minutes : new int[]{2, 5, 9, 30})
				{
					logIn();
					tracker.settings.put("pauseSkillAfter", pause);
					for (int i = 0; i < lamps; i++)
					{
						tracker.gain(MAGIC, 20_000);
						tracker.pass(3000);
					}
					away(minutes);
					alch(25);
					assertEquals(lamps + " lamps, " + minutes + " minutes, pause " + pause, ALCHING, perHour(MAGIC), ALCHING / 10);
				}
			}
		}
	}

	/** Big rewards a few minutes apart, and then rounds of small drops with one at the end. The walks in between aren't a start. */
	@Test
	public void roundsWithARewardAtTheEndStayRight()
	{
		for (int i = 0; i < 12; i++)
		{
			tracker.gain(MAGIC, 20_000);
			tracker.pass(200_000);
		}
		final int rounds = (40 * 30 + 20_000) * (3600 / 200);
		for (int round = 0; round < 4; round++)
		{
			for (int part = 0; part < 4; part++)
			{
				train(MAGIC, 10, 30, 3000);
				final String at = "round " + round + ", part " + part + ": " + perHour(MAGIC);
				// It takes two of these rounds to catch up. Starting over, it would only see the small drops, a tenth of this.
				assertTrue(at, perHour(MAGIC) > rounds / 4);
			}
			tracker.gain(MAGIC, 20_000);
			tracker.pass(80_000);
		}
	}

	/** Wintertodt and then plain firemaking, Tempoross and then plain fishing. The next reward never comes. */
	@Test
	public void rewardsStopCountingWhenTheRoundsAreOver()
	{
		for (int round = 0; round < 12; round++)
		{
			train(MAGIC, 100, 100, 3000);
			tracker.gain(MAGIC, 25_000);
			tracker.pass(60_000);
		}
		assertTrue("" + perHour(MAGIC), perHour(MAGIC) > 250_000);
		train(MAGIC, 120, 65, 9000);
		assertEquals(65 * 400, perHour(MAGIC), 65 * 400 * 0.1);
	}

	/** Eight drops and a walk of over a minute, again and again. */
	@Test
	public void startsAgainWhenYouTrainInTrips()
	{
		final int trips = 8 * 500 * 3600 / (8 * 3 + 65);
		for (int trip = 0; trip < 20; trip++)
		{
			train(MAGIC, 8, 500, 3000);
			tracker.pass(65_000);
		}
		away(20);
		for (int trip = 0; trip < 25; trip++)
		{
			train(MAGIC, 8, 500, 3000);
			tracker.pass(65_000);
		}
		assertEquals(trips, perHour(MAGIC), trips / 20);
	}

	private void train(Skill skill, int drops, int xp, long wait)
	{
		for (int i = 0; i < drops; i++)
		{
			tracker.gain(skill, xp);
			tracker.pass(wait);
		}
	}

	/** 1.2.2 never started XP/hr again for a skill that "Pause if idle for" had paused. */
	@Test
	public void pausedByIdlingStartsAgainToo() throws Exception
	{
		for (int pause : new int[]{1, 3, 9, 10, 15})
		{
			for (String break_ : new String[]{"logged in", "logged out", "logged out and paused for it", "another skill"})
			{
				logIn();
				tracker.settings.put("pauseSkillAfter", pause);
				tracker.settings.put("logoutPausing", break_.endsWith("paused for it"));
				for (int i = 0; i < 200; i++)
				{
					tracker.gain(MAGIC, 65);
					tracker.pass(9000);
				}
				final int before = perHour(MAGIC);
				if (break_.startsWith("logged out"))
				{
					tracker.pass(2 * MINUTE);
					tracker.logout();
					for (int i = 0; i < 40; i++)
					{
						tracker.pass(MINUTE);
					}
					tracker.login();
					tracker.pass(1000, 1000);
				}
				else if (break_.equals("another skill"))
				{
					run(HUNTER, 120, 500);
				}
				else
				{
					away(40);
				}
				final String at = "pause " + pause + ", " + break_;
				if (pause < 10 && !break_.startsWith("logged out"))
				{
					assertTrue(at, tracker.panelMenuItems(MAGIC).contains("Unpause"));
				}
				assertEquals(at + ", it stays while you're away", before, perHour(MAGIC), before / 3);
				alch(25);
				assertEquals(at, ALCHING, perHour(MAGIC), ALCHING / 20);
			}
		}
	}

	@Test
	public void aShortBreakStillDoesntWithPausingOn()
	{
		tracker.settings.put("pauseSkillAfter", 3);
		for (int i = 0; i < 200; i++)
		{
			tracker.gain(MAGIC, 65);
			tracker.pass(9000);
		}
		away(9);
		alch(25);
		assertTrue("" + perHour(MAGIC), perHour(MAGIC) < ALCHING / 2);
	}

	/** A teleport or a lamp while you're away, with the skill paused before and after it. */
	@Test
	public void oneDropIsntComingBackWithPausingOnEither() throws Exception
	{
		for (int pause : new int[]{1, 3})
		{
			for (int walk : new int[]{2, 6, 8, 30})
			{
				logIn();
				tracker.settings.put("pauseSkillAfter", pause);
				alch(400);
				away(30);
				tracker.gain(MAGIC, 35);
				away(walk);
				assertTrue(perHour(MAGIC) + " after the teleport", perHour(MAGIC) > ALCHING / 2);
				alch(25);
				assertEquals("pause " + pause + ", walk " + walk, ALCHING, perHour(MAGIC), ALCHING / 10);
			}
		}
	}

	/** The game sends a skill again when a boost wears off, with the same XP. */
	@Test
	public void aBoostWearingOffIsntComingBack()
	{
		alch(400);
		final int before = perHour(MAGIC);
		for (int i = 0; i < 40; i++)
		{
			away(1);
			tracker.setXp(MAGIC, tracker.xp.get(MAGIC));
		}
		assertEquals(before, perHour(MAGIC));
		alch(25);
		assertEquals(ALCHING, perHour(MAGIC), ALCHING / 20);
	}

	@Test
	public void offMeansNever()
	{
		tracker.settings.put("resetSkillRateAfter", 0);
		alch(400);
		away(40);
		alch(25);
		assertTrue(perHour(MAGIC) < ALCHING * 0.8);
	}

	/** RuneLite saved the old default, 0, for everyone who had the plugin before 1.2.1. */
	@Test
	public void turnsOnOnceForPlayersFromBefore() throws Exception
	{
		for (String had : new String[]{"0", "25"})
		{
			tracker = new ReplicaTracker();
			tracker.configured.put("resetSkillRateAfter", had);
			tracker.launch().login();
			assertEquals(had.equals("0") ? "10" : had, tracker.configured.get("resetSkillRateAfter"));
			tracker.configured.put("resetSkillRateAfter", "0");
			tracker.restart();
			assertEquals("it stays off once they turn it off", "0", tracker.configured.get("resetSkillRateAfter"));

			// Another RuneLite profile
			tracker.configured.clear();
			tracker.configured.put("resetSkillRateAfter", had);
			tracker.plugin.onProfileChanged(new net.runelite.client.events.ProfileChanged());
			assertEquals(had.equals("0") ? "10" : had, tracker.configured.get("resetSkillRateAfter"));
		}
		tracker = new ReplicaTracker();
		tracker.launch().login();
		assertFalse("new players have the default", tracker.configured.containsKey("resetSkillRateAfter"));
	}

	/** It has no time for the last XP or the session. */
	@Test
	public void aSessionSavedBefore121StillLoads() throws Exception
	{
		tracker = new ReplicaTracker();
		tracker.xp.put(MAGIC, 1_026_000);
		tracker.saved.put("goal-xp-tracker.profile1[MEMBERS].state", "{\"skills\":{\"MAGIC\":{\"s\":1000000,\"br\":13000,\"ar\":13000,\"t\":1800000,\"r\":[0,0,0,0]}},"
			+ "\"compactViewSkills\":[],\"overall\":{\"s\":1001154,\"br\":0,\"ar\":26000,\"t\":3600000}}");
		tracker.settings.remove("resetSkillRateAfter");
		tracker.launch().login().pass(2000);
		assertEquals(26_000, tracker.plugin.getSkillSnapshot(MAGIC).getXpGainedInSession());
		assertEquals(26_000, session(MAGIC), 200);
		tracker.gain(MAGIC, 65);
		assertEquals(26_065, tracker.plugin.getSkillSnapshot(MAGIC).getXpGainedInSession());
		assertEquals(26_100, session(MAGIC), 300);
	}
}
