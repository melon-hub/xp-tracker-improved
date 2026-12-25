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
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import javax.swing.JButton;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayUtil;
import net.runelite.client.ui.overlay.components.TextComponent;

/**
 * A button for a default bar colour. It's a full bar, with the start's colour on the left and the goal's on the right.
 */
class BarColorChoice extends JButton
{
	private static final int HEIGHT = 20;
	private static final int BORDER = 2;

	private final DefaultBarColor color;
	private final Skill skill;
	private boolean picked;

	BarColorChoice(DefaultBarColor color, Skill skill)
	{
		this.color = color;
		this.skill = skill;
		setName(color.toString());
		getAccessibleContext().setAccessibleName(color.toString());
		setBorder(null);
		setContentAreaFilled(false);
		setPreferredSize(new Dimension(0, HEIGHT));
		setCursor(new Cursor(Cursor.HAND_CURSOR));
	}

	void setPicked(boolean picked)
	{
		this.picked = picked;
		repaint();
	}

	static void paintBar(Graphics graphics, DefaultBarColor color, Skill skill, Rectangle bar)
	{
		for (int x = 0; x < bar.width; x++)
		{
			graphics.setColor(BarColor.of(skill, color.name(), (double) x / bar.width).getColor());
			graphics.fillRect(bar.x + x, bar.y, 1, bar.height);
		}
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		final Graphics2D graphics = (Graphics2D) g.create();
		graphics.setColor(picked ? ColorScheme.BRAND_ORANGE : getModel().isRollover() || isFocusOwner() ? Color.WHITE : ColorScheme.MEDIUM_GRAY_COLOR);
		graphics.fillRect(0, 0, getWidth(), getHeight());
		paintBar(graphics, color, skill, new Rectangle(BORDER, BORDER, getWidth() - 2 * BORDER, getHeight() - 2 * BORDER));

		OverlayUtil.setGraphicProperties(graphics);
		graphics.setFont(FontManager.getRunescapeSmallFont());
		final TextComponent name = new TextComponent();
		name.setText(color.toString());
		// The outline keeps the name readable on the lighter colours.
		name.setOutline(true);
		name.setPosition(new Point(7, 15));
		name.render(graphics);
		if (picked)
		{
			SettingsPanel.drawTick(graphics, getWidth() - SettingsPanel.TICK - BORDER, BORDER);
		}
		graphics.dispose();
	}
}
