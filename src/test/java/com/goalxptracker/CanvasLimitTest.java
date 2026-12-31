package com.goalxptracker;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import static net.runelite.api.Skill.*;
import static org.junit.Assert.*;
import org.junit.Before;
import org.junit.Test;

public class CanvasLimitTest
{
	private static final int LEVEL_70 = 737_627;
	private static final int LEVEL_75 = 1_210_421;
	private static final int MINUTE = 60_000;
	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.settings.put("canvasBox", "ONE_BOX");
		for (Skill skill : new Skill[]{ATTACK, STRENGTH, HITPOINTS, SLAYER, FISHING})
		{
			tracker.xp.put(skill, LEVEL_70 + 1000);
		}
		tracker.launch().login().pass(1000);
	}

	private List<Skill> fitted(int most)
	{
		tracker.settings.put("skillsToShow", most);
		return tracker.plugin.fitCanvasRows(tracker.canvasRows()).stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	private CanvasBoxOverlay box()
	{
		return (CanvasBoxOverlay) tracker.canvasBoxOverlay;
	}

	private Dimension draw()
	{
		return box().render(new BufferedImage(200, 400, BufferedImage.TYPE_INT_ARGB).createGraphics());
	}

	private CanvasRow row(Skill skill)
	{
		return tracker.canvasRows().stream().filter(r -> r.getSkill() == skill).findFirst().get();
	}

	/** Fished, stopped, took it off, put it back. It hasn't been trained since. */
	@Test
	public void addedBackIdleSkillStaysBelow()
	{
		tracker.gain(FISHING, 50_000);
		tracker.pass(5 * MINUTE);
		tracker.gain(STRENGTH, 40);
		assertEquals(Arrays.asList(STRENGTH), fitted(1));
		assertEquals(Arrays.asList(STRENGTH, FISHING), fitted(0));
		assertTrue(row(FISHING).isResting());
		tracker.choose(FISHING, "Remove from canvas");
		tracker.choose(FISHING, "Add to canvas");
		assertEquals(Arrays.asList(STRENGTH, FISHING), fitted(0));
		assertEquals("adding always shows it", Arrays.asList(FISHING), fitted(1));
	}

	@Test
	public void addedBackIdleSkillGoesIdleAgain()
	{
		tracker.gain(FISHING, 50_000);
		tracker.pass(5 * MINUTE);
		tracker.choose(FISHING, "Remove from canvas");
		tracker.choose(FISHING, "Add to canvas");
		for (int i = 0; i < 30; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 40);
		}
		assertEquals("status " + row(FISHING).getStatus(), Arrays.asList(STRENGTH, FISHING), fitted(0));
		assertEquals(Arrays.asList(STRENGTH), fitted(1));
	}

	@Test
	public void targetOnASkillFromTheSavedSessionStaysBelow() throws Exception
	{
		tracker.gain(FISHING, 50_000);
		tracker.pass(5 * MINUTE);
		tracker.restart();
		tracker.login().pass(1000);
		tracker.typeTarget(FISHING, "80");
		for (int i = 0; i < 10; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 40);
		}
		assertEquals("status " + row(FISHING).getStatus(), Arrays.asList(STRENGTH), fitted(1));
	}

	/** Strength trained for a target, with Hitpoints alongside it. */
	@Test
	public void resettingXpPerHourKeepsTheTargetOnTop()
	{
		tracker.typeTarget(STRENGTH, "75");
		for (int i = 0; i < 30; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 400);
			tracker.gain(HITPOINTS, 133);
		}
		assertEquals(Arrays.asList(STRENGTH, HITPOINTS), fitted(0));
		tracker.panelMenu(STRENGTH, "Reset XP/hr");
		assertEquals(Arrays.asList(STRENGTH, HITPOINTS), fitted(0));
		tracker.gain(STRENGTH, 44);
		tracker.gain(HITPOINTS, 15);
		tracker.pass(1000);
		assertTrue(row(STRENGTH).getXpPerHour() < row(HITPOINTS).getXpPerHour());
		assertEquals(Arrays.asList(STRENGTH, HITPOINTS), fitted(0));
		assertEquals(Arrays.asList(STRENGTH), fitted(1));
		// Once it's idle, the one still being trained goes above it
		for (int i = 0; i < 4; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(HITPOINTS, 15);
		}
		assertEquals(Arrays.asList(HITPOINTS, STRENGTH), fitted(0));
	}

	@Test
	public void exactlyReachedTargetGivesItsSpotBack()
	{
		tracker.typeTarget(FISHING, "75");
		tracker.setXp(FISHING, LEVEL_75);
		assertEquals(Arrays.asList(FISHING), fitted(1));
		for (int i = 0; i < 60; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 40);
		}
		assertEquals("an hour later: " + row(FISHING).getStatus(), Arrays.asList(STRENGTH), fitted(1));
	}

	@Test
	public void reached200mGivesItsSpotBack()
	{
		tracker.setXp(FISHING, 199_999_000);
		tracker.typeTarget(FISHING, "200m");
		tracker.setXp(FISHING, Experience.MAX_SKILL_XP);
		for (int i = 0; i < 60; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 40);
		}
		assertEquals("an hour later: " + row(FISHING).getStatus(), Arrays.asList(STRENGTH), fitted(1));
	}

	/** An hour of fishing, half an hour of Strength, then a Fishing target for later. */
	@Test
	public void targetForLaterDoesntTakeTheSpot()
	{
		for (int i = 0; i < 60; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(FISHING, 900);
		}
		for (int i = 0; i < 30; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 300);
		}
		assertEquals("Fishing left by itself", Arrays.asList(STRENGTH), fitted(0));
		tracker.typeTarget(FISHING, "80");
		for (int i = 0; i < 20; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 300);
		}
		assertEquals("Fishing says " + row(FISHING).getStatus() + ", Strength " + row(STRENGTH).getStatus(), Arrays.asList(STRENGTH), fitted(1));
	}

	/** Two targets reached within ten minutes: the one just reached has to be the one you see. */
	@Test
	public void theLatestReachedTargetHasTheSpot()
	{
		tracker.typeTarget(FISHING, "71");
		tracker.typeTarget(STRENGTH, "71");
		tracker.gain(FISHING, 4_000_000);
		assertEquals(Arrays.asList(FISHING), fitted(1));
		tracker.pass(5 * MINUTE);
		tracker.setXp(STRENGTH, Experience.getXpForLevel(71) + 5);
		assertTrue(row(STRENGTH).isReached());
		assertEquals(Arrays.asList(STRENGTH), fitted(1));
	}

	/** Training Hitpoints with the skill it comes with taken off: a skill that stopped shouldn't have the big bar. */
	@Test
	public void idleSkillDoesntHaveTheBigBar()
	{
		tracker.gain(FISHING, 500);
		tracker.pass(5 * MINUTE);
		tracker.gain(STRENGTH, 40);
		tracker.gain(HITPOINTS, 13);
		tracker.choose(STRENGTH, "Remove from canvas");
		assertEquals(Arrays.asList(HITPOINTS, FISHING), fitted(2));
		draw();
		assertEquals("Hitpoints has the big one", HITPOINTS, box().rowAt(30).getSkill());
	}

	/** With idling off, a skill you stopped training still gives up the only spot. */
	@Test
	public void neverIdleStillFollowsYou()
	{
		tracker.settings.put("idleAfter", 0);
		tracker.typeTarget(FISHING, "80");
		tracker.gain(FISHING, 50_000);
		for (int i = 0; i < 60; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 40);
		}
		assertEquals(Arrays.asList(STRENGTH), fitted(1));
	}

	/** Random play, in both looks. */
	@Test
	public void mouseAndNumberAlwaysAgree()
	{
		final Skill[] skills = {ATTACK, STRENGTH, HITPOINTS, SLAYER, FISHING};
		final Random random = new Random(3);
		for (int i = 0; i < 300; i++)
		{
			final Skill skill = skills[random.nextInt(5)];
			tracker.pass(random.nextInt(100_000));
			tracker.gain(skill, 1 + random.nextInt(400));
			final String target = random.nextInt(8) == 0 ? "99" : null;
			if (target != null)
			{
				tracker.typeTarget(skill, target);
			}
			if (random.nextInt(10) == 0)
			{
				tracker.panelMenu(skill, "Pause");
			}
			tracker.settings.put("canvasBox", random.nextBoolean() ? "ONE_BOX" : "SLIM_BARS");
			final int most = new int[]{0, 1, 2, 3, 30}[random.nextInt(5)];
			final List<Skill> all = fitted(0);
			final List<Skill> some = fitted(most);
			assertEquals(most == 0 ? all.size() : Math.min(most, all.size()), some.size());
			assertEquals("same order", all.stream().filter(some::contains).collect(Collectors.toList()), some);
			final Dimension size = draw();
			final java.util.LinkedHashSet<Skill> under = new java.util.LinkedHashSet<>();
			for (int y = 0; y < size.height; y++)
			{
				under.add(box().rowAt(y).getSkill());
				tracker.mouse = new net.runelite.api.Point(20, y);
				box().onMouseOver();
				final Skill now = box().rowAt(y).getSkill();
				assertEquals(box().rowAt(y).isPaused() ? 3 : 4, box().getMenuEntries().size());
				assertTrue(box().getMenuEntries().stream().allMatch(e -> e.getOption().equals("Configure") || e.getTarget().equals(now.getName())));
			}
			assertEquals(some, new java.util.ArrayList<>(under));
		}
	}

	/** Fishing is on the canvas, but only Hitpoints has been trained. */
	@Test
	public void addedButUntrainedSkillDoesntHaveTheBigBar()
	{
		tracker.choose(FISHING, "Add to canvas");
		tracker.gain(HITPOINTS, 13);
		assertEquals(Arrays.asList(HITPOINTS, FISHING), fitted(0));
		draw();
		assertEquals("Hitpoints has the big one", HITPOINTS, box().rowAt(30).getSkill());
		tracker.gain(FISHING, 1);
		assertEquals(Arrays.asList(HITPOINTS, FISHING), fitted(0));
		draw();
		assertEquals("Fishing has it now", FISHING, box().rowAt(30).getSkill());
	}

	/** Never idle, so only its last XP says it was stopped. */
	@Test
	public void stoppedSkillThatNeverSaysIdleDoesntHaveTheBigBar()
	{
		tracker.settings.put("idleAfter", 0);
		tracker.choose(FISHING, "Add to canvas");
		tracker.gain(FISHING, 500);
		tracker.pass(11 * MINUTE);
		tracker.gain(HITPOINTS, 13);
		assertEquals(Arrays.asList(HITPOINTS, FISHING), fitted(0));
		draw();
		assertEquals("Hitpoints has the big one", HITPOINTS, box().rowAt(30).getSkill());
	}

	@Test
	public void aLookAtClassicKeepsTheOrder()
	{
		tracker.gain(ATTACK, 100);
		tracker.gain(FISHING, 120);
		assertEquals(Arrays.asList(FISHING), fitted(1));
		tracker.gain(ATTACK, 10);
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
		assertNull(draw());
		tracker.pickCanvasBox(CanvasBox.ONE_BOX);
		assertEquals("Attack isn't clearly ahead", Arrays.asList(FISHING), fitted(1));
	}
}
