package com.goalxptracker;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import net.runelite.api.SpritePixels;
import net.runelite.client.ui.overlay.Overlay;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * "Match resource pack", with made-up artwork in one colour for the background and an edge you can see through.
 */
public class GameFrameTest
{
	private static final Color STONE = new Color(60, 50, 40);
	private static final Color PACK = new Color(20, 30, 90);
	private static final Color LIGHT_PACK = new Color(170, 140, 110);
	/** See-through, so what the box draws near it can be checked. */
	private static final Color EDGE = new Color(0, 0, 0, 0);
	private static final Color QUIET = new Color(190, 190, 190);

	private final ReplicaTracker tracker = new ReplicaTracker();
	private Dimension size;

	@Before
	public void logIn() throws Exception
	{
		for (int sprite : GameFrame.SPRITES)
		{
			tracker.sprites.put(sprite, image(sprite == GameFrame.SPRITES[0] ? STONE : EDGE));
		}
		tracker.xp.put(Skill.FISHING, 9_500_000);
		tracker.xp.put(Skill.COOKING, 1_000_000);
		tracker.launch().login().pass(1000);
		tracker.typeTarget(Skill.FISHING, "99");
		tracker.typeTarget(Skill.COOKING, "80");
		tracker.gain(Skill.COOKING, 100);
		tracker.gain(Skill.FISHING, 100);
	}

	private static BufferedImage image(Color color)
	{
		return image(color, 9, 9);
	}

	private static BufferedImage image(Color color, int width, int height)
	{
		final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D graphics = image.createGraphics();
		graphics.setColor(color);
		graphics.fillRect(0, 0, width, height);
		graphics.dispose();
		return image;
	}

	private void wear(Color color)
	{
		final SpritePixels sprite = Mockito.mock(SpritePixels.class);
		Mockito.when(sprite.getWidth()).thenReturn(9);
		Mockito.when(sprite.getHeight()).thenReturn(9);
		Mockito.when(sprite.toBufferedImage()).thenReturn(image(color));
		tracker.pack.put(GameFrame.SPRITES[0], sprite);
	}

	private BufferedImage draw(CanvasBox box)
	{
		tracker.pickCanvasBox(box);
		final Overlay overlay = box == CanvasBox.CLASSIC
			? tracker.overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).findFirst().get() : tracker.canvasBoxOverlay;
		BufferedImage image = null;
		// Classic takes a few frames to settle, as RuneLite's does
		for (int i = 0; i < 4; i++)
		{
			image = new BufferedImage(250, 200, BufferedImage.TYPE_INT_ARGB);
			size = overlay.render(image.createGraphics());
		}
		return image;
	}

	private static Color at(BufferedImage image, int x, int y)
	{
		return new Color(image.getRGB(x, y), true);
	}

	private void assertBackground(Color expected)
	{
		for (CanvasBox box : CanvasBox.values())
		{
			assertEquals(box.toString(), expected, at(draw(box), 2, 2));
		}
	}

	@Test
	public void everyStyleLooksLikeThePack()
	{
		for (Color pack : new Color[]{PACK, LIGHT_PACK, STONE})
		{
			wear(pack);
			tracker.tick();
			assertBackground(pack);
		}
	}

	@Test
	public void nothingChangesWithoutAPack()
	{
		final List<BufferedImage> before = drawAll();
		tracker.settings.put("matchResourcePack", false);
		assertSame(before, drawAll());
		tracker.settings.remove("matchResourcePack");
		wear(PACK);
		tracker.tick();
		assertBackground(PACK);
		tracker.pack.clear();
		tracker.tick();
		assertSame(before, drawAll());
	}

	@Test
	public void offIgnoresThePack()
	{
		final List<BufferedImage> before = drawAll();
		tracker.settings.put("matchResourcePack", false);
		wear(PACK);
		tracker.tick();
		assertSame(before, drawAll());
	}

	private List<BufferedImage> drawAll()
	{
		return Arrays.stream(CanvasBox.values()).map(this::draw).collect(Collectors.toList());
	}

	private static void assertSame(List<BufferedImage> expected, List<BufferedImage> actual)
	{
		for (int i = 0; i < expected.size(); i++)
		{
			final int width = expected.get(i).getWidth();
			final int height = expected.get(i).getHeight();
			assertArrayEquals(CanvasBox.values()[i].toString(), expected.get(i).getRGB(0, 0, width, height, null, 0, width),
				actual.get(i).getRGB(0, 0, width, height, null, 0, width));
		}
	}

	/** The game loads its own artwork late after starting. */
	@Test
	public void waitsForTheGamesArtwork()
	{
		final Map<Integer, BufferedImage> artwork = new HashMap<>(tracker.sprites);
		final List<BufferedImage> before = drawAll();
		tracker.sprites.clear();
		wear(PACK);
		tracker.tick();
		assertSame(before, drawAll());
		tracker.sprites.putAll(artwork);
		tracker.tick();
		assertBackground(PACK);
	}

	@Test
	public void nothingTouchesTheEdge()
	{
		wear(PACK);
		tracker.tick();
		for (CanvasBox box : CanvasBox.values())
		{
			final BufferedImage image = draw(box);
			for (int x = 1; x < size.width - 1; x++)
			{
				assertEquals(box + " top " + x, PACK, at(image, x, 1));
				assertEquals(box + " bottom " + x, PACK, at(image, x, size.height - 2));
			}
			for (int y = 1; y < 20; y++)
			{
				assertEquals(box + " left " + y, PACK, at(image, 1, y));
				assertEquals(box + " right " + y, PACK, at(image, size.width - 2, y));
			}
		}
	}

	@Test
	public void noGreyTextOnALightPack()
	{
		wear(PACK);
		tracker.tick();
		assertTrue(hasGrey(draw(CanvasBox.ONE_BOX)));
		wear(LIGHT_PACK);
		tracker.tick();
		assertFalse(hasGrey(draw(CanvasBox.ONE_BOX)));
	}

	private static boolean hasGrey(BufferedImage image)
	{
		for (int i = 0; i < image.getWidth() * image.getHeight(); i++)
		{
			if (at(image, i % image.getWidth(), i / image.getWidth()).equals(QUIET))
			{
				return true;
			}
		}
		return false;
	}

	/** Each Slim bar is as tall as its frame, and the skill under the mouse has to be the one you see. */
	@Test
	public void theMouseFindsTheRightSkill()
	{
		wear(PACK);
		tracker.tick();
		final BufferedImage image = draw(CanvasBox.SLIM_BARS);
		final CanvasBoxOverlay box = (CanvasBoxOverlay) tracker.canvasBoxOverlay;
		int gap = 0;
		while (at(image, 30, gap + 1).getAlpha() != 0 || at(image, 2, gap + 1).getAlpha() != 0)
		{
			gap++;
		}
		assertTrue(gap > 25 && gap < size.height / 2 + 2);
		assertFalse(box.rowAt(gap - 2).getSkill() == box.rowAt(gap + 4).getSkill());
		assertEquals(box.rowAt(0).getSkill(), box.rowAt(gap - 2).getSkill());
		assertEquals(box.rowAt(size.height - 1).getSkill(), box.rowAt(gap + 4).getSkill());
	}

	/** Packs hide an edge by leaving its artwork empty. */
	@Test
	public void emptyArtworkIsFine()
	{
		for (int sprite : GameFrame.SPRITES)
		{
			tracker.pack.put(sprite, Mockito.mock(SpritePixels.class));
		}
		wear(PACK);
		tracker.tick();
		assertBackground(PACK);
	}

	/** The game keeps an edge as a thin strip, where packs have a whole square. A pack that leaves the edges alone gets the strips. */
	@Test
	public void theGamesOwnEdgesStayThin()
	{
		final Color edge = Color.RED;
		for (int i = 1; i <= 4; i++)
		{
			tracker.sprites.put(GameFrame.SPRITES[i], i <= 2 ? image(edge, 2, 9) : image(edge, 9, 2));
		}
		wear(PACK);
		tracker.tick();
		for (CanvasBox box : CanvasBox.values())
		{
			final BufferedImage image = draw(box);
			final int right = size.width - 1;
			final int bottom = size.height - 1;
			for (int in = 0; in < 3; in++)
			{
				final Color expected = in < 2 ? edge : PACK;
				assertEquals(box + " left " + in, expected, at(image, in, 12));
				assertEquals(box + " right " + in, expected, at(image, right - in, 12));
				assertEquals(box + " top " + in, expected, at(image, 12, in));
				assertEquals(box + " bottom " + in, expected, at(image, 12, bottom - in));
			}
		}
	}
}
