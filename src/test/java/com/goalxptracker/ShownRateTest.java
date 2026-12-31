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

import com.goalxptracker.compare.Tracker;
import net.runelite.api.Skill;
import static net.runelite.api.Skill.FARMING;
import static net.runelite.api.Skill.FISHING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

/** Where {@link RecentRate} is shown, and what brings it back or clears it. RecentRateTest checks its numbers. */
public class ShownRateTest
{
	private static final int START = 1_000_000;
	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.settings.clear();
		tracker.xp.put(FISHING, START);
		tracker.xp.put(FARMING, START);
		tracker.launch().login().pass(1000);
	}

	/** A drop every 10 seconds. */
	private static void train(Tracker tracker, Skill skill, int minutes, int perHour)
	{
		for (int i = 0; i < minutes * 6; i++)
		{
			tracker.gain(skill, perHour / 360);
			tracker.pass(10_000);
		}
	}

	private XpSnapshotSingle snapshot(Skill skill)
	{
		return tracker.plugin.getSkillSnapshot(skill);
	}

	private void assertRate(int perHour, Skill skill)
	{
		assertEquals(perHour, snapshot(skill).getXpPerHour(), perHour * 0.05);
	}

	/** Two hours at 18K, then 20 minutes at 54K. The average of both is 23K. */
	private void changeMethod(Skill skill)
	{
		train(tracker, skill, 120, 18_000);
		assertRate(18_000, skill);
		train(tracker, skill, 20, 54_000);
	}

	@Test
	public void everythingShowsTheNewMethod()
	{
		tracker.typeTarget(FISHING, "2000000");
		changeMethod(FISHING);
		assertRate(54_000, FISHING);
		assertEquals("the actions are from the same time", 360, snapshot(FISHING).getActionsPerHour(), 10);
		final int left = 2_000_000 - tracker.xp.get(FISHING);
		final double hours = left / 54_000.0;
		assertEquals(hours, hours(snapshot(FISHING).getTimeTillGoalHours()), hours * 0.03);
		final CanvasRow row = tracker.canvasRows().get(0);
		assertRate(row.getXpPerHour(), FISHING);
		assertEquals(hours, hours(row.getTimeLeft()), hours * 0.03);
	}

	private static double hours(String time)
	{
		assertTrue(time, time.matches("\\d+h \\d+m"));
		return Integer.parseInt(time.split("h")[0]) + Integer.parseInt(time.split(" ")[1].replace("m", "")) / 60.0;
	}

	@Test
	public void theRestOfTheSessionStays()
	{
		changeMethod(FISHING);
		assertEquals(tracker.xp.get(FISHING) - START, snapshot(FISHING).getXpGainedInSession());
		assertEquals(140 * 6, snapshot(FISHING).getActionsInSession());
	}

	@Test
	public void farmingIsAnAverageSinceTheReset()
	{
		changeMethod(FARMING);
		assertRate((120 * 18_000 + 20 * 54_000) / 140, FARMING);
	}

	@Test
	public void staysTheSameWhileWaiting()
	{
		changeMethod(FISHING);
		final XpSnapshotSingle before = snapshot(FISHING);
		tracker.pass(120_000);
		final XpSnapshotSingle after = snapshot(FISHING);
		assertTrue("the whole session's does go down", after.getSessionXpPerHour() < before.getSessionXpPerHour());
		assertEquals(before.toString().replaceAll("sessionXpPerHour=\\d+", ""), after.toString().replaceAll("sessionXpPerHour=\\d+", ""));
	}

	@Test
	public void comesBackAfterARestart() throws Exception
	{
		changeMethod(FISHING);
		tracker.restart();
		tracker.pass(1000);
		assertRate(54_000, FISHING);
		train(tracker, FISHING, 30, 18_000);
		assertRate(18_000, FISHING);
	}

	@Test
	public void loggingOutDoesNotCount()
	{
		changeMethod(FISHING);
		tracker.logout();
		tracker.pass(8 * 3_600_000L);
		tracker.login();
		train(tracker, FISHING, 5, 54_000);
		assertRate(54_000, FISHING);
	}

	@Test
	public void resettingStartsOver()
	{
		changeMethod(FISHING);
		tracker.plugin.resetSkillPerHourState(FISHING);
		assertEquals(0, snapshot(FISHING).getXpPerHour());
		assertEquals("\u221e", snapshot(FISHING).getTimeTillGoalHours());
		train(tracker, FISHING, 5, 18_000);
		assertRate(18_000, FISHING);
	}

	@Test
	public void sessionsSavedByOlderVersionsStillLoad() throws Exception
	{
		changeMethod(FISHING);
		tracker.logout();
		tracker.plugin.onClientShutdown(null);
		tracker.saved.replaceAll((key, value) -> value.replaceAll(",\"r\":\\[[^]]*]", ""));
		assertTrue(tracker.saved.values().stream().anyMatch(v -> v.contains("\"ar\"")));
		assertTrue(tracker.saved.values().stream().noneMatch(v -> v.contains("\"r\"")));
		tracker.launch().login().pass(1000);
		assertRate((120 * 18_000 + 20 * 54_000) / 140, FISHING);
		train(tracker, FISHING, 3, 54_000);
		assertRate(54_000, FISHING);
		assertNotEquals(0, snapshot(FISHING).getXpGainedInSession());
	}
}
