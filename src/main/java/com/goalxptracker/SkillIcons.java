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

import com.google.common.collect.ImmutableMap;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.util.ImageUtil;

/**
 * The skill icons as the player's resource pack draws them. RuneLite's own fill in for the ones a pack leaves alone.
 */
class SkillIcons extends SkillIconManager
{
	/** RuneLite's icons fit in these, and the rows are made for them. */
	private static final int BIG = 25;
	private static final int SMALL = 16;
	/** RuneLite's copies of the game's icons are off by at most this much. */
	private static final int SAME_COLOR = 32;

	static final Map<Skill, Integer> SPRITES = ImmutableMap.<Skill, Integer>builder()
		.put(Skill.ATTACK, SpriteID.Staticons.ATTACK)
		.put(Skill.STRENGTH, SpriteID.Staticons.STRENGTH)
		.put(Skill.DEFENCE, SpriteID.Staticons.DEFENCE)
		.put(Skill.RANGED, SpriteID.Staticons.RANGED)
		.put(Skill.PRAYER, SpriteID.Staticons.PRAYER)
		.put(Skill.MAGIC, SpriteID.Staticons.MAGIC)
		.put(Skill.HITPOINTS, SpriteID.Staticons.HITPOINTS)
		.put(Skill.AGILITY, SpriteID.Staticons.AGILITY)
		.put(Skill.HERBLORE, SpriteID.Staticons.HERBLORE)
		.put(Skill.THIEVING, SpriteID.Staticons.THIEVING)
		.put(Skill.CRAFTING, SpriteID.Staticons.CRAFTING)
		.put(Skill.FLETCHING, SpriteID.Staticons.FLETCHING)
		.put(Skill.MINING, SpriteID.Staticons.MINING)
		.put(Skill.SMITHING, SpriteID.Staticons.SMITHING)
		.put(Skill.FISHING, SpriteID.Staticons.FISHING)
		.put(Skill.COOKING, SpriteID.Staticons.COOKING)
		.put(Skill.FIREMAKING, SpriteID.Staticons.FIREMAKING)
		.put(Skill.WOODCUTTING, SpriteID.Staticons.WOODCUTTING)
		.put(Skill.RUNECRAFT, SpriteID.Staticons2.RUNECRAFT)
		.put(Skill.SLAYER, SpriteID.Staticons2.SLAYER)
		.put(Skill.FARMING, SpriteID.Staticons2.FARMING)
		.put(Skill.HUNTER, SpriteID.Staticons2.HUNTER)
		.put(Skill.CONSTRUCTION, SpriteID.Staticons2.CONSTRUCTION)
		.put(Skill.SAILING, SpriteID.Staticons2.SAILING)
		.build();
	static final int TOTAL = SpriteID.Staticons2.TOTAL;

	private final Client client;
	private final XpTrackerConfig config;
	private final BufferedImage ownTotal = ImageUtil.loadImageResource(SkillIconManager.class, "/skill_icons/overall.png");

	/** What the pack put in place of each sprite. */
	private Map<Integer, SpritePixels> replaced = Collections.emptyMap();
	/** Only what the pack draws differently. The side panel reads these on Swing's thread. */
	private volatile Map<Skill, BufferedImage> big = Collections.emptyMap();
	private volatile Map<Skill, BufferedImage> small = Collections.emptyMap();
	private volatile BufferedImage total = ownTotal;

	@Inject
	SkillIcons(Client client, XpTrackerConfig config)
	{
		this.client = client;
		this.config = config;
	}

	/**
	 * Reads the icons again if the player switched packs. Packs don't say when they do that, so this looks for it.
	 *
	 * @return whether the pack's icons changed
	 */
	boolean update()
	{
		final Map<Integer, SpritePixels> now = new HashMap<>();
		if (config.matchResourcePack())
		{
			final Map<Integer, SpritePixels> packs = client.getSpriteOverrides();
			SPRITES.values().forEach(sprite -> now.put(sprite, packs.get(sprite)));
			now.put(TOTAL, packs.get(TOTAL));
			now.values().removeIf(sprite -> sprite == null);
		}
		if (now.equals(replaced))
		{
			return false;
		}
		replaced = now;

		final Map<Skill, BufferedImage> newBig = new EnumMap<>(Skill.class);
		final Map<Skill, BufferedImage> newSmall = new EnumMap<>(Skill.class);
		SPRITES.forEach((skill, sprite) ->
		{
			final BufferedImage icon = read(now.get(sprite), super.getSkillImage(skill, false));
			if (icon != null)
			{
				newBig.put(skill, fit(icon, BIG));
				// The pack's own small icons are smaller than RuneLite's, and some packs forget to change them
				newSmall.put(skill, fit(icon, SMALL));
			}
		});
		big = newBig;
		small = newSmall;
		final BufferedImage packTotal = read(now.get(TOTAL), ownTotal);
		total = packTotal == null ? ownTotal : fit(packTotal, ownTotal.getWidth());
		return true;
	}

	@Override
	public BufferedImage getSkillImage(Skill skill, boolean small)
	{
		final BufferedImage icon = (small ? this.small : big).get(skill);
		return icon == null ? super.getSkillImage(skill, small) : icon;
	}

	/** The room for it, the same with every pack, so the rows below don't move. */
	Dimension getTotalSize()
	{
		return new Dimension(ownTotal.getWidth(), ownTotal.getHeight());
	}

	BufferedImage getTotal()
	{
		return total;
	}

	/** Without the empty space around it, which RuneLite's icons don't have. Null if there's nothing in it, or it's the game's own. */
	private static BufferedImage read(SpritePixels sprite, BufferedImage own)
	{
		if (sprite == null || sprite.getWidth() <= 0 || sprite.getHeight() <= 0)
		{
			return null;
		}
		final BufferedImage image = sprite.toBufferedImage();
		final Rectangle drawn = new Rectangle(-1, -1);
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				if (image.getRGB(x, y) >>> 24 != 0)
				{
					drawn.add(new Rectangle(x, y, 1, 1));
				}
			}
		}
		if (drawn.isEmpty())
		{
			return null;
		}
		final BufferedImage icon = image.getSubimage(drawn.x, drawn.y, drawn.width, drawn.height);
		return isSame(icon, own) ? null : icon;
	}

	private static boolean isSame(BufferedImage icon, BufferedImage own)
	{
		if (icon.getWidth() != own.getWidth() || icon.getHeight() != own.getHeight())
		{
			return false;
		}
		for (int y = 0; y < icon.getHeight(); y++)
		{
			for (int x = 0; x < icon.getWidth(); x++)
			{
				final Color a = new Color(icon.getRGB(x, y), true);
				final Color b = new Color(own.getRGB(x, y), true);
				if (a.getAlpha() != b.getAlpha() || a.getAlpha() != 0 && (Math.abs(a.getRed() - b.getRed()) > SAME_COLOR
					|| Math.abs(a.getGreen() - b.getGreen()) > SAME_COLOR || Math.abs(a.getBlue() - b.getBlue()) > SAME_COLOR))
				{
					return false;
				}
			}
		}
		return true;
	}

	private static BufferedImage fit(BufferedImage icon, int size)
	{
		final int longest = Math.max(icon.getWidth(), icon.getHeight());
		return longest <= size ? icon
			: ImageUtil.resizeImage(icon, Math.max(1, icon.getWidth() * size / longest), Math.max(1, icon.getHeight() * size / longest));
	}
}
