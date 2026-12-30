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
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Objects;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.util.QuantityFormatter;

/**
 * The side panel popup for a skill's target and bar colour, opened from the cog or the right-click menu.
 */
class TargetPopup extends JPopupMenu
{
	static final List<Color> COLORS = List.of(
		new Color(178, 54, 48),
		new Color(205, 112, 30),
		new Color(236, 204, 72),
		new Color(62, 152, 66),
		new Color(62, 140, 200),
		new Color(134, 84, 176),
		new Color(226, 140, 178));

	private static final Color REFUSED = new Color(230, 90, 80);

	private final GoalXpTrackerPlugin plugin;
	private final Client client;
	private final Skill skill;
	/** The session it was opened in. */
	private final String session;
	private final JTextField input = new JTextField();
	private final JLabel hint = new JLabel(" ");

	TargetPopup(GoalXpTrackerPlugin plugin, Client client, Skill skill, int width, Runnable onClose)
	{
		this.plugin = plugin;
		this.client = client;
		this.skill = skill;
		session = plugin.session();
		setBackground(ColorScheme.DARK_GRAY_COLOR);
		setBorder(new CompoundBorder(new LineBorder(ColorScheme.MEDIUM_GRAY_COLOR), new EmptyBorder(6, 7, 7, 7)));

		final JPanel content = new JPanel(new DynamicGridLayout(0, 1, 0, 5));
		content.setOpaque(false);
		add(content);

		final Target target = plugin.getTarget(skill);
		if (plugin.canSetTarget(skill))
		{
			addTarget(content, target);
			content.add(line());
		}

		content.add(heading(skill.getName() + " bar colour"));
		final JPanel colors = new JPanel(new GridLayout(1, 0, 4, 0));
		colors.setOpaque(false);
		colors.add(new Swatch(null));
		COLORS.forEach(color -> colors.add(new Swatch(color)));
		colors.add(new OtherColor());
		content.add(colors);
		content.add(small(new JLabel("Or one that changes as you go")));
		final JPanel presets = new JPanel(new GridLayout(1, 0, 4, 0));
		presets.setOpaque(false);
		for (DefaultBarColor preset : DefaultBarColor.values())
		{
			if (preset != DefaultBarColor.RUNELITE)
			{
				presets.add(new PresetTile(preset));
			}
		}
		content.add(presets);
		final JButton all = button("Replace all skill colours", () -> plugin.saveBarColorForAll(plugin.getPickedBarColor(skill)));
		all.setToolTipText("To go back to RuneLite's colours, pick the first colour and use this again");
		content.add(all);

		if (target != null)
		{
			content.add(line());
			final JButton clear = button("Clear target", () ->
			{
				if (isReady())
				{
					plugin.clearTarget(session, skill);
					setVisible(false);
				}
			});
			clear.setEnabled(client.getGameState() == GameState.LOGGED_IN);
			content.add(clear);
		}
		setPreferredSize(new Dimension(width, getPreferredSize().height));

		addPopupMenuListener(new PopupMenuListener()
		{
			@Override
			public void popupMenuWillBecomeVisible(PopupMenuEvent e)
			{
				SwingUtilities.invokeLater(() ->
				{
					input.requestFocusInWindow();
					input.selectAll();
				});
			}

			@Override
			public void popupMenuWillBecomeInvisible(PopupMenuEvent e)
			{
				onClose.run();
			}

			@Override
			public void popupMenuCanceled(PopupMenuEvent e)
			{
			}
		});
	}

	private void addTarget(JPanel content, Target target)
	{
		content.add(heading(skill.getName() + " target"));

		input.setName("target");
		input.setFont(FontManager.getRunescapeFont());
		input.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		input.setForeground(Color.WHITE);
		input.setText(target == null ? "" : typed(target.getEndXp()));
		input.addActionListener(e -> submit());
		input.getDocument().addDocumentListener(new DocumentListener()
		{
			@Override
			public void insertUpdate(DocumentEvent e)
			{
				showHint();
			}

			@Override
			public void removeUpdate(DocumentEvent e)
			{
				showHint();
			}

			@Override
			public void changedUpdate(DocumentEvent e)
			{
			}
		});

		final JPanel entry = new JPanel(new BorderLayout(4, 0));
		entry.setOpaque(false);
		entry.add(input, BorderLayout.CENTER);
		entry.add(button(target == null ? "Set" : "Change", this::submit), BorderLayout.EAST);
		content.add(entry);
		content.add(small(hint));
		content.add(shortcuts(target));
		showHint();

	}

	private JPanel shortcuts(Target target)
	{
		final JPanel shortcuts = new JPanel(new GridLayout(1, 0, 4, 0));
		shortcuts.setOpaque(false);
		final int nextLevel = level() + 1;
		if (nextLevel <= Experience.MAX_VIRT_LEVEL)
		{
			shortcuts.add(shortcut("Next (" + nextLevel + ")", Experience.getXpForLevel(nextLevel), target));
		}
		final int far = nextLevel < Experience.MAX_REAL_LEVEL ? Experience.MAX_REAL_LEVEL : Experience.MAX_VIRT_LEVEL;
		if (nextLevel < far)
		{
			shortcuts.add(shortcut(String.valueOf(far), Experience.getXpForLevel(far), target));
		}
		shortcuts.add(shortcut("200M", Experience.MAX_SKILL_XP, target));
		return shortcuts;
	}

	private JButton shortcut(String text, int endXp, Target target)
	{
		final JButton button = button(text, () -> set(endXp));
		if (target != null && target.getEndXp() == endXp)
		{
			button.setForeground(ColorScheme.BRAND_ORANGE);
			button.setBorder(buttonBorder(ColorScheme.BRAND_ORANGE));
		}
		return button;
	}

	private int xp()
	{
		return client.getSkillExperience(skill);
	}

	private int level()
	{
		return Experience.getLevelForXp(xp());
	}

	/** What a player would type for this target, such as "80" or "1,000,000". */
	private static String typed(int endXp)
	{
		final int level = Experience.getLevelForXp(endXp);
		if (Experience.getXpForLevel(level) == endXp)
		{
			return String.valueOf(level);
		}
		// A number this low would be read as a level, so write it in thousands.
		return endXp <= Experience.MAX_VIRT_LEVEL ? endXp / 1000d + "k" : QuantityFormatter.formatNumber(endXp);
	}

	private void showHint()
	{
		final int endXp = Target.parse(input.getText(), xp());
		String text = Target.howTo(xp());
		if (endXp > 0)
		{
			final int level = Experience.getLevelForXp(endXp);
			text = (Experience.getXpForLevel(level) == endXp ? "Level " + level + ", " : "")
				+ QuantityFormatter.formatNumber(endXp - xp()) + " XP to go";
		}
		showHint(text, ColorScheme.LIGHT_GRAY_COLOR, ColorScheme.MEDIUM_GRAY_COLOR);
	}

	private void showHint(String text, Color textColor, Color borderColor)
	{
		hint.setText(text);
		hint.setForeground(textColor);
		input.setBorder(new CompoundBorder(new LineBorder(borderColor), new EmptyBorder(3, 5, 3, 5)));
	}

	private void submit()
	{
		final int endXp = Target.parse(input.getText(), xp());
		if (endXp > 0)
		{
			set(endXp);
		}
		else
		{
			refuse(Target.refusal(input.getText(), xp()));
		}
	}

	/** Whether a target can be saved now. If not, it says why, or closes when it was opened for another account. */
	private boolean isReady()
	{
		if (!plugin.isTargetReady())
		{
			refuse(plugin.notReady());
			return false;
		}
		if (!session.equals(plugin.session()))
		{
			setVisible(false);
			return false;
		}
		return true;
	}

	private void set(int endXp)
	{
		if (!isReady())
		{
			return;
		}
		if (endXp <= xp())
		{
			// XP reached or passed the target while the popup was open.
			refuse(Target.refusal(String.valueOf(endXp), xp()));
			return;
		}
		plugin.changeTargetFromPanel(session, skill, endXp, saved ->
		{
			if (saved)
			{
				setVisible(false);
			}
			else
			{
				// Try again, which shows the reason.
				set(endXp);
			}
		});
	}

	private void refuse(String why)
	{
		showHint(why, REFUSED, REFUSED);
		input.selectAll();
	}

	private static JButton button(String text, Runnable action)
	{
		final JButton button = new JButton(text);
		button.setName(text);
		button.setFont(FontManager.getRunescapeSmallFont());
		button.setForeground(Color.WHITE);
		button.setBorder(buttonBorder(ColorScheme.MEDIUM_GRAY_COLOR));
		// Keeps the text box focused.
		button.setFocusable(false);
		button.addActionListener(e -> action.run());
		return button;
	}

	private static Border buttonBorder(Color color)
	{
		return new CompoundBorder(new LineBorder(color), new EmptyBorder(5, 6, 5, 6));
	}

	private static JLabel heading(String text)
	{
		final JLabel heading = new JLabel(text);
		heading.setFont(FontManager.getRunescapeBoldFont());
		heading.setForeground(ColorScheme.BRAND_ORANGE);
		return heading;
	}

	private static JLabel small(JLabel label)
	{
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return label;
	}

	private static JPanel line()
	{
		final JPanel line = new JPanel();
		line.setBackground(ColorScheme.MEDIUM_GRAY_COLOR);
		line.setPreferredSize(new Dimension(1, 1));
		return line;
	}

	private Color getPickedColor()
	{
		return BarColor.load(plugin.getPickedBarColor(skill));
	}

	private abstract class Choice extends JComponent
	{
		Choice(String name, int width, int height)
		{
			setName(name);
			setPreferredSize(new Dimension(width, height));
			setCursor(new Cursor(Cursor.HAND_CURSOR));
			addMouseListener(new MouseAdapter()
			{
				@Override
				public void mousePressed(MouseEvent e)
				{
					if (e.getButton() == MouseEvent.BUTTON1)
					{
						pick();
						TargetPopup.this.repaint();
					}
				}
			});
		}

		abstract void pick();

		abstract boolean isInUse();
	}

	/**
	 * A preset drawn from start to end. Its name is orange while it's in use.
	 */
	private class PresetTile extends Choice
	{
		private final DefaultBarColor preset;

		PresetTile(DefaultBarColor preset)
		{
			super(preset.toString(), 1, 28);
			this.preset = preset;
		}

		@Override
		void pick()
		{
			plugin.saveBarColor(skill, preset.name());
		}

		@Override
		boolean isInUse()
		{
			return preset.name().equals(plugin.getPickedBarColor(skill));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			g.setColor(ColorScheme.DARKER_GRAY_COLOR);
			g.fillRect(0, 0, getWidth(), getHeight());
			final int width = getWidth() - 6;
			for (int x = 0; x < width; x++)
			{
				g.setColor(BarColor.of(skill, preset.name(), (double) x / width));
				g.fillRect(3 + x, 3, 1, 8);
			}
			g.setColor(isInUse() ? ColorScheme.BRAND_ORANGE : ColorScheme.MEDIUM_GRAY_COLOR);
			g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			g.setColor(isInUse() ? ColorScheme.BRAND_ORANGE : Color.WHITE);
			g.setFont(FontManager.getRunescapeSmallFont());
			g.drawString(preset.toString(), (getWidth() - g.getFontMetrics().stringWidth(preset.toString())) / 2, getHeight() - 3);
		}
	}

	private class Swatch extends Choice
	{
		/** Null for RuneLite's own colour. */
		private final Color color;

		Swatch(Color color)
		{
			super(color == null ? "default" : BarColor.save(color), 18, 18);
			this.color = color;
			setToolTipText(color == null ? "RuneLite's" : null);
		}

		@Override
		void pick()
		{
			plugin.saveBarColor(skill, color == null ? null : BarColor.save(color));
		}

		@Override
		boolean isInUse()
		{
			return Objects.equals(color, getPickedColor()) && DefaultBarColor.find(plugin.getPickedBarColor(skill)) == null;
		}

		Color getFill()
		{
			return shown(color);
		}

		/** As the bar shows it, which can be a little lighter or darker than what was picked. */
		Color shown(Color picked)
		{
			return BarColor.of(skill, picked == null ? null : BarColor.save(picked), 0);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			g.setColor(getFill());
			g.fillRect(0, 0, getWidth(), getHeight());
			if (isInUse())
			{
				g.setColor(Color.BLACK);
				g.drawRect(1, 1, getWidth() - 3, getHeight() - 3);
				g.setColor(Color.WHITE);
				g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			}
		}
	}

	/**
	 * Opens RuneLite's colour picker. Shows the picked colour when it isn't one of the others.
	 */
	private class OtherColor extends Swatch
	{
		OtherColor()
		{
			super(ColorScheme.DARKER_GRAY_COLOR);
			setName("other");
			setToolTipText("Any colour");
		}

		@Override
		void pick()
		{
			plugin.openBarColorPicker(skill, getInvoker());
			TargetPopup.this.setVisible(false);
		}

		@Override
		boolean isInUse()
		{
			final Color picked = getPickedColor();
			return picked != null && !COLORS.contains(picked);
		}

		@Override
		Color getFill()
		{
			return isInUse() ? shown(getPickedColor()) : ColorScheme.DARKER_GRAY_COLOR;
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			super.paintComponent(g);
			if (!isInUse())
			{
				g.setColor(ColorScheme.MEDIUM_GRAY_COLOR);
				g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
			}
			g.setColor(BarColor.contrast(Color.WHITE, getFill()) < 3 ? Color.BLACK : Color.WHITE);
			g.fillRect(getWidth() / 2 - 4, getHeight() / 2, 9, 1);
			g.fillRect(getWidth() / 2, getHeight() / 2 - 4, 1, 9);
		}
	}
}
