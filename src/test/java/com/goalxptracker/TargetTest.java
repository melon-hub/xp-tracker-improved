package com.goalxptracker;

import com.goalxptracker.compare.Tracker;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.client.config.Notification;
import net.runelite.client.ui.SkillColor;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static com.goalxptracker.ReplicaTracker.find;
import static com.goalxptracker.ReplicaTracker.press;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.FISHING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The part XP Tracker doesn't have: targets set by right-clicking a skill.
 */
public class TargetTest
{
	private static final int LEVEL_60 = 273_742;
	private static final int LEVEL_66 = 496_254;
	private static final int LEVEL_68 = 605_032;
	private static final int LEVEL_70 = 737_627;
	private static final int LEVEL_71 = 814_445;
	private static final int LEVEL_75 = 1_210_421;

	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.xp.put(ATTACK, LEVEL_66);
		tracker.launch().login().pass(1000);
	}

	private void showsGoal(int start, int end)
	{
		String shown = tracker.read(ATTACK);
		assertTrue(shown, shown.contains("startGoalXp=" + start + ", endGoalXp=" + end + ","));
	}

	private boolean canClear()
	{
		return tracker.rightClick(ATTACK).stream().anyMatch(o -> o.startsWith("Clear target"));
	}

	@Test
	public void newTargetStartsAtCurrentXpAndShowsStraightAway()
	{
		assertFalse(canClear());
		assertFalse(tracker.onCanvas(ATTACK));
		assertTrue(tracker.typeTarget(ATTACK, "70"));
		showsGoal(LEVEL_66, LEVEL_70);
		assertTrue(tracker.onCanvas(ATTACK));
		assertTrue(canClear());
	}

	@Test
	public void changingATargetKeepsItsStart()
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.setXp(ATTACK, LEVEL_68);
		tracker.typeTarget(ATTACK, "75");
		showsGoal(LEVEL_66, LEVEL_75);
	}

	@Test
	public void clearingGoesBackToNextLevelAndTheNextTargetStartsFresh()
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.setXp(ATTACK, LEVEL_68);
		tracker.choose(ATTACK, "Clear target");
		showsGoal(LEVEL_68, 668_051);
		assertFalse(canClear());
		tracker.typeTarget(ATTACK, "75");
		showsGoal(LEVEL_68, LEVEL_75);
	}

	@Test
	public void clearingGoesBackToTheInGameGoal()
	{
		tracker.inGameGoal(ATTACK, LEVEL_60, LEVEL_71);
		tracker.typeTarget(ATTACK, "70");
		showsGoal(LEVEL_66, LEVEL_70);
		tracker.choose(ATTACK, "Clear target");
		showsGoal(LEVEL_60, LEVEL_71);
	}

	@Test
	public void passingATargetIsLikeClearingIt()
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.setXp(ATTACK, LEVEL_70);
		showsGoal(LEVEL_66, LEVEL_70);
		tracker.setXp(ATTACK, LEVEL_70 + 1);
		showsGoal(LEVEL_70, LEVEL_71);
		assertFalse(canClear());
		tracker.typeTarget(ATTACK, "75");
		showsGoal(LEVEL_70 + 1, LEVEL_75);
	}

	@Test
	public void startsWithAFixedOrder()
	{
		tracker.settings.remove("prioritizeRecentXpSkills");
		tracker.gain(ATTACK, 5);
		tracker.gain(FISHING, 5);
		assertEquals(List.of(ATTACK, FISHING), tracker.skillsInPanel());
	}

	@Test
	public void notifiesOnceWhenATargetIsReached() throws Exception
	{
		tracker.settings.put("notifyTarget", Notification.ON);
		tracker.typeTarget(ATTACK, "70");
		tracker.setXp(ATTACK, LEVEL_70 - 1);
		assertEquals(List.of(), tracker.notified);
		// Right on it, then past it
		tracker.setXp(ATTACK, LEVEL_70);
		assertEquals(List.of("Attack target reached: level 70"), tracker.notified);
		tracker.setXp(ATTACK, LEVEL_70);
		tracker.hop();
		tracker.pass(1000);
		tracker.restart();
		tracker.login().pass(1000);
		tracker.gain(ATTACK, 5);
		assertEquals(1, tracker.notified.size());

		// In one go, by an amount of XP
		tracker.typeTarget(ATTACK, "750k");
		tracker.setXp(ATTACK, LEVEL_71);
		tracker.gain(ATTACK, 5);
		assertEquals(List.of("Attack target reached: level 70", "Attack target reached: 750,000 XP"), tracker.notified);
	}

	/** Reaching 99 is when the tracker drops a skill with this on. */
	@Test
	public void notifiesAt99WhenThoseArentTracked()
	{
		tracker.settings.put("notifyTarget", Notification.ON);
		tracker.settings.put("hideMaxed", true);
		tracker.typeTarget(ATTACK, "99");
		tracker.setXp(ATTACK, 13_034_431);
		tracker.gain(ATTACK, 5);
		assertEquals(List.of("Attack target reached: level 99"), tracker.notified);
	}

	@Test
	public void staysQuietUnlessItsATargetYouSetAndReachedJustNow()
	{
		// Off to start with
		tracker.typeTarget(ATTACK, "70");
		tracker.setXp(ATTACK, LEVEL_70);
		tracker.settings.put("notifyTarget", Notification.ON);
		assertEquals(List.of(), tracker.notified);

		// A goal in the game, and a level without any goal
		tracker.choose(ATTACK, "Clear target");
		tracker.inGameGoal(ATTACK, LEVEL_60, LEVEL_71);
		tracker.setXp(ATTACK, LEVEL_75);
		assertEquals(List.of(), tracker.notified);

		// Reached somewhere else, seen on login
		tracker.typeTarget(ATTACK, "80");
		tracker.logout();
		tracker.xp.put(ATTACK, 2_000_000);
		tracker.login().pass(1000);
		tracker.gain(ATTACK, 5);
		assertEquals(List.of(), tracker.notified);
	}

	@Test
	public void refusesTargetsAtOrBelowCurrentXp()
	{
		for (String typed : new String[]{"66", "65", "1", "0", String.valueOf(LEVEL_66), "496k", "", " ", "abc", "-70", "127.5m5", "200.1m", "99999999999999999999", "2.5.5m", "k", "70.5", "1,5m", "7,0", "2,5", ".9m", "-1m", "1e6"})
		{
			assertFalse(typed, tracker.typeTarget(ATTACK, typed));
		}
		assertFalse(canClear());
		assertFalse(tracker.onCanvas(ATTACK));
	}

	/** The prompt stays open and says why. */
	@Test
	public void refusedTargetsSayWhy() throws Exception
	{
		tracker.choose(ATTACK, "Set target");
		assertEquals("Attack target: A level, or total XP like 2.5m", tracker.promptText);
		for (String[] c : new String[][]{
			{"60", "You're past that, you're level 66"},
			{"1000", "You already have 496.2K XP"},
			{"201m", "The most you can enter is 200M XP"},
			{"99.5", "Can't read that. Try a level or 2.5m XP"},
			{"1,00", "Can't read that. Try a level or 2.5m XP"}})
		{
			assertFalse(tracker.answer(c[0]));
			assertEquals(c[0], "Attack target: " + c[1], tracker.promptText);
			assertTrue(tracker.isPromptOpen());
		}
		tracker.state(GameState.HOPPING);
		assertFalse(tracker.answer("70"));
		assertEquals("Attack target: Log in first", tracker.promptText);
		tracker.login();
		assertTrue(tracker.answer("70"));
	}

	/** The example is always one that works. */
	@Test
	public void exampleIsNeverPassedAlready()
	{
		for (int xp : new int[]{0, 2_499_999, 2_500_000, 15_000_000, 49_999_999, 50_000_000, 199_999_999})
		{
			final String howTo = Target.howTo(xp);
			assertNotEquals("Enter without typing seems to do nothing", howTo, Target.refusal(" ", xp));
			assertTrue(howTo + " at " + xp, Target.parse(howTo.substring(howTo.lastIndexOf(' ') + 1), xp) > xp);
		}
	}

	@Test
	public void turningItOffLeavesNothingBehind() throws Exception
	{
		assertEquals("settings are behind the same button", 1, tracker.sidebar.size());
		tracker.typeTarget(ATTACK, "70");
		tracker.choose(ATTACK, "Change target");
		tracker.shutDown();
		assertEquals(0, tracker.sidebar.size());
		assertFalse(tracker.isPromptOpen());
		assertFalse(tracker.onCanvas(ATTACK));
	}

	/** A change redraws the row, which must not make it look like it's training. */
	@Test
	public void changingATargetKeepsAPausedSkillDimmed()
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.gain(ATTACK, 20_000);
		tracker.pass(1000);
		tracker.panelMenu(ATTACK, "Pause");
		tracker.choose(ATTACK, "Change target");
		tracker.answer("71");
		final BufferedImage panel = tracker.drawPanel();
		final Color color = SkillColor.ATTACK.getColor();
		assertTrue(IntStream.range(0, panel.getHeight()).anyMatch(y -> row(panel, y).contains(color.darker().getRGB())));
		assertFalse(IntStream.range(0, panel.getHeight()).anyMatch(y -> row(panel, y).contains(color.getRGB())));
	}

	/** Each skill's goal in the game is in two numbers of its own. */
	@Test
	public void everySkillReadsItsOwnInGameGoal() throws Exception
	{
		final ReplicaTracker t = new ReplicaTracker();
		for (Skill skill : Skill.values())
		{
			t.xp.put(skill, LEVEL_66);
			t.inGameGoal(skill, LEVEL_66 - 100 - skill.ordinal(), LEVEL_70 + 100 + skill.ordinal());
		}
		t.launch().login().pass(1000);
		for (Skill skill : Skill.values())
		{
			t.gain(skill, 10);
			final String shown = t.read(skill);
			assertTrue(shown, shown.contains("startGoalXp=" + (LEVEL_66 - 100 - skill.ordinal()) + ", endGoalXp=" + (LEVEL_70 + 100 + skill.ordinal()) + ","));
		}
	}

	/** On the last XP before a level and the first of it. */
	@Test
	public void levelOnTheIconIsExact() throws Exception
	{
		tracker.typeTarget(ATTACK, "99");
		for (int level = 67; level < 99; level++)
		{
			for (int xp : new int[]{Experience.getXpForLevel(level + 1) - 1, Experience.getXpForLevel(level + 1)})
			{
				if (xp < Experience.getXpForLevel(99))
				{
					tracker.setXp(ATTACK, xp);
					final String shown = String.valueOf(Experience.getLevelForXp(xp));
					assertEquals(shown, tracker.canvasWords().get(0));
					for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS, CanvasBox.CLASSIC})
					{
						tracker.pickCanvasBox(box);
						assertEquals(box.getName(), shown, box == CanvasBox.CLASSIC ? tracker.canvasWords().get(0) : ReplicaTracker.words(tracker.canvasBoxOverlay).get(0));
					}
				}
			}
		}
	}

	@Test
	public void readsLevelsAndXp()
	{
		assertEquals(LEVEL_70, Target.parse(" 70 ", LEVEL_66));
		assertEquals(188_884_740, Target.parse("126", LEVEL_66));
		assertEquals("127 is XP, not a level", 127, Target.parse("127", 0));
		assertEquals("70k is XP, not level 70", 70_000, Target.parse("70k", 0));
		assertEquals(2_500_000, Target.parse("2.5M", LEVEL_66));
		assertEquals(2_500_000, Target.parse("2.5 m", LEVEL_66));
		assertEquals(13_034_431, Target.parse("13,034,431", LEVEL_66));
		assertEquals(200_000_000, Target.parse("200m", LEVEL_66));
		assertEquals(200_000_000, Target.parse("200,000,000", LEVEL_66));
		final String endless = "9".repeat(1_000_000);
		assertEquals("too long to be one", -1, Target.parse(endless, LEVEL_66));
		assertTrue(Target.refusal(endless, LEVEL_66), Target.refusal(endless, LEVEL_66).startsWith("Can't read that"));
		assertEquals(-1, Target.parse("0." + "0".repeat(20) + "1m", 0));
	}

	@Test
	public void readsUpTo20Characters()
	{
		final String longest = "0".repeat(18) + "70";
		assertEquals(LEVEL_70, Target.parse(longest, LEVEL_66));
		assertEquals("You're past that, you're level 70", Target.refusal(longest, LEVEL_70));
		assertEquals(-1, Target.parse("0" + longest, LEVEL_66));
		assertEquals("Can't read that. Try a level or 2.5m XP", Target.refusal("0" + longest, LEVEL_70));
	}

	@Test
	public void doesNotTouchTheSession()
	{
		tracker.setXp(ATTACK, LEVEL_66 + 5000).pass(600_000);
		String before = session();
		tracker.typeTarget(ATTACK, "70");
		assertEquals(before, session());
		tracker.typeTarget(ATTACK, "75");
		assertEquals(before, session());
		tracker.choose(ATTACK, "Clear target");
		assertEquals(before, session());
	}

	private String session()
	{
		return tracker.read(ATTACK).replaceAll(".*(xpGainedInSession=\\d+).*(xpPerHour=\\d+).*(actionsInSession=\\d+).*(actionsPerHour=\\d+).*", "$1 $2 $3 $4");
	}

	@Test
	public void savedPerAccountAndSurvivesARestart() throws Exception
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.gain(ATTACK, 100);
		tracker.pass(1000);
		tracker.restart();
		showsGoal(LEVEL_66, LEVEL_70);

		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.gain(ATTACK, 100);
		showsGoal(LEVEL_66, 547_953);
		assertFalse(canClear());

		tracker.switchTo(1, WorldType.MEMBERS);
		tracker.gain(ATTACK, 100);
		showsGoal(LEVEL_66, LEVEL_70);
	}

	@Test
	public void ignoresADamagedSave()
	{
		assertEquals(new Target(LEVEL_66, LEVEL_70), Target.load(new Target(LEVEL_66, LEVEL_70).save()));
		for (String saved : new String[]{null, "", "5", "5,", "5,5", "70,60", "a,b", "1,2,3", "1,999999999"})
		{
			assertNull(saved, Target.load(saved));
		}
	}

	@Test
	public void targetIsOfferedForEverySkill()
	{
		for (Skill skill : Skill.values())
		{
			List<String> options = tracker.rightClick(skill);
			assertTrue(skill + " " + options, options.stream().anyMatch(o -> o.startsWith("Set target")));
		}
	}

	@Test
	public void checksAgainstXpWhenEnteredNotWhenAsked()
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.choose(ATTACK, "Set target");
		tracker.setXp(ATTACK, LEVEL_68);
		assertFalse("550k was above the XP when the prompt opened", tracker.answer("550k"));
		showsGoal(LEVEL_66, LEVEL_70);
		assertTrue(canClear());
	}

	@Test
	public void showsStraightAwayAfterRestartToggleAndReset() throws Exception
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.restart();
		showsGoal(LEVEL_66, LEVEL_70);
		tracker.toggleOffAndOn();
		showsGoal(LEVEL_66, LEVEL_70);

		tracker.gain(ATTACK, 100);
		tracker.pass(1000);
		tracker.panelMenu(ATTACK, "Reset");
		tracker.choose(ATTACK, "Add to canvas");
		showsGoal(LEVEL_66, LEVEL_70);
	}

	@Test
	public void passedTargetStaysGoneWhenXpIsLost()
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.setXp(ATTACK, LEVEL_70 + 1);
		tracker.setXp(ATTACK, LEVEL_68);
		tracker.gain(ATTACK, 10);
		showsGoal(LEVEL_68, 668_051);
		assertFalse(canClear());
	}

	@Test
	public void changedTargetNeverStartsAboveCurrentXp()
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.setXp(ATTACK, LEVEL_60);
		tracker.typeTarget(ATTACK, "75");
		showsGoal(LEVEL_60, LEVEL_75);
	}

	@Test
	public void notOfferedWhereItCannotShow()
	{
		tracker.setXp(ATTACK, 200_000_000);
		assertEquals(1, tracker.rightClick(ATTACK).size());

		tracker.setXp(ATTACK, 14_000_000);
		assertEquals(2, tracker.rightClick(ATTACK).size());
		tracker.typeTarget(ATTACK, "100");
		tracker.gain(ATTACK, 20);
		showsGoal(14_000_000, 14_391_160);
	}

	@Test
	public void a99WithoutItsTargetLeavesThePanel()
	{
		tracker.setXp(ATTACK, 13_030_000);
		tracker.typeTarget(ATTACK, "14m");
		tracker.gain(ATTACK, 10);
		tracker.settings.put("hideMaxed", true);
		tracker.gain(ATTACK, 5_000);
		assertEquals("it has a target", List.of(ATTACK), tracker.skillsInPanel());
		tracker.choose(ATTACK, "Clear target");
		assertTrue(tracker.skillsInPanel().isEmpty());
		tracker.gain(ATTACK, 10);
		assertTrue(tracker.skillsInPanel().isEmpty());
	}

	@Test
	public void panelShowsSetAndClearedTargetsStraightAway()
	{
		for (boolean prioritize : new boolean[]{false, true})
		{
			tracker.settings.put("prioritizeRecentXpSkills", prioritize);
			tracker.gain(ATTACK, 10);
			tracker.typeTarget(ATTACK, "99");
			assertTrue(tracker.panelText(), tracker.panelText().contains("Lvl. 99"));
			tracker.choose(ATTACK, "Clear target");
			assertFalse(tracker.panelText(), tracker.panelText().contains("Lvl. 99"));
		}
		// Losing XP starts the count again but leaves the skill in the panel
		tracker.setXp(ATTACK, LEVEL_66);
		tracker.typeTarget(ATTACK, "99");
		assertTrue(tracker.panelText(), tracker.panelText().contains("Lvl. 99"));
	}

	@Test
	public void noBoxOnTheCanvasWhenItsOptionsAreOff()
	{
		tracker.settings.put("skillTabOverlayMenuOptions", false);
		tracker.typeTarget(ATTACK, "70");
		showsGoal(LEVEL_66, LEVEL_70);
		assertFalse(tracker.onCanvas(ATTACK));
	}

	@Test
	public void savedSeparatelyFromXpTracker()
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.gain(ATTACK, 10);
		tracker.autosave();
		assertEquals(2, tracker.saved.size());
		assertTrue(tracker.saved.toString(), tracker.saved.keySet().stream().allMatch(k -> k.startsWith("goal-xp-tracker.")));
	}

	@Test
	public void settingATargetDoesNotReorderThePanel()
	{
		tracker.settings.put("prioritizeRecentXpSkills", true);
		tracker.gain(ATTACK, 10);
		tracker.gain(Skill.MINING, 10);
		List<Skill> before = tracker.skillsInPanel();
		tracker.typeTarget(ATTACK, "70");
		assertEquals(before, tracker.skillsInPanel());
	}

	/** How a target is saved can't change, or players lose theirs. */
	@Test
	public void targetsAreSavedTheSameWay() throws Exception
	{
		Tracker t = new ReplicaTracker();
		t.xp.put(ATTACK, 9_556_052);
		t.launch();
		t.login();
		t.typeTarget(ATTACK, "99");
		String key = t.saved.keySet().stream().filter(k -> k.endsWith("target_ATTACK")).findFirst().get();
		assertTrue(key, key.matches("goal-xp-tracker\\.profile.*\\.target_ATTACK"));
		assertEquals("9556052,13034431", t.saved.get(key));
		t.restart();
		t.setXp(ATTACK, 9_600_000);
		assertTrue(t.read(ATTACK).contains("startGoalXp=9556052, endGoalXp=13034431,"));
	}

	@Test
	public void puttingTheBoxBackOnTheCanvasKeepsTheTarget()
	{
		tracker.typeTarget(ATTACK, "99");
		tracker.choose(ATTACK, "Remove from canvas");
		assertFalse(tracker.onCanvas(ATTACK));
		tracker.choose(ATTACK, "Add to canvas");
		assertTrue(tracker.onCanvas(ATTACK));
		showsGoal(LEVEL_66, 13_034_431);
	}

	/** Goals past 99, at the 200M cap and between levels: every line is inside the bar. */
	@Test
	public void canvasMarksFitAnyTarget() throws Exception
	{
		Object[][] cases = {{LEVEL_66, "99"}, {LEVEL_66, "700k"}, {LEVEL_66, "126"}, {13_034_431, "200m"}, {0, "3"}, {0, "200m"}, {199_000_000, "200m"}};
		for (Object[] c : cases)
		{
			ReplicaTracker t = new ReplicaTracker();
			t.xp.put(ATTACK, (Integer) c[0]);
			t.launch().login().pass(1000);
			assertTrue(t.typeTarget(ATTACK, (String) c[1]));
			BufferedImage without = t.drawCanvas();
			t.settings.put("showIntermediateLevels", true);
			BufferedImage with = t.drawCanvas();
			int lines = 0;
			for (int x = 0; x < with.getWidth(); x++)
			{
				boolean line = false;
				for (int y = 0; y < with.getHeight(); y++)
				{
					line |= with.getRGB(x, y) != without.getRGB(x, y);
				}
				if (line)
				{
					lines++;
					assertTrue(c[1] + " at " + x, x > 6 && x < 6 + 125);
				}
			}
			assertEquals(c[1] + "", c[0].equals(199_000_000), lines == 0);
		}
	}

	/** The level lines on the canvas bar have to be where the side panel draws them, and only when they're switched on. */
	@Test
	public void canvasMarksTheLevelsOnTheWay() throws Exception
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.setXp(ATTACK, LEVEL_66 + 1000);
		BufferedImage without = tracker.drawCanvas();
		tracker.settings.put("showIntermediateLevels", true);
		BufferedImage with = tracker.drawCanvas();

		// Levels 67, 68 and 69 as percentages of the way from 66 to 70, on a bar 125 wide that starts 6 in
		List<Integer> expected = new ArrayList<>();
		for (int level = 67; level <= 69; level++)
		{
			int percent = 100 * (Experience.getXpForLevel(level) - LEVEL_66) / (LEVEL_70 - LEVEL_66);
			expected.add(6 + 125 * percent / 100);
		}
		Set<Integer> changed = new TreeSet<>();
		for (int x = 0; x < with.getWidth(); x++)
		{
			for (int y = 0; y < with.getHeight(); y++)
			{
				if (with.getRGB(x, y) != without.getRGB(x, y))
				{
					changed.add(x);
					assertEquals(BarColor.line(SkillColor.ATTACK.getColor(), BarColor.EMPTY).getRGB(), with.getRGB(x, y));
				}
			}
		}
		assertEquals(expected, new ArrayList<>(changed));
	}

	/** 95 to 99 at about 48%: 96 and 97 are passed and 98 isn't, and all three show on both bars. */
	@Test
	public void passedLevelsStayMarked() throws Exception
	{
		int l95 = Experience.getXpForLevel(95);
		int l99 = Experience.getXpForLevel(99);
		ReplicaTracker t = new ReplicaTracker();
		t.xp.put(FISHING, l95);
		t.settings.put("showIntermediateLevels", true);
		t.launch().login().pass(1000);
		t.typeTarget(FISHING, "99");
		t.setXp(FISHING, l95 + (int) ((l99 - l95) * 0.48));
		int skill = SkillColor.FISHING.getColor().getRGB();
		int background = new Color(61, 56, 49).getRGB();
		int passed = BarColor.line(new Color(background), new Color(skill)).getRGB();
		int ahead = BarColor.line(new Color(skill), new Color(background)).getRGB();
		for (BufferedImage drawn : new BufferedImage[]{t.drawCanvas(), t.drawPanel()})
		{
			// The bar's top row, above the text
			int y = 0;
			while (!row(drawn, y).contains(skill) || !row(drawn, y).contains(background))
			{
				y++;
			}
			List<Integer> row = row(drawn, y);
			int left = row.indexOf(skill);
			int width = Math.max(row.lastIndexOf(background), row.lastIndexOf(skill)) - left + 1;
			for (int level = 96; level <= 98; level++)
			{
				int percent = (int) (100.0 * (Experience.getXpForLevel(level) - l95) / (l99 - l95));
				int x = left + width * percent / 100;
				assertEquals(level + " is marked", level == 98 ? ahead : passed, (int) row.get(x));
				assertEquals("left of " + level, level == 98 ? background : skill, (int) row.get(x - 1));
				assertEquals("right of " + level, level == 98 ? background : skill, (int) row.get(x + 1));
			}
		}
	}

	@Test
	public void levelShowsWheneverTheresALevelUpOnTheWay() throws Exception
	{
		int[][] cases = {{700_000, 800_000, 740_000, 1}, {700_000, 730_000, 710_000, 0}, {700_000, 737_627, 710_000, 0},
			{171_077_457, 200_000_000, 190_000_000, 1}, {188_884_740, 200_000_000, 190_000_000, 0}};
		for (int[] c : cases)
		{
			ReplicaTracker t = new ReplicaTracker();
			t.xp.put(ATTACK, c[0]);
			t.launch().login().pass(1000);
			t.typeTarget(ATTACK, String.valueOf(c[1]));
			t.setXp(ATTACK, c[2]);
			boolean shown = IntStream.range(0, 34).anyMatch(y -> row(t.drawCanvas(), y).contains(Color.YELLOW.getRGB()));
			assertEquals(c[0] + " to " + c[1], c[3] == 1, shown);
		}
	}

	@Test
	public void aTargetReachedExactlyIsDone() throws Exception
	{
		tracker.typeTarget(ATTACK, "700k");
		tracker.setXp(ATTACK, 700_000);
		tracker.typeTarget(ATTACK, "800k");
		showsGoal(700_000, 800_000);
	}

	/** Until the new world's XP is in, it could be compared with another account's or world's target. */
	@Test
	public void targetsWaitUntilAHopIsOver() throws Exception
	{
		tracker.choose(ATTACK, "Set target");
		for (GameState state : new GameState[]{GameState.HOPPING, GameState.LOADING, GameState.LOGGED_IN})
		{
			tracker.state(state);
			assertFalse(state.name(), tracker.answer("70"));
			assertEquals("Attack target: " + (state == GameState.LOGGED_IN ? "Still logging in, try again" : "Log in first"), tracker.promptText);
		}
		tracker.hop();
		assertTrue(tracker.answer("70"));
		showsGoal(LEVEL_66, LEVEL_70);
	}


	@Test
	public void sidePanelTargetsNeedTheGame() throws Exception
	{
		tracker.gain(ATTACK, 100);
		tracker.typeTarget(ATTACK, "70");
		tracker.logout();
		press(find(tracker.popup(ATTACK), "99"));
		tracker.panelMenu(ATTACK, "Clear target");
		tracker.login();
		assertTrue("still there", canClear());
	}

	@Test
	public void sidePanelHidesTargetsWhereTheyCannotShow() throws Exception
	{
		tracker.xp.put(ATTACK, 199_999_900);
		tracker.login();
		tracker.hop();
		tracker.gain(ATTACK, 10);
		assertTrue(tracker.panelMenuItems(ATTACK).contains("Set target"));
		tracker.gain(ATTACK, 90);
		assertEquals(List.of("Pause", "Reset", "Reset XP/hr", "Reset other skills", "-", "Add to canvas"), tracker.panelMenuAsDrawn(ATTACK));
	}

	/** Level ups change it, and past 99 it counts on like the numbers on the bar. */
	@Test
	public void levelNumberIsReadableOnEveryIcon() throws Exception
	{
		File out = new File("build/compare");
		out.mkdirs();
		for (int[] levels : new int[][]{{66, 70, 69}, {90, 126, 104}})
		{
			for (Skill skill : Skill.values())
			{
				ReplicaTracker t = new ReplicaTracker();
				t.xp.put(skill, Experience.getXpForLevel(levels[0]));
				t.launch().login().pass(1000);
				t.typeTarget(skill, String.valueOf(levels[1]));
				t.setXp(skill, Experience.getXpForLevel(levels[2]) - 1);
				BufferedImage before = t.drawCanvas();
				t.setXp(skill, Experience.getXpForLevel(levels[2]));
				BufferedImage after = t.drawCanvas();
				t.settings.put("showCurrentLevel", false);
				BufferedImage without = t.drawCanvas();
				int yellow = 0;
				boolean changed = false;
				for (int x = 7; x < 34; x++)
				{
					for (int y = 6; y < 34; y++)
					{
						yellow += after.getRGB(x, y) == Color.YELLOW.getRGB() && without.getRGB(x, y) != Color.YELLOW.getRGB() ? 1 : 0;
						changed |= after.getRGB(x, y) != before.getRGB(x, y);
					}
				}
				assertTrue(skill + " " + yellow, yellow >= 20);
				assertTrue(skill + " changes on level up", changed);
				ImageIO.write(after, "png", new File(out, "icon-" + skill + "-" + levels[2] + ".png"));
			}
		}
	}

	private static List<Integer> row(BufferedImage image, int y)
	{
		return IntStream.range(0, image.getWidth()).mapToObj(x -> image.getRGB(x, y)).collect(Collectors.toList());
	}

	private void clearInPopupWhile(GameState state)
	{
		tracker.gain(ATTACK, 100);
		tracker.typeTarget(ATTACK, "75");
		tracker.pass(1000);
		tracker.state(state);
		press(find(tracker.popup(ATTACK), "Clear target"));
		assertTrue("target is still saved", tracker.saved.keySet().stream().anyMatch(k -> k.contains("target_ATTACK")));
	}

	@Test
	public void popupDoesNotClearATargetAtTheLoginScreen()
	{
		clearInPopupWhile(GameState.LOGIN_SCREEN);
	}

	@Test
	public void popupDoesNotClearATargetWhileHopping()
	{
		clearInPopupWhile(GameState.HOPPING);
	}

	@Test
	public void popupLeftOpenDoesNotClearATargetAfterTurningOff() throws Exception
	{
		tracker.gain(ATTACK, 100);
		tracker.typeTarget(ATTACK, "75");
		tracker.pass(1000);
		TargetPopup popup = tracker.popup(ATTACK);
		tracker.plugin.shutDown();
		assertTrue(tracker.saved.keySet().stream().anyMatch(k -> k.contains("target_ATTACK")));
		press(find(popup, "Clear target"));
		assertTrue("target is still saved", tracker.saved.keySet().stream().anyMatch(k -> k.contains("target_ATTACK")));
	}

	/** As on worlds where everyone starts over on the same RuneLite profile. */
	@Test
	public void targetStartsOverWithTheXp() throws Exception
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.logout();
		tracker.xp.put(ATTACK, 1000);
		tracker.login().pass(1000);
		tracker.gain(ATTACK, 100);
		showsGoal(1000, LEVEL_70);
		tracker.gain(ATTACK, 100);
		showsGoal(1000, LEVEL_70);
	}

	@Test
	public void losingXpKeepsTheTargetOnScreen() throws Exception
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.gain(ATTACK, 1000);
		tracker.setXp(ATTACK, LEVEL_66 + 500);
		showsGoal(LEVEL_66, LEVEL_70);
	}

	/** 5.5M to 6M has one level up on the way, which RuneLite's own leaves out. */
	@Test
	public void aSingleLevelOnTheWayIsMarked()
	{
		int[][] cases = {{5_500_000, 6_000_000, 1}, {LEVEL_66, LEVEL_68, 1}, {LEVEL_66, Experience.getXpForLevel(67), 0}, {LEVEL_66, LEVEL_66 + 50, 0}};
		XpTrackerConfig config = Mockito.mock(XpTrackerConfig.class);
		Mockito.when(config.showIntermediateLevels()).thenReturn(true);
		for (int[] c : cases)
		{
			XpStateSingle state = new XpStateSingle(c[0]);
			state.updateGoals(c[0], c[0], c[1]);
			assertEquals(c[0] + " to " + c[1], c[2], XpInfoBox.intermediateLevels(config, state.snapshot()).size());
		}
	}
}
