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
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;
import net.runelite.client.ui.overlay.components.ProgressBarComponent;

/**
 * RuneLite's canvas progress bar with lines at the levels between the start and the goal, as many as fit. Levels still
 * to go are lines in the bar's colour, and levels already passed are darker lines in the filled part.
 */
class LevelMarkerBar extends ProgressBarComponent
{
	private static final Color TRANSPARENT = new Color(0, 0, 0, 0);

	private final Color color;
	private final Color empty;
	private final Color behind;
	private final double percent;
	private final List<Integer> markers;

	/**
	 * @param empty the colour of the empty part, which can be see-through
	 * @param behind the colour behind the bar
	 */
	LevelMarkerBar(Color color, Color empty, Color behind, double percent, List<Integer> markers, String left, String right)
	{
		this.color = color;
		this.empty = empty;
		this.behind = behind;
		this.percent = percent;
		this.markers = markers;
		setValue(percent);
		setLeftLabel(left);
		setRightLabel(right);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		setBackgroundColor(empty);
		setForegroundColor(color);
		if (markers.isEmpty())
		{
			return super.render(graphics);
		}

		// The lines go under RuneLite's text, and the bar only knows where it is once it's drawn. So draw it out of sight first.
		final Graphics2D hidden = (Graphics2D) graphics.create();
		hidden.setClip(0, 0, 0, 0);
		super.render(hidden);
		hidden.dispose();
		paintBar(graphics, getBounds());
		setBackgroundColor(TRANSPARENT);
		setForegroundColor(TRANSPARENT);
		return super.render(graphics);
	}

	private void paintBar(Graphics2D graphics, Rectangle bar)
	{
		final int filled = (int) (bar.width * Math.min(1, percent / 100));
		graphics.setColor(empty);
		graphics.fillRect(bar.x, bar.y, bar.width, bar.height);
		graphics.setColor(color);
		graphics.fillRect(bar.x, bar.y, filled, bar.height);
		final Color passed = BarColor.line(BarColor.EMPTY, color);
		final Color ahead = BarColor.lineAhead(color, BarColor.over(empty, behind));
		int last = 0;
		for (int marker : markers)
		{
			final int x = bar.width * marker / 100;
			if (x > 0 && x < bar.width && x != filled && x - last >= BarColor.LINE_GAP)
			{
				last = x;
				graphics.setColor(x < filled ? passed : ahead);
				graphics.fillRect(bar.x + x, bar.y, 1, bar.height);
			}
		}
	}
}
