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
import java.util.regex.Pattern;
import lombok.Value;
import net.runelite.api.Skill;
import net.runelite.client.ui.SkillColor;

/**
 * The colour of a skill's bar, wherever it's drawn: RuneLite's own, or one picked by the player.
 */
@Value
class BarColor
{
	static final Color EMPTY = new Color(61, 56, 49);
	private static final Pattern SAVED = Pattern.compile("#[0-9A-Fa-f]{6}");
	/** The fewest pixels between level lines. Any closer and they run together and hide the text. */
	static final int LINE_GAP = 5;
	/** The least contrast a picked colour may have with the empty part. RuneLite's own colours are left alone, though some have less. */
	private static final double MIN_CONTRAST = 1.7;
	/** Text is black on a picked colour whose contrast with white is below this. */
	private static final double MIN_TEXT_CONTRAST = 3;

	Color color;
	/** Whether the text on the filled part is black. Always false for RuneLite's own colours, so they look as they do in its tracker. */
	boolean darkText;

	/**
	 * @param saved what {@link #save} made, the name of a {@link DefaultBarColor}, or null for RuneLite's own
	 * @param progress how far to the goal, from 0 to 1
	 */
	static BarColor of(Skill skill, String saved, double progress)
	{
		final DefaultBarColor preset = DefaultBarColor.find(saved);
		final Color picked = preset != null ? preset.at(progress) : load(saved);
		if (picked == null)
		{
			return new BarColor(SkillColor.find(skill).getColor(), false);
		}
		final Color visible = visible(picked);
		return new BarColor(visible, contrast(Color.WHITE, visible) < MIN_TEXT_CONTRAST);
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
		for (int white = 0; white < 100; white++)
		{
			final Color mixed = mix(color, Color.WHITE, white / 100d);
			if (luminance(mixed) > luminance(EMPTY) && contrast(mixed, EMPTY) >= MIN_CONTRAST)
			{
				return mixed;
			}
		}
		return Color.WHITE;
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
