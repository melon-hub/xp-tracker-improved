package com.goalxptracker;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.SkillColor;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * The target shown when hovering a skill in the skills tab, next to the game's own box. Better Skill Tooltips and
 * Easy Goal make that box taller and add lines under the first, so boxes with those are tried too.
 */
public class TargetHoverTest
{
	private static final String GAME = "%s XP:<br>Next level at:<br>Remaining XP:";
	private static final String BETTER_SKILL_TOOLTIPS = GAME + "<br>Goal XP:<br>Until goal:";
	private static final String EASY_GOAL = GAME + "<br>Target level:<br>Remaining:";

	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		for (Skill skill : Skill.values())
		{
			tracker.xp.put(skill, 671_529);
		}
		tracker.launch().login().pass(1000);
	}

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	private static Widget box(String text, Rectangle bounds)
	{
		Widget labels = Mockito.mock(Widget.class);
		Mockito.when(labels.getText()).thenReturn(text);
		Widget box = Mockito.mock(Widget.class);
		Mockito.when(box.getBounds()).thenReturn(bounds);
		// Background and border come before the text
		Mockito.when(box.getChildren()).thenReturn(new Widget[]{Mockito.mock(Widget.class), null, labels});
		return box;
	}

	/** Where ours was drawn on an otherwise see-through canvas, or null. */
	private Rectangle drawn(BufferedImage image)
	{
		Graphics2D g = image.createGraphics();
		tracker.hoverOverlay.render(g);
		g.dispose();
		Rectangle found = null;
		for (int x = 0; x < image.getWidth(); x++)
		{
			for (int y = 0; y < image.getHeight(); y++)
			{
				if (image.getRGB(x, y) >>> 24 != 0)
				{
					Rectangle pixel = new Rectangle(x, y, 1, 1);
					found = found == null ? pixel : found.union(pixel);
				}
			}
		}
		return found;
	}

	private Rectangle drawn()
	{
		return drawn(new BufferedImage(tracker.canvas.width, tracker.canvas.height, BufferedImage.TYPE_INT_ARGB));
	}

	@Test
	public void aReached99StopsShowingWhenItsHidden()
	{
		tracker.hoverBox = box("Attack XP:", new Rectangle(560, 250, 130, 43));
		tracker.settings.put("hideMaxed", true);
		tracker.typeTarget(Skill.ATTACK, "15m");
		tracker.setXp(Skill.ATTACK, 15_000_000);
		assertNotNull("reached just now", drawn());
		tracker.pass(11 * 60_000);
		assertNull("hidden", drawn());
		tracker.typeTarget(Skill.ATTACK, "16m");
		assertNotNull("a new target", drawn());
	}

	@Test
	public void showsForEverySkillWithATargetAndOnlyThen()
	{
		Rectangle bounds = new Rectangle(560, 250, 130, 43);
		for (Skill skill : Skill.values())
		{
			for (String text : new String[]{GAME, BETTER_SKILL_TOOLTIPS, EASY_GOAL})
			{
				tracker.hoverBox = box(String.format(text, skill.getName()), bounds);
				assertNull(skill + " has no target", drawn());
			}
			assertTrue(tracker.typeTarget(skill, "99"));
			for (String text : new String[]{GAME, BETTER_SKILL_TOOLTIPS, EASY_GOAL})
			{
				tracker.hoverBox = box(String.format(text, skill.getName()), bounds);
				assertNotNull(skill + " has a target", drawn());
			}
			tracker.choose(skill, "Clear target");
			assertNull(skill + " was cleared", drawn());
		}
	}

	@Test
	public void nothingWithoutASkillsBox() throws Exception
	{
		tracker.typeTarget(Skill.ATTACK, "99");
		Rectangle bounds = new Rectangle(560, 250, 130, 43);
		tracker.hoverBox = null;
		assertNull(drawn());
		tracker.hoverBox = box("Total XP:", bounds);
		assertNull(drawn());
		tracker.hoverBox = box("<col=ff0000>Attack:</col>", bounds);
		assertNull(drawn());
		tracker.hoverBox = box("Attack XP:", bounds);
		assertNotNull(drawn());
		Mockito.when(tracker.hoverBox.isHidden()).thenReturn(true);
		assertNull(drawn());
		Mockito.when(tracker.hoverBox.isHidden()).thenReturn(false);
		Mockito.when(tracker.hoverBox.getChildren()).thenReturn(null);
		assertNull(drawn());
		assertNotNull(tracker.hoverOverlay);
		tracker.shutDown();
		assertNull("gone with the plugin off", tracker.hoverOverlay);
	}

	/** Many places and sizes on three canvases: never over the game's box, never off the screen, never over the skill. */
	@Test
	public void neverCoversTheGamesBoxOrTheSkill()
	{
		int height = 51;
		for (Dimension canvas : new Dimension[]{new Dimension(765, 503), new Dimension(1920, 1080), new Dimension(800, 600)})
		{
			for (int boxHeight : new int[]{19, 43, 67, 90, 115}) // The game's own up to the most lines another plugin adds
			{
				for (int width : new int[]{120, 150})
				{
					for (int tileY = canvas.height - 300; tileY <= canvas.height - 70; tileY += 8)
					{
						for (int x = canvas.width - 220; x + 130 <= canvas.width; x += 15)
						{
							boolean above = tileY + 37 + boxHeight > canvas.height - 37;
							Rectangle game = new Rectangle(x, above ? tileY - 5 - boxHeight : tileY + 37, 130, boxHeight);
							Point at = TargetHoverOverlay.place(game, above, Math.max(130, width), height, canvas.width, canvas.height);
							Rectangle ours = new Rectangle(at.x, at.y, Math.max(130, width), height);
							String where = game + " " + ours + " on " + canvas;
							assertTrue(where, new Rectangle(canvas).contains(ours));
							Rectangle shared = game.intersection(ours);
							assertTrue(where, shared.width <= 1 || shared.height <= 1);
							assertTrue(where, !ours.intersects(new Rectangle(x - 5, tileY, 60, 32)));
						}
					}
				}
			}
		}
	}

	@Test
	public void drawnOverEverythingButTheRightClickMenu()
	{
		assertEquals(OverlayLayer.ALWAYS_ON_TOP, tracker.hoverOverlay.getLayer());
		assertEquals(OverlayPosition.DYNAMIC, tracker.hoverOverlay.getPosition());
		tracker.typeTarget(Skill.ATTACK, "99");
		tracker.hoverBox = box("Attack XP:", new Rectangle(560, 250, 130, 43));
		assertNotNull(drawn());
		tracker.menuOpen = true;
		assertNull(drawn());
	}

	@Test
	public void sitsOnTheSideAwayFromTheSkill()
	{
		tracker.typeTarget(Skill.ATTACK, "99");
		tracker.hoverBox = box("Attack XP:", new Rectangle(560, 250, 130, 43));
		tracker.mouse = new net.runelite.api.Point(580, 235);
		assertEquals("under the game's box, sharing its border", new Point(560, 292), drawn().getLocation());
		tracker.mouse = new net.runelite.api.Point(580, 310);
		Rectangle ours = drawn();
		assertEquals("above it", new Point(560, 251), new Point(ours.x, ours.y + ours.height));
	}

	@Test
	public void countsFromTheTargetsStartAndNeverSaysDoneEarly()
	{
		Target target = new Target(1000, 2000);
		assertEquals("0.00%", TargetHoverOverlay.percent(TargetHoverOverlay.progress(target, 1000)));
		assertEquals("25.00%", TargetHoverOverlay.percent(TargetHoverOverlay.progress(target, 1250)));
		assertEquals("100.00%", TargetHoverOverlay.percent(TargetHoverOverlay.progress(target, 2000)));
		assertEquals("100.00%", TargetHoverOverlay.percent(TargetHoverOverlay.progress(target, 2500)));
		assertEquals("99.99%", TargetHoverOverlay.percent(TargetHoverOverlay.progress(new Target(8_771_558, 13_034_431), 13_034_430)));
	}

	@Test
	public void wordsAndBarAreAboutTheTarget()
	{
		tracker.setXp(Skill.ATTACK, 700_000);
		tracker.typeTarget(Skill.ATTACK, "800k");
		tracker.setXp(Skill.ATTACK, 725_000);
		tracker.hoverBox = box("Attack XP:", new Rectangle(560, 250, 130, 43));
		assertEquals(Arrays.asList("Target XP:", "800,000", "Until target:", "75,000", "25.00%"), ReplicaTracker.words(tracker.hoverOverlay));

		BufferedImage image = new BufferedImage(tracker.canvas.width, tracker.canvas.height, BufferedImage.TYPE_INT_ARGB);
		Rectangle ours = drawn(image);
		int y = ours.y + ours.height - 7;
		int color = SkillColor.ATTACK.getColor().getRGB();
		long filled = IntStream.range(0, image.getWidth()).filter(x -> image.getRGB(x, y) == color).count();
		assertEquals((ours.width - 8) / 4, filled);
		assertEquals("from the left", color, image.getRGB(ours.x + 4, y));
	}

	/** On a short game window it goes beside the game's box, level with the edge nearest the skill. */
	@Test
	public void besideTheBoxItLinesUpWithTheSkillsSide()
	{
		// A box 71 high on a window 110 high: no room above or below it
		assertEquals("above the skill, so the bottoms line up", new Point(431, 40), TargetHoverOverlay.place(new Rectangle(560, 20, 130, 71), true, 130, 51, 765, 110));
		assertEquals("under the skill, so the tops do", new Point(431, 20), TargetHoverOverlay.place(new Rectangle(560, 20, 130, 71), false, 130, 51, 765, 110));
	}

	@Test
	public void emptyPartOfTheBarHasThePickedColour()
	{
		tracker.hoverBox = box("Attack XP:", new Rectangle(560, 250, 130, 43));
		tracker.typeTarget(Skill.ATTACK, "99");
		Map<Color, Color> shown = new LinkedHashMap<>();
		shown.put(new Color(36, 32, 27), new Color(61, 56, 49));
		shown.put(Color.BLUE, Color.BLUE);
		// Not the hover's own yellow, or the white text can't be read
		shown.put(new Color(0, 0, 255, 0), new Color(61, 56, 49));
		shown.forEach((picked, expected) ->
		{
			tracker.settings.put("emptyBarColor", picked);
			BufferedImage image = new BufferedImage(tracker.canvas.width, tracker.canvas.height, BufferedImage.TYPE_INT_ARGB);
			Rectangle drawn = drawn(image);
			assertEquals(expected, new Color(image.getRGB(drawn.x + drawn.width - 8, drawn.y + drawn.height - 12)));
		});
	}

	/** Draws build/hover.png, to check by eye. */
	@Test
	public void screenshot() throws Exception
	{
		tracker.setXp(Skill.ATTACK, Experience.getXpForLevel(66));
		tracker.typeTarget(Skill.ATTACK, "75");
		tracker.setXp(Skill.ATTACK, 671_529);
		String[] values = {"671,529", "737,627", "66,098", "737,627", "66,098"};
		BufferedImage image = new BufferedImage(340, 160, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setColor(new Color(76, 76, 72));
		g.fillRect(0, 0, 340, 160);
		int x = 10;
		for (String text : new String[]{GAME, BETTER_SKILL_TOOLTIPS})
		{
			String[] labels = String.format(text, "Attack").split("<br>");
			Rectangle bounds = new Rectangle(x, 10, 130, 7 + 12 * labels.length);
			g.setColor(new Color(255, 255, 160));
			g.fill(bounds);
			g.setColor(Color.BLACK);
			g.drawRect(bounds.x, bounds.y, bounds.width - 1, bounds.height - 1);
			g.setFont(FontManager.getRunescapeFont());
			for (int i = 0; i < labels.length; i++)
			{
				g.drawString(labels[i], x + 3, 24 + 12 * i);
				g.drawString(values[i], x + 127 - g.getFontMetrics().stringWidth(values[i]), 24 + 12 * i);
			}
			tracker.hoverBox = box(labels[0], bounds);
			tracker.hoverOverlay.render(g);
			x += 170;
		}
		g.dispose();
		File out = new File("build/hover.png");
		assertTrue(ImageIO.write(image, "png", out));
	}
}
