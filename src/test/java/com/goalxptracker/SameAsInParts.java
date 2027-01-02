package com.goalxptracker;

import com.goalxptracker.compare.FakeClock;
import com.goalxptracker.compare.Tracker;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.plugins.xptracker.OriginalTracker;
import static com.goalxptracker.SameAsXpTrackerTest.LINES;
import static com.goalxptracker.SameAsXpTrackerTest.NONE;
import static com.goalxptracker.SameAsXpTrackerTest.TRAINED;
import static com.goalxptracker.SameAsXpTrackerTest.addTargetBox;
import static com.goalxptracker.SameAsXpTrackerTest.attackCase;
import static com.goalxptracker.SameAsXpTrackerTest.attempt;
import static com.goalxptracker.SameAsXpTrackerTest.check;
import static com.goalxptracker.SameAsXpTrackerTest.compare;
import static com.goalxptracker.SameAsXpTrackerTest.forgetTrackers;
import static com.goalxptracker.SameAsXpTrackerTest.lines;
import static com.goalxptracker.SameAsXpTrackerTest.randomStep;
import static com.goalxptracker.SameAsXpTrackerTest.step;
import static com.goalxptracker.SameAsXpTrackerTest.targetStep;
import static com.goalxptracker.SameAsXpTrackerTest.typed;
import org.junit.After;
import static org.junit.Assert.assertTrue;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestName;

/**
 * The long runs of {@link SameAsXpTrackerTest}, dealt out over a few classes because Gradle can only run whole classes
 * at the same time. Each case is in exactly one part.
 */
public abstract class SameAsInParts
{
	private static final List<Class<? extends SameAsInParts>> PARTS = Arrays.asList(
		SameAsPart1Test.class, SameAsPart2Test.class, SameAsPart3Test.class, SameAsPart4Test.class);

	@Rule
	public final TestName test = new TestName();

	private final int part = PARTS.indexOf(getClass());

	@BeforeClass
	public static void setUp()
	{
		SameAsXpTrackerTest.setUp();
	}

	@After
	public void writeTable() throws Exception
	{
		SameAsXpTrackerTest.writeTable(test.getMethodName() + "-" + (part + 1));
	}

	private boolean mine(int number)
	{
		assertTrue(getClass() + " isn't in the list of parts", part >= 0);
		return number % PARTS.size() == part;
	}

	@Test
	public void everyLevel() throws Exception
	{
		List<String> failed = new ArrayList<>();
		for (int level = 2; level <= Experience.MAX_VIRT_LEVEL; level++)
		{
			if (!mine(level))
			{
				continue;
			}
			int xp = Experience.getXpForLevel(level);
			for (int offset = -1; offset <= 1; offset++)
			{
				String id = "level-" + level + (offset < 0 ? "-one-below" : offset == 0 ? "-exact" : "-one-above");
				int gained = Math.min(40, xp - 2);
				int start = xp + offset - gained;
				if (!attackCase(id + "-no-goal", start, NONE, new int[]{gained}, 60, lines(level), offset == 0, false))
				{
					failed.add(id + "-no-goal");
				}
				if (!attackCase(id + "-goal-at-level", start, xp, new int[]{gained}, 60, lines(level + 1), offset == 0, false))
				{
					failed.add(id + "-goal-at-level");
				}
			}
		}
		check(failed);
	}

	@Test
	public void edges() throws Exception
	{
		List<String> failed = new ArrayList<>();
		int max = Experience.MAX_SKILL_XP;
		int l99 = Experience.getXpForLevel(99);
		Object[][] cases = {
			{"zero-xp-no-drops", 0, NONE, new int[]{}, 60},
			{"zero-xp-first-drop", 0, NONE, new int[]{1}, 60},
			{"zero-xp-goal-1-xp", 0, 1, new int[]{1}, 60},
			{"goal-set-no-drops-yet", 0, 83, new int[]{}, 60},
			{"empty-drop", 500, NONE, new int[]{0}, 60},
			{"tiny-drops", 273742, 737627, new int[]{1, 1, 1}, 1},
			{"no-time-passed", 273742, 737627, new int[]{100}, 0},
			{"goal-below-current", 273742, 1000, new int[]{100}, 60},
			{"goal-end-negative", 273742, -500, new int[]{100}, 60},
			{"goal-reached-exactly", 273742, 273842, new int[]{100}, 60},
			{"goal-passed-by-one", 273742, 273842, new int[]{101}, 60},
			{"goal-passed-then-more", 273742, 273842, new int[]{50, 100, 60}, 60},
			{"98-to-99", l99 - 1000, l99, new int[]{250, 250}, 60},
			{"past-99", l99, NONE, new int[]{500}, 60},
			{"200m-goal", l99, max, new int[]{5000, 5000}, 60},
			{"one-below-200m", max - 501, max, new int[]{500}, 60},
			{"exactly-200m", max - 500, max, new int[]{500}, 60},
			{"at-200m-no-goal", max - 500, NONE, new int[]{500}, 60},
			{"over-200m", max, NONE, new int[]{1000}, 60},
			{"over-200m-with-goal", max - 500, max, new int[]{1000}, 60},
			{"goal-over-200m", 1000, max + 1, new int[]{1000}, 60},
			{"200m-in-one-drop", 0, max, new int[]{max}, 60},
			{"biggest-number", 0, NONE, new int[]{Integer.MAX_VALUE}, 60},
			{"past-biggest-number", 1000, NONE, new int[]{Integer.MAX_VALUE}, 60},
			{"negative-xp", 100, NONE, new int[]{50, -500}, 60},
			{"xp-goes-down", 273742, 737627, new int[]{100, 100, -150, 100}, 60},
			{"9999-xp", 0, NONE, new int[]{9999}, 3600},
			{"10000-xp", 0, NONE, new int[]{10000}, 3600},
			{"99999-xp", 0, NONE, new int[]{99999}, 3600},
			{"100000-xp", 0, NONE, new int[]{100000}, 3600},
			{"999999-xp", 0, NONE, new int[]{999999}, 3600},
			{"1000000-xp", 0, NONE, new int[]{1000000}, 3600},
			{"9999999-xp", 0, NONE, new int[]{9999999}, 3600},
			{"10000000-xp", 0, NONE, new int[]{10000000}, 3600},
			{"over-a-day-to-go", 0, l99, new int[]{25, 25}, 300},
			{"months-to-go", 0, max, new int[]{4}, 3600},
			{"ten-drops-forgotten", 1000, 737627, new int[]{900, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10}, 3},
		};
		for (int number = 0; number < cases.length; number++)
		{
			if (!mine(number))
			{
				continue;
			}
			Object[] c = cases[number];
			for (int i = 0; i < LINES.length; i++)
			{
				String id = "edge-" + c[0] + (i == 0 ? "" : "-" + i);
				if (!attackCase(id, (int) c[1], (int) c[2], (int[]) c[3], (int) c[4], lines(i * 8), true, false))
				{
					failed.add(id);
				}
			}
		}
		check(failed);
	}

	@Test
	public void randomTraining() throws Exception
	{
		List<String> failed = new ArrayList<>();
		Random random = new Random(60_70);
		for (int i = 0; i < 300; i++)
		{
			int start = (int) Math.pow(10, 1 + random.nextDouble() * 7.2);
			int goal = random.nextInt(5) == 0 ? NONE : start + 1 + (int) Math.min(Experience.MAX_SKILL_XP - start - 1, Math.pow(10, random.nextDouble() * 8));
			int[] drops = random.ints(1 + random.nextInt(25), 1, 2 + random.nextInt(5000)).toArray();
			// All picked first, so each part gets the same cases as when they were all in one
			long pause = random.nextInt(200);
			String[] lines = lines(random.nextInt(1000));
			if (mine(i) && !attackCase("random-" + i, start, goal, drops, pause, lines, i % 3 == 0, false))
			{
				failed.add("random-" + i);
			}
		}
		check(failed);
	}

	/** Long random sessions using everything XP Tracker can do, compared after every single step. */
	@Test
	public void randomSessions() throws Exception
	{
		List<String> failed = new ArrayList<>();
		for (int session = 0; session < 60; session++)
		{
			if (!mine(session))
			{
				continue;
			}
			forgetTrackers();
			Random random = new Random(session);
			Tracker original = new OriginalTracker();
			Tracker replica = ReplicaTracker.sinceReset();
			for (Tracker t : new Tracker[]{original, replica})
			{
				t.xp.put(Skill.ATTACK, 533146);
				t.xp.put(Skill.PRAYER, 13_030_000);
				t.xp.put(Skill.SAILING, 199_990_000);
				FakeClock.set(t.clock);
				t.launch().login().pass(1000);
				t.clock = FakeClock.now();
			}
			for (int i = 0; i < 80; i++)
			{
				String[] next;
				do
				{
					next = randomStep(random);
				}
				// On purpose: ours forgets what a hidden 99 gained, where RuneLite's brings it back. TargetStateTest checks that
				while (next[1 % next.length].equals("hideMaxed"));
				String[] step = next;
				String originalError = attempt(original, t -> step(t, step));
				String replicaError = attempt(replica, t -> step(t, step));
				String id = "session-" + session + "-step-" + i;
				if (!compare(id, String.join(" ", step), "game", original, replica, originalError, replicaError, i % 8 == 0, session < 3 && i == 72))
				{
					failed.add(id + " " + String.join(" ", step));
					break;
				}
			}
		}
		check(failed);
	}

	/**
	 * Random sessions with targets set, changed and cleared by right-clicking. RuneLite's gets an in-game goal
	 * worked out here from the rules for targets: a new target starts at the current XP, changing an active one keeps
	 * its start, and clearing or passing it means the next one starts fresh.
	 */
	@Test
	public void randomTargetSessions() throws Exception
	{
		List<String> failed = new ArrayList<>();
		for (int session = 0; session < 60; session++)
		{
			if (!mine(session))
			{
				continue;
			}
			forgetTrackers();
			Random random = new Random(1000 + session);
			Tracker original = new OriginalTracker();
			Tracker replica = ReplicaTracker.sinceReset();
			for (Tracker t : new Tracker[]{original, replica})
			{
				t.xp.put(Skill.ATTACK, 533146);
				t.xp.put(Skill.PRAYER, 13_030_000);
				FakeClock.set(t.clock);
				t.launch().login().pass(1000);
				t.clock = FakeClock.now();
			}
			Map<Skill, int[]> goals = new EnumMap<>(Skill.class);
			Set<Skill> removed = EnumSet.noneOf(Skill.class);
			Set<Skill> passed = EnumSet.noneOf(Skill.class);
			for (int i = 0; i < 60; i++)
			{
				Skill skill = TRAINED[random.nextInt(TRAINED.length)];
				int xp = replica.xp.get(skill);
				String[] step = {"gain", skill.name(), "10"};
				String did = "";
				int[] active = goals.get(skill);
				if (random.nextInt(4) == 0)
				{
					if (active != null && random.nextInt(3) == 0)
					{
						did = "clear target, then ";
						replica.choose(skill, "Clear target");
						goals.remove(skill);
						original.inGameGoal(skill, 0, 0);
						// On purpose: clearing a target removes its box, unless the player added the skill. RandomPlayTest checks which
						if (!replica.onCanvas(skill) && original.onCanvas(skill))
						{
							original.choose(skill, "Remove from canvas");
						}
					}
					else
					{
						int end = xp + 1 + random.nextInt(random.nextBoolean() ? 1000 : 1_000_000);
						did = "target " + end + ", then ";
						assertTrue(replica.typeTarget(skill, typed(end)));
						goals.put(skill, new int[]{active == null ? xp : Math.min(active[0], xp), end});
						original.inGameGoal(skill, goals.get(skill)[0], end);
						if (!original.onCanvas(skill))
						{
							original.choose(skill, "Add to canvas");
						}
						removed.remove(skill);
					}
				}
				else
				{
					do
					{
						step = randomStep(random);
					}
					// On purpose: ours still follows a 99 with a target when "Don't track level 99 skills" is on. TargetStateTest checks that
					while (step[0].equals("goal") || step[0].equals("switch") || step[1 % step.length].equals("hideMaxed") || step[1 % step.length].startsWith("skillTab"));
				}
				if (step[0].equals("logoutfor"))
				{
					step[0] = "awayfor";
				}
				String[] next = step;
				boolean settle = !next[0].equals("gain") && !next[0].equals("pass");
				int[] drained = step[0].equals("drain") ? goals.get(Skill.valueOf(step[1])) : null;
				int less = drained == null ? 0 : Math.max(0, replica.xp.get(Skill.valueOf(step[1])) - 50);
				if (drained != null && less < drained[0])
				{
					// With less XP than at its start, a target starts over from there
					drained[0] = less;
					original.inGameGoal(Skill.valueOf(step[1]), less, drained[1]);
				}
				String id = "target-session-" + session + "-step-" + i;
				boolean same = targetStep(id, did + String.join(" ", step), original, replica, t ->
				{
					Skill about = next.length > 1 && next[1].matches("[A-Z]+") ? Skill.valueOf(next[1]) : null;
					boolean had = about != null && t.onCanvas(about);
					step(t, next);
					if (t != original)
					{
						return;
					}
					if (next[0].equals("canvas") || next[next.length - 1].endsWith(" canvas"))
					{
						if (t.onCanvas(about))
						{
							removed.remove(about);
						}
						else if (had)
						{
							removed.add(about);
						}
					}
					else if (next[0].equals("gain"))
					{
						addTargetBox(t, about, Integer.parseInt(next[2]), goals, removed);
					}
				}, goals, removed, passed, settle, i % 8 == 0);
				for (Skill s : TRAINED)
				{
					// Passing a target clears it for good, where an in-game goal would return if XP was lost
					if (goals.containsKey(s) && replica.xp.get(s) > goals.get(s)[1])
					{
						goals.remove(s);
						passed.add(s);
						original.inGameGoal(s, 0, 0);
					}
				}
				if (!same)
				{
					failed.add(id + " " + did + String.join(" ", step));
					break;
				}
			}
		}
		check(failed);
	}
}
