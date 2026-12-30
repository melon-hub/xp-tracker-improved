package com.goalxptracker;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import static net.runelite.api.Skill.*;
import static org.junit.Assert.*;
import org.junit.Before;
import org.junit.Test;

/** The canvas only shows skills with a target and skills the player added, unless "Show any skill you train" is on. */
public class CanvasPickedTest
{
	private static final int LEVEL_70 = 737_627;
	private static final int MINUTE = 60_000;
	private static final Skill[] SKILLS = {STRENGTH, HITPOINTS, ATTACK, SLAYER, FISHING};
	private ReplicaTracker tracker;

	@Before
	public void logIn() throws Exception
	{
		tracker = new ReplicaTracker();
		tracker.settings.put("showTrainedSkills", false);
		for (Skill skill : SKILLS)
		{
			tracker.xp.put(skill, LEVEL_70 + 1000);
		}
		tracker.launch().login().pass(1000);
		tracker.pickCanvasBox(CanvasBox.ONE_BOX);
	}

	private List<Skill> shown()
	{
		return tracker.plugin.fitCanvasRows(tracker.canvasRows()).stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	private void trainAll()
	{
		for (Skill skill : SKILLS)
		{
			tracker.gain(skill, 40);
		}
		tracker.pass(1000);
	}

	@Test
	public void sameSkillsInEveryStyle() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			logIn();
			tracker.pickCanvasBox(box);
			trainAll();
			check(box + ", only trained");
			tracker.typeTarget(STRENGTH, "75");
			trainAll();
			check(box + ", target", STRENGTH);
			tracker.choose(FISHING, "Add to canvas");
			trainAll();
			check(box + ", added", STRENGTH, FISHING);
			tracker.choose(STRENGTH, "Remove from canvas");
			trainAll();
			check(box + ", removed", FISHING);
			for (CanvasBox other : CanvasBox.values())
			{
				tracker.pickCanvasBox(other);
				trainAll();
				check(box + ", then " + other, FISHING);
			}
		}
	}

	/** Classic said "1, \u221e%, 1" until the first XP. */
	@Test
	public void addedBeforeTrainingCountsToTheNextLevel() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			logIn();
			tracker.pickCanvasBox(box);
			tracker.choose(STRENGTH, "Add to canvas");
			final XpSnapshotSingle snapshot = tracker.plugin.getSkillSnapshot(STRENGTH);
			final int xp = tracker.xp.get(STRENGTH);
			final int level = Experience.getLevelForXp(xp);
			assertEquals(box.name(), level, snapshot.getStartLevel());
			assertEquals(box.name(), level + 1, snapshot.getEndLevel());
			assertEquals(box.name(), Experience.getXpForLevel(level + 1) - xp, snapshot.getXpRemainingToGoal());
		}
	}

	/** RandomPlayTest found that Classic left it out when it was trained after the reset. */
	@Test
	public void addedSkillIsBackAtLoginAfterResetAll() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			logIn();
			tracker.pickCanvasBox(box);
			tracker.choose(FISHING, "Add to canvas");
			tracker.panelMenu(null, "Reset All");
			tracker.gain(FISHING, 40);
			tracker.hop();
			tracker.pass(1000);
			check(box + ", after a hop", FISHING);
		}
	}

	/** Also that the menu offers to add exactly the skills that aren't there. */
	private void check(String at, Skill... skills)
	{
		final List<Skill> expected = Arrays.asList(skills);
		tracker.nextFrame();
		for (Skill skill : SKILLS)
		{
			assertEquals(at + " " + skill, expected.contains(skill), tracker.plugin.hasOverlay(skill));
			assertEquals(at + " " + skill, expected.contains(skill), tracker.onCanvas(skill) || drawn(skill));
		}
	}

	private boolean drawn(Skill skill)
	{
		return tracker.settings.get("canvasBox") != CanvasBox.CLASSIC.name() && shown().contains(skill);
	}

	@Test
	public void addingShowsItWhateverTheLimit() throws Exception
	{
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			for (boolean sidePanel : new boolean[]{false, true})
			{
				logIn();
				tracker.pickCanvasBox(box);
				tracker.settings.put("skillsToShow", 1);
				tracker.typeTarget(STRENGTH, "75");
				trainAll();
				tracker.gain(FISHING, 40);
				check(box + ", target", STRENGTH);
				choose(sidePanel, "Add to canvas");
				check(box + ", added", STRENGTH, FISHING);
				trainAll();
				check(box + ", added and trained", STRENGTH, FISHING);
				choose(sidePanel, "Remove from canvas");
				trainAll();
				check(box + ", removed", STRENGTH);
			}
		}
	}

	/** Magic had the only spot, and a paused Herblore that didn't fit said "Remove from canvas". */
	@Test
	public void skillWithNoRoomCanBeAdded() throws Exception
	{
		for (boolean sidePanel : new boolean[]{false, true})
		{
			logIn();
			tracker.pickCanvasBox(CanvasBox.SLIM_BARS);
			tracker.settings.put("showTrainedSkills", true);
			tracker.settings.put("skillsToShow", 1);
			tracker.gain(FISHING, 40);
			tracker.pass(1000);
			tracker.panelMenu(FISHING, "Pause");
			tracker.pass(2 * MINUTE);
			tracker.gain(STRENGTH, 400);
			assertEquals(EnumSet.of(STRENGTH), menuMatchesScreen("Fishing has no room"));
			choose(sidePanel, "Add to canvas");
			assertEquals(EnumSet.of(STRENGTH, FISHING), menuMatchesScreen("added"));
		}
	}

	/** Agility had a target but was paused, and Magic had the only spot without one. */
	@Test
	public void pausedTargetShowsBesideTheSkillYouTrain() throws Exception
	{
		for (CanvasBox style : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			for (int most = 0; most <= 1; most++)
			{
				logIn();
				tracker.pickCanvasBox(style);
				tracker.settings.put("showTrainedSkills", true);
				tracker.settings.put("skillsToShow", most);
				tracker.typeTarget(FISHING, "75");
				tracker.gain(FISHING, 40);
				tracker.pass(1000);
				tracker.panelMenu(FISHING, "Pause");
				tracker.pass(2 * MINUTE);
				tracker.gain(STRENGTH, 400);
				if (most == 1)
				{
					assertEquals("the one being trained goes first", EnumSet.of(STRENGTH), menuMatchesScreen(style + ", limit 1"));
					tracker.settings.put("showTrainedSkills", false);
					assertEquals("only targets", EnumSet.of(FISHING), menuMatchesScreen(style + ", limit 1"));
					continue;
				}
				assertEquals(EnumSet.of(STRENGTH, FISHING), menuMatchesScreen(style + ", no limit"));
				assertEquals(style + ", limit " + most + tracker.canvasRows(), Arrays.asList(STRENGTH, FISHING), shown());
				final CanvasBoxOverlay box = (CanvasBoxOverlay) tracker.canvasBoxOverlay;
				if (style == CanvasBox.ONE_BOX)
				{
					assertEquals("the one being trained has the full bar", STRENGTH, box.rowAt(30).getSkill());
					tracker.panelMenu(STRENGTH, "Pause");
					menuMatchesScreen("both paused");
					assertEquals("nothing is being trained, so the target has it", FISHING, box.rowAt(50).getSkill());
				}
			}
		}
	}

	/** Three targets and room for one. */
	@Test
	public void theOneSpotFollowsTheTargetYouTrain() throws Exception
	{
		for (CanvasBox style : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			logIn();
			tracker.pickCanvasBox(style);
			tracker.settings.put("skillsToShow", 1);
			for (Skill skill : new Skill[]{HITPOINTS, STRENGTH, SLAYER, FISHING})
			{
				tracker.typeTarget(skill, "80");
			}
			for (int round = 0; round < 3; round++)
			{
				tracker.pass(20_000);
				tracker.gain(FISHING, 40);
				assertEquals("on the first drop", EnumSet.of(FISHING), menuMatchesScreen(style + ", fishing"));
				tracker.pass(20_000);
				for (int kill = 0; kill < 5; kill++)
				{
					for (int hit = 0; hit < 6; hit++)
					{
						// The game can send these in any order
						tracker.gain(hit % 2 == 0 ? HITPOINTS : STRENGTH, 40);
						tracker.gain(hit % 2 == 0 ? STRENGTH : HITPOINTS, 40);
						assertEquals(EnumSet.of(STRENGTH), menuMatchesScreen(style + ", kill " + kill + ", hit " + hit));
						tracker.pass(2400);
					}
					tracker.gain(SLAYER, 60);
					assertEquals(EnumSet.of(STRENGTH), menuMatchesScreen(style + ", Slayer XP for the kill"));
					tracker.pass(12_000);
				}
			}
			tracker.choose(STRENGTH, "Remove from canvas");
			for (int hit = 0; hit < 60; hit++)
			{
				tracker.gain(STRENGTH, 40);
				tracker.gain(HITPOINTS, 13);
				assertEquals(style + ", still training what was removed", EnumSet.noneOf(Skill.class), menuMatchesScreen("hit " + hit));
				tracker.pass(2400);
			}
			tracker.pass(60 * MINUTE);
			assertEquals(EnumSet.noneOf(Skill.class), menuMatchesScreen("an hour later"));
			tracker.gain(FISHING, 40);
			assertEquals(EnumSet.of(FISHING), menuMatchesScreen("trained"));
			tracker.choose(STRENGTH, "Add to canvas");
			assertEquals(EnumSet.of(STRENGTH, FISHING), menuMatchesScreen("added, so it isn't counted"));
			tracker.choose(STRENGTH, "Remove from canvas");
			assertEquals(EnumSet.of(FISHING), menuMatchesScreen("removed again"));
			tracker.choose(FISHING, "Remove from canvas");
			tracker.typeTarget(SLAYER, "85");
			assertEquals("a new target goes in the empty place", EnumSet.of(SLAYER), menuMatchesScreen("Slayer"));
		}
	}

	@Test
	public void addedBackIsntCounted() throws Exception
	{
		tracker.settings.put("skillsToShow", 1);
		tracker.typeTarget(STRENGTH, "80");
		tracker.typeTarget(ATTACK, "80");
		tracker.gain(STRENGTH, 40);
		menuMatchesScreen("trained");
		tracker.choose(STRENGTH, "Remove from canvas");
		tracker.choose(STRENGTH, "Add to canvas");
		assertEquals("adding it doesn't bring in Attack", EnumSet.of(STRENGTH), menuMatchesScreen("added back"));
		for (int hit = 0; hit < 6; hit++)
		{
			tracker.pass(2400);
			tracker.gain(STRENGTH, 40);
			tracker.gain(ATTACK, 40);
			menuMatchesScreen("hit " + hit);
		}
		assertEquals(EnumSet.of(STRENGTH, ATTACK), menuMatchesScreen("training both"));
	}

	/** Random play and menu clicks in every style, with every setting that decides what's shown. */
	@Test
	public void menuAlwaysMatchesTheScreen() throws Exception
	{
		final Random random = new Random(5);
		int noRoom = 0;
		for (int game = 0; game < 40; game++)
		{
			logIn();
			tracker.settings.put("showTrainedSkills", game % 2 == 0);
			tracker.settings.put("skillsToShow", 1 + game % 3);
			for (int i = 0; i < 40; i++)
			{
				final Skill skill = SKILLS[random.nextInt(SKILLS.length)];
				final int step = random.nextInt(30);
				String did = "trained " + skill;
				if (step == 0)
				{
					did = "style";
					tracker.pickCanvasBox(CanvasBox.values()[random.nextInt(3)]);
				}
				else if (step == 1)
				{
					did = "Show any skill you train";
					tracker.settings.put("showTrainedSkills", random.nextBoolean());
				}
				else if (step == 2)
				{
					did = "Max targets shown";
					tracker.settings.put("skillsToShow", random.nextInt(4));
				}
				else if (step == 3)
				{
					did = "a break";
					tracker.pass(random.nextInt(15) * MINUTE);
				}
				else if (step == 4)
				{
					did = "target for " + skill;
					tracker.typeTarget(skill, "" + (71 + random.nextInt(20)));
				}
				else if (step == 5 && tracker.plugin.getTarget(skill) != null)
				{
					did = "cleared " + skill;
					tracker.choose(skill, "Clear target");
				}
				else if (step == 6)
				{
					did = "restart";
					tracker.restart();
					tracker.pass(1000);
				}
				else
				{
					tracker.gain(skill, random.nextInt(10) == 0 ? 200_000 : 1 + random.nextInt(400));
					if (step < 10 && tracker.panelMenuItems(skill).contains("Pause"))
					{
						did = "paused " + skill;
						tracker.panelMenu(skill, "Pause");
					}
				}
				final String at = "game " + game + ", step " + i + ", " + did + ", " + tracker.settings;
				final Set<Skill> before = menuMatchesScreen(at);
				noRoom += tracker.settings.get("canvasBox") != CanvasBox.CLASSIC.name() && tracker.canvasRows().size() > before.size() ? 1 : 0;
				if (random.nextInt(3) == 0)
				{
					final boolean remove = before.contains(skill);
					final String option = remove ? "Remove from canvas" : "Add to canvas";
					if (random.nextBoolean() && tracker.skillsInPanel().contains(skill))
					{
						tracker.panelMenu(skill, option);
					}
					else
					{
						tracker.choose(skill, option);
					}
					assertEquals(at + ", then " + option + " " + skill, !remove, menuMatchesScreen(at).contains(skill));
				}
			}
		}
		assertTrue("some skills had no room " + noRoom + " times", noRoom > 50);
	}

	/** Compares both menus with what's drawn, which is returned. */
	private Set<Skill> menuMatchesScreen(String at)
	{
		final CanvasBoxOverlay box = (CanvasBoxOverlay) tracker.canvasBoxOverlay;
		final Dimension size = box.render(new BufferedImage(200, 400, BufferedImage.TYPE_INT_ARGB).createGraphics());
		final Set<Skill> onScreen = EnumSet.noneOf(Skill.class);
		for (int y = 0; size != null && y < size.height; y++)
		{
			onScreen.add(box.rowAt(y).getSkill());
		}
		Arrays.stream(SKILLS).filter(tracker::onCanvas).forEach(onScreen::add);
		for (Skill skill : SKILLS)
		{
			final String option = (onScreen.contains(skill) ? "Remove from" : "Add to") + " canvas";
			assertTrue(at + ", skills tab, " + skill + " should say " + option, tracker.rightClick(skill).stream().anyMatch(o -> o.startsWith(option)));
			assertTrue(at + ", side panel, " + skill + " should say " + option,
				!tracker.skillsInPanel().contains(skill) || tracker.panelMenuItems(skill).contains(option));
		}
		return onScreen;
	}

	private void choose(boolean sidePanel, String option)
	{
		if (sidePanel)
		{
			tracker.panelMenu(FISHING, option);
		}
		else
		{
			tracker.choose(FISHING, option);
		}
	}

	@Test
	public void addedSkillsComeBackAtLogin() throws Exception
	{
		tracker.choose(FISHING, "Add to canvas");
		tracker.restart();
		tracker.pass(1000);
		assertEquals("nothing trained yet", Arrays.asList(FISHING), shown());
		trainAll();
		assertEquals(Arrays.asList(FISHING), shown());
		for (int i = 0; i < 20; i++)
		{
			tracker.pass(MINUTE);
			tracker.gain(STRENGTH, 40);
		}
		assertEquals("added, so it stays when idle", Arrays.asList(FISHING), shown());

		tracker.panelMenu(FISHING, "Reset");
		assertEquals(Collections.emptyList(), shown());
		trainAll();
		assertEquals("after Reset", Arrays.asList(FISHING), shown());
		tracker.plugin.resetAndInitState();
		trainAll();
		assertEquals("after Reset All", Arrays.asList(FISHING), shown());

		tracker.choose(FISHING, "Remove from canvas");
		tracker.restart();
		tracker.pass(1000);
		trainAll();
		assertEquals("removed again", Collections.emptyList(), shown());
	}

	@Test
	public void reachedStaysUntilYouStopTrainingIt()
	{
		tracker.typeTarget(STRENGTH, "71");
		tracker.choose(ATTACK, "Add to canvas");
		tracker.typeTarget(ATTACK, "71");
		tracker.gain(STRENGTH, 100_000);
		tracker.gain(ATTACK, 100_000);
		assertEquals(2, shown().size());
		for (int i = 0; i < 9; i++)
		{
			tracker.pass(MINUTE);
			tracker.tick();
			tracker.gain(STRENGTH, 40);
		}
		assertTrue(shown().contains(STRENGTH));
		tracker.pass(2 * MINUTE);
		tracker.gain(STRENGTH, 40);
		assertEquals("still trained, so it counts to the next level", EnumSet.of(STRENGTH, ATTACK), EnumSet.copyOf(shown()));
		assertFalse(tracker.canvasRows().stream().anyMatch(CanvasRow::isReached));
		for (int i = 0; i < 4; i++)
		{
			tracker.pass(MINUTE);
			tracker.tick();
		}
		assertEquals("idle, and Attack was added", Arrays.asList(ATTACK), shown());
		tracker.gain(STRENGTH, 40);
		assertEquals("gone for good", Arrays.asList(ATTACK), shown());
	}

	@Test
	public void reachedLeavesWhenPaused()
	{
		tracker.typeTarget(STRENGTH, "71");
		tracker.gain(STRENGTH, 100_000);
		for (int i = 0; i < 11; i++)
		{
			tracker.pass(MINUTE);
			tracker.tick();
			tracker.gain(STRENGTH, 40);
		}
		tracker.pass(1000);
		assertEquals(Arrays.asList(STRENGTH), shown());
		tracker.panelMenu(STRENGTH, "Pause");
		tracker.pass(1000);
		tracker.tick();
		assertEquals(Collections.emptyList(), shown());
	}

	/** Hitpoints passes its target during a fight, with Strength in the only place. */
	@Test
	public void reachedShowsFirstForAMinute()
	{
		tracker.settings.put("skillsToShow", 1);
		tracker.typeTarget(STRENGTH, "80");
		tracker.typeTarget(HITPOINTS, "71");
		boolean reached = false;
		int gold = 0;
		for (int hit = 0; hit < 60; hit++)
		{
			tracker.gain(STRENGTH, 40);
			tracker.gain(HITPOINTS, hit == 10 ? 100_000 : 13);
			gold += shown().equals(Arrays.asList(HITPOINTS)) ? 1 : 0;
			reached |= hit == 10 && shown().equals(Arrays.asList(HITPOINTS));
			tracker.pass(2400);
		}
		assertTrue("on the hit that reached it", reached);
		assertTrue("about a minute: " + gold, gold >= 25 && gold <= 27);
		assertEquals(Arrays.asList(STRENGTH), shown());
	}

	/** There's no more XP to gain at 200M, so nothing else would clear it. */
	@Test
	public void a200mTargetIsntReachedForever() throws Exception
	{
		tracker = new ReplicaTracker();
		tracker.settings.put("showTrainedSkills", false);
		tracker.xp.put(FISHING, 199_999_000);
		tracker.launch().login().pass(1000);
		tracker.typeTarget(FISHING, "200m");
		tracker.setXp(FISHING, 200_000_000);
		tracker.pass(1000);
		assertTrue(tracker.canvasRows().get(0).isReached());
		for (int i = 0; i < 11; i++)
		{
			tracker.pass(MINUTE);
			tracker.tick();
		}
		assertEquals(Collections.emptyList(), shown());
		assertNull(tracker.plugin.getTarget(FISHING));

		for (String step : new String[]{"relog", "hop", "restart"})
		{
			tracker.setXp(FISHING, 199_999_000);
			tracker.typeTarget(FISHING, "200m");
			tracker.setXp(FISHING, 200_000_000);
			tracker.pass(5 * MINUTE);
			if (step.equals("restart"))
			{
				tracker.restart();
			}
			else
			{
				tracker.logout();
				tracker.pass(step.equals("hop") ? MINUTE * 5 + 1 : 7 * MINUTE);
				tracker.login();
			}
			tracker.pass(1000);
			tracker.tick();
			assertNull(step, tracker.plugin.getTarget(FISHING));
			assertEquals(step, Collections.emptyList(), shown());
		}
	}

	@Test
	public void stoppingDoesntChangeTheBoxesSize() throws Exception
	{
		for (Skill skill : SKILLS)
		{
			tracker.typeTarget(skill, "80");
			tracker.gain(skill, 40);
			tracker.pass(4 * MINUTE);
		}
		tracker.gain(STRENGTH, 40);
		tracker.gain(HITPOINTS, 13);
		final int height = height();
		for (int i = 0; i < 15; i++)
		{
			tracker.pass(MINUTE);
			assertEquals(i + " minutes", height, height());
		}
		tracker.gain(STRENGTH, 40);
		tracker.gain(HITPOINTS, 13);
		assertEquals("training again", height, height());
	}

	private int height()
	{
		return ((CanvasBoxOverlay) tracker.canvasBoxOverlay).render(new BufferedImage(200, 400, BufferedImage.TYPE_INT_ARGB).createGraphics()).height;
	}

	@Test
	public void addedBeforeARestartStillCountsAsAdded() throws Exception
	{
		tracker.choose(FISHING, "Add to canvas");
		tracker.restart();
		tracker.settings.put("skillsToShow", 1);
		tracker.typeTarget(STRENGTH, "80");
		tracker.gain(STRENGTH, 40);
		tracker.typeTarget(FISHING, "80");
		assertEquals(EnumSet.of(STRENGTH, FISHING), menuMatchesScreen("with a target"));
		tracker.choose(FISHING, "Clear target");
		assertEquals(EnumSet.of(STRENGTH, FISHING), menuMatchesScreen("cleared"));
	}

	@Test
	public void resettingTheOthersGivesUpTheirPlaces()
	{
		tracker.settings.put("skillsToShow", 1);
		tracker.typeTarget(FISHING, "80");
		tracker.typeTarget(STRENGTH, "80");
		tracker.gain(FISHING, 40);
		tracker.pass(5000);
		tracker.gain(STRENGTH, 40);
		assertEquals(Arrays.asList(FISHING), shown());
		tracker.panelMenu(STRENGTH, "Reset other skills");
		assertEquals(Arrays.asList(STRENGTH), shown());
	}

	@Test
	public void targetsAndWhereTheyStartedSurviveResetsAndRestarts() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			logIn();
			tracker.pickCanvasBox(box);
			tracker.typeTarget(STRENGTH, "75");
			tracker.typeTarget(ATTACK, "80");
			tracker.choose(ATTACK, "Remove from canvas");
			trainAll();
			final Target strength = tracker.plugin.getTarget(STRENGTH);
			final Target attack = tracker.plugin.getTarget(ATTACK);
			check(box + ", target set", STRENGTH);
			for (String step : new String[]{"Reset All", "restart", "Reset", "Reset All", "restart"})
			{
				final String at = box + ", " + step;
				if (step.equals("Reset All"))
				{
					tracker.plugin.resetAndInitState();
				}
				else if (step.equals("Reset"))
				{
					tracker.panelMenu(STRENGTH, "Reset");
				}
				else
				{
					tracker.restart();
				}
				tracker.pass(1000);
				check(at, step.equals("restart") ? new Skill[]{STRENGTH} : new Skill[0]);
				trainAll();
				check(at + ", trained", STRENGTH);
				assertEquals(at, strength, tracker.plugin.getTarget(STRENGTH));
				assertEquals(at, attack, tracker.plugin.getTarget(ATTACK));
				final XpSnapshotSingle counts = tracker.plugin.getSkillSnapshot(STRENGTH);
				assertEquals(at, strength, new Target(counts.getStartGoalXp(), counts.getEndGoalXp()));
			}
		}
	}

	@Test
	public void clearedLeavesUnlessItWasAdded()
	{
		tracker.typeTarget(STRENGTH, "75");
		tracker.typeTarget(ATTACK, "75");
		tracker.choose(ATTACK, "Remove from canvas");
		tracker.choose(ATTACK, "Add to canvas");
		trainAll();
		assertEquals(2, shown().size());
		tracker.choose(STRENGTH, "Clear target");
		tracker.choose(ATTACK, "Clear target");
		trainAll();
		assertEquals(Arrays.asList(ATTACK), shown());
	}

	@Test
	public void turningTheSettingOnShowsWhatYouTrained()
	{
		tracker.typeTarget(STRENGTH, "75");
		tracker.typeTarget(ATTACK, "75");
		trainAll();
		tracker.choose(STRENGTH, "Remove from canvas");
		tracker.settings.put("showTrainedSkills", true);
		trainAll();
		assertFalse(shown().contains(STRENGTH));
		assertEquals(4, shown().size());
		tracker.settings.put("showTrainedSkills", false);
		assertEquals(Arrays.asList(ATTACK), shown());
	}
}
