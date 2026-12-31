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

import net.runelite.api.Experience;

/** Checks on a saved session. They're not in {@link XpSave} because that's RuneLite's file. */
class SavedSession
{
	private SavedSession()
	{
	}

	/** Whether the save can be restored. A damaged one would break the plugin's setup at every login and never be written over. */
	static boolean isWhole(XpSave save)
	{
		// Hitpoints starts above 0 XP, so the total does too.
		return save.skills != null && save.compactViewSkills != null && save.overall != null && save.overall.startXp > 0 && isPossible(save.overall)
			&& !save.skills.containsKey(null)
			&& save.skills.values().stream().allMatch(skill -> skill != null && isPossible(skill) && xp(skill) <= Experience.MAX_SKILL_XP);
	}

	private static boolean isPossible(XpSaveSingle skill)
	{
		return skill.startXp >= 0 && skill.xpGainedBeforeReset >= 0 && skill.xpGainedSinceReset >= 0 && skill.time >= 0
			&& skill.sessionXp >= 0 && skill.sessionTime >= 0;
	}

	static long xp(XpSaveSingle skill)
	{
		return skill.startXp + skill.xpGainedBeforeReset + skill.xpGainedSinceReset;
	}
}
