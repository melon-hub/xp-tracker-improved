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

import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.util.ImageUtil;

/**
 * The cog and the shrink arrow at the end of a skill's bar. They show while the mouse is on the row.
 */
class RowButtons extends JPanel
{
	static final String COG = "cog";
	static final String ARROW = "arrow";
	private static final int COG_SIZE = 12;
	private static final Dimension BUTTON_SIZE = new Dimension(16, 1);
	static final ImageIcon COG_ICON = new ImageIcon(ImageUtil.resizeImage(
		ImageUtil.loadImageResource(RowButtons.class, "gear.png"), COG_SIZE, COG_SIZE));

	private final JLabel arrow;
	private final MouseAdapter hover;

	RowButtons(JComponent row, Runnable open, Runnable toggle)
	{
		setLayout(new GridLayout(1, 0));
		setBackground(ColorScheme.DARKER_GRAY_COLOR);
		setVisible(false);
		setInheritsPopupMenu(true);
		hover = new MouseAdapter()
		{
			@Override
			public void mouseEntered(MouseEvent e)
			{
				follow(e);
			}

			@Override
			public void mouseExited(MouseEvent e)
			{
				follow(e);
			}

			private void follow(MouseEvent e)
			{
				// Swing reports an exit when the mouse moves between parts of the row or onto a menu over it.
				final boolean ontoMenu = e.getID() == MouseEvent.MOUSE_EXITED
					&& MenuSelectionManager.defaultManager().getSelectedPath().length > 0;
				setVisible(!ontoMenu && row.contains(SwingUtilities.convertPoint(e.getComponent(), e.getPoint(), row)));
			}
		};
		final JLabel cog = button(COG, open);
		cog.setIcon(COG_ICON);
		cog.setToolTipText("Target and bar colour");
		arrow = button(ARROW, toggle);
		setCompact(false);
		watch(row);
	}

	/** Call this for each part of the row that takes mouse events for itself. */
	void watch(JComponent part)
	{
		part.addMouseListener(hover);
	}

	void setCompact(boolean compact)
	{
		arrow.setIcon(new Chevrons(1, !compact));
		arrow.setToolTipText(compact ? "Open (or click the row)" : "Shrink (or click the row)");
	}

	private JLabel button(String name, Runnable action)
	{
		final JLabel button = new JLabel();
		button.setName(name);
		button.setHorizontalAlignment(JLabel.CENTER);
		button.setPreferredSize(BUTTON_SIZE);
		button.setCursor(new Cursor(Cursor.HAND_CURSOR));
		button.setInheritsPopupMenu(true);
		button.addMouseListener(new MouseAdapter()
		{
			@Override
			public void mousePressed(MouseEvent e)
			{
				if (e.getButton() == MouseEvent.BUTTON1)
				{
					action.run();
				}
			}
		});
		watch(button);
		add(button);
		return button;
	}
}
