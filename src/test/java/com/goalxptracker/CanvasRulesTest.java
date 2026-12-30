package com.goalxptracker;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import javax.swing.JLabel;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.util.QuantityFormatter;
import static net.runelite.api.Skill.*;
import static org.junit.Assert.*;
import org.junit.Test;

/** The rules for what's on the canvas, one test for each. BothTrackersTest has the ones with RuneLite's XP Tracker on as well. */
public class CanvasRulesTest
{
	private static final int LEVEL_70 = 737_627;
	private static final int MINUTE = 60_000;
	private static final Skill[] SKILLS = {STRENGTH, HITPOINTS, ATTACK, SLAYER, FISHING, HERBLORE, AGILITY, MAGIC};
	private static final List<CanvasBox> WITH_LIMIT = List.of(CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS);
	private ReplicaTracker tracker;
	private String style;

	private void start(CanvasBox box, int limit) throws Exception
	{
		style = box.toString();
		tracker = new ReplicaTracker();
		tracker.settings.put("showTrainedSkills", false);
		tracker.settings.put("canvasBox", box.name());
		tracker.settings.put("skillsToShow", limit);
		for (Skill skill : SKILLS)
		{
			tracker.xp.put(skill, LEVEL_70 + 1000);
		}
		tracker.launch().login().pass(1000);
	}

	private void train(int drops, Skill... skills)
	{
		for (int i = 0; i < drops; i++)
		{
			for (Skill skill : skills)
			{
				tracker.gain(skill, skill == HITPOINTS ? 13 : 40);
			}
			tracker.pass(2400);
			tracker.tick();
			screen();
		}
	}

	private Dimension draw()
	{
		return ((CanvasBoxOverlay) tracker.canvasBoxOverlay).render(new BufferedImage(200, 400, BufferedImage.TYPE_INT_ARGB).createGraphics());
	}

	/** What's drawn, after checking that both menus and the side panel agree with it. */
	private Set<Skill> screen()
	{
		final Set<Skill> onScreen = EnumSet.noneOf(Skill.class);
		final Dimension size = draw();
		for (int y = 0; size != null && y < size.height; y++)
		{
			onScreen.add(((CanvasBoxOverlay) tracker.canvasBoxOverlay).rowAt(y).getSkill());
		}
		Arrays.stream(SKILLS).filter(tracker::onCanvas).forEach(onScreen::add);
		for (Skill skill : SKILLS)
		{
			final String option = (onScreen.contains(skill) ? "Remove from" : "Add to") + " canvas";
			assertTrue(style + ", skills tab, " + skill, tracker.rightClick(skill).stream().anyMatch(o -> o.startsWith(option)));
			if (tracker.skillsInPanel().contains(skill))
			{
				assertTrue(style + ", side panel, " + skill, tracker.panelMenuItems(skill).contains(option));
			}
		}
		for (CanvasRow row : tracker.canvasRows())
		{
			assertEquals(style, (int) tracker.xp.get(row.getSkill()), row.getXp());
			if (tracker.skillsInPanel().contains(row.getSkill()) && !row.isReached())
			{
				assertEquals(style, List.of("XP Gained: " + QuantityFormatter.quantityToRSDecimalStack(row.getXpGained(), true),
					"XP Left: " + QuantityFormatter.quantityToRSDecimalStack(row.getGoalXp() - row.getXp(), true)),
					List.of(sideStat(row.getSkill(), 0), sideStat(row.getSkill(), 1)));
			}
		}
		return onScreen;
	}

	private String sideStat(Skill skill, int stat)
	{
		return ((JLabel) tracker.row(skill).getStats().get(stat)).getText().replaceAll("<[^>]*>", "");
	}

	private void shows(String at, Skill... skills)
	{
		assertEquals(style + ", " + at, skills.length == 0 ? EnumSet.noneOf(Skill.class) : EnumSet.copyOf(Arrays.asList(skills)), screen());
	}

	private Skill fullBar()
	{
		draw();
		return ((CanvasBoxOverlay) tracker.canvasBoxOverlay).rowAt(30).getSkill();
	}

	@Test
	public void rule1TrainingASkillWithNoTargetOnlyShowsItInTheSidePanel() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box, 0);
			train(20, FISHING);
			shows("trained");
			assertTrue(tracker.skillsInPanel().contains(FISHING));
		}
	}

	@Test
	public void rule2FightingAndRemovingNeverBringInAnother() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			for (int limit : new int[]{0, 1, 2})
			{
				start(box, box == CanvasBox.CLASSIC ? 0 : limit);
				tracker.typeTarget(STRENGTH, "75");
				train(30, STRENGTH, HITPOINTS);
				shows("fighting", STRENGTH);
				tracker.typeTarget(FISHING, "80");
				final Set<Skill> left = screen();
				left.remove(STRENGTH);
				if (tracker.plugin.hasOverlay(STRENGTH))
				{
					tracker.choose(STRENGTH, "Remove from canvas");
				}
				assertEquals(style, left, screen());
				train(30, STRENGTH, HITPOINTS);
				assertEquals(style + ", fighting on", left, screen());
			}
		}
	}

	@Test
	public void rule3RemovedStaysGoneUntilYouAddItOrSetATarget() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box, 0);
			tracker.typeTarget(STRENGTH, "75");
			train(5, STRENGTH, HITPOINTS);
			tracker.choose(STRENGTH, "Remove from canvas");
			for (String step : new String[]{"training", "Reset All", "hop", "relog", "restart"})
			{
				switch (step)
				{
					case "Reset All":
						tracker.panelMenu(null, "Reset All");
						break;
					case "hop":
						tracker.hop();
						break;
					case "relog":
						tracker.logout();
						tracker.pass(5000);
						tracker.login();
						break;
					case "restart":
						tracker.restart();
						break;
				}
				tracker.pass(1000);
				train(5, STRENGTH, HITPOINTS);
				shows(step);
			}
			tracker.choose(STRENGTH, "Add to canvas");
			shows("added", STRENGTH);
			tracker.choose(STRENGTH, "Remove from canvas");
			tracker.typeTarget(STRENGTH, "80");
			shows("new target", STRENGTH);
		}
	}

	@Test
	public void rule4OneSpotFollowsTheTargetYouTrain() throws Exception
	{
		for (CanvasBox box : WITH_LIMIT)
		{
			start(box, 1);
			for (Skill skill : new Skill[]{STRENGTH, HITPOINTS, FISHING})
			{
				tracker.typeTarget(skill, "80");
			}
			for (int round = 0; round < 3; round++)
			{
				tracker.pass(15_000);
				train(1, FISHING);
				shows("fishing", FISHING);
				tracker.pass(15_000);
				for (int hit = 0; hit < 40; hit++)
				{
					train(1, hit % 2 == 0 ? new Skill[]{HITPOINTS, STRENGTH} : new Skill[]{STRENGTH, HITPOINTS});
					shows("hit " + hit, STRENGTH);
				}
			}
		}
	}

	@Test
	public void rule5ASkillYouAddShowsBesideYourTarget() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box, 1);
			tracker.typeTarget(STRENGTH, "75");
			train(5, STRENGTH);
			train(5, FISHING);
			shows("before", STRENGTH);
			tracker.choose(FISHING, "Add to canvas");
			shows("added", STRENGTH, FISHING);
			train(20, FISHING);
			shows("trained", STRENGTH, FISHING);
		}
	}

	@Test
	public void rule6ASkillThatIsntShownCanBeAdded() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			for (boolean showTrained : new boolean[]{false, true})
			{
				start(box, 1);
				tracker.settings.put("showTrainedSkills", showTrained);
				train(5, HERBLORE);
				tracker.panelMenu(HERBLORE, "Pause");
				tracker.pass(2 * MINUTE);
				tracker.typeTarget(MAGIC, "80");
				train(5, MAGIC);
				shows("Herblore isn't shown", MAGIC);
				tracker.panelMenu(HERBLORE, "Add to canvas");
				shows("added", MAGIC, HERBLORE);
			}
		}
	}

	@Test
	public void rule7APausedTargetShowsAndTheFullBarGoesToWhatYouTrain() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box, 1);
			tracker.typeTarget(AGILITY, "75");
			train(5, AGILITY);
			tracker.panelMenu(AGILITY, "Pause");
			tracker.pass(2 * MINUTE);
			train(20, MAGIC);
			shows("training Magic", AGILITY);
			tracker.settings.put("skillsToShow", 0);
			tracker.choose(MAGIC, "Add to canvas");
			shows("all", AGILITY, MAGIC);
			if (box == CanvasBox.ONE_BOX)
			{
				assertEquals(MAGIC, fullBar());
			}
		}
	}

	@Test
	public void rule8TargetsSurviveResetAllAndRestarts() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box, 0);
			tracker.typeTarget(STRENGTH, "75");
			train(5, STRENGTH);
			final Target target = tracker.plugin.getTarget(STRENGTH);
			tracker.panelMenu(null, "Reset All");
			assertEquals(style, target, tracker.plugin.getTarget(STRENGTH));
			train(1, STRENGTH);
			shows("after Reset All", STRENGTH);
			tracker.restart();
			tracker.pass(1000);
			assertEquals(style, target, tracker.plugin.getTarget(STRENGTH));
			train(1, STRENGTH);
			shows("after a restart", STRENGTH);
		}
	}

	/** screen() compares them after every step of every test here. */
	@Test
	public void rule9SidePanelAndCanvasAgree() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box, 0);
			tracker.typeTarget(STRENGTH, "75");
			train(5, STRENGTH, HITPOINTS);
			tracker.typeTarget(STRENGTH, "80");
			shows("changed", STRENGTH);
			tracker.panelMenu(HITPOINTS, "Add to canvas");
			tracker.panelMenu(STRENGTH, "Clear target");
			shows("cleared", HITPOINTS);
			tracker.panelMenu(HITPOINTS, "Reset");
			shows("reset");
			train(2, HITPOINTS);
			tracker.hop();
			train(2, HITPOINTS, STRENGTH);
			assertEquals(style, "XP Gained: 52", sideStat(HITPOINTS, 0));
		}
	}

	@Test
	public void rule11AReachedTargetShowsItsGoldAndStaysWhileYouTrain() throws Exception
	{
		for (CanvasBox box : WITH_LIMIT)
		{
			for (int limit : new int[]{0, 1, 2})
			{
				start(box, limit);
				tracker.typeTarget(STRENGTH, "80");
				tracker.typeTarget(HITPOINTS, "71");
				train(10, STRENGTH, HITPOINTS);
				tracker.gain(STRENGTH, 40);
				tracker.gain(HITPOINTS, 100_000);
				assertTrue(style + ", limit " + limit, screen().contains(HITPOINTS));
				assertTrue(tracker.canvasRows().stream().anyMatch(r -> r.getSkill() == HITPOINTS && r.isReached()));
			}
			start(box, 1);
			tracker.typeTarget(FISHING, "71");
			tracker.gain(FISHING, 100_000);
			train(500, FISHING);
			shows("20 minutes later", FISHING);
			assertFalse(tracker.canvasRows().get(0).isReached());
		}
	}

	@Test
	public void rule12AnInGameGoalDoesntPutASkillOnTheCanvas() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box, 0);
			tracker.inGameGoal(FISHING, LEVEL_70, 2_000_000);
			train(5, FISHING);
			shows("in-game goal");
			tracker.choose(FISHING, "Add to canvas");
			shows("added", FISHING);
			assertEquals("XP Left: " + QuantityFormatter.quantityToRSDecimalStack(2_000_000 - tracker.xp.get(FISHING), true), sideStat(FISHING, 1));
		}
	}

	@Test
	public void rule13AddedSkillsAreOnTopOfTargetsToShow() throws Exception
	{
		for (CanvasBox box : WITH_LIMIT)
		{
			start(box, 1);
			tracker.typeTarget(STRENGTH, "80");
			tracker.typeTarget(MAGIC, "80");
			tracker.choose(FISHING, "Add to canvas");
			tracker.choose(AGILITY, "Add to canvas");
			train(5, STRENGTH);
			shows("two added and a target", STRENGTH, FISHING, AGILITY);
			tracker.choose(FISHING, "Remove from canvas");
			shows("removed", STRENGTH, AGILITY);
			tracker.choose(FISHING, "Add to canvas");
			shows("added back", STRENGTH, FISHING, AGILITY);
			tracker.pass(15_000);
			train(1, MAGIC);
			shows("another target", MAGIC, FISHING, AGILITY);
		}
	}

	/** What 1.0.0 saved after a minute of training Strength and Fishing for a target, with Hitpoints and Cooking. */
	@Test
	public void rule14UpgradingFrom100KeepsTargetsSessionAndLimit() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			start(box, 1);
			tracker.logout();
			tracker = new ReplicaTracker();
			tracker.settings.remove("showTrainedSkills");
			tracker.settings.put("canvasBox", box.name());
			tracker.settings.put("skillsToShow", 1);
			for (Skill skill : new Skill[]{STRENGTH, HITPOINTS, FISHING, COOKING})
			{
				tracker.xp.put(skill, 738_627);
			}
			tracker.xp.merge(STRENGTH, 800, Integer::sum);
			tracker.xp.merge(HITPOINTS, 260, Integer::sum);
			tracker.xp.merge(FISHING, 1000, Integer::sum);
			tracker.xp.merge(COOKING, 2000, Integer::sum);
			final String profile = "goal-xp-tracker.profile1[MEMBERS].";
			tracker.saved.put(profile + "target_STRENGTH", "738627,1210421");
			tracker.saved.put(profile + "target_FISHING", "738627,1986068");
			tracker.saved.put(profile + "state", "{\"skills\":{\"STRENGTH\":{\"s\":738627,\"br\":0,\"ar\":800,\"t\":60000},"
				+ "\"HITPOINTS\":{\"s\":738627,\"br\":0,\"ar\":260,\"t\":60000},\"FISHING\":{\"s\":738627,\"br\":0,\"ar\":1000,\"t\":60000},"
				+ "\"COOKING\":{\"s\":738627,\"br\":0,\"ar\":2000,\"t\":60000}},\"compactViewSkills\":[],"
				+ "\"overall\":{\"s\":2954508,\"br\":0,\"ar\":4060,\"t\":60000}}");
			tracker.launch().login().pass(1000);
			assertEquals(new Target(738_627, Experience.getXpForLevel(75)), tracker.plugin.getTarget(STRENGTH));
			assertEquals(new Target(738_627, Experience.getXpForLevel(80)), tracker.plugin.getTarget(FISHING));
			assertEquals("XP Gained: 800", sideStat(STRENGTH, 0));
			assertEquals(4, tracker.skillsInPanel().size());
			train(3, STRENGTH, HITPOINTS);
			train(1, COOKING);
			if (box == CanvasBox.CLASSIC)
			{
				continue;
			}
			shows("only the target being trained", STRENGTH);
			tracker.pass(15_000);
			train(1, FISHING);
			shows("the limit of 1 is kept", FISHING);
		}
	}

	@Test
	public void rule15TargetsAndAddedSkillsShowAsSoonAsYouLogIn() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			for (boolean save : new boolean[]{true, false})
			{
				start(box, 0);
				tracker.settings.put("saveState", save);
				tracker.typeTarget(STRENGTH, "75");
				tracker.typeTarget(MAGIC, "80");
				tracker.typeTarget(AGILITY, "80");
				tracker.choose(AGILITY, "Remove from canvas");
				tracker.choose(FISHING, "Add to canvas");
				train(20, STRENGTH, FISHING);
				final int perHour = tracker.plugin.getSkillSnapshot(STRENGTH).getXpPerHour();
				tracker.autosave();
				tracker.restart();
				tracker.pass(1000);
				tracker.tick();
				shows("logged in, saved: " + save, STRENGTH, MAGIC, FISHING);
				for (CanvasRow row : tracker.canvasRows())
				{
					assertTrue(row.toString(), row.isResting());
				}
				final XpSnapshotSingle now = tracker.plugin.getSkillSnapshot(STRENGTH);
				assertEquals(save ? 800 : 0, now.getXpGainedInSession());
				assertEquals(save ? perHour : 0, now.getXpPerHour(), perHour / 50.0);
				assertEquals(save, tracker.skillsInPanel().contains(STRENGTH));
				if (box == CanvasBox.ONE_BOX)
				{
					final CanvasRow row = tracker.canvasRows().stream().filter(r -> r.getSkill() == STRENGTH).findFirst().get();
					assertTrue(ReplicaTracker.words(tracker.canvasBoxOverlay).contains(row.getStat(XpPanelLabel.XP_GAINED, true)));
				}
				train(1, STRENGTH);
				shows("trained again", STRENGTH, MAGIC, FISHING);
				assertFalse(tracker.canvasRows().stream().anyMatch(r -> r.getSkill() == STRENGTH && r.isResting()));
			}
		}
	}

	@Test
	public void rule16TheLimitHoldsAtLoginAndFollowsWhatYouTrain() throws Exception
	{
		for (CanvasBox box : WITH_LIMIT)
		{
			start(box, 1);
			tracker.typeTarget(STRENGTH, "75");
			tracker.typeTarget(FISHING, "80");
			tracker.restart();
			tracker.pass(1000);
			tracker.tick();
			assertEquals(style, 1, screen().size());
			train(1, FISHING);
			shows("the first hit", FISHING);
		}
	}

	/** Such as in the mobile app. The plugin wasn't running, so it only sees the new XP at login. */
	@Test
	public void rule17XpGainedWhileRuneLiteWasClosedCountsAtLogin() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			for (boolean save : new boolean[]{true, false})
			{
				for (boolean past : new boolean[]{false, true})
				{
					start(box, 0);
					tracker.settings.put("saveState", save);
					tracker.typeTarget(STRENGTH, "75");
					tracker.choose(MAGIC, "Add to canvas");
					tracker.typeTarget(MAGIC, "75");
					train(5, STRENGTH, MAGIC);
					final int xp = Experience.getXpForLevel(past ? 75 : 73) + 5000;
					tracker.autosave();
					tracker.logout();
					tracker.send(new ClientShutdown());
					tracker.launch();
					tracker.xp.put(STRENGTH, xp);
					tracker.xp.put(MAGIC, xp);
					tracker.login();
					tracker.pass(1000);
					tracker.tick();

					final int goal = Experience.getXpForLevel(past ? 76 : 75);
					final int from = past ? Experience.getXpForLevel(75) : LEVEL_70 + 1000;
					final String percent = 1000L * (xp - from) / (goal - from) / 10 + "";
					// Magic was added too, so it stays when its target is gone
					shows(past ? "past it" : "short of it", past ? new Skill[]{MAGIC} : new Skill[]{STRENGTH, MAGIC});
					assertEquals(style, past, tracker.plugin.getTarget(STRENGTH) == null);
					for (CanvasRow row : tracker.canvasRows())
					{
						if (row.getSkill() != STRENGTH && row.getSkill() != MAGIC)
						{
							continue;
						}
						assertEquals(style, past ? 75 : 73, row.getLevel());
						assertEquals(style, goal - xp, row.getGoalXp() - row.getXp());
						assertTrue(style + " " + row.getPercent() + " " + percent, row.getPercent().startsWith(percent));
					}
					for (Skill skill : new Skill[]{STRENGTH, MAGIC})
					{
						assertEquals(style, save, tracker.skillsInPanel().contains(skill));
						if (save)
						{
							assertEquals(style, "XP Left: " + QuantityFormatter.quantityToRSDecimalStack(goal - xp, true), sideStat(skill, 1));
							assertEquals(style, goal, tracker.plugin.getSkillSnapshot(skill).getEndGoalXp());
						}
					}
				}
			}
		}
	}
}
