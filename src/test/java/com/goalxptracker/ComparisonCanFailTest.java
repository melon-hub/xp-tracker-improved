package com.goalxptracker;

import com.goalxptracker.compare.FakeClock;
import com.goalxptracker.compare.Tracker;
import java.awt.Color;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.plugins.xptracker.OriginalTracker;
import net.runelite.client.ui.SkillColor;
import net.runelite.client.ui.components.ProgressBar;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.After;
import org.junit.BeforeClass;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Plants differences and checks that the comparisons with RuneLite's XP Tracker notice them. */
public class ComparisonCanFailTest
{
	@BeforeClass
	public static void setUp()
	{
		RuneLiteLAF.setup();
		new File("build/compare").mkdirs();
	}

	/** The planted rows aren't results, and the next class can run in the same process. */
	@After
	public void forgetRows()
	{
		SameAsXpTrackerTest.TABLE.clear();
		SameAsXpTrackerTest.forgetTrackers();
	}

	/** Two trackers that have done the same: Attack part of the way from level 66 to 70. */
	private static Tracker[] both(boolean markers) throws Exception
	{
		Tracker[] both = {new OriginalTracker(), ReplicaTracker.sinceReset()};
		for (Tracker t : both)
		{
			FakeClock.set(t.clock);
			t.xp.put(Skill.ATTACK, 600_000);
			t.settings.put("showIntermediateLevels", markers);
			t.launch().login().pass(1000);
			t.inGameGoal(Skill.ATTACK, 533_146, 737_627);
			t.gain(Skill.ATTACK, 100);
			t.pass(60_000);
			t.clock = FakeClock.now();
		}
		return both;
	}

	private static BufferedImage copy(BufferedImage image)
	{
		BufferedImage copy = new BufferedImage(image.getWidth(), image.getHeight(), image.getType());
		copy.setData(image.getData());
		return copy;
	}

	@Test
	public void threeMissingFillPixelsFail() throws Exception
	{
		Tracker[] both = both(false);
		BufferedImage original = both[0].drawPanel();
		BufferedImage replica = ((ReplicaTracker) both[1]).drawPanelWithoutShrinkAll();
		assertEquals("PASS", SameAsXpTrackerTest.panelPixels(both[0], original, (ReplicaTracker) both[1], replica));

		BufferedImage holed = copy(replica);
		int fill = SkillColor.ATTACK.getColor().getRGB();
		boolean done = false;
		for (int y = 0; y < holed.getHeight() && !done; y++)
		{
			for (int x = 1; x < holed.getWidth() - 3 && !done; x++)
			{
				if (holed.getRGB(x - 1, y) == fill && holed.getRGB(x, y) == fill && holed.getRGB(x + 1, y) == fill
					&& holed.getRGB(x + 2, y) == fill && holed.getRGB(x + 3, y) == fill)
				{
					for (int i = 0; i < 3; i++)
					{
						holed.setRGB(x + i, y, new Color(61, 56, 49).getRGB());
					}
					done = true;
				}
			}
		}
		assertTrue(done);
		assertEquals("FAIL", SameAsXpTrackerTest.panelPixels(both[0], original, (ReplicaTracker) both[1], holed));
	}

	@Test
	public void markerGapsStillPass() throws Exception
	{
		Tracker[] both = both(true);
		BufferedImage original = both[0].drawPanel();
		BufferedImage replica = ((ReplicaTracker) both[1]).drawPanelWithoutShrinkAll();
		assertEquals("ON PURPOSE", SameAsXpTrackerTest.panelPixels(both[0], original, (ReplicaTracker) both[1], replica));
	}

	@Test
	public void missingMarkerGapFails() throws Exception
	{
		Tracker[] both = both(true);
		BufferedImage original = both[0].drawPanel();
		// Lays ours out, so its bar has a size
		((ReplicaTracker) both[1]).drawPanelWithoutShrinkAll();
		assertEquals("FAIL", SameAsXpTrackerTest.panelPixels(both[0], original, (ReplicaTracker) both[1], original));
	}

	@Test
	public void changedNumberFails() throws Exception
	{
		Tracker[] both = both(false);
		JLabel label = find(((ReplicaTracker) both[1]).row(Skill.ATTACK), "Lvl. 66");
		label.setText("Lvl. 67");
		assertFalse(SameAsXpTrackerTest.compare("planted-digit", "gain", "game", both[0], both[1], "", "", true, false));
	}

	@Test
	public void sameErrorOnBothSidesFails() throws Exception
	{
		Tracker[] both = both(false);
		// With no stack, so it isn't taken for a fault in the pretend game
		SameAsXpTrackerTest.Play boom = t ->
		{
			RuntimeException e = new IllegalStateException("boom");
			e.setStackTrace(new StackTraceElement[0]);
			throw e;
		};
		String error = SameAsXpTrackerTest.attempt(both[0], boom);
		assertFalse(error.isEmpty());
		assertEquals(error, SameAsXpTrackerTest.attempt(both[1], boom));
		assertFalse(SameAsXpTrackerTest.compare("planted-error", "gain", "game", both[0], both[1], error, error, false, false));
	}

	@Test
	public void staleDisplayFailsBeforeTheNextGain() throws Exception
	{
		Tracker[] both = both(false);
		// A label that only the next XP drop would write again
		JLabel label = find(((ReplicaTracker) both[1]).row(Skill.ATTACK), "Lvl. 66");
		label.setText("Lvl. 65");
		assertFalse(SameAsXpTrackerTest.targetStep("planted-stale", "pass 1000", both[0], both[1], t -> t.pass(1000),
			Collections.singletonMap(Skill.ATTACK, new int[]{533_146, 737_627}), Collections.emptySet(), Collections.emptySet(), true, false));
	}

	/** Ours, with something done to its pictures. */
	private static class Damaged extends ReplicaTracker
	{
		final OriginalTracker original = new OriginalTracker();
		UnaryOperator<BufferedImage> canvas = image -> image;
		UnaryOperator<BufferedImage> panel = image -> image;

		@Override
		public BufferedImage drawCanvas()
		{
			return canvas.apply(super.drawCanvas());
		}

		@Override
		BufferedImage drawPanelWithoutShrinkAll()
		{
			return panel.apply(super.drawPanelWithoutShrinkAll());
		}
	}

	/** Of the canvas box in {@link Tracker#drawCanvas()}. */
	private static final int BAR_TOP = 41;
	private static final int BAR_HEIGHT = 16;
	private static final int LEVEL_70 = 737_627;
	/** Not a level, so ours says 800K at the end of the bar where RuneLite's says 70. */
	private static final int XP_GOAL = 800_000;

	/** Ours and RuneLite's with a target from level 66, halfway there or 1 XP short of it. */
	private static Damaged at(int target, boolean halfway) throws Exception
	{
		Damaged ours = new Damaged();
		int start = 533_146;
		for (Tracker t : new Tracker[]{ours.original, ours})
		{
			FakeClock.set(t.clock);
			t.xp.put(Skill.ATTACK, start);
			t.settings.put("showIntermediateLevels", true);
			t.launch().login().pass(1000);
			if (t == ours)
			{
				assertTrue(t.typeTarget(Skill.ATTACK, String.valueOf(target)));
			}
			else
			{
				t.inGameGoal(Skill.ATTACK, start, target).choose(Skill.ATTACK, "Add to canvas");
			}
			t.gain(Skill.ATTACK, halfway ? (target - start) / 2 : target - start - 1);
			t.pass(60_000);
			t.clock = FakeClock.now();
		}
		return ours;
	}

	private static boolean accepts(Damaged ours) throws Exception
	{
		return SameAsXpTrackerTest.compare("planted-picture", "gain", "right-click", ours.original, ours, "", "", true, false);
	}

	private static UnaryOperator<BufferedImage> fill(int x, int y, int width, int height, int color)
	{
		return image ->
		{
			BufferedImage damaged = copy(image);
			for (int i = 0; i < width * height; i++)
			{
				damaged.setRGB(x + i % width, y + i / width, color);
			}
			assertFalse("it should change something", SameAsXpTrackerTest.samePixels(image, damaged));
			return damaged;
		};
	}

	/** The percentage and the word at the end are meant to differ here. Everything around them still has to be the same. */
	@Test
	public void damagedCanvasFailsWhereWordsDiffer() throws Exception
	{
		int empty = BarColor.EMPTY.getRGB();
		int red = Color.RED.getRGB();
		Map<String, UnaryOperator<BufferedImage>> damages = new LinkedHashMap<>();
		damages.put("icon", fill(18, 18, 1, 1, red));
		damages.put("number beside the icon", fill(120, 14, 1, 1, red));
		damages.put("hole in the filled part", fill(32, 45, 1, 1, empty));
		damages.put("marker", fill(36, BAR_TOP, 1, BAR_HEIGHT, empty));
		damages.put("label at the start", fill(12, 48, 1, 1, red));
		damages.put("just before the percentage", fill(48, 48, 1, 1, red));
		damages.put("just after the percentage", fill(90, 48, 1, 1, red));
		damages.put("just above the percentage", fill(68, BAR_TOP, 1, 1, red));
		damages.put("in the percentage", fill(66, 48, 1, 1, red));
		damages.put("just before the label at the end", fill(100, 48, 1, 1, red));
		damages.put("just above the label at the end", fill(120, BAR_TOP, 1, 1, red));
		damages.put("just after the label at the end", fill(130, 48, 1, 1, red));
		damages.put("in the label at the end", fill(121, 48, 1, 1, red));
		damages.put("bar's bottom edge", fill(68, BAR_TOP + BAR_HEIGHT - 1, 1, 1, red));
		damages.put("outside the box", fill(1, 1, 1, 1, red));

		List<String> missed = new ArrayList<>();
		for (int target : new int[]{LEVEL_70, XP_GOAL})
		{
			for (boolean halfway : new boolean[]{true, false})
			{
				String at = (target == XP_GOAL ? "XP goal, " : "level, ") + (halfway ? "halfway: " : "1 XP short: ");
				Damaged ours = at(target, halfway);
				assertTrue(at + "nothing damaged", accepts(ours));
				for (Map.Entry<String, UnaryOperator<BufferedImage>> damage : damages.entrySet())
				{
					ours.canvas = damage.getValue();
					if (accepts(ours))
					{
						missed.add(at + damage.getKey());
					}
				}
			}
		}
		assertEquals(Collections.emptyList(), missed);
	}

	/** The same in the side panel, where only the lines at levels are meant to differ. */
	@Test
	public void damagedPanelFailsWhereWordsDiffer() throws Exception
	{
		List<String> missed = new ArrayList<>();
		for (int target : new int[]{LEVEL_70, XP_GOAL})
		{
			for (boolean halfway : new boolean[]{true, false})
			{
				Damaged ours = at(target, halfway);
				assertTrue("nothing damaged", accepts(ours));
				ProgressBar bar = ReplicaTracker.find(ours.row(Skill.ATTACK), ProgressBar.class);
				Point at = SwingUtilities.convertPoint(bar, 0, 0, ours.panel());
				// Level 67 is the first on the way
				int marker = bar.getWidth() * (int) ((Experience.getXpForLevel(67) - 533_146) * 100L / (target - 533_146)) / 100;
				Map<String, UnaryOperator<BufferedImage>> damages = new LinkedHashMap<>();
				damages.put("icon", fill(at.x + 12, at.y - 25, 1, 1, Color.RED.getRGB()));
				damages.put("filled part", fill(at.x + 5, at.y + 5, 1, 1, bar.getBackground().getRGB()));
				damages.put("marker", fill(at.x + marker, at.y, 1, bar.getHeight(), bar.getForeground().getRGB()));
				for (Map.Entry<String, UnaryOperator<BufferedImage>> damage : damages.entrySet())
				{
					ours.panel = damage.getValue();
					if (accepts(ours))
					{
						missed.add(target + (halfway ? " halfway: " : " 1 XP short: ") + damage.getKey());
					}
				}
			}
		}
		assertEquals(Collections.emptyList(), missed);
	}

	/** Ours and RuneLite's with a target from some XP, and this much gained towards it. The marks are only turned on during play. */
	private static Damaged towards(int start, int target, int gained) throws Exception
	{
		Damaged ours = new Damaged();
		for (Tracker t : new Tracker[]{ours.original, ours})
		{
			FakeClock.set(t.clock);
			t.xp.put(Skill.ATTACK, start);
			t.launch().login().pass(1000);
			if (t == ours)
			{
				assertTrue(t.typeTarget(Skill.ATTACK, String.valueOf(target)));
			}
			else
			{
				t.inGameGoal(Skill.ATTACK, start, target).choose(Skill.ATTACK, "Add to canvas");
			}
			t.gain(Skill.ATTACK, 1);
			t.settings.put("showIntermediateLevels", true);
			t.gain(Skill.ATTACK, gained - 1);
			t.pass(60_000);
			t.clock = FakeClock.now();
		}
		assertTrue("nothing damaged", accepts(ours));
		return ours;
	}

	/** Level 70 is the only one on the way. RuneLite's never marks that, so nothing in its bar says that ours should. */
	@Test
	public void missingMarkFailsAfterTurningThemOnDuringPlay() throws Exception
	{
		missingMarkFails(towards(735_627, 750_000, 12_473));
	}

	/** A bar keeps its marks until it's drawn again, so ours still has to have them after they're turned off. */
	@Test
	public void missingMarkFailsAfterTurningThemOffSinceTheLastGain() throws Exception
	{
		Damaged ours = towards(735_627, 750_000, 12_473);
		for (Tracker t : new Tracker[]{ours.original, ours})
		{
			SameAsXpTrackerTest.step(t, new String[]{"set", "showIntermediateLevels"});
		}
		assertTrue("nothing damaged", accepts(ours));
		missingMarkFails(ours);
	}

	private static void missingMarkFails(Damaged ours) throws Exception
	{
		ProgressBar bar = ReplicaTracker.find(ours.row(Skill.ATTACK), ProgressBar.class);
		Point at = SwingUtilities.convertPoint(bar, 0, 0, ours.panel());
		int mark = bar.getWidth() * (int) ((LEVEL_70 - 735_627) * 100L / (750_000 - 735_627)) / 100;
		ours.panel = fill(at.x + mark, at.y, 1, bar.getHeight(), bar.getForeground().getRGB());
		assertFalse("only the picture", accepts(ours));
		ours.panel = image -> image;
		((LevelMarkerPanelBar) bar).setPositions(Collections.emptyList());
		assertFalse("the bar itself", accepts(ours));
	}

	/** Where RuneLite's loses a hundredth to floating point, ours has to have it and nothing else will do. */
	@Test
	public void lostHundredthsFail() throws Exception
	{
		Damaged ours = towards(1000, 1500, 299);
		JLabel label = find(ours.row(Skill.ATTACK), "59.80%");
		label.setText("59.79%");
		assertFalse(accepts(ours));

		ours = towards(1000, 1100, 57);
		LevelMarkerPanelBar bar = ReplicaTracker.find(ours.row(Skill.ATTACK), LevelMarkerPanelBar.class);
		assertEquals(57, bar.getPercentage());
		bar.setValue(56);
		assertFalse(accepts(ours));
	}

	@Test
	public void wrongWordAtTheEndFails() throws Exception
	{
		for (boolean halfway : new boolean[]{true, false})
		{
			Damaged ours = at(XP_GOAL, halfway);
			for (String wrong : new String[]{"801K", "70", ""})
			{
				ours.canvas = image -> ours.drawCanvas(Tracker.GAME, (box, g) ->
					SameAsXpTrackerTest.writing(g, (word, middle) -> word.equals("800K") ? wrong : word));
				assertFalse(wrong, accepts(ours));
			}
		}
	}

	/** RuneLite's picture passes for ours only where ours should be no different, so comparing it with itself by mistake shows. */
	@Test
	public void originalWithItself() throws Exception
	{
		assertTrue(acceptsItself(LEVEL_70, true));
		assertFalse("99.9%", acceptsItself(LEVEL_70, false));
		assertFalse("800K", acceptsItself(XP_GOAL, true));
		assertFalse("800K and 99.9%", acceptsItself(XP_GOAL, false));
	}

	private static boolean acceptsItself(int target, boolean halfway) throws Exception
	{
		Damaged ours = at(target, halfway);
		ours.canvas = image -> ours.original.drawCanvas();
		return accepts(ours);
	}

	private static JLabel find(java.awt.Component in, String text)
	{
		if (in instanceof JLabel && text.equals(((JLabel) in).getText()))
		{
			return (JLabel) in;
		}
		if (in instanceof java.awt.Container)
		{
			for (java.awt.Component child : ((java.awt.Container) in).getComponents())
			{
				JLabel found = find(child, text);
				if (found != null)
				{
					return found;
				}
			}
		}
		return null;
	}
}
