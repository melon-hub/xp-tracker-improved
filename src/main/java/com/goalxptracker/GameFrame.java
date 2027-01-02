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
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Map;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.SpritePixels;
import net.runelite.api.gameval.SpriteID;
import net.runelite.client.game.SpriteManager;

/**
 * The game's dark background with the stone edge of its buttons, the way a resource pack draws them. Without a pack there's no
 * frame, and the boxes keep RuneLite's background.
 */
class GameFrame
{
	/** How much room a box needs on each side to stay clear of the corners. */
	static final int EDGE = 3;
	/** The size of the edge's sprites. */
	private static final int PIECE = 9;
	/** Above this, grey text is hard to read on it. */
	private static final int LIGHT = 100;

	/** The background, then the sides, then the corners on top of those. */
	static final int[] SPRITES = {
		SpriteID.TRADEBACKING_DARK,
		SpriteID.V2StoneButton.LEFT, SpriteID.V2StoneButton.RIGHT, SpriteID.V2StoneButton.TOP, SpriteID.V2StoneButton.BOTTOM,
		SpriteID.V2StoneButton.TOP_LEFT, SpriteID.V2StoneButton.TOP_RIGHT, SpriteID.V2StoneButton.BOTTOM_LEFT, SpriteID.V2StoneButton.BOTTOM_RIGHT,
	};

	private final Client client;
	private final SpriteManager spriteManager;

	/** What a pack put in place of each sprite, or null for the game's own. */
	private final SpritePixels[] replaced = new SpritePixels[SPRITES.length];
	/** Null without a pack, and until all of them are loaded. The settings preview reads it on Swing's thread. */
	private volatile BufferedImage[] images;
	private volatile boolean light;
	private volatile Color color;

	@Inject
	GameFrame(Client client, SpriteManager spriteManager)
	{
		this.client = client;
		this.spriteManager = spriteManager;
	}

	/**
	 * Loads the sprites again if the player switched packs. Packs don't say when they do that, so this looks for it.
	 *
	 * @return whether it looks different now
	 */
	boolean update()
	{
		final Map<Integer, SpritePixels> packs = client.getSpriteOverrides();
		boolean changed = false;
		boolean hasPack = false;
		for (int i = 0; i < SPRITES.length; i++)
		{
			final SpritePixels pack = packs.get(SPRITES[i]);
			changed |= pack != replaced[i];
			hasPack |= pack != null;
			replaced[i] = pack;
		}
		if (!changed && (images != null || !hasPack))
		{
			return false;
		}

		final BufferedImage[] before = images;
		images = hasPack ? load() : null;
		return before != images;
	}

	/** The game's own sprites fill in for the ones a pack leaves alone. Null if the game hasn't loaded those yet. */
	private BufferedImage[] load()
	{
		final BufferedImage[] loaded = new BufferedImage[SPRITES.length];
		for (int i = 0; i < SPRITES.length; i++)
		{
			loaded[i] = replaced[i] == null ? spriteManager.getSprite(SPRITES[i], 0) : toImage(replaced[i]);
			if (loaded[i] == null)
			{
				return null;
			}
		}
		measure(loaded[0]);
		return loaded;
	}

	/** Packs leave out an edge by making its sprite empty, and an image can't be. Not tiny, or it takes long to fill a box with. */
	private static BufferedImage toImage(SpritePixels sprite)
	{
		return sprite.getWidth() <= 0 || sprite.getHeight() <= 0 ? new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB) : sprite.toBufferedImage();
	}

	private void measure(BufferedImage image)
	{
		long red = 0;
		long green = 0;
		long blue = 0;
		for (int y = 0; y < image.getHeight(); y++)
		{
			for (int x = 0; x < image.getWidth(); x++)
			{
				final Color color = new Color(image.getRGB(x, y));
				red += color.getRed();
				green += color.getGreen();
				blue += color.getBlue();
			}
		}
		final long pixels = (long) image.getWidth() * image.getHeight();
		color = new Color((int) (red / pixels), (int) (green / pixels), (int) (blue / pixels));
		light = (red + green + blue) / (3 * pixels) > LIGHT;
	}

	boolean isReady()
	{
		return images != null;
	}

	boolean isLight()
	{
		return light;
	}

	/** The background's average colour. */
	Color getColor()
	{
		return color;
	}

	void draw(Graphics2D graphics, Rectangle box)
	{
		final BufferedImage[] parts = images;
		if (parts == null)
		{
			return;
		}
		final int right = box.x + box.width - PIECE;
		final int bottom = box.y + box.height - PIECE;
		final int across = box.width - 2 * PIECE;
		final int down = box.height - 2 * PIECE;
		// Just inside the edge, whose corners are round
		tile(graphics, parts[0], box.x + 1, box.y + 1, box.width - 2, box.height - 2);
		// The game's own sides are thin strips, and a pack's are whole squares
		final int rightWidth = Math.min(PIECE, parts[2].getWidth());
		final int bottomHeight = Math.min(PIECE, parts[4].getHeight());
		tile(graphics, parts[1], box.x, box.y + PIECE, Math.min(PIECE, parts[1].getWidth()), down);
		tile(graphics, parts[2], box.x + box.width - rightWidth, box.y + PIECE, rightWidth, down);
		tile(graphics, parts[3], box.x + PIECE, box.y, across, Math.min(PIECE, parts[3].getHeight()));
		tile(graphics, parts[4], box.x + PIECE, box.y + box.height - bottomHeight, across, bottomHeight);
		tile(graphics, parts[5], box.x, box.y, PIECE, PIECE);
		tile(graphics, parts[6], right, box.y, PIECE, PIECE);
		tile(graphics, parts[7], box.x, bottom, PIECE, PIECE);
		tile(graphics, parts[8], right, bottom, PIECE, PIECE);
	}

	private static void tile(Graphics2D graphics, BufferedImage image, int x, int y, int width, int height)
	{
		final Graphics2D area = (Graphics2D) graphics.create();
		area.clipRect(x, y, width, height);
		for (int left = x; left < x + width; left += image.getWidth())
		{
			for (int top = y; top < y + height; top += image.getHeight())
			{
				area.drawImage(image, left, top, null);
			}
		}
		area.dispose();
	}
}
