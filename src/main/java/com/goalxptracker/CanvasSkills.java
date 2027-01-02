/*
 * Copyright (c) 2026, melon-hub
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.goalxptracker;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.runelite.api.Skill;

/**
 * Decides which skills the canvas box shows, and in what order. The side panel calls this from Swing's thread, so it's synchronized.
 */
class CanvasSkills
{
	/** With "Show any skill you train" on, a skill with no goal that the player didn't add is removed once another skill was trained this much later. The time is measured from the newest XP on the canvas instead of from now, so a break doesn't empty the box. */
	static final long LEAVES_AFTER = 10 * 60_000;
	/** How long a reached target keeps its place on the canvas. */
	static final long REACHED_FOR = 10 * 60_000;

	/**
	 * With a limit, another skill takes a place once it's trained this long after the one that has it. Attacks can train several
	 * skills at once, and a kill gives Slayer XP on its own, so without this they'd keep swapping. Hitpoints waits longer,
	 * because it gains XP alongside other combat skills.
	 */
	private static final long KEEPS_PLACE_FOR = 10_000;

	/**
	 * A skill goes below the others once it was last trained this much longer ago, or twice its usual wait between XP drops.
	 * Slayer only gains XP at the end of a kill.
	 */
	private static final long FALLS_BEHIND_AFTER = 30_000;
	private static final int USUAL_WAITS = 5;
	/** A longer wait is a break. */
	private static final long LONGEST_USUAL_WAIT = 2 * 60_000;
	/** How many XP drops it takes to catch up again, so one teleport doesn't move Magic up. */
	private static final int CATCHES_UP_AFTER = 2;

	/** A skill that was removed for now comes back after this long without XP, once it has had a few XP drops, so a teleport doesn't bring Magic back. */
	static final long REMOVED_FOR = 10 * 60_000;
	static final int COMES_BACK_AFTER = 3;

	/** With a limit, a target that was just reached is shown first for this long. */
	private static final long REACHED_FIRST_FOR = 60_000;

	/** Skills keep their order while their XP/hr is within this factor of the highest in their group. */
	private static final double CLEARLY_AHEAD = 1.1;

	private static class Shown
	{
		/** When it was last trained, added, given a target or shown at login. */
		private long usedAt;
		private boolean added;
		private long addedAt;
		/** Shown when the player logged in, and not trained since. */
		private boolean waiting;
		private Target reached;
	}

	private final Map<Skill, Shown> shown = new LinkedHashMap<>();
	/** Includes skills that aren't shown, so one that comes back keeps its real idle time. */
	private final Map<Skill, Long> lastXpAt = new EnumMap<>(Skill.class);
	/** Skills that gained XP since the last start or reset. Restoring a skill doesn't add it. */
	private final Set<Skill> trained = EnumSet.noneOf(Skill.class);
	/** When each skill last reached a target, including skills that aren't on the canvas. */
	private final Map<Skill, Long> reachedAt = new EnumMap<>(Skill.class);
	/** Skills the player added. One that isn't shown, such as after a reset, comes back once it's trained. */
	private final Set<Skill> wanted = EnumSet.noneOf(Skill.class);
	private final Set<Skill> removed = EnumSet.noneOf(Skill.class);
	/** Skills that were reset and not trained, added or given a target since. */
	private final Set<Skill> reset = EnumSet.noneOf(Skill.class);
	/** When each skill that was removed for now was removed or last trained. */
	private Map<Skill, Long> removedAt = new EnumMap<>(Skill.class);
	private final Map<String, Map<Skill, Long>> removedAtOn = new HashMap<>();
	/** XP drops of removed skills since their break, and when the last one was. */
	private final Map<Skill, Integer> comingBack = new EnumMap<>(Skill.class);
	private final Map<Skill, Long> countedAt = new EnumMap<>(Skill.class);
	/** The order the skills were last shown in, from top to bottom. */
	private final List<Skill> order = new ArrayList<>();
	/** The skills that had room the last time the canvas was drawn, and when each was last trained. */
	private final Map<Skill, Long> places = new EnumMap<>(Skill.class);
	/** Skills that are still being trained, but not as recently as another, and their XP drops since then. */
	private final Map<Skill, Integer> behind = new EnumMap<>(Skill.class);
	/** The latest waits between XP drops, in milliseconds. */
	private final Map<Skill, Deque<Long>> waits = new EnumMap<>(Skill.class);
	private int limit;

	/** @param backAgain whether a skill the player added before is added again */
	synchronized void gained(Skill skill, boolean backAgain)
	{
		final long wait = trained.contains(skill) ? idle(skill) : 0;
		// Several drops at once are one
		if (wait >= 1000)
		{
			behind.computeIfPresent(skill, (s, drops) -> drops + 1);
			if (wait <= LONGEST_USUAL_WAIT)
			{
				final Deque<Long> latest = waits.computeIfAbsent(skill, s -> new ArrayDeque<>());
				latest.add(wait);
				if (latest.size() > USUAL_WAITS)
				{
					latest.remove();
				}
			}
		}
		restored(skill);
		trained.add(skill);
		reset.remove(skill);
		if (!removed.contains(skill))
		{
			final Shown state = shown.computeIfAbsent(skill, s -> new Shown());
			state.usedAt = System.currentTimeMillis();
			state.added |= backAgain && wanted.contains(skill);
			state.waiting = false;
		}
	}

	/** Starts the idle time from now. Also used for restored skills, because the time of their last XP isn't saved. */
	synchronized void restored(Skill skill)
	{
		lastXpAt.put(skill, System.currentTimeMillis());
	}

	/** Called when the player adds a skill, so it isn't removed for lack of XP. */
	synchronized void add(Skill skill)
	{
		putBack(skill);
		shown.get(skill).added = true;
		shown.get(skill).addedAt = System.currentTimeMillis();
		wanted.add(skill);
	}

	/** Called when leaving Classic, where a skill the player added doesn't come back by itself after a reset. */
	synchronized void addWanted()
	{
		shown.forEach((skill, state) -> state.added |= wanted.contains(skill));
	}

	/** Called for a skill the player added in an earlier session. */
	synchronized void addOnceTrained(Skill skill)
	{
		wanted.add(skill);
	}

	/**
	 * Called for a skill the player added, or one with a target, when they log in. One they removed stays off.
	 *
	 * @param again whether to show one that left the canvas before they logged out
	 */
	synchronized void showAtLogin(Skill skill, boolean again)
	{
		reset.remove(skill);
		if (!removed.contains(skill))
		{
			final Shown state = shown.computeIfAbsent(skill, s -> new Shown());
			if (state.usedAt == 0)
			{
				state.usedAt = System.currentTimeMillis();
				state.waiting = true;
			}
			else if (again)
			{
				state.usedAt = System.currentTimeMillis();
			}
			// In Classic it can be here without being added, after a reset.
			state.added |= wanted.contains(skill);
		}
	}

	/** Called when a skill gets a target. It isn't marked as added, so it can leave again once the target is gone. */
	synchronized void show(Skill skill)
	{
		putBack(skill);
	}

	private void putBack(Skill skill)
	{
		// It goes in the place of a skill the player removed.
		if (!places.containsKey(skill))
		{
			places.keySet().stream().filter(s -> !shown.containsKey(s)).findFirst().ifPresent(s -> places.put(skill, places.remove(s)));
		}
		forgetRemoved(skill);
		reset.remove(skill);
		final Shown state = shown.computeIfAbsent(skill, s -> new Shown());
		state.usedAt = System.currentTimeMillis();
		state.added |= wanted.contains(skill);
		state.waiting = false;
		state.reached = null;
	}

	/** Called when the player removes a skill while removed skills can come back, see {@link #comesBack}. */
	synchronized void removeForNow(Skill skill)
	{
		remove(skill);
		removedAt.put(skill, System.currentTimeMillis());
	}

	/** Called when the player removes a skill, or did in an earlier session, so more XP doesn't bring it back. */
	synchronized void remove(Skill skill)
	{
		shown.remove(skill);
		wanted.remove(skill);
		removed.add(skill);
	}

	/**
	 * Called for each XP drop, before {@link #gained}. One that wasn't removed for now, or that was before a restart, has had its break.
	 *
	 * @param can whether removed skills come back by themselves
	 * @return whether it was removed, and this drop brings it back
	 */
	synchronized boolean comesBack(Skill skill, boolean can)
	{
		if (!removed.contains(skill))
		{
			return false;
		}
		final long now = System.currentTimeMillis();
		if (removedAt.containsKey(skill) && (!can || now - removedAt.get(skill) < REMOVED_FOR))
		{
			removedAt.put(skill, now);
			return false;
		}
		if (!can)
		{
			return false;
		}
		removedAt.remove(skill);
		final int drops = !trained.contains(skill) || idle(skill) >= REMOVED_FOR ? 0 : comingBack.getOrDefault(skill, 0);
		// Several drops at once are one
		if (drops == 0 || now - countedAt.get(skill) >= 1000)
		{
			countedAt.put(skill, now);
			comingBack.put(skill, drops + 1);
		}
		if (comingBack.get(skill) < COMES_BACK_AFTER)
		{
			return false;
		}
		forgetRemoved(skill);
		return true;
	}

	/** Each account and special world has its own removed skills. Called after {@link #resetAll}. */
	synchronized void setProfile(String profile)
	{
		removedAt = removedAtOn.computeIfAbsent(profile, p -> new EnumMap<>(Skill.class));
	}

	/** Called when the plugin is turned off. */
	synchronized void forgetProfiles()
	{
		removedAtOn.clear();
	}

	private void forgetRemoved(Skill skill)
	{
		removed.remove(skill);
		removedAt.remove(skill);
		comingBack.remove(skill);
	}

	/** Whether it was reset and not trained, added or given a target since. */
	synchronized boolean isReset(Skill skill)
	{
		return reset.contains(skill);
	}

	/** Takes a skill off until it's trained again. One the player removed stays off. */
	synchronized void reset(Skill skill)
	{
		reset.add(skill);
		shown.remove(skill);
		lastXpAt.remove(skill);
		trained.remove(skill);
		reachedAt.remove(skill);
		waits.remove(skill);
	}

	synchronized void resetAll()
	{
		shown.clear();
		lastXpAt.clear();
		trained.clear();
		reachedAt.clear();
		wanted.clear();
		removed.clear();
		reset.clear();
		removedAt = new EnumMap<>(Skill.class);
		comingBack.clear();
		order.clear();
		places.clear();
		behind.clear();
		waits.clear();
	}

	/** Called when a target is cleared, so the box stops saying it was reached. */
	synchronized void forgetReached(Skill skill)
	{
		reachedAt.remove(skill);
		if (shown.containsKey(skill))
		{
			shown.get(skill).reached = null;
		}
	}

	/** Whether it's on the canvas because it reached a target. It stays for REACHED_FOR, and then for as long as it's trained. */
	synchronized boolean hasReached(Skill skill)
	{
		return shown.containsKey(skill) && shown.get(skill).reached != null;
	}

	/** Lets go of skills that reached a target a while ago and aren't being trained any more. */
	synchronized void forgetStopped(Predicate<Skill> isTraining)
	{
		shown.keySet().stream().filter(skill -> hasReached(skill) && !hasJustReached(skill) && !isTraining.test(skill)).forEach(this::forgetReached);
	}

	synchronized void reached(Skill skill, Target target)
	{
		reachedAt.put(skill, System.currentTimeMillis());
		if (!removed.contains(skill))
		{
			shown.computeIfAbsent(skill, s -> new Shown()).reached = target;
		}
	}

	/**
	 * Sorts the skills being trained right now first, then the ones trained before those, then the rest. The first two have
	 * skills with a goal first. In each group the highest XP/hr is first. Two that are close together keep their order, or they'd keep swapping.
	 *
	 * @param most how many to show, or 0 for all
	 * @param hideAfter see {@link #isStopped}
	 */
	synchronized List<CanvasRow> fit(List<CanvasRow> rows, int most, long hideAfter)
	{
		findBehind(rows);
		final List<CanvasRow> left = new ArrayList<>(rows);
		// A skill that wasn't shown before starts at the bottom.
		left.sort(Comparator.comparingInt(row -> order.contains(row.getSkill()) ? order.indexOf(row.getSkill()) : order.size()));
		final List<CanvasRow> sorted = new ArrayList<>();
		while (!left.isEmpty())
		{
			final int group = left.stream().mapToInt(this::group).min().orElse(0);
			final int highest = left.stream().filter(row -> group(row) == group).mapToInt(CanvasRow::getXpPerHour).max().orElse(0);
			final CanvasRow next = left.stream()
				.filter(row -> group(row) == group && row.getXpPerHour() * CLEARLY_AHEAD >= highest).findFirst().orElse(left.get(0));
			left.remove(next);
			sorted.add(next);
		}
		order.clear();
		sorted.forEach(row -> order.add(row.getSkill()));

		if (most != limit)
		{
			limit = most;
			giveUpEmptyPlaces();
		}
		// A skill the player removed or reset keeps its place empty, so that alone never brings in another skill. So does one that
		// stopped, until another is trained, added or given a target after it left.
		final long latest = sorted.stream().map(CanvasRow::getSkill).filter(skill -> shown.containsKey(skill) && !places.containsKey(skill))
			.mapToLong(skill -> shown.get(skill).usedAt).max().orElse(0);
		final List<Skill> candidates = places.keySet().stream()
			.filter(skill -> !shown.containsKey(skill) || isStopped(skill, hideAfter) && latest < shown.get(skill).usedAt + hideAfter).collect(Collectors.toList());
		sorted.stream().map(CanvasRow::getSkill).filter(skill -> !candidates.contains(skill)).forEach(candidates::add);
		candidates.sort(Comparator.comparingLong(this::placeOrder).reversed());
		final Map<Skill, Long> kept = new EnumMap<>(Skill.class);
		candidates.stream().limit(most <= 0 ? candidates.size() : most).forEach(skill -> kept.put(skill, lastTrained(skill)));
		places.clear();
		places.putAll(kept);
		return sorted.stream().filter(row -> places.containsKey(row.getSkill())).collect(Collectors.toList());
	}

	/** Lets other skills have the places of skills the player removed or reset. */
	synchronized void giveUpEmptyPlaces()
	{
		places.keySet().retainAll(shown.keySet());
	}

	/** The most recently trained or added skill is highest. */
	private long placeOrder(Skill skill)
	{
		if (getReached(skill) != null && System.currentTimeMillis() - reachedAt.get(skill) <= REACHED_FIRST_FOR)
		{
			// The latest one first.
			return Long.MAX_VALUE / 2 + reachedAt.get(skill);
		}
		final Shown state = shown.get(skill);
		if (state != null && System.currentTimeMillis() - state.addedAt <= KEEPS_PLACE_FOR)
		{
			// Adding a skill always shows it, even when there's no room.
			return Long.MAX_VALUE / 2 + state.addedAt;
		}
		return lastTrained(skill) + (places.containsKey(skill) ? KEEPS_PLACE_FOR : 0) - (skill == Skill.HITPOINTS ? 2 * KEEPS_PLACE_FOR : 0);
	}

	private long lastTrained(Skill skill)
	{
		final long addedAt = shown.containsKey(skill) ? shown.get(skill).addedAt : 0;
		return Math.max(Math.max(trained.contains(skill) ? lastXpAt.getOrDefault(skill, 0L) : 0, addedAt), places.getOrDefault(skill, 0L));
	}

	private void findBehind(List<CanvasRow> rows)
	{
		final Set<Skill> training = EnumSet.noneOf(Skill.class);
		rows.stream().filter(this::isTraining).map(CanvasRow::getSkill).forEach(training::add);
		behind.keySet().retainAll(training);
		behind.values().removeIf(drops -> drops >= CATCHES_UP_AFTER);
		if (behind.keySet().equals(training))
		{
			behind.clear();
		}
		final long latest = training.stream().filter(skill -> !behind.containsKey(skill)).mapToLong(this::lastXp).max().orElse(0);
		training.stream().filter(skill -> !behind.containsKey(skill) && lastXp(skill) + usualWait(skill) < latest).forEach(skill -> behind.put(skill, 0));
	}

	private long usualWait(Skill skill)
	{
		final long longest = waits.getOrDefault(skill, new ArrayDeque<>()).stream().mapToLong(wait -> wait).max().orElse(0);
		return Math.max(FALLS_BEHIND_AFTER, 2 * longest);
	}

	private long lastXp(Skill skill)
	{
		return lastXpAt.getOrDefault(skill, 0L);
	}

	private int group(CanvasRow row)
	{
		return !isTraining(row) ? 4 : (behind.containsKey(row.getSkill()) ? 2 : 0) + (row.isGoal() || row.isReached() ? 0 : 1);
	}

	synchronized boolean isTraining(CanvasRow row)
	{
		// A skill can have a target without being trained, so check that it has gained XP.
		return reachedAt(row.getSkill()) > 0
			|| !row.isReached() && !row.isResting() && row.getXpGained() > 0 && idle(row.getSkill()) < LEAVES_AFTER;
	}

	/** When it reached the target its box still shows as reached, or 0. */
	private long reachedAt(Skill skill)
	{
		return getReached(skill) == null ? 0 : reachedAt.get(skill);
	}

	synchronized boolean isRemoved(Skill skill)
	{
		return removed.contains(skill);
	}

	synchronized boolean isWanted(Skill skill)
	{
		return wanted.contains(skill);
	}

	/** Whether it was shown because the player logged in, and hasn't been trained since. */
	synchronized boolean isWaiting(Skill skill)
	{
		return shown.containsKey(skill) && shown.get(skill).waiting;
	}

	synchronized boolean isAdded(Skill skill)
	{
		return shown.containsKey(skill) && shown.get(skill).added;
	}

	/** Whether it's on the canvas. With a limit, that's whether it had room the last time the canvas was drawn. */
	synchronized boolean isShown(Skill skill, int most)
	{
		return shown.containsKey(skill) && (most <= 0 || places.containsKey(skill));
	}

	/**
	 * Whether the player stopped training it, so it's hidden until its next XP. One that just reached its target isn't.
	 *
	 * @param after how many milliseconds without XP that takes, or 0 for never
	 */
	synchronized boolean isStopped(Skill skill, long after)
	{
		return after > 0 && getReached(skill) == null
			&& (!shown.containsKey(skill) || System.currentTimeMillis() - shown.get(skill).usedAt >= after);
	}

	/** @param isPicked whether the canvas may show it. One it doesn't show never takes another's place. */
	synchronized List<Skill> get(Predicate<Skill> hasGoal, Predicate<Skill> isPicked)
	{
		final long latest = shown.keySet().stream().filter(isPicked).mapToLong(s -> lastXpAt.getOrDefault(s, 0L)).max().orElse(0);
		final List<Skill> old = shown.entrySet().stream()
			.filter(e -> !e.getValue().added && latest - e.getValue().usedAt > LEAVES_AFTER && !hasGoal.test(e.getKey())).map(Map.Entry::getKey).collect(Collectors.toList());
		shown.keySet().removeAll(old);
		places.keySet().removeAll(old);
		return new ArrayList<>(shown.keySet());
	}

	/** Whether gaining XP now means training has just started, because it's the first XP since a restart or for this many milliseconds. */
	synchronized boolean isStarting(Skill skill, long after)
	{
		return !trained.contains(skill) || idle(skill) >= after;
	}

	/** Milliseconds since its last XP, or 0 when it has none. */
	synchronized long idle(Skill skill)
	{
		return lastXpAt.containsKey(skill) ? System.currentTimeMillis() - lastXpAt.get(skill) : 0;
	}

	/** Whether it reached a target within REACHED_FOR, on the canvas or not. */
	synchronized boolean hasJustReached(Skill skill)
	{
		return reachedAt.containsKey(skill) && System.currentTimeMillis() - reachedAt.get(skill) <= REACHED_FOR;
	}

	/** The skills whose target was reached longer than REACHED_FOR ago. Each one is only returned once. */
	synchronized List<Skill> takeOldReached()
	{
		final List<Skill> old = reachedAt.keySet().stream().filter(skill -> !hasJustReached(skill)).collect(Collectors.toList());
		reachedAt.keySet().removeAll(old);
		return old;
	}

	/** The target its canvas box shows as reached, or null. */
	synchronized Target getReached(Skill skill)
	{
		final Shown state = shown.get(skill);
		return state == null || !hasJustReached(skill) ? null : state.reached;
	}
}
