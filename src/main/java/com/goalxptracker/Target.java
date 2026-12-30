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

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;
import net.runelite.api.Experience;
import net.runelite.client.util.QuantityFormatter;

/**
 * The XP to reach for a skill, and the XP it counts from.
 */
@Value
class Target
{
	private static final Pattern LEVEL = Pattern.compile("0*(\\d{1,2}|1[01]\\d|12[0-6])");
	private static final Pattern INPUT = Pattern.compile("(\\d+|\\d{1,3}(?:,\\d{3})+)(?:(\\.\\d+)?\\s*([km]))?");

	private static final Pattern SAVED = Pattern.compile("\\d{1,9},\\d{1,9}");

	/** No real amount is this long. It keeps a huge number from being slow to read. */
	private static final int LONGEST = 20;

	int startXp;
	int endXp;

	/**
	 * Turns what the player typed into XP. A number up to 126 is a level, and anything else is XP, such as "13,034,431",
	 * "500k" or "2.5m". Returns -1 when it can't be read, is over 200M or isn't above the current XP.
	 */
	static int parse(String input, int currentXp)
	{
		Matcher matcher = INPUT.matcher(input.trim().toLowerCase());
		if (input.trim().length() > LONGEST || !matcher.matches())
		{
			return -1;
		}

		String suffix = matcher.group(3);
		String decimals = matcher.group(2) == null ? "" : matcher.group(2);
		BigDecimal number = new BigDecimal(matcher.group(1).replace(",", "") + decimals)
			.movePointRight(suffix == null ? 0 : suffix.equals("m") ? 6 : 3);
		if (number.compareTo(BigDecimal.valueOf(Experience.MAX_SKILL_XP)) > 0)
		{
			return -1;
		}

		int value = number.intValue();
		int endXp = suffix == null && value >= 1 && value <= Experience.MAX_VIRT_LEVEL
			? Experience.getXpForLevel(value)
			: value;
		return endXp > currentXp ? endXp : -1;
	}

	/** Tells the player why {@link #parse} returned -1. */
	static String refusal(String input, int currentXp)
	{
		if (parse(input, -1) >= 0)
		{
			return LEVEL.matcher(input.trim()).matches() ? "You're past that, you're level " + Experience.getLevelForXp(currentXp)
				: "You already have " + QuantityFormatter.quantityToRSDecimalStack(currentXp, true) + " XP";
		}
		if (input.trim().length() <= LONGEST && INPUT.matcher(input.trim().toLowerCase()).matches())
		{
			return "The most you can enter is 200M XP";
		}
		// Nothing would seem to happen if this repeated the hint that's already there.
		return input.trim().isEmpty() ? "Type a level or an XP amount first" : "Can't read that. Try a level or " + example(currentXp) + " XP";
	}

	/** The hint for the player, with an example above their current XP. */
	static String howTo(int currentXp)
	{
		return "A level, or total XP like " + example(currentXp);
	}

	private static String example(int currentXp)
	{
		return currentXp < 2_500_000 ? "2.5m" : currentXp < 50_000_000 ? "50m" : "200m";
	}

	String save()
	{
		return startXp + "," + endXp;
	}

	/**
	 * The saved target, or null when there is none or it can't be read.
	 */
	static Target load(String saved)
	{
		if (saved == null || !SAVED.matcher(saved).matches())
		{
			return null;
		}
		String[] parts = saved.split(",");
		Target target = new Target(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]));
		return target.startXp < target.endXp && target.endXp <= Experience.MAX_SKILL_XP ? target : null;
	}
}
