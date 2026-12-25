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

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.border.EmptyBorder;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.util.ColorUtil;

/**
 * A clickable box around a part of the preview. It opens a menu of what that part can show.
 */
class SettingsChoice extends JButton
{
	private static final Color EDGE = ColorUtil.colorWithAlpha(Color.WHITE, 120);
	private static final Color HOVER = ColorUtil.colorWithAlpha(ColorScheme.BRAND_ORANGE, 50);
	/** The width of the arrow, including the gap on its right. */
	static final int ARROW = 8;

	private final ConfigManager configManager;
	private final String key;
	private final Class<? extends Enum<?>> type;
	private final XpSnapshotSingle snapshot;

	SettingsChoice(ConfigManager configManager, String key, String title, Class<? extends Enum<?>> type, XpSnapshotSingle snapshot)
	{
		this.configManager = configManager;
		this.key = key;
		this.type = type;
		this.snapshot = snapshot;

		setName(key);
		// The button has no text, so screen readers need a name.
		getAccessibleContext().setAccessibleName(title);
		showHint("");
		setOpaque(false);
		setContentAreaFilled(false);
		setBorder(null);
		setCursor(new Cursor(Cursor.HAND_CURSOR));
		addActionListener(e -> menu().show(this, 0, getHeight()));
	}

	/** @param hint an extra line, or an empty string */
	void showHint(String hint)
	{
		final String text = getAccessibleContext().getAccessibleName() + ": click to change";
		setToolTipText(hint.isEmpty() ? text : "<html>" + text + "<br>" + hint + "</html>");
	}

	JPopupMenu menu()
	{
		final Object current = configManager.getConfiguration(GoalXpTrackerPlugin.CONFIG_GROUP, key, type);
		final JPopupMenu menu = new JPopupMenu();
		for (Enum<?> choice : type.getEnumConstants())
		{
			final JLabel sample = new JLabel(sample(choice));
			sample.setBorder(new EmptyBorder(0, 0, 0, 8));
			sample.setForeground(ColorScheme.LIGHT_GRAY_COLOR);

			// A radio button marks the current choice, so it doesn't rely on colour.
			final JMenuItem item = new JRadioButtonMenuItem(choice.toString(), choice == current)
			{
				@Override
				public Dimension getPreferredSize()
				{
					final Dimension size = super.getPreferredSize();
					return new Dimension(size.width + sample.getPreferredSize().width + 12, size.height);
				}
			};
			item.setLayout(new BorderLayout());
			item.add(sample, BorderLayout.EAST);
			item.setForeground(choice == current ? ColorScheme.BRAND_ORANGE : Color.WHITE);
			item.addActionListener(e -> configManager.setConfiguration(GoalXpTrackerPlugin.CONFIG_GROUP, key, choice.name()));
			menu.add(item);
		}
		return menu;
	}

	private String sample(Enum<?> choice)
	{
		return choice instanceof XpPanelLabel
			? ((XpPanelLabel) choice).getValueFunc().apply(snapshot)
			: ((XpProgressBarLabel) choice).getValueFunc().apply(snapshot);
	}

	@Override
	protected void paintComponent(Graphics g)
	{
		final boolean hover = getModel().isRollover() || isFocusOwner();
		final int arrow = getWidth() - ARROW;
		final int middle = getHeight() / 2;
		if (hover)
		{
			g.setColor(HOVER);
			g.fillRect(0, 0, getWidth(), getHeight());
		}
		g.setColor(ColorScheme.DARK_GRAY_COLOR);
		g.fillRect(arrow, 0, ARROW, getHeight());
		g.setColor(ColorScheme.BRAND_ORANGE);
		for (int i = 0; i < 3; i++)
		{
			g.fillRect(arrow + i, middle - 1 + i, 5 - 2 * i, 1);
		}
		g.setColor(hover ? ColorScheme.BRAND_ORANGE : EDGE);
		g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
	}
}
