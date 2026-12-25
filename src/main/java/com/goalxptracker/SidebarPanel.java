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
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.materialtabs.MaterialTab;
import net.runelite.client.ui.components.materialtabs.MaterialTabGroup;
import net.runelite.client.util.ImageUtil;

/**
 * The side panel, with a tab for the tracker and one for its settings. The tabs stay at the top when scrolling.
 */
class SidebarPanel extends PluginPanel
{
	private static final int ICON_SIZE = 14;

	private final JPanel display = new JPanel();
	private final MaterialTabGroup tabs = new MaterialTabGroup(display);
	private final MaterialTab settingsTab;
	private final SettingsPanel settingsPanel;

	SidebarPanel(XpPanel xpPanel, SettingsPanel settingsPanel)
	{
		// Each tab scrolls by itself, so leave out the panel's own scroll bar.
		super(false);
		this.settingsPanel = settingsPanel;
		setLayout(new BorderLayout());
		setBackground(ColorScheme.DARK_GRAY_COLOR);

		tabs.setLayout(new GridLayout(1, 0));
		tabs.setOpaque(true);
		tabs.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		final MaterialTab trackerTab = addTab("Tracker", icon("icon.png"), xpPanel);
		settingsTab = addTab("Settings", icon("gear.png"), settingsPanel);
		add(tabs, BorderLayout.NORTH);
		add(display, BorderLayout.CENTER);
		tabs.select(trackerTab);
	}

	private MaterialTab addTab(String name, Icon icon, PluginPanel panel)
	{
		final MaterialTab tab = new MaterialTab(name, tabs, panel.getWrappedPanel())
		{
			@Override
			public void setForeground(Color color)
			{
				// RuneLite's grey is hard to read on the tab that isn't selected.
				super.setForeground(Color.GRAY.equals(color) ? ColorScheme.LIGHT_GRAY_COLOR : color);
			}

			@Override
			public boolean select()
			{
				setBackground(ColorScheme.MEDIUM_GRAY_COLOR);
				return super.select();
			}

			@Override
			public void unselect()
			{
				setBackground(ColorScheme.DARKER_GRAY_COLOR);
				super.unselect();
			}
		};
		tab.setOpaque(true);
		tab.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				if (!tab.isSelected())
				{
					tab.setBackground(ColorScheme.DARKER_GRAY_HOVER_COLOR);
				}
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				if (!tab.isSelected())
				{
					tab.setBackground(ColorScheme.DARKER_GRAY_COLOR);
				}
			}
		});
		tab.setName(name);
		tab.setIcon(icon);
		tab.setIconTextGap(6);
		tab.setHorizontalAlignment(SwingConstants.CENTER);
		tab.setCursor(new Cursor(Cursor.HAND_CURSOR));
		tab.setOnSelectEvent(() ->
		{
			panel.onActivate();
			return true;
		});
		tabs.addTab(tab);
		return tab;
	}

	private static Icon icon(String file)
	{
		return new ImageIcon(ImageUtil.resizeImage(ImageUtil.loadImageResource(SidebarPanel.class, file), ICON_SIZE, ICON_SIZE));
	}

	void showSettings()
	{
		tabs.select(settingsTab);
	}

	@Override
	public void onActivate()
	{
		// The panel may have been closed with a half-typed number in the settings.
		if (settingsTab.isSelected())
		{
			settingsPanel.onActivate();
		}
	}
}
