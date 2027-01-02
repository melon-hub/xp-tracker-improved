package com.goalxptracker;

import net.runelite.api.Skill;
import static net.runelite.api.Skill.FISHING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** What the guide says about Reset and passed targets, in every canvas style. */
public class ResetTest
{
	private static final int MINUTE = 60_000;
	private ReplicaTracker tracker;

	private void start(CanvasBox box) throws Exception
	{
		tracker = new ReplicaTracker();
		tracker.settings.remove("hideAfter");
		tracker.settings.put("showTrainedSkills", false);
		tracker.settings.put("canvasBox", box.name());
		for (Skill skill : Skill.values())
		{
			tracker.xp.put(skill, 1_000_000);
		}
		tracker.launch().login().pass(1000);
	}

	private void train(int drops)
	{
		for (int i = 0; i < drops; i++)
		{
			tracker.gain(FISHING, 100);
			tracker.tick();
			tracker.pass(3000);
		}
	}

	private boolean isShown()
	{
		tracker.drawCanvas();
		final boolean shown = tracker.canvasRows().stream().anyMatch(r -> r.getSkill() == FISHING);
		final boolean drawn = tracker.settings.get("canvasBox").equals("CLASSIC") ? !tracker.canvasWords().isEmpty() : shown;
		assertEquals("the menu", drawn, tracker.plugin.hasOverlay(FISHING));
		return drawn;
	}

	@Test
	public void aPassedTargetDoesntComeBackAfterABreak() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			for (int hideAfter : new int[]{0, 10})
			{
				start(box);
				tracker.settings.put("hideAfter", hideAfter);
				tracker.typeTarget(FISHING, "1000500");
				train(200);
				assertTrue(box + " stays while you train it", isShown());
				for (int i = 0; i < 20; i++)
				{
					tracker.pass(MINUTE);
					tracker.tick();
				}
				train(10);
				assertFalse(box + ", hide after " + hideAfter, isShown());
			}
		}
	}

	@Test
	public void resetTakesItOffUntilYouTrainIt() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			for (boolean all : new boolean[]{false, true})
			{
				for (boolean target : new boolean[]{false, true})
				{
					final String at = box + ", all " + all + ", target " + target;
					start(box);
					if (target)
					{
						tracker.typeTarget(FISHING, "90");
					}
					else
					{
						tracker.choose(FISHING, "Add to canvas");
					}
					train(10);
					if (all)
					{
						tracker.panelMenu(null, "Reset All");
					}
					else
					{
						tracker.panelMenu(FISHING, "Reset");
					}
					tracker.pass(1000);
					assertFalse(at, isShown());
					tracker.hop();
					tracker.pass(1000, 1000);
					assertFalse(at + ", hopped", isShown());
					train(1);
					// RuneLite's own boxes don't come back after a reset, so Classic's only do for a target
					assertEquals(at + ", trained", target || box != CanvasBox.CLASSIC, isShown());
					tracker.logout();
					tracker.pass(1000);
					tracker.login();
					assertTrue(at + ", next login", isShown());
				}
			}
		}
	}

	/** Levels gained on mobile. RuneLite's own tracker counts to the old level until the next XP. */
	@Test
	public void aLevelGainedLoggedOutShowsAtLogin() throws Exception
	{
		for (boolean restart : new boolean[]{false, true})
		{
			start(CanvasBox.ONE_BOX);
			train(10);
			tracker.autosave();
			tracker.logout();
			tracker.xp.put(FISHING, 1_300_000);
			if (restart)
			{
				tracker.launch();
			}
			tracker.login().pass(1000, 1000);
			final XpSnapshotSingle snapshot = tracker.plugin.getSkillSnapshot(FISHING);
			assertEquals(1_336_443 - 1_300_000, snapshot.getXpRemainingToGoal());
			assertEquals(1000, snapshot.getXpGainedInSession());
			assertTrue(tracker.panelText(), tracker.panelText().contains("Lvl. 75") && !tracker.panelText().contains("-"));
		}
	}

	/** Logging in shows what you picked, also when you reset it before. */
	@Test
	public void loggingInShowsItAgain() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box);
			tracker.typeTarget(FISHING, "90");
			train(10);
			tracker.panelMenu(FISHING, "Reset");
			tracker.logout();
			tracker.pass(MINUTE);
			tracker.login().pass(1000, 1000);
			assertTrue("" + box, isShown());
		}
	}
}
