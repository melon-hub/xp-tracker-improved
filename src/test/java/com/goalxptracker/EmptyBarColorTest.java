package com.goalxptracker;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.api.SpritePixels;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/** "Empty bar colour", in every place a bar is drawn. The target hover's bar is in TargetHoverTest. */
public class EmptyBarColorTest
{
	private static final Skill SKILL = Skill.FISHING;
	private static final Color BLUE = new Color(40, 70, 110);
	/** One in the empty part of each picture's bar, away from the text and the lines. */
	private static final Map<String, int[]> SPOTS = Map.of("ONE_BOX", new int[]{100, 25}, "SLIM_BARS", new int[]{100, 21}, "CLASSIC", new int[]{100, 43});

	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.settings.put("showIntermediateLevels", true);
		for (int sprite : GameFrame.SPRITES)
		{
			tracker.sprites.put(sprite, image(sprite == GameFrame.SPRITES[0] ? Color.DARK_GRAY : new Color(0, 0, 0, 0)));
		}
		tracker.xp.put(SKILL, 800_000);
		tracker.launch().login().pass(1000);
		tracker.typeTarget(SKILL, "80");
		tracker.gain(SKILL, 100_000);
	}

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	private static BufferedImage image(Color color)
	{
		final BufferedImage image = new BufferedImage(9, 9, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D graphics = image.createGraphics();
		graphics.setColor(color);
		graphics.fillRect(0, 0, 9, 9);
		return image;
	}

	private void wear(Color color)
	{
		final SpritePixels sprite = Mockito.mock(SpritePixels.class);
		Mockito.when(sprite.getWidth()).thenReturn(9);
		Mockito.when(sprite.getHeight()).thenReturn(9);
		Mockito.when(sprite.toBufferedImage()).thenReturn(image(color));
		tracker.pack.put(GameFrame.SPRITES[0], sprite);
		tracker.tick();
	}

	private void pick(Color color) throws Exception
	{
		tracker.settings.put("emptyBarColor", color);
		final ConfigChanged event = new ConfigChanged();
		event.setGroup(GoalXpTrackerPlugin.CONFIG_GROUP);
		event.setKey("emptyBarColor");
		tracker.plugin.onConfigChanged(event);
		SwingUtilities.invokeAndWait(() -> { });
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
			image = new BufferedImage(200, 80, BufferedImage.TYPE_INT_ARGB);
			overlay.render(image.createGraphics());
		}
		return image;
	}

	private Map<String, BufferedImage> drawAll()
	{
		final Map<String, BufferedImage> all = new LinkedHashMap<>();
		Arrays.stream(CanvasBox.values()).forEach(box -> all.put(box.name(), draw(box)));
		all.put("side panel", tracker.drawPanel(true));
		return all;
	}

	private static int[] pixels(BufferedImage image)
	{
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

	private static int count(BufferedImage image, Color color)
	{
		return (int) Arrays.stream(pixels(image)).filter(pixel -> pixel == color.getRGB()).count();
	}

	/** Nobody's bars change until they pick a colour. Each place has the brown it had before this was a setting. */
	@Test
	public void startsAsEachBarsOwnColour() throws Exception
	{
		for (Color pack : new Color[]{null, new Color(25, 25, 30), new Color(200, 190, 170)})
		{
			if (pack != null)
			{
				wear(pack);
			}
			tracker.settings.remove("emptyBarColor");
			final Map<String, BufferedImage> before = drawAll();
			assertTrue(count(before.get("ONE_BOX"), new Color(36, 32, 27)) > 300);
			assertTrue(count(before.get("SLIM_BARS"), new Color(36, 32, 27)) > 100);
			assertTrue(count(before.get("CLASSIC"), new Color(61, 56, 49)) > 300);
			assertTrue(count(before.get("side panel"), new Color(61, 56, 49)) > 300);
			pick(BLUE);
			drawAll().forEach((where, image) ->
			{
				assertTrue(where, count(image, BLUE) > 100);
				assertEquals(where, 0, count(image, new Color(36, 32, 27)) + count(image, new Color(61, 56, 49)));
			});
			// What "Reset" saves
			pick(new Color(36, 32, 27));
			drawAll().forEach((where, image) -> assertArrayEquals(where, pixels(before.get(where)), pixels(image)));
		}
	}

	/** Only the empty part, so the fill and the text stay the same. */
	@Test
	public void changesNothingButTheEmptyPart() throws Exception
	{
		pick(new Color(61, 56, 50));
		final Map<String, BufferedImage> before = drawAll();
		pick(new Color(60, 56, 49));
		drawAll().forEach((where, image) ->
		{
			final int[] was = pixels(before.get(where));
			final int[] is = pixels(image);
			for (int i = 0; i < is.length; i++)
			{
				if (was[i] == new Color(61, 56, 50).getRGB())
				{
					assertEquals(where, new Color(60, 56, 49).getRGB(), is[i]);
				}
			}
			assertEquals(where, count(before.get(where), Color.WHITE), count(image, Color.WHITE));
		});
	}

	/** With no opacity the box behind shows, and a half see-through colour is mixed with it once, not twice. */
	@Test
	public void lowerOpacityShowsWhatsBehind() throws Exception
	{
		final Color pack = new Color(25, 50, 45);
		wear(pack);
		for (int alpha : new int[]{0, 1, 128, 254, 255})
		{
			pick(new Color(40, 70, 110, alpha));
			final Color expected = BarColor.over(new Color(40, 70, 110, alpha), pack);
			for (CanvasBox box : CanvasBox.values())
			{
				final int[] spot = SPOTS.get(box.name());
				assertClose(box + " " + alpha, expected, new Color(draw(box).getRGB(spot[0], spot[1])));
			}
			final Color side = BarColor.over(new Color(40, 70, 110, alpha), ColorScheme.DARKER_GRAY_COLOR);
			assertTrue("side panel " + alpha, count(tracker.drawPanel(true), side) > 100);
		}
	}

	private static void assertClose(String where, Color expected, Color actual)
	{
		assertEquals(where, expected.getRed(), actual.getRed(), 1);
		assertEquals(where, expected.getGreen(), actual.getGreen(), 1);
		assertEquals(where, expected.getBlue(), actual.getBlue(), 1);
	}

	/** Or moving the opacity a little would make some bars another brown. */
	@Test
	public void onlyLoweringTheOpacityKeepsEachBarsOwnColour()
	{
		for (Color own : new Color[]{BarColor.EMPTY, CanvasBoxOverlay.EMPTY_BAR})
		{
			assertEquals(own, BarColor.empty(new Color(36, 32, 27), own));
			final Color shown = BarColor.empty(new Color(36, 32, 27, 200), own);
			assertEquals(new Color(own.getRed(), own.getGreen(), own.getBlue(), 200), shown);
		}
	}

	/** RuneLite's box is see-through too, so the lines have to work in a cave and on snow. */
	@Test
	public void levelLinesCanBeSeenInAnyPlace()
	{
		final Color box = new Color(70, 61, 50, 156);
		Mockito.when(tracker.runeLiteConfig.overlayBackgroundColor()).thenReturn(box);
		for (Skill skill : Skill.values())
		{
			final Color line = BarColor.lineAhead(BarColor.of(skill, null, 0), tracker.plugin.getBoxColor());
			for (Color ground : new Color[]{Color.BLACK, Color.GRAY, new Color(200, 200, 200)})
			{
				assertTrue(skill + " " + ground, BarColor.contrast(line, BarColor.over(box, ground)) > 1.5);
			}
		}
	}

	/** White text is on it. */
	@Test
	public void veryLightColoursAreTonedDown()
	{
		for (Color light : new Color[]{Color.WHITE, Color.YELLOW, Color.CYAN, Color.LIGHT_GRAY})
		{
			final Color shown = BarColor.empty(light, BarColor.EMPTY);
			assertTrue(light + " " + shown, BarColor.contrast(Color.WHITE, shown) >= BarColor.MIN_TEXT_CONTRAST);
		}
		for (Color fine : new Color[]{Color.BLACK, Color.RED, BLUE})
		{
			assertEquals(fine, BarColor.empty(fine, BarColor.EMPTY));
		}
	}

	/** Level lines are as easy to see as they were, whatever is behind them. */
	@Test
	public void levelLinesStandOutOnEveryColour() throws Exception
	{
		wear(new Color(200, 190, 170));
		for (Color color : new Color[]{BLUE, Color.BLACK, Color.WHITE, new Color(0, 0, 0, 0), new Color(0, 120, 0, 60)})
		{
			pick(color);
			for (CanvasBox box : CanvasBox.values())
			{
				final BufferedImage image = draw(box);
				final int[] spot = SPOTS.get(box.name());
				final Color empty = new Color(image.getRGB(spot[0], spot[1]));
				final long lines = Arrays.stream(image.getRGB(spot[0], spot[1], 75, 1, null, 0, 75))
					.filter(pixel -> BarColor.contrast(new Color(pixel), empty) > 1.5).count();
				assertTrue(box + " " + color, lines > 0);
			}
		}
	}

	/** The lines still show, and nothing throws. */
	@Test
	public void sameColourAsTheFill() throws Exception
	{
		final Color fill = BarColor.of(SKILL, null, 0);
		tracker.settings.put("showIntermediateLevels", false);
		pick(fill);
		final Map<String, BufferedImage> without = drawAll();
		tracker.settings.put("showIntermediateLevels", true);
		pick(fill);
		drawAll().forEach((where, image) ->
		{
			assertTrue(where, count(without.get(where), fill) > 300);
			// Three levels to go and two passed, each a few pixels high
			assertTrue(where, count(image, BarColor.lineAhead(fill, fill)) >= 3);
		});
	}

	/** RuneLite's picker saves its colour when it's closed, and a reset on RuneLite's page doesn't close ours. */
	@Test
	public void resetElsewhereClosesOurPicker() throws Exception
	{
		for (boolean emptyBar : new boolean[]{true, false})
		{
			final RuneliteColorPicker picker = Mockito.mock(RuneliteColorPicker.class);
			final ColorPickerManager pickers = Mockito.mock(ColorPickerManager.class);
			Mockito.when(pickers.create(Mockito.nullable(Component.class), Mockito.any(), Mockito.any(), Mockito.anyBoolean())).thenReturn(picker);
			final Field field = GoalXpTrackerPlugin.class.getDeclaredField("colorPickerManager");
			field.setAccessible(true);
			field.set(tracker.plugin, pickers);
			if (emptyBar)
			{
				tracker.plugin.openEmptyBarColorPicker("Empty bar colour", null);
			}
			else
			{
				tracker.plugin.openBarColorPicker(SKILL, null);
			}

			Mockito.when(picker.getSelectedColor()).thenReturn(BLUE);
			if (emptyBar)
			{
				pick(BLUE);
				Mockito.verify(picker, Mockito.never()).dispose();
			}
			pick(BarColor.EMPTY_START);
			Mockito.verify(picker, Mockito.times(emptyBar ? 1 : 0)).dispose();
		}
	}
}
