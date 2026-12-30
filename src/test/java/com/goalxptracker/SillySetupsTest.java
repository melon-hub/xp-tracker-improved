package com.goalxptracker;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.EnumSet;
import java.util.Set;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Far more targets, added skills and limits than anyone needs. The box may get tall, but every row that should be there is drawn. */
public class SillySetupsTest
{
	private static final CanvasBox[] WITH_LIMIT = {CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS};
	private static final int ALL = Skill.values().length;
	private ReplicaTracker tracker;

	private void start(CanvasBox box, int limit) throws Exception
	{
		tracker = new ReplicaTracker();
		tracker.settings.put("showTrainedSkills", false);
		tracker.settings.put("canvasBox", box.name());
		tracker.settings.put("skillsToShow", limit);
		for (Skill skill : Skill.values())
		{
			tracker.xp.put(skill, Experience.getXpForLevel(70));
		}
		tracker.launch().login().pass(1000);
	}

	/** Trains everything once and draws it. Each skill has to have its own rows of pixels, from top to bottom. */
	private Set<Skill> trainAndDraw(int shortestRow)
	{
		for (Skill skill : Skill.values())
		{
			tracker.gain(skill, 40);
			tracker.pass(600);
			tracker.tick();
		}
		final CanvasBoxOverlay overlay = (CanvasBoxOverlay) tracker.canvasBoxOverlay;
		final Dimension size = overlay.render(new BufferedImage(200, 1000, BufferedImage.TYPE_INT_ARGB).createGraphics());
		final Set<Skill> seen = EnumSet.noneOf(Skill.class);
		Skill last = null;
		int height = 0;
		for (int y = 0; y < size.height; y++)
		{
			final Skill skill = overlay.rowAt(y).getSkill();
			if (skill != last)
			{
				assertTrue(last + " is only " + height + " tall", last == null || height >= shortestRow);
				assertTrue(skill + " is there twice", seen.add(skill));
				height = 0;
			}
			last = skill;
			height++;
		}
		return seen;
	}

	@Test
	public void aTargetOnEverySkill() throws Exception
	{
		for (CanvasBox box : WITH_LIMIT)
		{
			for (int limit : new int[]{0, 1, 3, ALL, 1000})
			{
				start(box, limit);
				for (Skill skill : Skill.values())
				{
					tracker.typeTarget(skill, "99");
				}
				assertEquals(box + ", limit " + limit, limit == 0 ? ALL : Math.min(limit, ALL), trainAndDraw(10).size());
			}
		}
	}

	@Test
	public void everySkillAddedAndOneTargetWithALimitOfOne() throws Exception
	{
		for (CanvasBox box : WITH_LIMIT)
		{
			start(box, 1);
			for (Skill skill : Skill.values())
			{
				if (skill == Skill.STRENGTH)
				{
					tracker.typeTarget(skill, "99");
				}
				else
				{
					tracker.choose(skill, "Add to canvas");
				}
			}
			assertEquals(box.toString(), EnumSet.allOf(Skill.class), trainAndDraw(10));
		}
	}
}
