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
import java.awt.Component;
import java.awt.Graphics;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.JLabel;
import net.runelite.client.ui.components.ProgressBar;

/**
 * RuneLite's side panel progress bar, but its level lines are fainter, levels already passed have one too, and a long
 * time isn't cut off.
 */
class LevelMarkerPanelBar extends ProgressBar
{
	private List<Integer> markers = Collections.emptyList();

	@Override
	public void setPositions(List<Integer> positions)
	{
		markers = positions;
		super.setPositions(positions);
	}

	/** RuneLite gives each label a third of the bar, which cuts off a long time such as "23d 23h 59m" in a shrunk row. This lets the middle one take room from the sides. */
	@Override
	public void doLayout()
	{
		super.doLayout();
		if (!hasUsualLabels())
		{
			return;
		}
		final Component left = getComponent(0);
		final Component center = getComponent(1);
		final Component right = getComponent(2);
		final int more = center.getPreferredSize().width - center.getWidth();
		if (more > 0)
		{
			final int side = (more + 1) / 2;
			left.setSize(left.getWidth() - side, left.getHeight());
			center.setBounds(center.getX() - side, center.getY(), center.getWidth() + 2 * side, center.getHeight());
			right.setBounds(right.getX() + side, right.getY(), right.getWidth() - side, right.getHeight());
		}
	}

	@Override
	public void paint(Graphics g)
	{
		super.paint(g);
		if (hasUsualLabels() && !markers.isEmpty())
		{
			paintLevels(g);
			// The lines cover the text, so draw it again
			paintComponents(g);
		}
	}

	/** Whether the bar still has RuneLite's three labels. If not, RuneLite's drawing is left as it is. */
	private boolean hasUsualLabels()
	{
		return getComponentCount() == 3 && Arrays.stream(getComponents()).allMatch(label -> label instanceof JLabel);
	}

	/** Paints over RuneLite's lines, which are brighter and can be too close together. */
	private void paintLevels(Graphics g)
	{
		final int filled = (int) (getWidth() * (getPercentage() / 100f));
		final Color passed = BarColor.line(isDimmed() ? BarColor.EMPTY.darker() : BarColor.EMPTY, getForeground());
		final Color ahead = BarColor.lineAhead(getForeground(), getBackground());
		int last = 0;
		for (int marker : markers)
		{
			final int x = getWidth() * marker / 100;
			// Low levels can be so close that they're at the same place
			if (x == last || x == filled)
			{
				continue;
			}
			if (x - last >= BarColor.LINE_GAP)
			{
				last = x;
				g.setColor(x < filled ? passed : ahead);
			}
			else
			{
				g.setColor(x < filled ? getForeground() : getBackground());
			}
			g.fillRect(x, 0, 1, getHeight());
		}
	}
}
