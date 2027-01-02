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

import java.awt.Color;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import net.runelite.api.Skill;
import net.runelite.client.ui.SkillColor;

/**
 * The colour of a skill's bar and its level lines, wherever they're drawn: RuneLite's own, or one picked by the player.
 */
final class BarColor
{
	static final Color EMPTY = new Color(61, 56, 49);
	/** What "Empty bar colour" starts as. Until the player picks another one, every bar keeps its own, and they aren't all the same. */
	static final Color EMPTY_START = new Color(36, 32, 27);
	private static final Pattern SAVED = Pattern.compile("#[0-9A-Fa-f]{6}");
	/** The fewest pixels between level lines. Any closer and they run together and hide the text. */
	static final int LINE_GAP = 5;
	/** The least contrast a picked colour may have with the empty part. RuneLite's own colours are left alone, though some have less. */
	private static final double MIN_CONTRAST = 1.7;
	/** The least contrast a picked colour may have with the white text on it. */
	static final double MIN_TEXT_CONTRAST = 2.2;
	/** The contrast between a level line and the bar behind it. The same on every colour, and low enough to read the text on top. */
	static final double LINE_CONTRAST = 2.5;

	private BarColor()
	{
	}

	/**
	 * @param saved what {@link #save} made, the name of a {@link DefaultBarColor}, or null for RuneLite's own
	 * @param progress how far to the goal, from 0 to 1
	 */
	static Color of(Skill skill, String saved, double progress)
	{
		final DefaultBarColor preset = DefaultBarColor.find(saved);
		final Color picked = preset != null ? preset.at(progress) : load(saved);
		if (picked == null)
		{
			return SkillColor.find(skill).getColor();
		}
		return readable(visible(picked));
	}

	/**
	 * The colour of a level line: as much of the wanted colour as it takes to stand out from what's behind it.
	 */
	static Color line(Color wanted, Color behind)
	{
		final Predicate<Color> standsOut = line -> contrast(line, behind) >= LINE_CONTRAST;
		final Color line = mixUntil(behind, wanted, standsOut);
		// Dark skill colours don't stand out from the empty part by themselves, so those get some white.
		return standsOut.test(line) || luminance(wanted) < luminance(behind) ? line : mixUntil(wanted, Color.WHITE, standsOut);
	}

	/**
	 * The empty part of a bar, in the picked opacity. A light colour is made darker, so the white text on it can be read.
	 *
	 * @param own this bar's own colour, for when no other is picked
	 */
	static Color empty(Color picked, Color own)
	{
		if (picked == null)
		{
			return own;
		}
		final Color color = save(picked).equals(save(EMPTY_START)) ? own : readable(picked);
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), picked.getAlpha());
	}

	/** The colour of a level line in the empty part. That can be any colour, so a line that's too dark for it becomes lighter. */
	static Color lineAhead(Color color, Color empty)
	{
		final Color line = line(color, empty);
		return contrast(line, empty) >= LINE_CONTRAST ? line : mixUntil(color, Color.WHITE, lighter -> luminance(lighter) > luminance(empty) && contrast(lighter, empty) >= LINE_CONTRAST);
	}

	/** What a see-through colour looks like with another one behind it. */
	static Color over(Color color, Color behind)
	{
		return mix(behind, color, color.getAlpha() / 255d);
	}

	/** Mixes in just enough black to read the white text on it. */
	private static Color readable(Color color)
	{
		return mixUntil(color, Color.BLACK, mixed -> contrast(Color.WHITE, mixed) >= MIN_TEXT_CONTRAST);
	}

	static String save(Color color)
	{
		return String.format("#%06X", color.getRGB() & 0xFFFFFF);
	}

	/** The picked colour, or null when nothing is saved or it can't be read. */
	static Color load(String saved)
	{
		return saved != null && SAVED.matcher(saved).matches() ? Color.decode(saved) : null;
	}

	/** Mixes in just enough white to stand out from the empty part of the bar. */
	private static Color visible(Color color)
	{
		return mixUntil(color, Color.WHITE, mixed -> luminance(mixed) > luminance(EMPTY) && contrast(mixed, EMPTY) >= MIN_CONTRAST);
	}

	/** Mixes in just enough of the second colour, or all of it when it's never enough. */
	private static Color mixUntil(Color from, Color to, Predicate<Color> enough)
	{
		for (int percent = 0; percent <= 100; percent++)
		{
			final Color mixed = mix(from, to, percent / 100d);
			if (enough.test(mixed))
			{
				return mixed;
			}
		}
		return to;
	}

	static Color mix(Color from, Color to, double amount)
	{
		return new Color(
			mix(from.getRed(), to.getRed(), amount),
			mix(from.getGreen(), to.getGreen(), amount),
			mix(from.getBlue(), to.getBlue(), amount));
	}

	private static int mix(int from, int to, double amount)
	{
		return (int) Math.round(from + (to - from) * amount);
	}

	/** The WCAG contrast ratio, from 1 for the same colour to 21 for black on white. */
	static double contrast(Color a, Color b)
	{
		final double x = luminance(a);
		final double y = luminance(b);
		return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
	}

	private static double luminance(Color color)
	{
		return 0.2126 * linear(color.getRed()) + 0.7152 * linear(color.getGreen()) + 0.0722 * linear(color.getBlue());
	}

	private static double linear(int channel)
	{
		final double value = channel / 255d;
		return value <= 0.03928 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
	}
}
