/*
 * Copyright (c) 2017, Cameron <moberg@tuta.io>
 * Copyright (c) 2018, Levi <me@levischuck.com>
 * Copyright (c) 2020, Anthony <https://github.com/while-loop>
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

import java.util.Arrays;
import lombok.Getter;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Experience;

@Slf4j
class XpStateSingle
{
	private int actions = 0;
	private int actionsSinceReset = 0;
	private boolean actionsHistoryInitialized = false;
	private final int[] actionExps = new int[10];
	private int actionExpIndex = 0;

	@Getter
	@Setter
	private long startXp;

	@Getter
	private int xpGainedSinceReset = 0;

	private int xpGainedBeforeReset = 0;

	// how long the skill has been trained for in ms
	@Setter
	private long skillTime = 0;
	// the last time the skill xp changed in ms
	@Getter
	private long lastChangeMillis;

	private int startLevelExp = 0;
	private int endLevelExp = 0;

	@Getter
	@Setter
	private boolean compactView;

	/** Null unless Agility is trained on a course. */
	@Getter
	@Setter
	private AgilityLaps laps;

	/** Null when the XP/hr is an average since the last reset, like RuneLite's. */
	private RecentRate recent;

	/** The XP/hr since coming back from a break. It takes over once it's clear that this is training, so a teleport or a bird house run doesn't. */
	private RecentRate sinceBreak;
	/** Whether that one is for the first training after a reset or a start, and not for a break. */
	private boolean isFirst;
	private static final int TRAINING_DROPS = 10;
	private static final int TRAINING_SECONDS = 5 * 60;
	/** A longer wait before that is a walk to where they train, such as after a teleport. */
	private static final long LONGEST_WALK = 60_000;
	/** After this many drops they're training, and a walk is part of it. */
	private static final int TRIP_DROPS = 5;
	/** Since the last XP, also while it was paused by itself. */
	private long wait;
	private boolean stopped;
	/** When the player clicked Unpause after pausing it by hand, which isn't coming back from a break. */
	private long unpausedAt;

	/** These carry on when the XP/hr starts again. */
	private int sessionXp;
	@Setter
	private long sessionTime;

	XpStateSingle(long startXp)
	{
		this.startXp = startXp;
	}

	XpStateSingle(long startXp, RecentRate recent)
	{
		this(startXp);
		this.recent = recent;
	}

	long getCurrentXp()
	{
		return startXp + getTotalXpGained();
	}

	int getTotalXpGained()
	{
		return xpGainedBeforeReset + xpGainedSinceReset;
	}

	private int getActionsHr()
	{
		return toHourly(isRecent() ? recent.getDrops() : actionsSinceReset);
	}

	private int toHourly(int value)
	{
		return (int) ((1.0 / (getTimeElapsedInSeconds() / 3600.0)) * value);
	}

	private boolean isRecent()
	{
		return recent != null && recent.isReady();
	}

	/** The XP that was gained in {@link #getTimeElapsedInSeconds}. */
	private int getRateXp()
	{
		return isRecent() ? recent.getXp() : xpGainedSinceReset;
	}

	private long getTimeElapsedInSeconds()
	{
		if (isRecent())
		{
			return recent.getSeconds();
		}

		// If the skill started just now, we can divide by near zero, this results in odd behavior.
		// To prevent that, pretend the skill has been active for a minute (60 seconds)
		// This will create a lower estimate for the first minute,
		// but it isn't ridiculous like saying 2 billion XP per hour.
		return Math.max(60, skillTime / 1000);
	}

	private int getXpRemaining()
	{
		return endLevelExp - (int) getCurrentXp();
	}

	private int getActionsRemaining()
	{
		if (actionsHistoryInitialized)
		{
			long xpRemaining = getXpRemaining() * actionExps.length;
			long totalActionXp = 0;

			for (int actionXp : actionExps)
			{
				totalActionXp += actionXp;
			}

			// Let's not divide by zero (or negative)
			if (totalActionXp > 0)
			{
				// Make sure to account for the very last action at the end
				long remainder = xpRemaining % totalActionXp;
				long quotient = xpRemaining / totalActionXp;
				return Math.toIntExact(quotient + (remainder > 0 ? 1 : 0));
			}
		}

		return Integer.MAX_VALUE;
	}

	private double getSkillProgress()
	{
		double xpGained = getCurrentXp() - startLevelExp;
		double xpGoal = endLevelExp - startLevelExp;
		// Divide last, because 57 of 100 comes out just under 57 otherwise.
		return xpGained * 100 / xpGoal;
	}

	private long getSecondsTillLevel()
	{
		long seconds = getTimeElapsedInSeconds();
		int xpGained = getRateXp();

		if (seconds <= 0 || xpGained <= 0)
		{
			return -1;
		}

		// formula is xpRemaining / xpPerSecond
		// xpPerSecond being xpGained / seconds
		// This can be simplified so division is only done once and we can work in whole numbers!
		return (getXpRemaining() * seconds) / xpGained;
	}

	private String getTimeTillLevel(XpGoalTimeType goalTimeType)
	{
		long remainingSeconds = getSecondsTillLevel();
		if (remainingSeconds < 0)
		{
			return "\u221e";
		}

		final long seconds = remainingSeconds % 60;
		final long minutes = remainingSeconds / 60 % 60;
		final long hours = remainingSeconds / (60 * 60);
		if (hours == 0)
		{
			return String.format("%dm %02ds", minutes, seconds);
		}
		if (hours < 24 || goalTimeType != XpGoalTimeType.DAYS)
		{
			return String.format("%dh %02dm", hours, minutes);
		}
		return String.format("%dd %dh %02dm", hours / 24, hours % 24, minutes);
	}

	int getXpHr()
	{
		return toHourly(getRateXp());
	}

	void resetPerHour()
	{
		//reset actions per hour
		actionsSinceReset = 0;

		//reset xp per hour
		xpGainedBeforeReset += xpGainedSinceReset;
		xpGainedSinceReset = 0;
		lastChangeMillis = System.currentTimeMillis();
		setSkillTime(0);
		if (laps != null)
		{
			laps.resetPerHour();
		}
		if (recent != null)
		{
			recent = new RecentRate();
			sinceBreak = null;
		}
	}

	void unpaused()
	{
		unpausedAt = System.currentTimeMillis();
	}

	/** When a break would have started, or 0. */
	long getBreakSince()
	{
		return lastChangeMillis == 0 ? 0 : Math.max(lastChangeMillis, unpausedAt);
	}

	/** Called while the player has stopped training. */
	void stopped()
	{
		stopped = true;
	}

	private void updateRecent(int xp)
	{
		if (stopped)
		{
			sinceBreak = new RecentRate();
			isFirst = false;
			stopped = false;
		}
		else if (wait > LONGEST_WALK)
		{
			if ((sinceBreak == null || isFirst) && recent.getAllDrops() < TRIP_DROPS)
			{
				// The first few drops can also be a quest's reward or a lamp, minutes before they start training.
				sinceBreak = new RecentRate();
				isFirst = true;
			}
			else if (sinceBreak != null && sinceBreak.getAllDrops() < TRIP_DROPS)
			{
				// When the first ones all came minutes apart, that's how it's trained.
				sinceBreak = isFirst ? null : new RecentRate();
			}
		}
		wait = 0;
		// The average from before the break knows better what's a one-off reward
		if (recent.add(xp, skillTime) && sinceBreak != null)
		{
			sinceBreak.add(xp, skillTime);
			if (sinceBreak.isReady() && (sinceBreak.getDrops() >= TRAINING_DROPS || sinceBreak.getSeconds() >= TRAINING_SECONDS))
			{
				recent = sinceBreak;
				sinceBreak = null;
			}
		}
	}

	private int getSessionXpHr()
	{
		return (int) (sessionXp * 3600.0 / Math.max(60, sessionTime / 1000));
	}

	void finishLap(Courses course, Client client)
	{
		if (laps == null || laps.getCourse() != course)
		{
			laps = new AgilityLaps(course);
		}
		laps.finish(client, skillTime);
	}

	boolean update(long currentXp)
	{
		if (startXp == -1)
		{
			log.warn("Attempted to update skill state {} but was not initialized with current xp", this);
			return false;
		}

		long originalXp = getTotalXpGained() + startXp;
		int actionExp = (int) (currentXp - originalXp);

		// No experience gained
		if (actionExp == 0)
		{
			return false;
		}

		sessionXp += actionExp;

		if (actionsHistoryInitialized)
		{
			actionExps[actionExpIndex] = actionExp;
		}
		else
		{
			// populate all values in our action history array with this first value that we see
			// so the average value of our action history starts out as this first value we see
			Arrays.fill(actionExps, actionExp);
			actionsHistoryInitialized = true;
		}

		actionExpIndex = (actionExpIndex + 1) % actionExps.length;
		actions++;
		actionsSinceReset++;

		// Calculate experience gained
		xpGainedSinceReset = (int) (currentXp - (startXp + xpGainedBeforeReset));
		lastChangeMillis = System.currentTimeMillis();
		if (recent != null)
		{
			updateRecent(actionExp);
		}

		return true;
	}

	void updateGoals(long currentXp, int goalStartXp, int goalEndXp)
	{
		if (goalStartXp < 0 || currentXp > goalEndXp)
		{
			startLevelExp = Experience.getXpForLevel(Experience.getLevelForXp((int) currentXp));
		}
		else
		{
			startLevelExp = goalStartXp;
		}

		if (goalEndXp <= 0 || currentXp > goalEndXp)
		{
			int currentLevel = Experience.getLevelForXp((int) currentXp);
			endLevelExp = currentLevel + 1 <= Experience.MAX_VIRT_LEVEL
				? Experience.getXpForLevel(currentLevel + 1)
				: Experience.MAX_SKILL_XP;
		}
		else
		{
			endLevelExp = goalEndXp;
		}
	}

	void addWait(long delta)
	{
		wait += delta;
	}

	public void tick(long delta)
	{
		if (sessionXp > 0)
		{
			sessionTime += delta;
		}
		// Don't tick skills that have not gained XP or have been reset.
		if (xpGainedSinceReset <= 0)
		{
			return;
		}
		skillTime += delta;
	}

	XpSnapshotSingle snapshot()
	{
		return XpSnapshotSingle.builder()
			.rateXp(getRateXp())
			.rateSeconds(getTimeElapsedInSeconds())
			.startLevel(Experience.getLevelForXp(startLevelExp))
			.endLevel(Experience.getLevelForXp(endLevelExp))
			.xpGainedInSession(getTotalXpGained())
			.xpRemainingToGoal(getXpRemaining())
			.xpPerHour(getXpHr())
			.skillProgressToGoal(getSkillProgress())
			.sessionXpPerHour(getSessionXpHr())
			.lapXp(laps == null ? 0 : laps.getLapXp())
			.actionsInSession(laps == null ? actions : laps.getDone())
			.actionsRemainingToGoal(laps == null ? getActionsRemaining() : AgilityLaps.count(getXpRemaining(), laps.getLapXp()))
			.actionsPerHour(laps == null ? getActionsHr() : laps.getPerHour())
			.timeTillGoal(getTimeTillLevel(XpGoalTimeType.DAYS))
			.timeTillGoalHours(getTimeTillLevel(XpGoalTimeType.HOURS))
			.timeTillGoalShort(getTimeTillLevel(XpGoalTimeType.SHORT))
			.startGoalXp(startLevelExp)
			.endGoalXp(endLevelExp)
			.compactView(compactView)
			.build();
	}

	XpSaveSingle save()
	{
		XpSaveSingle save = new XpSaveSingle();
		save.startXp = startXp;
		save.xpGainedBeforeReset = xpGainedBeforeReset;
		save.xpGainedSinceReset = xpGainedSinceReset;
		save.time = skillTime;
		save.recent = recent == null ? null : recent.save();
		save.lastXpAt = lastChangeMillis;
		save.sessionXp = sessionXp;
		save.sessionTime = sessionTime;
		return save;
	}

	void restore(XpSaveSingle save)
	{
		startXp = save.startXp;
		xpGainedBeforeReset = save.xpGainedBeforeReset;
		xpGainedSinceReset = save.xpGainedSinceReset;
		skillTime = save.time;
		if (recent != null)
		{
			recent.restore(save.recent, skillTime);
		}
		lastChangeMillis = save.lastXpAt;
		// Saves from before 1.2.1 only have what's since the last XP/hr reset.
		sessionXp = save.sessionXp > 0 ? save.sessionXp : save.xpGainedSinceReset;
		sessionTime = save.sessionXp > 0 ? save.sessionTime : save.time;
	}
}
