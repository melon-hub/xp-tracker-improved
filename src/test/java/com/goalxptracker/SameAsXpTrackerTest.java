package com.goalxptracker;

import com.goalxptracker.compare.FakeClock;
import com.goalxptracker.compare.Tracker;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.function.BiFunction;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.client.plugins.xptracker.OriginalTracker;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.components.PluginErrorPanel;
import net.runelite.client.ui.components.ProgressBar;
import net.runelite.client.ui.overlay.components.ComponentConstants;
import net.runelite.client.ui.overlay.components.TextComponent;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TestName;
import org.mockito.Mockito;

/**
 * Plays the same thing into RuneLite's XP Tracker and into this plugin and compares everything they show and
 * save, and at some steps what they draw. RuneLite's gets its goal from the game. Ours gets the same goal both ways: from the game, and from
 * a right-click target. Writes the table and screenshots to build/compare. The long runs are in {@link SameAsInParts}.
 */
public class SameAsXpTrackerTest
{
	private static final File OUT = new File("build/compare");
	static final List<String[]> TABLE = new ArrayList<>();
	static final String[] LINES = {"TIME_TO_LEVEL", "XP_GAINED", "XP_HOUR", "XP_LEFT", "ACTIONS_LEFT", "ACTIONS_HOUR", "ACTIONS_DONE"};
	private static final String[] BAR_LABELS = {"PERCENTAGE", "TIME_TO_LEVEL", "HOURS_TO_LEVEL"};
	static final int NONE = -1;
	/** Of the bar in a canvas box. */
	private static final int BAR_WIDTH = ComponentConstants.STANDARD_WIDTH - 4;

	interface Play
	{
		void on(Tracker tracker) throws Exception;
	}

	@BeforeClass
	public static void setUp()
	{
		RuneLiteLAF.setup();
		OUT.mkdirs();
	}

	@Rule
	public final TestName test = new TestName();

	@After
	public void writeTable() throws Exception
	{
		writeTable(test.getMethodName());
	}

	static void writeTable(String name) throws Exception
	{
		try (PrintWriter out = new PrintWriter(new File(OUT, name + ".tsv"), "UTF-8"))
		{
			out.println("case\tinput\tgoal set by\toriginal\treplica\tnumbers and text\tpixels");
			for (String[] row : TABLE)
			{
				out.println(String.join("\t", row));
			}
		}
		TABLE.clear();
	}

	private static final Pattern TARGET_MENU = Pattern.compile("(Set|Change|Clear) target <col=ff981f>Attack</col>,? ?");
	// From the start of a word: trying again from every letter of the saved session took half the whole run
	private static final Pattern SAVED_TARGET = Pattern.compile("(?<![^ {])[^ {]+\\.(target_[A-Z]+=[0-9]+,[0-9]+|canvas_[A-Z]+=(added|removed))(, )?");
	private static final Pattern SAVED_SESSION_TIME = Pattern.compile(",\"l\":\\d+,\"sx\":\\d+,\"st\":\\d+");

	/** Everything but the things this plugin adds on purpose. */
	private static String withoutTargets(String read)
	{
		// A line at a time, as looking for a pattern everywhere took a fifth of the time
		final StringBuilder left = new StringBuilder();
		for (String line : read.split("\n"))
		{
			if (line.startsWith("submitted ["))
			{
				// Left to RuneLite's own, which is meant to stay on
				continue;
			}
			if (line.contains(" target <col"))
			{
				line = TARGET_MENU.matcher(line).replaceAll("");
			}
			if (line.contains(".target_") || line.contains(".canvas_"))
			{
				line = SAVED_TARGET.matcher(line).replaceAll("");
			}
			if (line.contains("\"sx\":"))
			{
				// For the average over the session, checked in AfterABreakTest
				line = SAVED_SESSION_TIME.matcher(line).replaceAll("");
			}
			left.append(line).append('\n');
		}
		return left.toString()
			.replace(", }", "}")
			.replace("Open Wise Old Man, ", "")
			.replace("GoalXpInfoBoxOverlay", "XpInfoBoxOverlay")
			// Saved separately from XP Tracker's own, checked in TargetTest
			.replace("goal-xp-tracker.", "xpTracker.");
	}

	static String attempt(Tracker tracker, Play play)
	{
		FakeClock.set(tracker.clock);
		try
		{
			play.on(tracker);
			return "";
		}
		catch (Exception | AssertionError e)
		{
			// Only errors from the trackers count as a result; one from the pretend game would hide a difference
			for (StackTraceElement at : e.getStackTrace())
			{
				String in = at.getClassName();
				if (in.startsWith("com.goalxptracker.compare") || in.startsWith("org.mockito") || in.contains("Test") || in.contains("Tracker$"))
				{
					throw new IllegalStateException(e);
				}
				if (in.startsWith("com.goalxptracker.") || in.startsWith("net.runelite.client.plugins.xptracker."))
				{
					break;
				}
			}
			return e.toString();
		}
		finally
		{
			tracker.clock = FakeClock.now();
		}
	}

	static boolean samePixels(BufferedImage a, BufferedImage b)
	{
		return a.getWidth() == b.getWidth() && a.getHeight() == b.getHeight()
			&& Arrays.equals(a.getRGB(0, 0, a.getWidth(), a.getHeight(), null, 0, a.getWidth()),
			b.getRGB(0, 0, b.getWidth(), b.getHeight(), null, 0, b.getWidth()));
	}

	static String panelPixels(Tracker originalTracker, BufferedImage original, ReplicaTracker tracker, BufferedImage replica)
	{
		return pixels(original, withLevelMarkers(originalTracker, original, tracker), replica);
	}

	private static String pixels(BufferedImage original, BufferedImage expected, BufferedImage replica)
	{
		return !samePixels(expected, replica) ? "FAIL" : samePixels(original, replica) ? "PASS" : "ON PURPOSE";
	}

	/** A level between the start and the goal, and how far along the bar it is. */
	private static List<Integer> levelPositions(XpSnapshotSingle snapshot)
	{
		List<Integer> positions = new ArrayList<>();
		for (int level = snapshot.getStartLevel() + 1; level <= Experience.MAX_VIRT_LEVEL; level++)
		{
			int xp = Experience.getXpForLevel(level);
			if (xp > snapshot.getStartGoalXp() && xp < snapshot.getEndGoalXp())
			{
				positions.add((int) ((xp - snapshot.getStartGoalXp()) / (double) (snapshot.getEndGoalXp() - snapshot.getStartGoalXp()) * 100));
			}
		}
		return positions;
	}

	/**
	 * RuneLite's panel as ours should look. The only differences allowed are at the levels between the start and the
	 * goal, worked out here from XP: the line that RuneLite's leaves out when there's just one level on the way, drawn
	 * by RuneLite's own bar, a line in the filled part at each level passed, and fainter lines, only where they have
	 * room. A missing one fails too.
	 */
	private static BufferedImage withLevelMarkers(Tracker original, BufferedImage drawn, ReplicaTracker tracker)
	{
		List<Skill> skills = tracker.skillsInPanel();
		List<ProgressBar> theirs = new ArrayList<>();
		findBars(original.panel(), theirs);
		if (!skills.equals(original.skillsInPanel()))
		{
			return drawn;
		}
		List<ProgressBar> lined = new ArrayList<>();
		for (int i = 0; i < skills.size(); i++)
		{
			XpSnapshotSingle snapshot = tracker.plugin.getSkillSnapshot(skills.get(i));
			if (snapshot.getEndLevel() - snapshot.getStartLevel() == 1 && !levelPositions(snapshot).isEmpty()
				&& ((OriginalTracker) original).isMarked(skills.get(i)))
			{
				theirs.get(i).setPositions(levelPositions(snapshot));
				lined.add(theirs.get(i));
			}
		}
		BufferedImage expected = new BufferedImage(drawn.getWidth(), drawn.getHeight(), drawn.getType());
		expected.setData((lined.isEmpty() ? drawn : original.drawPanel()).getData());
		lined.forEach(bar -> bar.setPositions(Collections.emptyList()));
		for (Skill skill : skills)
		{
			XpSnapshotSingle snapshot = tracker.plugin.getSkillSnapshot(skill);
			ProgressBar bar = ReplicaTracker.find(tracker.row(skill), ProgressBar.class);
			assertTrue("draw ours first, so its bars have a size", bar.getWidth() > 0);
			Point at = SwingUtilities.convertPoint(bar, 0, 0, tracker.panel());
			int filled = (int) (bar.getWidth() * (theirs.get(skills.indexOf(skill)).getPercentage() / 100f));
			int last = 0;
			for (int position : ((OriginalTracker) original).isMarked(skill) ? levelPositions(snapshot) : Collections.<Integer>emptyList())
			{
				int x = bar.getWidth() * position / 100;
				if (x == last || x == filled)
				{
					continue;
				}
				Color behind = x < filled ? bar.getForeground() : bar.getBackground();
				boolean room = x - last >= BarColor.LINE_GAP;
				last = room ? x : last;
				Color line = room ? BarColor.line(x < filled ? bar.getBackground() : bar.getForeground(), behind) : behind;
				for (int y = at.y; y < at.y + bar.getHeight(); y++)
				{
					// Anything else in this column is text
					if (expected.getRGB(at.x + x, y) == bar.getForeground().getRGB() || expected.getRGB(at.x + x, y) == bar.getBackground().getRGB())
					{
						expected.setRGB(at.x + x, y, line.getRGB());
					}
				}
			}
		}
		return expected;
	}

	private static void findBars(Component in, List<ProgressBar> bars)
	{
		if (in instanceof ProgressBar)
		{
			bars.add((ProgressBar) in);
		}
		else if (in instanceof Container)
		{
			for (Component child : ((Container) in).getComponents())
			{
				findBars(child, bars);
			}
		}
	}

	/**
	 * One step of a session with targets, played into both and compared. An in-game goal only reaches XP Tracker at the
	 * next drop, for example after a restart or reset, but a target is there straight away. So after such a step both
	 * are read as they are, and again after each targeted skill has had a drop.
	 */
	static boolean targetStep(String id, String input, Tracker original, Tracker replica, Play play, Map<Skill, int[]> goals,
		Set<Skill> removed, Set<Skill> passed, boolean settle, boolean draw) throws Exception
	{
		String originalError = attempt(original, play);
		String replicaError = attempt(replica, play);
		for (Skill skill : passed)
		{
			// On purpose: a box that was only there for a target leaves once you stop training after passing it. ResetTest checks when
			if (!replica.onCanvas(skill) && original.onCanvas(skill))
			{
				original.choose(skill, "Remove from canvas");
			}
		}
		if (settle)
		{
			// The only difference allowed here is that ours already counts to a target, so where it does, RuneLite's is
			// given the same goal without a drop. After a reset neither counts to one yet. Lost XP leaves both bars as
			// they were, until the drop.
			// Coming back, ours also redraws a target's bar with the XP it has now, or the next level once it's passed or was reached a while ago.
			boolean back = input.matches("(.* )?(hop|relog|restart|toggle|awayfor \\d+|offline .*)");
			for (Map.Entry<Skill, int[]> goal : goals.entrySet())
			{
				if (back && replica.xp.get(goal.getKey()) >= goal.getValue()[1] && ((ReplicaTracker) replica).plugin.getTarget(goal.getKey()) == null)
				{
					((OriginalTracker) original).applyGoal(goal.getKey(), -1, -1, true, true);
					continue;
				}
				int start = goal.getValue()[0];
				int end = goal.getValue()[1];
				if (replica.read(goal.getKey()).contains("startGoalXp=" + start + ", endGoalXp=" + end + ","))
				{
					((OriginalTracker) original).applyGoal(goal.getKey(), start, end, !input.startsWith("drain "), back);
				}
			}
			if (back)
			{
				// Only now, as the hover text on a bar keeps the time left from when it was drawn
				originalError += attempt(original, t -> t.pass(1000));
				replicaError += attempt(replica, t -> t.pass(1000));
			}
		}
		boolean same = compare(id + (settle ? "-before-gain" : ""), input, "right-click", original, replica,
			originalError, replicaError, draw, false);
		if (settle)
		{
			Play drop = t ->
			{
				for (Skill skill : goals.keySet())
				{
					t.gain(skill, 1);
					if (t == original)
					{
						addTargetBox(t, skill, 1, goals, removed);
					}
				}
			};
			originalError = attempt(original, drop);
			replicaError = attempt(replica, drop);
			same &= compare(id, input, "right-click", original, replica, originalError, replicaError, draw, false);
		}
		return same;
	}

	/**
	 * On purpose: training a skill brings back the box of a target that's still to be reached, such as after a restart,
	 * unless it was removed by hand. RuneLite's has to be added again.
	 */
	static void addTargetBox(Tracker original, Skill skill, int gained, Map<Skill, int[]> goals, Set<Skill> removed)
	{
		final int[] goal = goals.get(skill);
		if (goal != null && original.xp.get(skill) - gained < goal[1] && !removed.contains(skill) && !original.onCanvas(skill))
		{
			original.choose(skill, "Add to canvas");
		}
	}

	/** On purpose: targets and added skills are back on the canvas at login. RuneLite's have to be added again. RandomPlayTest checks which. */
	private static void addBoxesAtLogin(String input, Tracker original, Tracker replica)
	{
		if (input.matches("(.* )?(restart|toggle|relog|hop|(switch|offline|logoutfor|awayfor) .*)"))
		{
			// In the order ours are, as RuneLite stacks them in the order they were added
			((ReplicaTracker) replica).overlays.stream().filter(o -> o instanceof XpInfoBoxOverlay).map(o -> ((XpInfoBoxOverlay) o).getSkill())
				.collect(Collectors.toList()).forEach(((OriginalTracker) original)::addBox);
		}
	}

	/** Compares two trackers as they are now and adds a row to the table. */
	static boolean compare(String id, String input, String goalBy, Tracker original, Tracker replica,
		String originalError, String replicaError, boolean draw, boolean screenshot) throws Exception
	{
		final Map<Skill, String> xpGoals = xpGoals((ReplicaTracker) replica);
		sayXpGoals(original, xpGoals);
		// On purpose: ours says how to set a target there
		PluginErrorPanel empty = ReplicaTracker.find(original.panel(), PluginErrorPanel.class);
		if (empty != null)
		{
			SwingUtilities.invokeAndWait(() -> empty.setContent("Exp trackers", "Skills show up here once you gain XP.<br>Right-click one in the skills tab to set a target."));
		}
		((OriginalTracker) original).spreadStats();
		addBoxesAtLogin(input, original, replica);
		final boolean turnedOver = turnOver(input, original, replica);
		// RuneLite's throws nothing in any of these, so an error on either side is a failure, even the same one
		boolean same = originalError.isEmpty() && replicaError.isEmpty()
			&& withoutTargets(original.read()).equals(withoutTargets(replica.read()));
		if (!same)
		{
			// Both in full, to diff
			Files.writeString(new File(OUT, id + "-original.txt").toPath(), originalError + withoutTargets(original.read()));
			Files.writeString(new File(OUT, id + "-replica.txt").toPath(), replicaError + withoutTargets(replica.read()));
		}
		String pixels = "-";
		if (draw)
		{
			BufferedImage[] a = {original.drawCanvas(), original.drawPanel()};
			// Ours can also mark levels on the canvas, on purpose, so compare the box without them. TargetTest checks them.
			Object markers = replica.settings.put("showIntermediateLevels", false);
			replica.settings.put("showCurrentLevel", false);
			BufferedImage canvas = replica.drawCanvas();
			replica.settings.remove("showCurrentLevel");
			replica.settings.put("showIntermediateLevels", markers != null && (boolean) markers);
			BufferedImage[] b = {canvas, ((ReplicaTracker) replica).drawPanelWithoutShrinkAll()};
			String box = pixels(a[0], withOurWords(original, a[0], (ReplicaTracker) replica, xpGoals), b[0]);
			String panel = panelPixels(original, a[1], (ReplicaTracker) replica, b[1]);
			pixels = box.equals("PASS") || panel.equals("FAIL") ? panel : box;
			if (screenshot || pixels.equals("FAIL"))
			{
				ImageIO.write(sideBySide(a, b), "png", new File(OUT, id + ".png"));
			}
		}
		TABLE.add(new String[]{id, input, goalBy, shown(original, input, originalError), shown(replica, input, replicaError),
			same ? turnedOver ? "ON PURPOSE" : "PASS" : "FAIL", pixels});
		return same && !pixels.equals("FAIL");
	}

	/**
	 * On purpose: with the skill trained last on top, RuneLite's has the side panel upside down after bringing back a
	 * saved session. Ours has it as it was, so RuneLite's is turned over, but only then.
	 */
	private static boolean turnOver(String input, Tracker original, Tracker replica) throws Exception
	{
		final List<Skill> ours = new ArrayList<>(replica.skillsInPanel());
		Collections.reverse(ours);
		if (ours.size() < 2 || !ours.equals(original.skillsInPanel()) || !input.matches("(.* )?(restart|toggle|switch .*)")
			|| !(boolean) original.settings.getOrDefault("prioritizeRecentXpSkills", false))
		{
			return false;
		}
		SwingUtilities.invokeAndWait(() ->
		{
			final Container boxes = original.boxes();
			for (Component box : boxes.getComponents())
			{
				boxes.setComponentZOrder(box, 0);
			}
		});
		return true;
	}

	/** On purpose: a goal that isn't a level says its XP at the end of the bar, where RuneLite's says a level. */
	private static Map<Skill, String> xpGoals(ReplicaTracker tracker)
	{
		final Map<Skill, String> labels = new EnumMap<>(Skill.class);
		for (Skill skill : Skill.values())
		{
			final int end = tracker.plugin.getSkillSnapshot(skill).getEndGoalXp();
			if (end > 0 && end != Experience.MAX_SKILL_XP && Experience.getXpForLevel(Experience.getLevelForXp(end)) != end)
			{
				labels.put(skill, end > Experience.MAX_SKILL_XP ? "200M" : shortXp(end));
			}
		}
		return labels;
	}

	/** In full below 10,000, then at most three digits: 9999, 52.1K, 850K, 2.51M. */
	private static String shortXp(int xp)
	{
		if (xp < 10_000)
		{
			return "" + xp;
		}
		final String digits = "" + xp;
		final int whole = digits.length() % 3 == 0 ? 3 : digits.length() % 3;
		final String rest = digits.substring(whole, 3).replaceAll("0+$", "");
		return digits.substring(0, whole) + (rest.isEmpty() ? "" : "." + rest) + (xp < 1_000_000 ? "K" : "M");
	}

	private static void sayXpGoals(Tracker original, Map<Skill, String> labels)
	{
		final List<Skill> skills = original.skillsInPanel();
		final List<ProgressBar> bars = new ArrayList<>();
		findBars(original.panel(), bars);
		labels.forEach((skill, label) ->
		{
			if (skills.contains(skill))
			{
				bars.get(skills.indexOf(skill)).setRightLabel(label);
			}
		});
	}

	/**
	 * RuneLite's canvas boxes as ours should look, drawn by RuneLite's with at most two words of the bar changed: an XP
	 * goal's label, and 99.9% just short of a target of ours, where RuneLite's rounds up to 100.0%. Every pixel still
	 * counts, those words' own too.
	 */
	private static BufferedImage withOurWords(Tracker original, BufferedImage drawn, ReplicaTracker tracker, Map<Skill, String> xpGoals)
	{
		final Set<Skill> justShort = EnumSet.noneOf(Skill.class);
		for (Skill skill : Skill.values())
		{
			if (tracker.plugin.getTarget(skill) != null && tracker.plugin.getSkillSnapshot(skill).getXpRemainingToGoal() > 0)
			{
				justShort.add(skill);
			}
		}
		if (xpGoals.isEmpty() && justShort.isEmpty())
		{
			return drawn;
		}
		return original.drawCanvas(Tracker.GAME, (box, graphics) ->
		{
			final Skill skill = Arrays.stream(Skill.values()).filter(s -> box.getName().endsWith("XpInfoBoxOverlay" + s.getName())).findFirst().get();
			return !xpGoals.containsKey(skill) && !justShort.contains(skill) ? graphics
				: writing(graphics, (word, middle) -> !middle ? xpGoals.getOrDefault(skill, word)
				: word.equals("100.0%") && justShort.contains(skill) ? "99.9%" : word);
		});
	}

	/** Draws on this, but with the words the way they should be instead, each kept in the middle or at the right end of the bar. */
	static Graphics2D writing(Graphics2D real, BiFunction<String, Boolean, String> words)
	{
		return Mockito.mock(Graphics2D.class, Mockito.withSettings().stubOnly().defaultAnswer(i ->
		{
			final Object[] args = i.getArguments();
			// The bar's own words are the ones this far down
			if (i.getMethod().getName().equals("drawString") && (int) args[2] > 40)
			{
				final String word = (String) args[0];
				final boolean middle = word.endsWith("%");
				if (middle || (int) args[1] > BAR_WIDTH / 2)
				{
					final FontMetrics font = real.getFontMetrics();
					final int was = font.stringWidth(word);
					args[0] = words.apply(word, middle);
					final int now = font.stringWidth((String) args[0]);
					args[1] = (int) args[1] + (middle ? (BAR_WIDTH - now) / 2 - (BAR_WIDTH - was) / 2 : was - now);
				}
			}
			return i.getMethod().invoke(real, args);
		}));
	}

	/** The numbers of the skill the input was about, for the table. Attack if it wasn't about one. */
	private static String shown(Tracker tracker, String input, String error)
	{
		Skill about = Skill.ATTACK;
		for (Skill skill : Skill.values())
		{
			if (input.matches(".*\\b" + skill.name() + "\\b.*"))
			{
				about = skill;
			}
		}
		return error.isEmpty() ? tracker.read(about).replaceAll("^XpSnapshotSingle\\(|\\)$", "") : error;
	}

	private static BufferedImage sideBySide(BufferedImage[] left, BufferedImage[] right)
	{
		int width = Math.max(left[0].getWidth(), left[1].getWidth());
		BufferedImage image = new BufferedImage(width * 2 + 30, left[0].getHeight() + left[1].getHeight() + 50, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setColor(new Color(90, 90, 90));
		g.fillRect(0, 0, image.getWidth(), image.getHeight());
		g.setColor(Color.WHITE);
		g.drawString("RuneLite's XP Tracker", 10, 15);
		g.drawString("XP Tracker Improved", width + 20, 15);
		for (int i = 0; i < 2; i++)
		{
			BufferedImage[] side = i == 0 ? left : right;
			int x = 10 + i * (width + 10);
			g.drawImage(side[0], x, 25, null);
			g.drawImage(side[1], x, 35 + side[0].getHeight(), null);
		}
		g.dispose();
		return image;
	}

	/**
	 * Attack at some XP, a goal from there, then some training. Runs it with the goal from the game in both, and
	 * again with ours from a right-click target.
	 */
	static boolean attackCase(String id, int startXp, int goalXp, int[] drops, long secondsPerDrop,
		String[] lines, boolean draw, boolean screenshot) throws Exception
	{
		Play setUp = t ->
		{
			t.xp.put(Skill.ATTACK, startXp);
			// The same two lines, which ours has under other names
			t.settings.put(t instanceof ReplicaTracker ? "canvasStat1" : "onScreenDisplayMode", lines[0]);
			t.settings.put(t instanceof ReplicaTracker ? "canvasStat2" : "onScreenDisplayModeBottom", lines[1]);
			t.settings.put("xpPanelLabel1", lines[1]);
			t.settings.put("xpPanelLabel4", lines[0]);
			t.settings.put("progressBarLabel", lines[2]);
			t.settings.put("showIntermediateLevels", true);
			t.launch().login().pass(1000);
		};
		Play train = t ->
		{
			for (int drop : drops)
			{
				t.gain(Skill.ATTACK, drop);
				t.pass(secondsPerDrop * 1000);
			}
		};
		Play inGame = t ->
		{
			setUp.on(t);
			if (goalXp != NONE)
			{
				t.inGameGoal(Skill.ATTACK, startXp, goalXp);
			}
			t.choose(Skill.ATTACK, "Add to canvas");
			train.on(t);
		};

		String input = "Attack " + startXp + " XP, goal " + (goalXp == NONE ? "none" : goalXp) + ", drops "
			+ (drops.length > 6 ? drops.length + "x, first " + drops[0] : Arrays.toString(drops)) + " every " + secondsPerDrop + "s";
		Tracker original = new OriginalTracker();
		String originalError = attempt(original, inGame);
		Tracker replica = ReplicaTracker.sinceReset();
		boolean same = compare(id, input, goalXp == NONE ? "nothing" : "game", original, replica,
			originalError, attempt(replica, inGame), draw, false);
		if (goalXp > startXp && goalXp <= Experience.MAX_SKILL_XP)
		{
			Tracker targeted = ReplicaTracker.sinceReset();
			String error = attempt(targeted, t ->
			{
				setUp.on(t);
				assertTrue(t.typeTarget(Skill.ATTACK, typed(goalXp)));
				train.on(t);
			});
			same &= compare(id, input, "right-click", original, targeted, originalError, error, draw, screenshot);
		}
		forgetTrackers();
		return same;
	}

	/** What a skill's right-click menu in the side panel says, which is different on purpose. */
	@Test
	public void sidePanelMenu() throws Exception
	{
		String ours = "Pause, Reset, Reset XP/hr, Reset other skills, -, Add to canvas";
		Object[][] cases = {
			{"no target", 737_627, null, "Set target, -, " + ours},
			{"a target", 737_627, "80", "Change target, Clear target, -, " + ours.replace("Add to", "Remove from")},
			{"200M XP", 200_000_000, null, ours},
		};
		for (Object[] c : cases)
		{
			for (boolean loggedIn : new boolean[]{true, false})
			{
				Tracker[] both = {new OriginalTracker(), ReplicaTracker.sinceReset()};
				for (Tracker t : both)
				{
					FakeClock.set(t.clock);
					t.xp.put(Skill.ATTACK, (Integer) c[1] - 10);
					t.launch().login().pass(1000);
					t.gain(Skill.ATTACK, 10);
					if (c[2] != null && t instanceof ReplicaTracker)
					{
						t.typeTarget(Skill.ATTACK, (String) c[2]);
					}
					if (!loggedIn)
					{
						t.logout();
					}
				}
				String theirs = String.join(", ", both[0].panelMenuAsDrawn(Skill.ATTACK));
				String drawn = String.join(", ", both[1].panelMenuAsDrawn(Skill.ATTACK));
				String expected = (String) c[3];
				if (!loggedIn)
				{
					expected = expected.replaceAll("(Set|Change|Clear) target", "($0)");
				}
				String input = "Right-click Attack in the side panel, " + c[0] + (loggedIn ? "" : ", logged out");
				TABLE.add(new String[]{"side-panel-menu", input, c[2] == null ? "nothing" : "right-click", theirs, drawn,
					drawn.equals(expected) ? "ON PURPOSE" : "FAIL", "-"});
				assertEquals("Open Wise Old Man, Reset, Reset others, Reset/hr, Pause, Add to canvas", theirs);
				assertEquals(expected, drawn);
				forgetTrackers();
			}
		}
	}

	/** Your level on the canvas box's icon is the only pixels that change, and only inside the icon. */
	@Test
	public void currentLevelOnTheIcon() throws Exception
	{
		Object[][] cases = {{66, 70, 69, true}, {1, 99, 50, true}, {95, 99, 97, true}, {99, 126, 104, true}, {98, 99, 98, false}, {104, 105, 104, false}};
		for (Object[] c : cases)
		{
			Tracker[] both = {new OriginalTracker(), ReplicaTracker.sinceReset()};
			int start = Experience.getXpForLevel((Integer) c[0]);
			int now = Experience.getXpForLevel((Integer) c[2]);
			for (Tracker t : both)
			{
				FakeClock.set(t.clock);
				t.xp.put(Skill.ATTACK, now);
				t.launch().login().pass(1000);
				t.inGameGoal(Skill.ATTACK, start, Experience.getXpForLevel((Integer) c[1]));
				t.choose(Skill.ATTACK, "Add to canvas");
				t.gain(Skill.ATTACK, 10);
			}
			BufferedImage theirs = both[0].drawCanvas();
			BufferedImage ours = both[1].drawCanvas();
			// Exactly RuneLite's box, plus the number painted somewhere on the icon
			boolean insideIcon = !(boolean) c[3] ? samePixels(theirs, ours) : withNumberOnIcon(theirs, ours, (Integer) c[2]);
			List<String> words = both[1].canvasWords();
			// The level is the only word that's added, and it's the right one
			boolean rightWords = !(boolean) c[3] || words.remove(String.valueOf(c[2]));
			rightWords &= words.equals(both[0].canvasWords());
			boolean right = insideIcon && rightWords;
			ImageIO.write(ours, "png", new File(OUT, "level-" + c[2] + "-of-" + c[1] + ".png"));
			TABLE.add(new String[]{"current-level", "Attack goal " + c[0] + " to " + c[1] + ", now " + c[2], "game", "no level on the icon",
				(boolean) c[3] ? "level " + c[2] + " on the icon" : "no level on the icon", right ? (boolean) c[3] ? "ON PURPOSE" : "PASS" : "FAIL", right ? (boolean) c[3] ? "ON PURPOSE" : "PASS" : "FAIL"});
			assertTrue(c[0] + " to " + c[1], right);
			both[1].settings.put("showCurrentLevel", false);
			assertTrue("off is the same as RuneLite's", samePixels(theirs, both[1].drawCanvas()));
			forgetTrackers();
		}
	}

	private static boolean withNumberOnIcon(BufferedImage theirs, BufferedImage ours, int level)
	{
		for (int x = 7; x < 34; x++)
		{
			for (int y = 10; y < 34; y++)
			{
				BufferedImage expected = new BufferedImage(theirs.getWidth(), theirs.getHeight(), theirs.getType());
				expected.setData(theirs.getData());
				Graphics2D g = expected.createGraphics();
				// As the box sets it
				g.setFont(FontManager.getRunescapeSmallFont());
				TextComponent number = new TextComponent();
				number.setText(String.valueOf(level));
				number.setColor(Color.YELLOW);
				number.setOutline(true);
				number.setPosition(new java.awt.Point(x, y));
				number.render(g);
				g.dispose();
				if (samePixels(expected, ours))
				{
					return true;
				}
			}
		}
		return false;
	}

	/** The goal as a player would type it. Up to 126 means a level, so XP that low is typed in thousands. */
	static String typed(int goalXp)
	{
		return goalXp <= Experience.MAX_VIRT_LEVEL ? String.format("%.3fk", goalXp / 1000.0) : String.valueOf(goalXp);
	}

	static String[] lines(int i)
	{
		return new String[]{LINES[i % LINES.length], LINES[(i / LINES.length + i + 1) % LINES.length], BAR_LABELS[i % BAR_LABELS.length]};
	}

	/** Mockito keeps every tracker made so far in memory until told otherwise. */
	static void forgetTrackers()
	{
		Mockito.framework().clearInlineMocks();
	}

	static void check(List<String> failed)
	{
		assertTrue(failed.size() + " differ: " + failed, failed.isEmpty());
	}

	@Test
	public void screenshots() throws Exception
	{
		List<String> failed = new ArrayList<>();
		int[] trained = new int[60];
		Arrays.fill(trained, 572);
		String[] his = {"XP_HOUR", "TIME_TO_LEVEL", "HOURS_TO_LEVEL"};
		Object[][] cases = {
			{"shot-1-attack-66-to-70", 533146, 737627, trained, 60},
			{"shot-2-just-set", 273742, 737627, new int[]{}, 60},
			{"shot-3-next-to-goal", 737000, 737627, new int[]{100, 100, 100}, 30},
			{"shot-4-goal-reached", 737000, 737627, new int[]{300, 327}, 30},
			{"shot-5-goal-passed", 737000, 737627, new int[]{300, 400}, 30},
			{"shot-6-99-to-200m", 13034431, 200000000, trained, 20},
			{"shot-7-xp-goal", 533146, 800000, trained, 60},
		};
		for (Object[] c : cases)
		{
			if (!attackCase((String) c[0], (int) c[1], (int) c[2], (int[]) c[3], (int) c[4], his, true, true))
			{
				failed.add((String) c[0]);
			}
		}
		check(failed);
	}

	/** XP where the last bit of a division decides the canvas box's percentage or fills one more column, and one XP either side. */
	@Test
	public void percentagesThatOnlyJustRound() throws Exception
	{
		List<String> failed = new ArrayList<>();
		int[][] cases = {
			{1_000_000, 1_100_000, 350},
			{1_000_000, 1_100_000, 5_600},
			{496_254, 498_254, 1_225},
			{Experience.getXpForLevel(80), NONE, 11_578},
		};
		for (int[] c : cases)
		{
			for (int gained = c[2] - 1; gained <= c[2] + 1; gained++)
			{
				String id = "rounding-" + c[0] + "-" + gained;
				if (!attackCase(id, c[0], c[1], new int[]{gained}, 60, lines(0), true, false))
				{
					failed.add(id);
				}
			}
		}
		check(failed);
	}

	/** Every skill, because the panel hides actions for some and colours each bar differently. */
	@Test
	public void everySkill() throws Exception
	{
		List<String> failed = new ArrayList<>();
		for (Skill skill : Skill.values())
		{
			Tracker original = new OriginalTracker();
			Tracker replica = ReplicaTracker.sinceReset();
			String[] errors = new String[2];
			for (Tracker t : new Tracker[]{original, replica})
			{
				errors[t == original ? 0 : 1] = attempt(t, x ->
				{
					x.xp.put(skill, 273742);
					x.launch().login().pass(1000);
					if (x == original)
					{
						x.inGameGoal(skill, 273742, 737627).choose(skill, "Add to canvas");
					}
					else
					{
						assertTrue(x.typeTarget(skill, "70"));
					}
					x.setXp(skill, 280000).pass(60_000);
				});
			}
			if (!compare("skill-" + skill.getName(), skill.getName() + " 273742 to level 70, 6258 XP gained", "right-click",
				original, replica, errors[0], errors[1], true, false))
			{
				failed.add(skill.getName());
			}
		}
		check(failed);
	}

	static final Skill[] TRAINED = {Skill.ATTACK, Skill.HITPOINTS, Skill.FISHING, Skill.SAILING, Skill.PRAYER};

	/** One thing a player, the game or RuneLite can do, picked at random, done the same way to any tracker. */
	static String[] randomStep(Random random)
	{
		Skill skill = TRAINED[random.nextInt(TRAINED.length)];
		String s = skill.name();
		int n = random.nextInt(100);
		if (n < 34)
		{
			return new String[]{"gain", s, String.valueOf(1 + random.nextInt(random.nextInt(4) == 0 ? 400_000 : 300))};
		}
		if (n < 58)
		{
			return new String[]{"pass", String.valueOf(random.nextInt(random.nextInt(5) == 0 ? 900_000 : 30_000))};
		}
		String[][] rest = {
			{"boost", s}, {"drain", s, "50"}, {"hop"}, {"relog"}, {"offline", s, "5000"}, {"restart"}, {"toggle"}, {"autosave"},
			{"switch", "2", "MEMBERS"}, {"switch", "1", "MEMBERS"}, {"switch", "1", "SEASONAL"}, {"switch", "1", "DEADMAN"},
			{"menu", s, "Reset"}, {"menu", s, "Reset others"}, {"menu", s, "Reset/hr"}, {"menu", s, "Pause"}, {"menu", s, "Unpause"},
			{"menu", s, "Add to canvas"}, {"menu", s, "Remove from canvas"},
			{"all", "Reset All"}, {"all", "Reset All/hr"}, {"all", "Pause All"}, {"all", "Unpause All"},
			{"click", s}, {"click", s}, {"drag", s, "0"}, {"drag", s, "1"}, {"canvas", s}, {"canvas", s}, {"canvas", s},
			{"goal", s, "737627"}, {"goal", s, "13034431"}, {"goal", s, "200000000"}, {"goal", s, "0"},
			{"set", "prioritizeRecentXpSkills"}, {"set", "saveState"}, {"set", "pauseOnLogout"}, {"set", "hideMaxed"},
			{"set", "showIntermediateLevels"}, {"set", "skillTabOverlayMenuOptions"},
			{"minutes", "pauseSkillAfter", "1"}, {"minutes", "pauseSkillAfter", "0"},
			{"logoutfor", "60000"},
		};
		return rest[random.nextInt(rest.length)];
	}

	static void step(Tracker t, String[] step) throws Exception
	{
		Skill skill = step.length > 1 && step[1].matches("[A-Z]+") ? Skill.valueOf(step[1]) : null;
		switch (step[0])
		{
			case "gain":
				// The game stops at 200M, and ours takes a saved session with more for a damaged one
				t.setXp(skill, Math.min(t.xp.get(skill) + Integer.parseInt(step[2]), Experience.MAX_SKILL_XP));
				break;
			case "pass":
				t.pass(Long.parseLong(step[1]));
				break;
			case "boost":
				t.gain(skill, 0);
				break;
			case "drain":
				t.setXp(skill, Math.max(0, t.xp.get(skill) - 50));
				break;
			case "hop":
				t.hop();
				break;
			case "relog":
				t.logout();
				t.pass(1000);
				t.login();
				break;
			case "logoutfor":
				t.logout();
				t.pass(1000, Long.parseLong(step[1]));
				t.login();
				t.pass(1000);
				break;
			case "awayfor":
				t.logout();
				t.pass(1000, Long.parseLong(step[1]));
				t.login();
				break;
			case "offline":
				t.logout();
				t.xp.merge(skill, 5000, (xp, more) -> Math.min(xp + more, Experience.MAX_SKILL_XP));
				t.login();
				break;
			case "restart":
				t.restart();
				break;
			case "toggle":
				if (!(t instanceof ReplicaTracker))
				{
					// On purpose: ours saves when it's turned off, where RuneLite's goes back to the last minute's save
					t.autosave();
				}
				t.toggleOffAndOn();
				break;
			case "autosave":
				t.autosave();
				break;
			case "switch":
				t.switchTo(Long.parseLong(step[1]), WorldType.valueOf(step[2]));
				break;
			case "menu":
				// The menus' words are compared after every step, so one that's missing from only one tracker still fails
				if (t.skillsInPanel().contains(skill) && t.panelMenuInOriginalWords(skill).contains(step[2]))
				{
					t.panelMenu(skill, step[2]);
				}
				break;
			case "all":
				t.panelMenu(null, step[1]);
				break;
			case "click":
				if (t.skillsInPanel().contains(skill))
				{
					t.clickBox(skill);
				}
				break;
			case "drag":
				if (t.skillsInPanel().contains(skill) && t.skillsInPanel().size() > Integer.parseInt(step[2]))
				{
					t.drag(skill, Integer.parseInt(step[2]));
				}
				break;
			case "canvas":
				if (t.rightClick(skill).stream().anyMatch(o -> o.contains("canvas")))
				{
					t.choose(skill, t.onCanvas(skill) ? "Remove from canvas" : "Add to canvas");
				}
				break;
			case "goal":
				t.inGameGoal(skill, step[2].equals("0") ? 0 : Math.min(t.xp.get(skill), 200_000_000), Integer.parseInt(step[2]));
				break;
			case "set":
				t.settings.put(step[1], !(boolean) t.settings.getOrDefault(step[1], step[1].matches("saveState|pauseOnLogout|wise.*|skillTab.*")));
				// Ours goes by the settings it was last played with
				t.tick();
				break;
			case "minutes":
				t.settings.put(step[1], Integer.parseInt(step[2]));
				break;
			default:
				throw new AssertionError(step[0]);
		}
	}
}
