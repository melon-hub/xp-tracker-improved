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
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.stream.IntStream;

/**
 * XP per hour since the player last changed what they're doing, worked out at each XP drop. RuneLite's is an average
 * since the last reset, so after a change of method it can take hours to show the new speed.
 */
class RecentRate
{
	private static final long MINUTE = 60_000;
	/** A longer wait between two XP drops was a break. This much of it still counts, as some XP comes this rarely. */
	private static final long LONGEST_WAIT = 10 * MINUTE;
	/** With fewer drops than this between two breaks, waiting is how it's trained, like bird houses, and all of it counts. */
	private static final int FEW_DROPS = 10;
	/** A wait longer than this isn't a slow way to bank, so it says nothing about the method. */
	private static final long LONGEST_TRIP = 4 * MINUTE;
	/** The average never goes back further than this. Any shorter, and a few breaks are most of it. */
	private static final long LONGEST_AVERAGE = 120 * MINUTE;
	/** How far back changes and rewards are looked for. */
	private static final long LONGEST = 90 * MINUTE;
	/** A player who changed this many times in the last three hours keeps swapping, so all of it counts, unless this is new. */
	private static final int SWAPS = 3;
	private static final long SWAPS_WITHIN = 180 * MINUTE;
	/** Changes this close together are one. */
	private static final long SAME_SWAP = 10 * MINUTE;
	/** One drop worth more than this long, and this many usual drops, is a lamp or a quest, unless another like it follows. */
	private static final int REWARD_MINUTES = 3;
	private static final int REWARD_DROPS = 5;
	/** A round can take longer than the last one, or start after a walk to the bank. */
	private static final long LATE_REWARD = 5 * MINUTE;
	/** Big drops this close together are the lamps of one quest. */
	private static final long SAME_QUEST = 2 * MINUTE;
	/** Too early to tell what a normal drop is before this many. */
	private static final int FIRST_DROPS = 10;
	/** How much faster or slower a new method has to be. */
	private static final double CHANGE = 1.3;
	/** How many standard errors apart two averages have to be, so that a lucky streak isn't a change. */
	private static final double CERTAIN = 4;
	/** The least minutes or blocks on both sides of a change. */
	private static final int LEAST = 3;
	/** The spread between minutes is taken as at least this part of the average. */
	private static final double LEAST_SPREAD = 0.1;

	/** The totals just after an XP drop, and the one after it. */
	private static class Point
	{
		private long time;
		private int xp;
		private int drops;
		private Point next;
	}

	/** XP in stretches of about the same length, to compare the newest few with the ones before. */
	private static class Stretches
	{
		private final long length;
		private final int most;
		private final int newest;
		private final List<Double> speeds = new ArrayList<>();
		private final List<Point> starts = new ArrayList<>();
		private Point start;
		private long time;
		private int xp;

		private Stretches(int minutes, int newest, Point start)
		{
			length = minutes * MINUTE;
			most = (int) (LONGEST / length);
			this.newest = newest;
			this.start = start;
		}

		private void clear(Point start)
		{
			speeds.clear();
			starts.clear();
			this.start = start;
		}

		private void forgetFirst(int count)
		{
			speeds.subList(0, count).clear();
			starts.subList(0, count).clear();
		}

		private void add(long time, int xp)
		{
			this.time += time;
			this.xp += xp;
		}

		private boolean isFull()
		{
			return time >= length;
		}

		/** Null, or where the player changed what they're doing. */
		private Point finish(Point now)
		{
			speeds.add((double) xp / time);
			starts.add(start);
			start = now;
			time = 0;
			xp = 0;
			forgetFirst(Math.max(0, speeds.size() - most));
			final int after = findChange();
			if (after == 0)
			{
				return null;
			}
			forgetFirst(speeds.size() - after);
			return starts.get(0);
		}

		/** How many of the newest are clearly faster or slower than the rest, or 0. */
		private int findChange()
		{
			final int size = speeds.size();
			int found = 0;
			double furthest = CERTAIN;
			for (int after = LEAST; after <= Math.min(newest, size - LEAST); after++)
			{
				final List<Double> old = speeds.subList(0, size - after);
				final List<Double> recent = speeds.subList(size - after, size);
				final double oldSpeed = average(old);
				final double newSpeed = average(recent);
				final double slowest = Math.min(oldSpeed, newSpeed);
				if (Math.max(oldSpeed, newSpeed) < CHANGE * slowest || !isWithoutOne(oldSpeed, recent, newSpeed))
				{
					continue;
				}
				final double spread = Math.max((squares(old, oldSpeed) + squares(recent, newSpeed)) / (size - 2), Math.pow(LEAST_SPREAD * slowest, 2));
				final double apart = Math.abs(oldSpeed - newSpeed) / Math.sqrt(spread * (1.0 / old.size() + 1.0 / after));
				if (apart > furthest)
				{
					furthest = apart;
					found = after;
				}
			}
			return found;
		}

		/** Whether they're still that far apart without the oddest new one, which can be a minute with a break in it. */
		private static boolean isWithoutOne(double oldSpeed, List<Double> recent, double newSpeed)
		{
			final boolean faster = newSpeed > oldSpeed;
			final double oddest = faster ? Collections.max(recent) : Collections.min(recent);
			final double rest = (newSpeed * recent.size() - oddest) / (recent.size() - 1);
			return faster ? rest >= CHANGE * oldSpeed : rest * CHANGE <= oldSpeed;
		}

		private static double average(List<Double> speeds)
		{
			return speeds.stream().mapToDouble(s -> s).average().orElse(0);
		}

		private static double squares(List<Double> speeds, double average)
		{
			return speeds.stream().mapToDouble(s -> (s - average) * (s - average)).sum();
		}
	}

	/** How many numbers are saved for a minute. */
	private static final int NUMBERS = 7;

	/** The skill's training time at the last drop, or -1 before the first. */
	private long lastDrop = -1;
	private int dropsSinceBreak = FEW_DROPS;
	private Point latest = new Point();
	/** The first of the last three hours. */
	private Point oldest = latest;
	/** Where the average starts, unless the player keeps swapping or gets big rewards. */
	private Point start = latest;
	/** Waits count for a minute at most here, so banking and breaks don't look like another method. */
	private final Stretches active = new Stretches(1, 20, latest);
	/** Notices when only the banking or waiting changes. */
	private final Stretches blocks = new Stretches(5, 8, latest);
	private final Deque<Point> changes = new ArrayDeque<>();

	/** A big drop that's left out until another like it follows. */
	private Point leftOut;
	private int leftOutXp;
	private int leftOutDrops;
	/** When the first of the big drops close together came. */
	private long leftOutSince;
	private int timesLeftOut;
	private Point lastReward;
	private Point rewardBefore;

	/** What's saved of the last three hours, a minute or so at a time. The last one is still filling up. */
	private final Deque<Minute> minutes = new ConcurrentLinkedDeque<>();
	private long minutesTime;
	private boolean isMinuteOver;

	/** One minute of XP drops, or more when there was a longer wait in it. */
	private static class Minute
	{
		private long activeTime;
		private long time;
		private int xp;
		private int drops;
		private int leftOut;
		private int leftOutDrops;
		private int rewarded;
	}

	/**
	 * @param skillTime how long the skill has been trained for, which stands still while it's paused
	 * @return false for a one-off reward, which is left out
	 */
	boolean add(int xp, long skillTime)
	{
		if (lastDrop >= 0)
		{
			// The first drop only starts the clock, as nobody knows how long it took
			final long wait = Math.max(0, skillTime - lastDrop);
			final long time = dropsSinceBreak < FEW_DROPS ? wait : Math.min(wait, LONGEST_WAIT);
			final Point now = after(time, 1);
			final boolean big = isBig(xp, now);
			if (big)
			{
				if (!getsRewards(now) && !isAnother(xp, now))
				{
					if (leftOut != latest)
					{
						leaveOut();
					}
					leftOutXp += xp;
					leftOutDrops++;
					fillingMinute().leftOut += xp;
					fillingMinute().leftOutDrops++;
					// As if it didn't happen, so the wait before it counts towards the next drop
					return false;
				}
				if (!getsRewards(now))
				{
					// The first one was for what came before it
					xp += leftOutXp - leftOutXp / leftOutDrops;
					now.drops += leftOutDrops - 1;
				}
				rewarded(now);
			}
			add(Math.min(wait, MINUTE), time, xp, now);
			if (big)
			{
				minutes.peekLast().rewarded = 1;
			}
		}
		lastDrop = skillTime;
		return true;
	}

	private Point after(long time, int drops)
	{
		final Point point = new Point();
		point.time = latest.time + time;
		point.drops = latest.drops + drops;
		return point;
	}

	private void add(long activeTime, long time, int xp, Point now)
	{
		final boolean wasBreak = time - activeTime >= LONGEST_WAIT - MINUTE;
		// The average can start from a lamp or a break, so a saved minute ends there
		isMinuteOver |= wasBreak || !minutes.isEmpty() && minutes.peekLast().leftOutDrops > 0;
		remember(activeTime, time, xp, now.drops - latest.drops);
		isMinuteOver = wasBreak;
		dropsSinceBreak = wasBreak ? 0 : dropsSinceBreak + now.drops - latest.drops;
		now.xp = latest.xp + xp;
		latest.next = now;
		latest = now;

		active.add(activeTime, xp);
		blocks.add(time > LONGEST_TRIP ? activeTime : time, xp);
		if (active.isFull())
		{
			isMinuteOver = true;
			changed(active.finish(now));
			// Only at the end of a minute, as that's what's saved, so it's the same after a restart
			if (blocks.isFull())
			{
				changed(blocks.finish(now));
			}
		}

		if (!isLately(leftOut, now))
		{
			leftOut = null;
		}
		if (!isLately(lastReward, now))
		{
			lastReward = null;
			rewardBefore = null;
		}
		start = skipTo(start, LONGEST_AVERAGE);
		oldest = skipTo(oldest, SWAPS_WITHIN);
		while (!changes.isEmpty() && now.time - changes.peekFirst().time > SWAPS_WITHIN)
		{
			changes.removeFirst();
		}
	}

	private void remember(long activeTime, long time, int xp, int drops)
	{
		final Minute minute = fillingMinute();
		minute.activeTime += activeTime;
		minute.time += time;
		minute.xp += xp;
		minute.drops += drops;
		minutesTime += time;
		while (minutesTime - minutes.peekFirst().time > SWAPS_WITHIN)
		{
			minutesTime -= minutes.removeFirst().time;
		}
	}

	private Minute fillingMinute()
	{
		if (minutes.isEmpty() || isMinuteOver)
		{
			minutes.addLast(new Minute());
			isMinuteOver = false;
		}
		return minutes.peekLast();
	}

	/** Seven numbers a minute: seconds without the long waits, seconds, XP, drops, the XP and drops of lamps and quests that were left out, and 1 when a big reward counts. */
	int[] save()
	{
		return minutes.stream().flatMapToInt(m -> IntStream.of(seconds(m.activeTime), seconds(m.time), m.xp, m.drops, m.leftOut, m.leftOutDrops, m.rewarded)).toArray();
	}

	private static int seconds(long time)
	{
		return (int) Math.round(time / 1000.0);
	}

	/** Goes through the saved minutes again, as if each was one drop. */
	void restore(int[] saved, long skillTime)
	{
		if (saved == null || saved.length % NUMBERS != 0 || IntStream.of(saved).anyMatch(n -> n < 0))
		{
			// From before this was saved, or damaged. It starts over, and the rest of the session is still good.
			return;
		}
		for (int i = 0; i < saved.length; i += NUMBERS)
		{
			final Point now = after(saved[i + 1] * 1000L, saved[i + 3]);
			if (saved[i + 6] == 1)
			{
				rewarded(now);
			}
			add(saved[i] * 1000L, saved[i + 1] * 1000L, saved[i + 2], now);
			minutes.peekLast().rewarded = saved[i + 6];
			if (saved[i + 5] > 0)
			{
				leaveOut();
				leftOutXp = saved[i + 4];
				leftOutDrops = saved[i + 5];
				minutes.peekLast().leftOut = leftOutXp;
				minutes.peekLast().leftOutDrops = leftOutDrops;
			}
			lastDrop = skillTime;
		}
	}

	private Point skipTo(Point from, long within)
	{
		while (from.next != null && from.next != latest && latest.time - from.next.time >= within)
		{
			from = from.next;
		}
		return from;
	}

	/** Whether one drop is worth so much that it's a lamp, a quest or the reward at the end of a round. */
	private boolean isBig(int xp, Point now)
	{
		final double usual = Math.max(1, latest.xp - start.xp);
		// After a long wait it can be what the wait was for
		return now.drops >= FIRST_DROPS && xp * (double) (now.time - start.time) > (now.time - latest.time + REWARD_MINUTES * MINUTE) * usual
			&& xp * (double) (now.drops - start.drops) > REWARD_DROPS * usual;
	}

	private void leaveOut()
	{
		if (!isLately(leftOut, latest))
		{
			timesLeftOut = 0;
		}
		if (timesLeftOut == 0 || latest.time - leftOutSince >= SAME_QUEST)
		{
			timesLeftOut++;
			leftOutSince = latest.time;
		}
		leftOut = latest;
		leftOutXp = 0;
		leftOutDrops = 0;
	}

	/** Whether it's like the one that was left out, or the third one, so big drops are how this skill is trained. */
	private boolean isAnother(int xp, Point now)
	{
		return isLately(leftOut, now) && now.time - leftOutSince >= SAME_QUEST
			&& (timesLeftOut > 1 || xp * 2.0 * leftOutDrops >= leftOutXp && xp * (double) leftOutDrops <= leftOutXp * 2.0);
	}

	private void rewarded(Point now)
	{
		if (!getsRewards(now) && leftOut != null)
		{
			// What came before says nothing about training for rewards, so the average starts here and nothing is compared with it
			if (leftOut.drops > start.drops)
			{
				start = leftOut;
			}
			lastReward = leftOut;
			leftOut = null;
			active.clear(now);
			blocks.clear(now);
		}
		rewardBefore = lastReward;
		lastReward = now;
	}

	private boolean getsRewards(Point now)
	{
		return isLately(lastReward, now);
	}

	private static boolean isLately(Point reward, Point now)
	{
		return reward != null && now.time - reward.time < LONGEST;
	}

	private void changed(Point at)
	{
		if (at == null)
		{
			return;
		}
		at = skipBreak(at);
		if (at.drops > start.drops)
		{
			start = at;
		}
		if (!changes.isEmpty() && start.time - changes.peekLast().time < SAME_SWAP)
		{
			changes.removeLast();
		}
		changes.addLast(start);
	}

	/** A break in the first minute of a new method came before it. */
	private static Point skipBreak(Point from)
	{
		for (Point point = from; point.next != null && point.time - from.time < MINUTE; point = point.next)
		{
			if (point.next.time - point.time > LONGEST_TRIP)
			{
				return point.next;
			}
		}
		return from;
	}

	/** Whether they're faster or slower now than with anything they did in the last three hours, so it's not something they swap back to. */
	private boolean isNew()
	{
		double slowest = Double.MAX_VALUE;
		double fastest = 0;
		Point from = oldest;
		for (Point change : changes)
		{
			if (change.time > from.time)
			{
				slowest = Math.min(slowest, speed(from, change));
				fastest = Math.max(fastest, speed(from, change));
			}
			from = change;
		}
		final double now = speed(from, latest);
		return now > fastest * CHANGE || now * CHANGE < slowest;
	}

	private static double speed(Point from, Point to)
	{
		return (double) (to.xp - from.xp) / (to.time - from.time);
	}

	private Point from()
	{
		Point from = changes.size() >= SWAPS && !isNew() ? oldest : start;
		// From just after a big reward up to the latest one, so it covers whole rounds
		if (getsRewards(latest) && rewardBefore != null && rewardBefore.drops < from.drops)
		{
			// Long after the next one was due, they're training another way
			from = latest.time - lastReward.time < 2 * (lastReward.time - rewardBefore.time) + LATE_REWARD ? rewardBefore
				: lastReward.drops < from.drops ? from : lastReward;
		}
		return from;
	}

	/** False in the first minute, when there's too little to go by. */
	boolean isReady()
	{
		return getSeconds() >= 60 && getXp() > 0;
	}

	int getXp()
	{
		return latest.xp - from().xp;
	}

	int getDrops()
	{
		return latest.drops - from().drops;
	}

	/** Also the ones from before a change or a reward. */
	int getAllDrops()
	{
		return latest.drops;
	}

	long getSeconds()
	{
		return (latest.time - from().time) / 1000;
	}
}
