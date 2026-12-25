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
import java.awt.Point;
import java.awt.Rectangle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.util.QuantityFormatter;

/**
 * Shows a skill's target against the edge of the box the game shows when you hover that skill. The game's box is only
 * read, so it doesn't matter what other plugins add to it.
 */
class TargetHoverOverlay extends Overlay
{
	private static final Pattern SKILL_LINE = Pattern.compile("^([A-Za-z]+) XP:");
	private static final Color BOX = new Color(255, 255, 160);
	private static final int PADDING = 4;
	private static final int LINE_HEIGHT = 12;
	private static final int BAR_HEIGHT = 15;
	private static final int TEXT_GAP = 4;
	private static final int HEIGHT = LINE_HEIGHT * 2 + BAR_HEIGHT + PADDING * 3;

	private final Client client;
	private final GoalXpTrackerPlugin plugin;

	TargetHoverOverlay(Client client, GoalXpTrackerPlugin plugin)
	{
		super(plugin);
		this.client = client;
		this.plugin = plugin;
		setPosition(OverlayPosition.DYNAMIC);
		// Drawn above RuneLite's own tooltips too.
		setLayer(OverlayLayer.ALWAYS_ON_TOP);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		final Widget gameBox = client.getWidget(InterfaceID.Stats.TOOLTIP);
		if (gameBox == null || gameBox.isHidden() || client.isMenuOpen())
		{
			return null;
		}
		final Skill skill = findSkill(gameBox);
		final Target target = skill == null ? null : plugin.getTarget(skill);
		if (target == null || plugin.isHiddenMaxed(skill))
		{
			return null;
		}

		final int xp = client.getSkillExperience(skill);
		final double progress = progress(target, xp);
		final String[][] lines = {
			{"Target XP:", QuantityFormatter.formatNumber(target.getEndXp())},
			{"Until target:", QuantityFormatter.formatNumber(Math.max(0, target.getEndXp() - xp))},
		};

		graphics.setFont(FontManager.getRunescapeFont());
		final FontMetrics text = graphics.getFontMetrics();
		int width = gameBox.getBounds().width;
		for (String[] line : lines)
		{
			width = Math.max(width, text.stringWidth(line[0]) + TEXT_GAP + text.stringWidth(line[1]) + PADDING * 2);
		}
		// The game puts its box above the skill when there's no room below. Ours then goes above that box, so it doesn't cover the skill.
		final boolean above = client.getMouseCanvasPosition().getY() >= gameBox.getBounds().getMaxY();
		final Point place = place(gameBox.getBounds(), above, width, HEIGHT, client.getCanvasWidth(), client.getCanvasHeight());
		final int x = place.x;
		final int y = place.y;

		graphics.setColor(BOX);
		graphics.fillRect(x, y, width, HEIGHT);
		graphics.setColor(Color.BLACK);
		graphics.drawRect(x, y, width - 1, HEIGHT - 1);

		int baseline = y + PADDING + LINE_HEIGHT;
		for (String[] line : lines)
		{
			graphics.drawString(line[0], x + PADDING, baseline);
			graphics.drawString(line[1], x + width - PADDING - text.stringWidth(line[1]), baseline);
			baseline += LINE_HEIGHT;
		}

		final Rectangle bar = new Rectangle(x + PADDING, y + HEIGHT - PADDING - BAR_HEIGHT, width - PADDING * 2, BAR_HEIGHT);
		graphics.setColor(BarColor.EMPTY);
		graphics.fill(bar);
		final BarColor color = plugin.getBarColor(skill, progress);
		final int filled = (int) (bar.width * progress);
		graphics.setColor(color.getColor());
		graphics.fillRect(bar.x, bar.y, filled, bar.height);

		graphics.setFont(FontManager.getRunescapeSmallFont());
		final FontMetrics small = graphics.getFontMetrics();
		final String percent = percent(progress);
		final int percentX = bar.x + (bar.width - small.stringWidth(percent)) / 2;
		final int percentY = bar.y + (bar.height + small.getAscent()) / 2;
		graphics.setColor(Color.BLACK);
		graphics.drawString(percent, percentX + 1, percentY + 1);
		graphics.setColor(Color.WHITE);
		graphics.drawString(percent, percentX, percentY);
		if (color.isDarkText())
		{
			final Graphics2D filledPart = (Graphics2D) graphics.create();
			filledPart.clipRect(bar.x, bar.y, filled, bar.height);
			filledPart.setColor(color.getColor());
			filledPart.fill(bar);
			filledPart.setColor(Color.BLACK);
			filledPart.drawString(percent, percentX, percentY);
			filledPart.dispose();
		}
		return null;
	}

	static double progress(Target target, int xp)
	{
		return Math.max(0, Math.min(1, (double) (xp - target.getStartXp()) / (target.getEndXp() - target.getStartXp())));
	}

	/** Rounded down, so it never says 100% early. */
	static String percent(double progress)
	{
		return String.format(Locale.ENGLISH, "%.2f%%", Math.floor(progress * 10_000 + 1e-9) / 100);
	}

	/** The skill in the game's "Attack XP:" line, or null. */
	private static Skill findSkill(Widget gameBox)
	{
		final Widget[] children = gameBox.getChildren();
		if (children == null)
		{
			return null;
		}
		for (Widget child : children)
		{
			final Matcher line = SKILL_LINE.matcher(child == null || child.getText() == null ? "" : child.getText());
			if (line.find())
			{
				for (Skill skill : Skill.values())
				{
					if (skill.getName().equalsIgnoreCase(line.group(1)))
					{
						return skill;
					}
				}
			}
		}
		return null;
	}

	/** Above or below the game's box so they share a border, or beside it when there's no room. */
	static Point place(Rectangle gameBox, boolean above, int width, int height, int canvasWidth, int canvasHeight)
	{
		final int y = above ? gameBox.y - height + 1 : gameBox.y + gameBox.height - 1;
		if (y >= 0 && y + height <= canvasHeight)
		{
			return new Point(Math.max(0, Math.min(gameBox.x, canvasWidth - width)), y);
		}
		final int left = gameBox.x - width + 1;
		// Line it up with the edge nearest the skill, so it doesn't cover the skill.
		final int beside = above ? gameBox.y + gameBox.height - height : gameBox.y;
		return new Point(left >= 0 ? left : gameBox.x + gameBox.width - 1, Math.max(0, Math.min(beside, canvasHeight - height)));
	}
}
