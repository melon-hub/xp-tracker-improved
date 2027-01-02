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
import net.runelite.api.WorldType;
import static net.runelite.api.Skill.*;
import static org.junit.Assert.*;
import org.junit.Before;
import org.junit.Test;

/** Removing a skill from the canvas leaves its place empty. */
public class CanvasRemoveTest
{
	private static final int LEVEL_70 = 737_627;
	private static final int MINUTE = 60_000;
	private static final Skill[] SKILLS = {STRENGTH, HITPOINTS, ATTACK, SLAYER, FISHING};
	private ReplicaTracker tracker;
	private boolean classic;

	@Before
	public void logIn() throws Exception
	{
		tracker = new ReplicaTracker();
		for (Skill skill : SKILLS)
		{
			tracker.xp.put(skill, LEVEL_70 + 1000);
		}
		tracker.launch().login().pass(1000);
	}

	/** Fished a few minutes ago, now training Strength for a target. Attack has a target too. */
	private void play(CanvasBox box, int most)
	{
		classic = box == CanvasBox.CLASSIC;
		tracker.pickCanvasBox(box);
		tracker.settings.put("skillsToShow", most);
		tracker.gain(FISHING, 500);
		tracker.typeTarget(ATTACK, "80");
		tracker.pass(2 * MINUTE);
		tracker.typeTarget(STRENGTH, "75");
		fight();
	}

	private void fight()
	{
		for (int i = 0; i < 10; i++)
		{
			tracker.gain(STRENGTH, 40);
			tracker.gain(HITPOINTS, 13);
			tracker.pass(3000);
			shown();
		}
	}

	private List<Skill> shown()
	{
		if (classic)
		{
			return Arrays.stream(SKILLS).filter(tracker::onCanvas).collect(Collectors.toList());
		}
		return tracker.plugin.fitCanvasRows(tracker.canvasRows()).stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	@Test
	public void removingNeverBringsInAnotherSkill() throws Exception
	{
		final StringBuilder wrong = new StringBuilder();
		for (CanvasBox box : CanvasBox.values())
		{
			for (int most = 0; most <= 4; most++)
			{
				logIn();
				play(box, most);
				List<Skill> before = shown();
				assertTrue(box + " " + most, before.contains(STRENGTH));
				while (!before.isEmpty())
				{
					final Skill removed = before.get(0);
					tracker.choose(removed, "Remove from canvas");
					final Set<Skill> left = EnumSet.copyOf(before);
					left.remove(removed);
					final List<Skill> after = shown();
					fight();
					final List<Skill> later = shown();
					if (!left.equals(set(after)) || !left.equals(set(later)))
					{
						wrong.append("\n").append(box).append(", ").append(most).append(" to show: removed ").append(removed).append(" from ").append(before)
							.append(", then ").append(after).append(", after more XP ").append(later);
					}
					if (later.size() >= before.size())
					{
						break;
					}
					before = later;
				}
			}
		}
		assertEquals("", wrong.toString());
	}

	/** Strength with Hitpoints alongside it. Attack's target and the fishing don't fit. */
	private void removeHitpoints()
	{
		play(CanvasBox.ONE_BOX, 2);
		tracker.pass(2 * MINUTE);
		fight();
		assertEquals(Arrays.asList(STRENGTH, HITPOINTS), shown());
		tracker.choose(HITPOINTS, "Remove from canvas");
		fight();
		assertEquals(Arrays.asList(STRENGTH), shown());
	}

	@Test
	public void theSkillYouSwitchToTakesTheEmptyPlace()
	{
		removeHitpoints();
		tracker.gain(ATTACK, 40);
		assertEquals("first XP of the session", Arrays.asList(STRENGTH, ATTACK), shown());

		logInAgain();
		removeHitpoints();
		tracker.gain(SLAYER, 40);
		assertEquals("wasn't on the canvas", Arrays.asList(STRENGTH, SLAYER), shown());

		logInAgain();
		removeHitpoints();
		tracker.pass(10 * MINUTE);
		tracker.gain(FISHING, 40);
		assertTrue("back after a while", shown().contains(FISHING));
		assertFalse("removed by hand", shown().contains(HITPOINTS));
	}

	@Test
	public void theSkillYouSwitchToShowsWithHitpointsStillThere()
	{
		play(CanvasBox.ONE_BOX, 2);
		tracker.gain(ATTACK, 40);
		tracker.pass(5 * MINUTE);
		fight();
		assertEquals(Arrays.asList(STRENGTH, HITPOINTS), shown());
		tracker.choose(STRENGTH, "Remove from canvas");
		train(ATTACK, 90);
		assertEquals(EnumSet.of(ATTACK, HITPOINTS), set(shown()));
	}

	@Test
	public void aChoiceDuringLoginCounts() throws Exception
	{
		play(CanvasBox.ONE_BOX, 0);
		tracker.choose(STRENGTH, "Remove from canvas");
		tracker.logout();
		tracker.launch();
		tracker.login();
		tracker.choose(STRENGTH, "Add to canvas");
		tracker.choose(ATTACK, "Remove from canvas");
		tracker.pass(1000);
		fight();
		assertTrue(shown().contains(STRENGTH));
		tracker.restart();
		tracker.pass(1000);
		fight();
		tracker.gain(ATTACK, 40);
		assertTrue(shown().contains(STRENGTH));
		assertFalse(shown().contains(ATTACK));
	}

	/** With Hitpoints gaining first, as the game can send them in any order. */
	private void train(Skill skill, int seconds)
	{
		for (int i = 0; i < seconds; i += 3)
		{
			tracker.gain(HITPOINTS, 13);
			tracker.gain(skill, 40);
			tracker.pass(3000);
			shown();
		}
	}

	@Test
	public void trainingAlongsideNeverFillsTheEmptyPlace()
	{
		play(CanvasBox.ONE_BOX, 1);
		tracker.gain(SLAYER, 100);
		shown();
		tracker.choose(STRENGTH, "Remove from canvas");
		tracker.panelMenu(STRENGTH, "Reset");
		for (int minute = 0; minute < 30; minute++)
		{
			train(STRENGTH, 60);
			tracker.gain(SLAYER, 100);
			assertEquals("minute " + minute, Collections.emptyList(), shown());
		}
	}

	@Test
	public void aBreakDoesntFillTheEmptyPlace()
	{
		play(CanvasBox.SLIM_BARS, 1);
		tracker.choose(STRENGTH, "Remove from canvas");
		tracker.pass(60 * MINUTE);
		for (int i = 0; i < 2; i++)
		{
			train(STRENGTH, 3);
			assertEquals(Collections.emptyList(), shown());
		}
		assertEquals(Collections.emptyList(), shown());
		train(STRENGTH, 60);
		assertEquals("its own place, see TrainedSkillsTest", Collections.singletonList(STRENGTH), shown());
	}

	@Test
	public void askingForASkillPutsItInTheEmptyPlace()
	{
		removeHitpoints();
		tracker.choose(FISHING, "Add to canvas");
		assertEquals("added", Arrays.asList(STRENGTH, FISHING), shown());

		logInAgain();
		removeHitpoints();
		tracker.typeTarget(FISHING, "80");
		assertEquals("new target", Arrays.asList(STRENGTH, FISHING), shown());

		logInAgain();
		removeHitpoints();
		tracker.settings.put("skillsToShow", 3);
		assertEquals("room for more", EnumSet.of(STRENGTH, ATTACK, FISHING), set(shown()));
	}

	@Test
	public void removingInClassicBringsNothingInEither()
	{
		play(CanvasBox.ONE_BOX, 1);
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		tracker.choose(STRENGTH, "Remove from canvas");
		tracker.pickCanvasBox(CanvasBox.ONE_BOX);
		assertEquals(Collections.emptyList(), shown());
	}

	private interface Step
	{
		void run() throws Exception;
	}

	@Test
	public void onlyYouBringBackWhatYouRemoved() throws Exception
	{
		final Map<String, Step> steps = new LinkedHashMap<>();
		steps.put("restart", () -> tracker.restart());
		steps.put("hop", () -> tracker.hop());
		steps.put("off and on", () -> tracker.toggleOffAndOn());
		steps.put("another account and back", () ->
		{
			tracker.switchTo(2, WorldType.MEMBERS);
			tracker.pass(1000);
			tracker.choose(STRENGTH, "Add to canvas");
			assertTrue("the other account didn't remove it", shown().contains(STRENGTH));
			tracker.switchTo(1, WorldType.MEMBERS);
		});
		steps.put("another world type and back", () ->
		{
			tracker.hopTo(WorldType.SEASONAL);
			tracker.hopTo(WorldType.MEMBERS);
		});
		steps.put("a long break", () -> tracker.pass(60 * MINUTE));
		steps.put("Reset All", () -> tracker.plugin.resetAndInitState());
		steps.put("Reset", () -> tracker.panelMenu(STRENGTH, "Reset"));
		steps.put("saving off", () ->
		{
			tracker.settings.put("saveState", false);
			tracker.restart();
		});
		for (CanvasBox box : CanvasBox.values())
		{
			for (Map.Entry<String, Step> step : steps.entrySet())
			{
				final String at = box + ", " + step.getKey();
				logIn();
				// With it on, a removed skill comes back after a break, see TrainedSkillsTest.
				tracker.settings.put("showTrainedSkills", false);
				play(box, 0);
				assertTrue(at, shown().contains(STRENGTH));
				tracker.choose(STRENGTH, "Remove from canvas");
				step.getValue().run();
				tracker.pass(1000);
				fight();
				assertFalse(at, shown().contains(STRENGTH));

				tracker.choose(STRENGTH, "Add to canvas");
				tracker.restart();
				tracker.pass(1000);
				fight();
				assertTrue(at + ", added back", shown().contains(STRENGTH));

				tracker.choose(STRENGTH, "Remove from canvas");
				tracker.typeTarget(STRENGTH, "76");
				tracker.restart();
				tracker.pass(1000);
				fight();
				assertTrue(at + ", new target", shown().contains(STRENGTH));
			}
		}
	}

	private void logInAgain()
	{
		try
		{
			logIn();
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
	}

	private static Set<Skill> set(List<Skill> skills)
	{
		return skills.isEmpty() ? Collections.emptySet() : EnumSet.copyOf(skills);
	}
}
