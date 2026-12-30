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

import com.google.common.collect.EvictingQueue;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.coords.WorldPoint;

/** Laps of one course, counted like RuneLite's Agility plugin does. */
@RequiredArgsConstructor
class AgilityLaps
{
	private static final long HOUR = 3_600_000;
	/** RuneLite's lap box is gone after this long without a lap by default, and starts again. */
	private static final long BREAK = 300_000;
	/** No course is this wide. */
	private static final int AWAY = 100;
	/** The top of the pyramid is on another part of the map. */
	private static final int PYRAMID_TOP = 12105;

	@Getter
	private final Courses course;
	private final EvictingQueue<Long> lapTimes = EvictingQueue.create(30);
	private WorldPoint end;
	@Getter
	private double lapXp;
	private long lastLapAt = -1;
	@Getter
	private int done;

	/** @param skillTime how long the skill has been trained for, which stands still while it's paused */
	void finish(Client client, long skillTime)
	{
		end = client.getLocalPlayer().getWorldLocation();
		lapXp = course.getTotalXpProvider().apply(client);
		if (course == Courses.PYRAMID)
		{
			// The bonus at the top isn't in the course's XP
			lapXp += Math.min(300 + 8 * client.getRealSkillLevel(Skill.AGILITY), 1000);
		}
		final long lapTime = skillTime - lastLapAt;
		if (lastLapAt >= 0 && lapTime > 0 && lapTime < BREAK)
		{
			lapTimes.add(lapTime);
		}
		lastLapAt = skillTime;
		done++;
	}

	void resetPerHour()
	{
		lapTimes.clear();
		lastLapAt = -1;
	}

	boolean isAway(WorldPoint player)
	{
		return player.distanceTo2D(end) > AWAY && !(course == Courses.PYRAMID && player.getRegionID() == PYRAMID_TOP);
	}

	static int count(int xp, double lapXp)
	{
		return (int) Math.ceil(Math.max(0, xp) / lapXp);
	}

	/** Integer.MAX_VALUE until there's a whole lap to go by. */
	int getPerHour()
	{
		return lapTimes.isEmpty() ? Integer.MAX_VALUE : (int) (HOUR / (lapTimes.stream().mapToLong(Long::longValue).sum() / lapTimes.size()));
	}
}
