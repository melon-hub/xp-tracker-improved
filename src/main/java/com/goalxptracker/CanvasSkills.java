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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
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
	/** A skill with no goal that the player didn't add is removed once another skill was trained this much later. The time is measured from the newest XP on the canvas instead of from now, so a break doesn't empty the box. */
	static final long LEAVES_AFTER = 10 * 60_000;
	/** How long a reached target keeps its place on the canvas. */
	static final long REACHED_FOR = 10 * 60_000;

	/** Skills keep their order while their XP/hr is within this factor of the highest in their group. */
	private static final double CLEARLY_AHEAD = 1.1;

	private static class Shown
	{
		/** When it was last trained or given a target. */
		private long usedAt;
		private boolean added;
		private Target reached;
	}

	private final Map<Skill, Shown> shown = new LinkedHashMap<>();
	/** Includes skills that aren't shown, so one that comes back keeps its real idle time. */
	private final Map<Skill, Long> lastXpAt = new EnumMap<>(Skill.class);
	/** Skills that gained XP since the last start or reset. Restoring a skill doesn't add it. */
	private final Set<Skill> trained = EnumSet.noneOf(Skill.class);
	/** When each skill last reached a target, including skills that aren't on the canvas. */
	private final Map<Skill, Long> reachedAt = new EnumMap<>(Skill.class);
	private final Set<Skill> removed = EnumSet.noneOf(Skill.class);
	/** The order the skills were last shown in, from top to bottom. */
	private final List<Skill> order = new ArrayList<>();

	synchronized void gained(Skill skill)
	{
		restored(skill);
		trained.add(skill);
		if (!removed.contains(skill))
		{
			shown.computeIfAbsent(skill, s -> new Shown()).usedAt = System.currentTimeMillis();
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
		show(skill);
		shown.get(skill).added = true;
	}

	/** Called when a skill gets a target. It isn't marked as added, so it can leave again once the target is gone. */
	synchronized void show(Skill skill)
	{
		removed.remove(skill);
		final Shown state = shown.computeIfAbsent(skill, s -> new Shown());
		state.usedAt = System.currentTimeMillis();
		state.reached = null;
	}

	/** Called when the player removes a skill, so more XP doesn't bring it back. */
	synchronized void remove(Skill skill)
	{
		shown.remove(skill);
		removed.add(skill);
	}

	/** Takes a skill off until it's trained again. One the player removed stays off. */
	synchronized void reset(Skill skill)
	{
		shown.remove(skill);
		lastXpAt.remove(skill);
		trained.remove(skill);
		reachedAt.remove(skill);
	}

	synchronized void resetAll()
	{
		shown.clear();
		lastXpAt.clear();
		trained.clear();
		reachedAt.clear();
		removed.clear();
		order.clear();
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

	synchronized void reached(Skill skill, Target target)
	{
		reachedAt.put(skill, System.currentTimeMillis());
		if (!removed.contains(skill))
		{
			shown.computeIfAbsent(skill, s -> new Shown()).reached = target;
		}
	}

	/**
	 * Sorts skills being trained with a goal first, then the others being trained, then the rest. In each group the highest
	 * XP/hr is first. Two that are close together keep their order, or they'd keep swapping.
	 *
	 * @param most how many to show, or 0 for all. Skills that just reached a target get a place first.
	 */
	synchronized List<CanvasRow> fit(List<CanvasRow> rows, int most)
	{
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

		if (most <= 0)
		{
			return sorted;
		}
		final Set<CanvasRow> fitting = sorted.stream().sorted(Comparator.comparing(row -> -reachedAt(row.getSkill()))).limit(most).collect(Collectors.toSet());
		return sorted.stream().filter(fitting::contains).collect(Collectors.toList());
	}

	private int group(CanvasRow row)
	{
		return !isTraining(row) ? 2 : row.isGoal() || row.isReached() ? 0 : 1;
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

	synchronized boolean isAdded(Skill skill)
	{
		return shown.containsKey(skill) && shown.get(skill).added;
	}

	synchronized boolean isShown(Skill skill)
	{
		return shown.containsKey(skill);
	}

	synchronized List<Skill> get(Predicate<Skill> hasGoal)
	{
		final long latest = shown.keySet().stream().mapToLong(s -> lastXpAt.getOrDefault(s, 0L)).max().orElse(0);
		shown.entrySet().removeIf(e -> !e.getValue().added && latest - e.getValue().usedAt > LEAVES_AFTER && !hasGoal.test(e.getKey()));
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
