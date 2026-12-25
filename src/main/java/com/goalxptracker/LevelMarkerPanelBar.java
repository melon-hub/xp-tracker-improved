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

import com.google.common.base.Strings;
import java.awt.Color;
import java.awt.Component;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.components.ProgressBar;

/**
 * RuneLite's side panel progress bar, but levels already passed show as gaps in the filled part, a long time isn't cut
 * off, and text on light colours is black.
 */
class LevelMarkerPanelBar extends ProgressBar
{
	private List<Integer> markers = Collections.emptyList();
	private boolean darkText;

	@Override
	public void setPositions(List<Integer> positions)
	{
		markers = positions;
		super.setPositions(positions);
	}

	void setColor(BarColor color)
	{
		darkText = color.isDarkText();
		setForeground(color.getColor());
		repaint();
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
		if (!hasUsualLabels())
		{
			return;
		}
		if (darkText)
		{
			// Repaint the filled part to cover the white text, before writing it in black.
			final Graphics filledPart = g.create();
			filledPart.clipRect(0, 0, filled(), getHeight());
			filledPart.setColor(getForeground());
			filledPart.fillRect(0, 0, filled(), getHeight());
			paintPassedLevels(filledPart);
			writeDarkText(filledPart);
			filledPart.dispose();
		}
		else if (!markers.isEmpty())
		{
			paintPassedLevels(g);
			// The gaps cover the text, so draw it again
			paintComponents(g);
		}
	}

	/** Whether the bar still has RuneLite's three labels. If not, RuneLite's drawing is left as it is. */
	private boolean hasUsualLabels()
	{
		return getComponentCount() == 3 && Arrays.stream(getComponents()).allMatch(label -> label instanceof JLabel);
	}

	private int filled()
	{
		return (int) (getWidth() * (getPercentage() / 100f));
	}

	private void paintPassedLevels(Graphics g)
	{
		g.setColor(getBackground());
		int last = 0;
		for (int marker : markers)
		{
			final int x = getWidth() * marker / 100;
			if (x > 0 && x < filled() && !(darkText && x - last < BarColor.LINE_GAP))
			{
				last = x;
				g.fillRect(x, 0, 1, getHeight());
			}
		}
	}

	/** Writes the labels in the same places, but black and without a shadow, which would smudge it. */
	private void writeDarkText(Graphics g)
	{
		for (Component child : getComponents())
		{
			final JLabel label = (JLabel) child;
			if (!label.isVisible() || Strings.isNullOrEmpty(label.getText()))
			{
				continue;
			}
			final FontMetrics text = label.getFontMetrics(label.getFont());
			final Rectangle at = new Rectangle();
			final String shown = SwingUtilities.layoutCompoundLabel(label, text, label.getText(), null,
				label.getVerticalAlignment(), label.getHorizontalAlignment(),
				label.getVerticalTextPosition(), label.getHorizontalTextPosition(),
				SwingUtilities.calculateInnerArea(label, null), new Rectangle(), at, 0);
			g.setFont(label.getFont());
			g.setColor(Color.BLACK);
			g.drawString(shown, label.getX() + at.x, label.getY() + at.y + text.getAscent());
		}
	}
}
