package com.goalxptracker;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.ImageIcon;
import javax.swing.SwingUtilities;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.api.SpritePixels;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.overlay.Overlay;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * "Match resource pack" for the skill icons: a pack that draws Fishing as a pink block.
 */
public class SkillIconsTest
{
	private static final Color PINK = new Color(250, 10, 200);
	private static final Color GREEN = new Color(20, 240, 30);

	private final ReplicaTracker tracker = new ReplicaTracker();
	private final SkillIconManager own = new SkillIconManager();

	@Before
	public void logIn() throws Exception
	{
		tracker.xp.put(Skill.FISHING, 9_500_000);
		tracker.xp.put(Skill.COOKING, 1_000_000);
		tracker.launch().login().pass(1000);
		tracker.typeTarget(Skill.FISHING, "99");
		tracker.typeTarget(Skill.COOKING, "80");
		tracker.gain(Skill.COOKING, 100);
		tracker.gain(Skill.FISHING, 100);
	}

	/** A block in the middle of an empty 25x25, as packs have them. */
	private static BufferedImage block(Color color, int width, int height)
	{
		final BufferedImage image = new BufferedImage(Math.max(25, width), Math.max(25, height), BufferedImage.TYPE_INT_ARGB);
		final Graphics2D graphics = image.createGraphics();
		graphics.setColor(color);
		graphics.fillRect((image.getWidth() - width) / 2, (image.getHeight() - height) / 2, width, height);
		graphics.dispose();
		return image;
	}

	private void wear(int sprite, BufferedImage art)
	{
		final SpritePixels pixels = Mockito.mock(SpritePixels.class);
		Mockito.when(pixels.getWidth()).thenReturn(art == null ? 0 : art.getWidth());
		Mockito.when(pixels.getHeight()).thenReturn(art == null ? 0 : art.getHeight());
		Mockito.when(pixels.toBufferedImage()).thenReturn(art);
		tracker.pack.put(sprite, pixels);
	}

	private void wear(Skill skill, BufferedImage art)
	{
		wear(SkillIcons.SPRITES.get(skill), art);
		tracker.tick();
	}

	private BufferedImage draw(CanvasBox box)
	{
		tracker.pickCanvasBox(box);
		BufferedImage image = null;
		for (int i = 0; i < 4; i++)
		{
			image = new BufferedImage(250, 200, BufferedImage.TYPE_INT_ARGB);
			final Graphics2D graphics = image.createGraphics();
			for (Overlay overlay : box == CanvasBox.CLASSIC
				? tracker.overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).collect(Collectors.toList()) : List.of(tracker.canvasBoxOverlay))
			{
				final Graphics2D part = (Graphics2D) graphics.create();
				overlay.render(part);
				part.dispose();
				graphics.translate(0, 70);
			}
			graphics.dispose();
		}
		return image;
	}

	/** Every place a skill icon shows: the three canvas styles, and the side panel open and shrunk. */
	private List<BufferedImage> drawAll()
	{
		final List<BufferedImage> all = Arrays.stream(CanvasBox.values()).map(this::draw).collect(Collectors.toList());
		all.add(tracker.drawPanel());
		ReplicaTracker.press(ReplicaTracker.find(tracker.row(Skill.FISHING), "arrow"));
		all.add(tracker.drawPanel());
		ReplicaTracker.press(ReplicaTracker.find(tracker.row(Skill.FISHING), "arrow"));
		return all;
	}

	private static int count(BufferedImage image, Color color)
	{
		return (int) Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth())).filter(p -> p == color.getRGB()).count();
	}

	private static void assertAllSame(List<BufferedImage> expected, List<BufferedImage> actual)
	{
		for (int i = 0; i < expected.size(); i++)
		{
			assertImage("picture " + i, expected.get(i), actual.get(i));
		}
	}

	private static void assertImage(String name, BufferedImage expected, BufferedImage actual)
	{
		assertEquals(name, new Point(expected.getWidth(), expected.getHeight()), new Point(actual.getWidth(), actual.getHeight()));
		final int width = expected.getWidth();
		assertArrayEquals(name, expected.getRGB(0, 0, width, expected.getHeight(), null, 0, width), actual.getRGB(0, 0, width, actual.getHeight(), null, 0, width));
	}

	@Test
	public void packIconShowsEverywhere()
	{
		final int panelHeight = tracker.drawPanel().getHeight();
		wear(Skill.FISHING, block(PINK, 20, 18));
		for (BufferedImage image : drawAll())
		{
			assertTrue("only " + count(image, PINK), count(image, PINK) > 100);
		}
		assertEquals(panelHeight, tracker.drawPanel().getHeight());
	}

	@Test
	public void previewInTheSettingsFollowsToo() throws Exception
	{
		ReplicaTracker.press(ReplicaTracker.find(tracker.sidebarPanel(), "Settings"));
		final XpInfoBox row = ReplicaTracker.find(tracker.page(SettingsPanel.class), XpInfoBox.class);
		for (Color color : new Color[]{PINK, GREEN})
		{
			wear(SettingsPreview.SKILL, block(color, 20, 18));
			SwingUtilities.invokeAndWait(() -> { });
			SwingUtilities.invokeAndWait(() -> { });
			final BufferedImage drawn = new BufferedImage(40, 40, BufferedImage.TYPE_INT_ARGB);
			((ImageIcon) row.getHeaderSkillIcon().getIcon()).paintIcon(row, drawn.createGraphics(), 0, 0);
			assertEquals(20 * 18, count(drawn, color));
		}
	}

	@Test
	public void everySkillHasItsSprite()
	{
		assertEquals(Skill.values().length, SkillIcons.SPRITES.size());
		assertEquals(Skill.values().length, SkillIcons.SPRITES.values().stream().distinct().count());
	}

	@Test
	public void switchingPacksWhilePlaying()
	{
		final List<BufferedImage> before = drawAll();
		wear(Skill.FISHING, block(PINK, 20, 18));
		wear(Skill.FISHING, block(GREEN, 20, 18));
		for (BufferedImage image : drawAll())
		{
			assertEquals(0, count(image, PINK));
			assertTrue(count(image, GREEN) > 100);
		}
		tracker.pack.clear();
		tracker.tick();
		assertAllSame(before, drawAll());
	}

	@Test
	public void turningTheSettingOffAndOn()
	{
		final List<BufferedImage> before = drawAll();
		wear(Skill.FISHING, block(PINK, 20, 18));
		final List<BufferedImage> dressed = drawAll();
		match(false);
		assertAllSame(before, drawAll());
		match(true);
		assertAllSame(dressed, drawAll());
	}

	private void match(boolean on)
	{
		tracker.settings.put("matchResourcePack", on);
		final ConfigChanged event = new ConfigChanged();
		event.setGroup(GoalXpTrackerPlugin.CONFIG_GROUP);
		event.setKey("matchResourcePack");
		tracker.plugin.onConfigChanged(event);
	}

	/** Some packs leave a skill out, empty it, or ship the game's own icon. */
	@Test
	public void keepsRuneLitesIconWithoutOneInThePack()
	{
		final List<BufferedImage> before = drawAll();
		wear(Skill.ATTACK, block(PINK, 20, 18));
		assertAllSame(before, drawAll());
		wear(Skill.FISHING, null);
		assertAllSame(before, drawAll());
		wear(Skill.FISHING, new BufferedImage(25, 25, BufferedImage.TYPE_INT_ARGB));
		assertAllSame(before, drawAll());
		final BufferedImage game = new BufferedImage(25, 25, BufferedImage.TYPE_INT_ARGB);
		game.createGraphics().drawImage(own.getSkillImage(Skill.FISHING), 1, 1, null);
		wear(Skill.FISHING, game);
		assertAllSame(before, drawAll());
	}

	@Test
	public void sizesFitTheRows()
	{
		final Client client = Mockito.mock(Client.class);
		Mockito.when(client.getSpriteOverrides()).thenReturn(tracker.pack);
		final XpTrackerConfig config = Mockito.mock(XpTrackerConfig.class);
		Mockito.when(config.matchResourcePack()).thenReturn(true);
		final SkillIcons icons = new SkillIcons(client, config);
		for (int[] size : new int[][]{{25, 25}, {20, 10}, {3, 25}, {200, 90}, {1, 1}})
		{
			wear(Skill.FISHING, block(PINK, size[0], size[1]));
			assertTrue(icons.update());
			final BufferedImage big = icons.getSkillImage(Skill.FISHING);
			final BufferedImage small = icons.getSkillImage(Skill.FISHING, true);
			assertTrue(big.getWidth() <= 25 && big.getHeight() <= 25);
			assertTrue(small.getWidth() <= 16 && small.getHeight() <= 16);
			assertEquals(size[0] <= 25 ? size[0] : 25, big.getWidth());
			assertEquals(false, icons.update());
		}
	}

	@Test
	public void totalFollowsThePackToo() throws Exception
	{
		final BufferedImage before = tracker.drawPanel();
		wear(SkillIcons.TOTAL, block(PINK, 25, 25));
		tracker.tick();
		final BufferedImage after = tracker.drawPanel();
		assertTrue(count(after, PINK) > 400);
		assertEquals(before.getHeight(), after.getHeight());
		tracker.pack.clear();
		tracker.tick();
		assertImage("total", before, tracker.drawPanel());
	}

	/** The side panel is built again while the pack's icon is still there. */
	@Test
	public void totalIsNotCutOffAfterANarrowOne() throws Exception
	{
		tracker.drawPanel();
		final BufferedImage before = tracker.drawPanel().getSubimage(0, 0, 40, 40);
		wear(SkillIcons.TOTAL, block(PINK, 10, 20));
		tracker.tick();
		tracker.toggleOffAndOn();
		tracker.gain(Skill.FISHING, 100);
		tracker.pack.clear();
		tracker.tick();
		assertImage("total", before, tracker.drawPanel().getSubimage(0, 0, 40, 40));
	}
}
