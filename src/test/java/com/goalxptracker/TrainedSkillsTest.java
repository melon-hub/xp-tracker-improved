package com.goalxptracker;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import static net.runelite.api.Skill.*;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** "Show any skill you train": removing a skill is for now, and "Hide combat skills" leaves those out. */
public class TrainedSkillsTest
{
	private static final int MINUTE = 60_000;
	private static final Set<Skill> COMBAT = EnumSet.of(ATTACK, STRENGTH, DEFENCE, HITPOINTS, RANGED, MAGIC, PRAYER);
	private static final CanvasBox[] BOTH = {CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS};
	private ReplicaTracker tracker;

	private interface Step
	{
		void run() throws Exception;
	}

	private void start(CanvasBox box, int most) throws Exception
	{
		tracker = new ReplicaTracker();
		tracker.settings.remove("hideAfter");
		tracker.settings.put("canvasBox", box.name());
		tracker.settings.put("showTrainedSkills", true);
		tracker.settings.put("skillsToShow", most);
		for (Skill skill : Skill.values())
		{
			tracker.xp.put(skill, 1_000_000);
		}
		tracker.launch().login().pass(1000);
	}

	private List<Skill> shown()
	{
		tracker.drawCanvas();
		return tracker.plugin.fitCanvasRows(tracker.canvasRows()).stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	private void train(Skill skill, int drops, int wait)
	{
		for (int i = 0; i < drops; i++)
		{
			tracker.gain(skill, 65);
			tracker.tick();
			shown();
			tracker.pass(wait);
		}
	}

	private void alch(int casts)
	{
		train(MAGIC, casts, 3000);
	}

	private void removeMagic()
	{
		alch(20);
		assertTrue(shown().contains(MAGIC));
		tracker.choose(MAGIC, "Remove from canvas");
		assertFalse(shown().contains(MAGIC));
	}

	private boolean isSavedAsRemoved()
	{
		return tracker.saved.entrySet().stream().anyMatch(e -> e.getKey().endsWith("canvas_MAGIC") && e.getValue().equals("removed"));
	}

	@Test
	public void aRemovedSkillComesBackAfterABreak() throws Exception
	{
		for (CanvasBox box : BOTH)
		{
			for (int most : new int[]{0, 1, 3})
			{
				for (Integer hideAfter : new Integer[]{null, 0, 1, 30})
				{
					start(box, most);
					if (hideAfter != null)
					{
						tracker.settings.put("hideAfter", hideAfter);
					}
					final String at = box + ", max " + most + ", hide after " + hideAfter;
					removeMagic();
					for (int minute = 0; minute < 20; minute++)
					{
						alch(20);
						assertFalse(at + ", still alching", shown().contains(MAGIC));
					}
					tracker.pass(9 * MINUTE);
					alch(20);
					assertFalse(at + ", 9 minutes isn't a break", shown().contains(MAGIC));
					assertTrue(isSavedAsRemoved());

					tracker.pass(10 * MINUTE);
					alch(2);
					assertFalse(at + ", two casts", shown().contains(MAGIC));
					alch(1);
					assertTrue(at + ", three casts", shown().contains(MAGIC));
					assertFalse(isSavedAsRemoved());
					tracker.hop();
					alch(1);
					assertTrue(at + ", and it stays", shown().contains(MAGIC));
				}
			}
		}
	}

	/** You removed it while it was idle, so the 10 minutes start there. */
	@Test
	public void theBreakStartsWhenYouRemoveIt() throws Exception
	{
		start(CanvasBox.SLIM_BARS, 0);
		alch(20);
		tracker.pass(9 * MINUTE);
		tracker.choose(MAGIC, "Remove from canvas");
		tracker.pass(5 * MINUTE);
		alch(20);
		assertFalse(shown().contains(MAGIC));
	}

	@Test
	public void whatIsABreak() throws Exception
	{
		final Map<String, Step> stays = new LinkedHashMap<>();
		stays.put("hop", () -> tracker.hop());
		stays.put("quick relog", () ->
		{
			tracker.logout();
			tracker.pass(MINUTE);
			tracker.login();
		});
		stays.put("pause", () -> tracker.panelMenu(MAGIC, "Pause"));
		stays.put("Reset", () -> tracker.panelMenu(MAGIC, "Reset"));
		stays.put("another account and back", () ->
		{
			tracker.switchTo(2, net.runelite.api.WorldType.MEMBERS);
			tracker.pass(MINUTE);
			tracker.switchTo(1, net.runelite.api.WorldType.MEMBERS);
		});
		stays.put("Reset All", () -> tracker.plugin.resetAndInitState());
		stays.put("ticking it off and on", () ->
		{
			tracker.settings.put("showTrainedSkills", false);
			alch(20);
			tracker.settings.put("showTrainedSkills", true);
		});
		stays.put("a while in Classic", () ->
		{
			tracker.pickCanvasBox(CanvasBox.CLASSIC);
			alch(400);
			tracker.pickCanvasBox(CanvasBox.SLIM_BARS);
		});
		final Map<String, Step> back = new LinkedHashMap<>();
		back.put("a night logged out", () ->
		{
			tracker.logout();
			tracker.pass(480 * MINUTE);
			tracker.login();
		});
		back.put("restart", () -> tracker.restart());
		back.put("plugin off and on", () -> tracker.toggleOffAndOn());
		for (boolean isBreak : new boolean[]{false, true})
		{
			for (Map.Entry<String, Step> step : (isBreak ? back : stays).entrySet())
			{
				start(CanvasBox.SLIM_BARS, 0);
				removeMagic();
				step.getValue().run();
				tracker.pass(1000);
				alch(2);
				assertFalse(step.getKey(), shown().contains(MAGIC));
				alch(20);
				assertEquals(step.getKey(), isBreak, shown().contains(MAGIC));
			}
		}
	}

	/** A teleport now and then isn't training Magic. */
	@Test
	public void teleportsDontBringMagicBack() throws Exception
	{
		for (int every : new int[]{3, 8, 12, 25})
		{
			start(CanvasBox.SLIM_BARS, 1);
			removeMagic();
			for (int i = 0; i < 20; i++)
			{
				train(FISHING, every * 6, 10_000);
				alch(1);
				assertEquals("teleport every " + every + " minutes", Collections.singletonList(FISHING), shown());
			}
		}
	}

	/** Every drop here comes with Hitpoints or is sent twice. */
	@Test
	public void dropsAtTheSameTimeAreOne() throws Exception
	{
		start(CanvasBox.SLIM_BARS, 0);
		removeMagic();
		tracker.pass(20 * MINUTE);
		for (int i = 0; i < 5; i++)
		{
			tracker.gain(MAGIC, 10);
		}
		assertFalse(shown().contains(MAGIC));
	}

	/** Some skills give XP every game tick. */
	@Test
	public void xpEveryTickBringsItBackToo() throws Exception
	{
		start(CanvasBox.SLIM_BARS, 0);
		removeMagic();
		tracker.pass(20 * MINUTE);
		train(MAGIC, 10, 600);
		assertTrue(shown().contains(MAGIC));
	}

	@Test
	public void addingItOrATargetBringsItStraightBack() throws Exception
	{
		start(CanvasBox.SLIM_BARS, 1);
		removeMagic();
		tracker.choose(MAGIC, "Add to canvas");
		assertTrue(shown().contains(MAGIC));
		tracker.choose(MAGIC, "Remove from canvas");
		tracker.typeTarget(MAGIC, "90");
		assertTrue(shown().contains(MAGIC));
		tracker.choose(MAGIC, "Remove from canvas");
		alch(20);
		assertFalse("removed with a target", shown().contains(MAGIC));
	}

	@Test
	public void withItOffOrInClassicRemovedIsForGood() throws Exception
	{
		for (boolean classic : new boolean[]{false, true})
		{
			for (boolean target : new boolean[]{false, true})
			{
				start(classic ? CanvasBox.CLASSIC : CanvasBox.SLIM_BARS, 0);
				tracker.settings.put("showTrainedSkills", classic);
				alch(1);
				if (target)
				{
					tracker.typeTarget(MAGIC, "90");
				}
				else
				{
					tracker.choose(MAGIC, "Add to canvas");
				}
				tracker.choose(MAGIC, "Remove from canvas");
				for (Step step : new Step[]{() -> tracker.pass(60 * MINUTE), () -> tracker.restart(), () -> tracker.hop()})
				{
					step.run();
					tracker.pass(1000);
					alch(20);
					assertFalse(classic ? tracker.onCanvas(MAGIC) : shown().contains(MAGIC));
					assertTrue(isSavedAsRemoved());
				}
			}
		}
	}

	/** Removed in an earlier version or with the setting off: the player turned on "any skill", so it shows while they train it. */
	@Test
	public void turningItOnBringsBackWhatWasRemovedBefore() throws Exception
	{
		start(CanvasBox.SLIM_BARS, 1);
		tracker.settings.put("showTrainedSkills", false);
		tracker.choose(MAGIC, "Add to canvas");
		alch(20);
		tracker.choose(MAGIC, "Remove from canvas");
		alch(20);
		tracker.settings.put("showTrainedSkills", true);
		alch(3);
		assertEquals(Collections.singletonList(MAGIC), shown());
	}

	@Test
	public void anotherAccountHasItsOwn() throws Exception
	{
		start(CanvasBox.SLIM_BARS, 0);
		removeMagic();
		tracker.switchTo(2, net.runelite.api.WorldType.MEMBERS);
		tracker.pass(1000);
		alch(1);
		assertTrue(shown().contains(MAGIC));
	}

	@Test
	public void hidesCombatSkillsYouOnlyTrain() throws Exception
	{
		for (CanvasBox box : BOTH)
		{
			start(box, 0);
			tracker.settings.put("hideCombatSkills", true);
			for (Skill skill : Skill.values())
			{
				train(skill, 3, 1000);
				assertEquals(box + " " + skill, !COMBAT.contains(skill), shown().contains(skill));
				assertEquals(!COMBAT.contains(skill), tracker.plugin.hasOverlay(skill));
				assertTrue("still tracked", tracker.skillsInPanel().contains(skill));
			}
			tracker.settings.put("hideCombatSkills", false);
			assertTrue("back when it's off", shown().containsAll(COMBAT));
		}
	}

	@Test
	public void addedCombatSkillsAndTargetsStillShow() throws Exception
	{
		start(CanvasBox.SLIM_BARS, 0);
		tracker.settings.put("hideCombatSkills", true);
		tracker.choose(STRENGTH, "Add to canvas");
		tracker.typeTarget(RANGED, "90");
		for (int i = 0; i < 20; i++)
		{
			train(STRENGTH, 1, 0);
			train(HITPOINTS, 1, 0);
			train(RANGED, 1, 3000);
		}
		assertEquals(EnumSet.of(STRENGTH, RANGED), EnumSet.copyOf(shown()));
		tracker.restart();
		tracker.pass(1000);
		train(HITPOINTS, 5, 3000);
		assertEquals("after a restart", EnumSet.of(STRENGTH, RANGED), EnumSet.copyOf(shown()));
		tracker.choose(RANGED, "Clear target");
		train(RANGED, 5, 3000);
		assertEquals(Collections.singletonList(STRENGTH), shown());

		// Removed, it only comes back by itself when it may show.
		tracker.choose(STRENGTH, "Remove from canvas");
		tracker.pass(20 * MINUTE);
		train(STRENGTH, 20, 3000);
		assertEquals(Collections.emptyList(), shown());
		tracker.settings.put("hideCombatSkills", false);
		assertTrue(shown().contains(STRENGTH));
	}

	/** A skill you can't see doesn't take a place, or push another one off. */
	@Test
	public void hiddenCombatNeverTakesAPlace() throws Exception
	{
		for (int most : new int[]{0, 1})
		{
			for (int hideAfter : new int[]{0, 60})
			{
				start(CanvasBox.SLIM_BARS, most);
				tracker.settings.put("hideCombatSkills", true);
				tracker.settings.put("hideAfter", hideAfter);
				train(FISHING, 20, 3000);
				train(STRENGTH, 400, 3000);
				assertEquals(Collections.singletonList(FISHING), shown());
			}
		}
	}

	/** It belongs to "Show any skill you train", so without that, or in Classic, it does nothing. */
	@Test
	public void hidingCombatAloneChangesNothing() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			for (boolean trained : new boolean[]{false, true})
			{
				if (trained && box != CanvasBox.CLASSIC)
				{
					continue;
				}
				String before = null;
				for (boolean hide : new boolean[]{false, true})
				{
					start(box, 0);
					tracker.settings.put("showTrainedSkills", trained);
					tracker.settings.put("hideCombatSkills", hide);
					tracker.typeTarget(STRENGTH, "90");
					tracker.choose(MAGIC, "Add to canvas");
					for (Skill skill : Arrays.asList(STRENGTH, HITPOINTS, MAGIC, FISHING, PRAYER))
					{
						train(skill, 5, 3000);
					}
					tracker.drawCanvas();
					final String now = tracker.canvasWords().toString();
					assertEquals(box + "", before == null ? now : before, now);
					before = now;
				}
			}
		}
	}
}
