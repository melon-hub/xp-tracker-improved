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

/**
 * The bar colour presets, used as the default or picked for one skill. These names are saved in settings, so they can't change.
 */
public enum DefaultBarColor
{
	RUNELITE("RuneLite's", false),
	/** Bronze, mithril, adamant, rune and dragon. The grey metals are left out, because grey means idle or paused on the canvas. */
	METALS("Metals", true, 0xCE885C, 0x6260B0, 0x349654, 0x62C0DC, 0xD0382A),
	HEAT_UP("Heat up", false, 0x2854C8, 0xA660E8, 0xF66E8C, 0xFFAA5A),
	TRAFFIC_LIGHT("Traffic light", true, 0xD23C3C, 0xF6983C, 0x96F0A0);

	/** Without this, exactly a third of the way can come out as just under a third. */
	private static final double ROUNDING = 1e-9;

	private final String title;
	/** Jumps from one colour to the next instead of blending them. */
	private final boolean stepped;
	private final int[] colors;

	DefaultBarColor(String title, boolean stepped, int... colors)
	{
		this.title = title;
		this.stepped = stepped;
		this.colors = colors;
	}

	@Override
	public String toString()
	{
		return title;
	}

	/** The preset with this saved name, or null when it's something else. */
	static DefaultBarColor find(String saved)
	{
		for (DefaultBarColor color : values())
		{
			if (color.name().equals(saved))
			{
				return color;
			}
		}
		return null;
	}

	/**
	 * @param progress from 0 to 1
	 * @return null for RuneLite's, which depends on the skill
	 */
	Color at(double progress)
	{
		if (this == RUNELITE)
		{
			return null;
		}
		final double within = Math.max(0, Math.min(1, progress));
		if (stepped)
		{
			return new Color(colors[Math.min(colors.length - 1, (int) (within * colors.length + ROUNDING))]);
		}
		final double place = within * (colors.length - 1);
		final int from = Math.min(colors.length - 2, (int) place);
		return BarColor.mix(new Color(colors[from]), new Color(colors[from + 1]), place - from);
	}
}
