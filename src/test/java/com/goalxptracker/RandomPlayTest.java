package com.goalxptracker;

import com.goalxptracker.compare.FakeClock;
import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import javax.swing.JLabel;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.client.util.QuantityFormatter;
import static net.runelite.api.Skill.*;
import static org.junit.Assert.*;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * Plays at random and checks the rules of the canvas after every action. Run more with -Dgames=5000 -Dseed=2. A failure lists
 * what was done, with the last action at the end.
 */
public class RandomPlayTest
{
	private static final int MINUTE = 60_000;
	private static final int GAMES = Integer.getInteger("games", 40);
	private static final Skill[] SKILLS = {STRENGTH, HITPOINTS, ATTACK, SLAYER, FISHING, AGILITY};
	private static final int LEVEL_70 = 737_627;

	private enum Action
	{
		TRAIN, TRAIN_LONG, FIGHT, TARGET, NEAR_TARGET, CLEAR, PASS, REACH, ADD, REMOVE, RESET, RESET_OTHERS, RESET_ALL, RESET_XP_HR,
		PAUSE, BREAK, STOP, HOP, RELOG, RESTART, OFF_AND_ON, OTHER_ACCOUNT, OTHER_WORLD, STYLE, LIMIT, SHOW_TRAINED, HIDE_COMBAT, IN_GAME_GOAL,
		SETTING
	}

	private final List<String> done = new ArrayList<>();
	private Random random;
	private ReplicaTracker tracker;
	private CanvasBox style;
	private int limit;
	private boolean showTrained;
	private boolean hideCombat;
	/** In minutes, 0 is off. */
	private int hideAfter;
	private int idleAfter;
	private int resetAfter;
	/** When a skill was last added. */
	private long addedAt;
	/** Paused or unpaused by hand since their last XP, which isn't a break. */
	private final Set<Skill> pausedByHand = EnumSet.noneOf(Skill.class);
	private int account;
	private boolean otherWorld;
	/** What the player chose, for each account and world. */
	private final Map<String, Set<Skill>> added = new HashMap<>();
	private final Map<String, Set<Skill>> removed = new HashMap<>();
	/** When a skill removed with "Show any skill you train" on was removed or last trained, and its XP drops since a 10 minute break. */
	private final Map<String, Map<Skill, Long>> removedAt = new HashMap<>();
	private final Map<Skill, Integer> dropsSince = new EnumMap<>(Skill.class);
	private final Map<Skill, Long> reachedAt = new EnumMap<>(Skill.class);
	private final Map<Skill, Long> trainedAt = new EnumMap<>(Skill.class);
	/** When each skill was last trained, added, given a target or shown at login. */
	private final Map<Skill, Long> usedAt = new EnumMap<>(Skill.class);
	/** Skills that can show, because they were trained, added or given a target since the start. */
	private final Set<Skill> started = EnumSet.noneOf(Skill.class);

	@Test
	public void theRulesHoldWhateverYouDo() throws Exception
	{
		final long seed = Long.getLong("seed", 1);
		for (int game = 0; game < GAMES; game++)
		{
			// Mockito keeps every pretend game until it's told not to
			Mockito.framework().clearInlineMocks();
			random = new Random(seed * 1_000_003 + game);
			start();
			for (int i = 8 + random.nextInt(35); i > 0; i--)
			{
				final Action action = Action.values()[random.nextInt(Action.values().length)];
				final Skill skill = SKILLS[random.nextInt(SKILLS.length)];
				done.add(action + " " + skill);
				try
				{
					act(action, skill);
					check();
				}
				catch (AssertionError | RuntimeException e)
				{
					throw new AssertionError("game " + game + ", " + style + ", limit " + limit + ", show trained " + showTrained + ", "
						+ done + ": " + e.getMessage(), e);
				}
			}
		}
	}

	private void start() throws Exception
	{
		done.clear();
		added.clear();
		removed.clear();
		removedAt.clear();
		forgetSession();
		style = CanvasBox.ONE_BOX;
		limit = 0;
		showTrained = false;
		hideCombat = false;
		hideAfter = 10;
		idleAfter = 3;
		resetAfter = 10;
		account = 1;
		otherWorld = false;
		tracker = new ReplicaTracker();
		for (Skill skill : SKILLS)
		{
			tracker.xp.put(skill, LEVEL_70 + 1000);
		}
		tracker.settings.put("showTrainedSkills", false);
		tracker.settings.remove("hideAfter");
		Arrays.asList("idleAfter", "logoutPausing", "saveState", "prioritizeRecentXpSkills", "matchResourcePack").forEach(tracker.settings::remove);
		tracker.settings.remove("resetSkillRateAfter");
		tracker.settings.put("canvasBox", style.name());
		tracker.settings.put("pauseSkillAfter", pick(0, 3));
		tracker.launch().login().pass(1000);
	}

	private void forgetSession()
	{
		reachedAt.clear();
		trainedAt.clear();
		usedAt.clear();
		started.clear();
		dropsSince.clear();
		pausedByHand.clear();
	}

	private Set<Skill> added()
	{
		return added.computeIfAbsent(account + " " + otherWorld, k -> EnumSet.noneOf(Skill.class));
	}

	private Set<Skill> removed()
	{
		return removed.computeIfAbsent(account + " " + otherWorld, k -> EnumSet.noneOf(Skill.class));
	}

	private Map<Skill, Long> removedAt()
	{
		return removedAt.computeIfAbsent(account + " " + otherWorld, k -> new EnumMap<>(Skill.class));
	}

	private void act(Action action, Skill skill) throws Exception
	{
		final Set<Skill> before = screen();
		switch (action)
		{
			case TRAIN:
				gain(skill, 40);
				break;
			case TRAIN_LONG:
				if (random.nextInt(3) == 0)
				{
					tracker.pass(20 * MINUTE);
					tracker.tick();
				}
				final boolean afterABreak = resetAfter > 0 && !pausedByHand.contains(skill) && trainedAt.containsKey(skill)
					&& FakeClock.now() - trainedAt.get(skill) >= resetAfter * MINUTE;
				for (int i = 0; i < 30; i++)
				{
					gain(skill, 40);
					tracker.pass(5000);
				}
				assertTrue("trained for its target, but it isn't shown", tracker.plugin.getTarget(skill) == null || removed().contains(skill)
					|| style == CanvasBox.CLASSIC || justReached().stream().anyMatch(s -> s != skill) || screen().contains(skill));
				if (afterABreak)
				{
					// Whatever the other settings are, such as "Pause if idle for"
					assertEquals("XP/hr didn't start again after a break", 40 * 720, tracker.plugin.getSkillSnapshot(skill).getXpPerHour(), 40 * 720 * 0.1);
				}
				break;
			case FIGHT:
				fight(random.nextBoolean() ? STRENGTH : ATTACK);
				break;
			case TARGET:
				target(skill, "" + (Experience.getLevelForXp(tracker.xp.get(skill)) + 1 + random.nextInt(25)));
				break;
			case NEAR_TARGET:
				target(skill, "" + (tracker.xp.get(skill) + 500));
				break;
			case CLEAR:
				if (tracker.plugin.getTarget(skill) != null)
				{
					tracker.choose(skill, "Clear target");
					reachedAt.remove(skill);
					if (limit == 0)
					{
						// With a limit, another target can have its place.
						onlyChanged(before, skill);
					}
				}
				break;
			case PASS:
			case REACH:
				if (tracker.plugin.getTarget(skill) != null)
				{
					gain(skill, tracker.plugin.getTarget(skill).getEndXp() - tracker.xp.get(skill) + (action == Action.PASS ? 20 : 0));
				}
				break;
			case ADD:
				if (!before.contains(skill))
				{
					menu(skill, "Add to canvas");
					added().add(skill);
					addedAt = FakeClock.now();
					removed().remove(skill);
					removedAt().remove(skill);
					dropsSince.remove(skill);
					started.add(skill);
					usedAt.put(skill, FakeClock.now());
					assertTrue("added, but it isn't shown", screen().contains(skill));
					if (limit == 0 || style == CanvasBox.CLASSIC)
					{
						// With a limit, it can take another's place.
						onlyChanged(before, skill);
					}
				}
				break;
			case REMOVE:
				if (before.contains(skill))
				{
					menu(skill, "Remove from canvas");
					added().remove(skill);
					removed().add(skill);
					removedAt().remove(skill);
					dropsSince.remove(skill);
					if (showTrained && style != CanvasBox.CLASSIC)
					{
						removedAt().put(skill, FakeClock.now());
					}
					if (limit == 0 || FakeClock.now() - addedAt > MINUTE)
					{
						// One that was only just added can still come in when there's room.
						onlyChanged(before, skill);
					}
				}
				break;
			case RESET:
			case RESET_XP_HR:
				if (tracker.skillsInPanel().contains(skill))
				{
					tracker.panelMenu(skill, action == Action.RESET ? "Reset" : "Reset XP/hr");
					if (action == Action.RESET)
					{
						started.remove(skill);
						dropsSince.remove(skill);
						usedAt.remove(skill);
						reachedAt.remove(skill);
					}
					onlyChanged(before, skill);
				}
				break;
			case RESET_OTHERS:
				if (tracker.skillsInPanel().contains(skill))
				{
					tracker.panelMenu(skill, "Reset other skills");
					started.retainAll(EnumSet.of(skill));
					dropsSince.keySet().retainAll(EnumSet.of(skill));
					usedAt.keySet().retainAll(EnumSet.of(skill));
					reachedAt.keySet().retainAll(EnumSet.of(skill));
					assertTrue("it isn't shown after resetting the others", isStopped(skill) || style == CanvasBox.CLASSIC || removed().contains(skill) || !started.contains(skill)
						|| tracker.plugin.getTarget(skill) == null || screen().contains(skill));
				}
				break;
			case RESET_ALL:
				tracker.panelMenu(null, "Reset All");
				forgetSession();
				assertEquals(EnumSet.noneOf(Skill.class), screen());
				break;
			case PAUSE:
				if (tracker.skillsInPanel().contains(skill))
				{
					tracker.panelMenu(skill, tracker.panelMenuItems(skill).contains("Pause") ? "Pause" : "Unpause");
					pausedByHand.add(skill);
				}
				break;
			case BREAK:
				tracker.pass(MINUTE * (1 + random.nextInt(12)));
				break;
			case STOP:
				stop();
				break;
			case HOP:
				tracker.hop();
				loggedIn(false);
				break;
			case RELOG:
				tracker.logout();
				tracker.pass(5000);
				tracker.login();
				loggedIn(true);
				break;
			case RESTART:
				tracker.autosave();
				tracker.restart();
				removedAt.clear();
				forgetSession();
				loggedIn(true);
				break;
			case OFF_AND_ON:
				tracker.toggleOffAndOn();
				removedAt.clear();
				forgetSession();
				loggedIn(true);
				break;
			case OTHER_ACCOUNT:
				account = 3 - account;
				tracker.switchTo(account, otherWorld ? WorldType.DEADMAN : WorldType.MEMBERS);
				forgetSession();
				loggedIn(true);
				break;
			case OTHER_WORLD:
				otherWorld = !otherWorld;
				tracker.hopTo(otherWorld ? WorldType.DEADMAN : WorldType.MEMBERS);
				forgetSession();
				loggedIn(true);
				break;
			case STYLE:
				style = CanvasBox.values()[random.nextInt(3)];
				tracker.pickCanvasBox(style);
				break;
			case LIMIT:
				limit = random.nextInt(4);
				tracker.settings.put("skillsToShow", limit);
				break;
			case SHOW_TRAINED:
				showTrained = random.nextBoolean();
				tracker.settings.put("showTrainedSkills", showTrained);
				break;
			case HIDE_COMBAT:
				hideCombat = random.nextBoolean();
				tracker.settings.put("hideCombatSkills", hideCombat);
				break;
			case IN_GAME_GOAL:
				tracker.inGameGoal(skill, tracker.xp.get(skill) - 1000, tracker.xp.get(skill) + 1000 * random.nextInt(100));
				gain(skill, 50);
				break;
			case SETTING:
				setting();
				break;
		}
		tracker.pass(1000);
		tracker.tick();
	}

	private void setting()
	{
		switch (random.nextInt(8))
		{
			case 0:
				tracker.settings.put("pauseSkillAfter", pick(0, 1, 3, 10));
				break;
			case 1:
				resetAfter = pick(0, 5, 10, 20);
				tracker.settings.put("resetSkillRateAfter", resetAfter);
				break;
			case 2:
				idleAfter = pick(0, 1, 3, 6);
				tracker.settings.put("idleAfter", idleAfter);
				break;
			case 3:
				hideAfter = pick(5, 10, 20);
				tracker.settings.put("hideAfter", hideAfter);
				break;
			case 4:
				tracker.settings.put("logoutPausing", random.nextBoolean());
				break;
			case 5:
				tracker.settings.put("saveState", random.nextBoolean());
				break;
			case 6:
				tracker.settings.put("prioritizeRecentXpSkills", random.nextBoolean());
				break;
			case 7:
				tracker.settings.put("matchResourcePack", random.nextBoolean());
				break;
		}
	}

	private int pick(int... values)
	{
		return values[random.nextInt(values.length)];
	}

	/** Targets and added skills show before any XP, as long as the player didn't remove them. */
	private void loggedIn(boolean again)
	{
		tracker.tick();
		tracker.tick();
		tracker.tick();
		final Set<Skill> now = screen();
		for (Skill skill : SKILLS)
		{
			final boolean target = tracker.plugin.getTarget(skill) != null;
			// One that was reset stays off when you only hop
			if ((target || added().contains(skill)) && !removed().contains(skill) && (again || started.contains(skill)))
			{
				started.add(skill);
				if (again || !usedAt.containsKey(skill))
				{
					usedAt.put(skill, FakeClock.now());
				}
				assertTrue(skill + " isn't shown after logging in", now.contains(skill) || isStopped(skill) || limit > 0 && style != CanvasBox.CLASSIC);
			}
		}
	}

	private void gain(Skill skill, int xp)
	{
		final Target target = tracker.plugin.getTarget(skill);
		if (xp <= 0)
		{
			return;
		}
		removedComesBack(skill);
		tracker.gain(skill, xp);
		started.add(skill);
		trainedAt.put(skill, FakeClock.now());
		pausedByHand.remove(skill);
		usedAt.put(skill, FakeClock.now());
		if (target != null && tracker.xp.get(skill) >= target.getEndXp() && tracker.xp.get(skill) - xp < target.getEndXp())
		{
			reachedAt.put(skill, FakeClock.now());
			assertTrue(skill + " reached its target, but it isn't shown", removed().contains(skill) || style == CanvasBox.CLASSIC || screen().contains(skill));
		}
	}

	/** With "Show any skill you train" on, a removed skill is back at the third drop after 10 minutes without XP, or after a restart. */
	private void removedComesBack(Skill skill)
	{
		final long now = FakeClock.now();
		final boolean can = showTrained && style != CanvasBox.CLASSIC;
		if (!removed().contains(skill) || !can && !removedAt().containsKey(skill))
		{
			return;
		}
		if (removedAt().containsKey(skill) && (!can || now - removedAt().get(skill) < 10 * MINUTE))
		{
			removedAt().put(skill, now);
			return;
		}
		removedAt().remove(skill);
		if (now - trainedAt.getOrDefault(skill, 0L) >= 10 * MINUTE)
		{
			dropsSince.remove(skill);
		}
		if (dropsSince.merge(skill, 1, Integer::sum) == 3)
		{
			removed().remove(skill);
			dropsSince.remove(skill);
		}
	}

	private void target(Skill skill, String typed)
	{
		assertTrue(tracker.typeTarget(skill, typed));
		removed().remove(skill);
		removedAt().remove(skill);
		dropsSince.remove(skill);
		started.add(skill);
		usedAt.put(skill, FakeClock.now());
		reachedAt.remove(skill);
		assertTrue("its new target isn't shown", limit > 0 || screen().contains(skill));
	}

	private void menu(Skill skill, String option)
	{
		if (tracker.skillsInPanel().contains(skill) && random.nextBoolean())
		{
			tracker.panelMenu(skill, option);
		}
		else
		{
			tracker.choose(skill, option);
		}
	}

	/** Several skills gain XP on each hit, and Slayer on each kill. Nothing swaps once the fight is under way. */
	private void fight(Skill trained)
	{
		Set<Skill> last = null;
		for (int hit = 0; hit < 40; hit++)
		{
			gain(trained, 40);
			gain(HITPOINTS, 13);
			if (hit % 8 == 7)
			{
				gain(SLAYER, 60);
			}
			final Set<Skill> now = screen();
			assertTrue("swapped from " + last + " to " + now, hit < 19 || now.equals(last) || !reachedAt.isEmpty() || last.stream().allMatch(s -> now.contains(s) || isStopped(s)) && last.containsAll(now));
			last = now;
			tracker.pass(2400);
		}
	}

	/** Stops playing for a few minutes. One box keeps its size, unless a reached target or a skill nobody picked leaves. */
	private void stop()
	{
		final Dimension size = draw();
		final Set<Skill> before = screen();
		for (int i = 0; i < 5; i++)
		{
			tracker.pass(MINUTE);
			tracker.tick();
			assertTrue("the box changed size while nothing was trained", !reachedAt.isEmpty() || !before.equals(screen()) || Objects.equals(size, draw()));
		}
	}

	private boolean isStopped(Skill skill)
	{
		return FakeClock.now() - usedAt.getOrDefault(skill, 0L) >= hideAfter * MINUTE;
	}

	private Set<Skill> justReached()
	{
		final Set<Skill> just = EnumSet.noneOf(Skill.class);
		reachedAt.forEach((skill, at) ->
		{
			if (FakeClock.now() - at <= 10 * MINUTE)
			{
				just.add(skill);
			}
		});
		return just;
	}

	private void onlyChanged(Set<Skill> before, Skill skill)
	{
		final Set<Skill> now = screen();
		for (Skill other : SKILLS)
		{
			assertTrue(other + " changed too: " + before + " to " + now, other == skill || before.contains(other) == now.contains(other));
		}
	}

	private Dimension draw()
	{
		return ((CanvasBoxOverlay) tracker.canvasBoxOverlay).render(new BufferedImage(200, 400, BufferedImage.TYPE_INT_ARGB).createGraphics());
	}

	private Set<Skill> screen()
	{
		final Set<Skill> onScreen = EnumSet.noneOf(Skill.class);
		final Dimension size = draw();
		for (int y = 0; size != null && y < size.height; y += 3)
		{
			onScreen.add(((CanvasBoxOverlay) tracker.canvasBoxOverlay).rowAt(y).getSkill());
		}
		Arrays.stream(SKILLS).filter(tracker::onCanvas).forEach(onScreen::add);
		return onScreen;
	}

	private void check()
	{
		final Set<Skill> onScreen = screen();
		final Set<Skill> just = justReached();
		for (Skill skill : SKILLS)
		{
			final boolean shown = onScreen.contains(skill);
			final boolean target = tracker.plugin.getTarget(skill) != null;
			final String option = shown ? "Remove from canvas" : "Add to canvas";
			assertTrue("skills tab should say " + option + " for " + skill, tracker.rightClick(skill).stream().anyMatch(o -> o.startsWith(option)));
			assertTrue("side panel should say " + option + " for " + skill, !tracker.skillsInPanel().contains(skill) || tracker.panelMenuItems(skill).contains(option));
			assertFalse(skill + " came back after it was removed", shown && removed().contains(skill));

			final boolean stillTrained = reachedAt.containsKey(skill) && (style == CanvasBox.CLASSIC || FakeClock.now() - trainedAt.getOrDefault(skill, 0L) < (idleAfter + 1) * MINUTE);
			assertTrue("nobody asked for " + skill, !shown || target || just.contains(skill) || stillTrained || added().contains(skill)
				|| showTrained && style != CanvasBox.CLASSIC && !(hideCombat && skill != SLAYER && skill != FISHING && skill != AGILITY));
			assertFalse(skill + " wasn't trained for " + hideAfter + " minutes", shown && isStopped(skill) && !just.contains(skill));
			assertTrue(skill + " is missing", shown || isStopped(skill) || style == CanvasBox.CLASSIC || !started.contains(skill) || removed().contains(skill)
				|| limit > 0 || !added().contains(skill) && !target && !just.contains(skill));
		}
		assertTrue("more than the limit: " + onScreen, limit == 0 || style == CanvasBox.CLASSIC || onScreen.size() <= limit);
		if (style != CanvasBox.CLASSIC)
		{
			for (CanvasRow row : tracker.canvasRows())
			{
				assertEquals(row.toString(), (int) tracker.xp.get(row.getSkill()), row.getXp());
				assertTrue("counts to a goal it passed: " + row, row.isReached() || row.getGoalXp() > row.getXp());
				if (tracker.skillsInPanel().contains(row.getSkill()) && tracker.plugin.getTarget(row.getSkill()) != null)
				{
					final String left = "XP Left: " + QuantityFormatter.quantityToRSDecimalStack(row.getGoalXp() - row.getXp(), true);
					assertEquals("side panel, " + row, left, ((JLabel) tracker.row(row.getSkill()).getStats().get(1)).getText().replaceAll("<[^>]*>", ""));
				}
			}
		}
	}
}
