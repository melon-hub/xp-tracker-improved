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
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.text.DecimalFormat;
import java.util.List;
import net.runelite.client.ui.overlay.components.ProgressBarComponent;

/**
 * RuneLite's canvas progress bar with lines at the levels between the start and the goal, as many as fit. Levels still
 * to go are lines in the bar's colour, and levels already passed are gaps in the filled part.
 */
class LevelMarkerBar extends ProgressBarComponent
{
	private static final Color TRANSPARENT = new Color(0, 0, 0, 0);

	/** The same margin RuneLite leaves between the end of the bar and the level. */
	private static final int LABEL_MARGIN = 4;
	private static final DecimalFormat PERCENT = new DecimalFormat("0.0");

	private final BarColor color;
	private final double percent;
	private final List<Integer> markers;

	private final String left;
	private final String right;

	LevelMarkerBar(BarColor color, double percent, List<Integer> markers, String left, String right)
	{
		this.color = color;
		this.percent = percent;
		this.markers = markers;
		this.left = left;
		this.right = right;
		setValue(percent);
		setLeftLabel(left);
		setRightLabel(right);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		setBackgroundColor(BarColor.EMPTY);
		setForegroundColor(color.getColor());
		final Dimension size = super.render(graphics);
		if (markers.isEmpty() && !color.isDarkText())
		{
			return size;
		}

		// Paint over RuneLite's text, add the lines, then write the text again on top.
		final Rectangle bar = getBounds();
		paintBar(graphics, bar);
		setBackgroundColor(TRANSPARENT);
		setForegroundColor(TRANSPARENT);
		super.render(graphics);
		if (color.isDarkText())
		{
			final Graphics2D filledPart = (Graphics2D) graphics.create();
			filledPart.clipRect(bar.x, bar.y, filled(bar), bar.height);
			paintBar(filledPart, bar);
			writeDarkText(filledPart, bar);
			filledPart.dispose();
		}
		return size;
	}

	private int filled(Rectangle bar)
	{
		return (int) (bar.width * Math.min(1, percent / 100));
	}

	private void paintBar(Graphics2D graphics, Rectangle bar)
	{
		final int filled = filled(bar);
		graphics.setColor(BarColor.EMPTY);
		graphics.fillRect(bar.x, bar.y, bar.width, bar.height);
		graphics.setColor(color.getColor());
		graphics.fillRect(bar.x, bar.y, filled, bar.height);
		int last = 0;
		for (int marker : markers)
		{
			final int x = bar.width * marker / 100;
			if (x > 0 && x < bar.width && x != filled && x - last >= BarColor.LINE_GAP)
			{
				last = x;
				graphics.setColor(x < filled ? BarColor.EMPTY : color.getColor());
				graphics.fillRect(bar.x + x, bar.y, 1, bar.height);
			}
		}
	}

	/** Writes RuneLite's text in the same places, but black and without a shadow, which would smudge it. */
	private void writeDarkText(Graphics2D graphics, Rectangle bar)
	{
		final FontMetrics text = graphics.getFontMetrics();
		final String middle = PERCENT.format(percent) + "%";
		final int baseline = bar.y + (bar.height - text.getHeight()) / 2 + text.getHeight();
		graphics.setColor(Color.BLACK);
		graphics.drawString(left, bar.x + LABEL_MARGIN, baseline);
		graphics.drawString(middle, bar.x + (bar.width - text.stringWidth(middle)) / 2, baseline);
		graphics.drawString(right, bar.x + bar.width - text.stringWidth(right) - LABEL_MARGIN, baseline);
	}
}
