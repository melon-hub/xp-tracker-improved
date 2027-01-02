package com.goalxptracker;

import com.google.gson.GsonBuilder;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import org.junit.BeforeClass;
import org.junit.Test;

import static net.runelite.api.Skill.*;

/**
 * Plays what players do, step by step, and saves what the plugin drew and what its menus said. The release check puts them
 * beside the last version's, so nothing players see changes without anybody noticing.
 */
public class FlowsTest
{
	private static final Path FOLDER = Paths.get("build/flows");
	private static final Color GAME = new Color(70, 90, 45);
	private static final int AT_70 = 737_627;
	private static final int SECOND = 1000;
	private static final int MINUTE = 60_000;

	private interface Play
	{
		void play(Run run) throws Exception;
	}

	private final Map<String, List<Map<String, Object>>> steps = new LinkedHashMap<>();

	@BeforeClass
	public static void clear() throws Exception
	{
		final File[] old = FOLDER.toFile().listFiles();
		for (File file : old == null ? new File[0] : old)
		{
			Files.delete(file.toPath());
		}
	}

	/** One flow in one canvas style. */
	private class Run
	{
		private final String flow;
		private final CanvasBox style;
		private final ReplicaTracker t = new ReplicaTracker();

		private Run(String flow, CanvasBox style) throws Exception
		{
			this.flow = flow;
			this.style = style;
			// What a new player gets. The tests start from RuneLite's own settings instead
			t.settings.clear();
			t.settings.put("canvasBox", style.name());
			t.xp.put(STRENGTH, 1_000_000);
			t.xp.put(FISHING, 770_000);
			t.xp.put(SLAYER, 900_000);
			t.xp.put(HITPOINTS, 1_100_000);
			t.launch().login().pass(SECOND);
		}

		private void train(int minutes, Skill... skills)
		{
			for (int i = 0; i < minutes * 6; i++)
			{
				drop(skills);
				pass(10 * SECOND);
			}
			drop(skills);
		}

		/** The game ticks all the time, and the plugin tidies up on ticks. */
		private void pass(long millis)
		{
			t.pass(millis);
			t.tick();
		}

		private void drop(Skill... skills)
		{
			for (Skill skill : skills)
			{
				t.gain(skill, skill == HITPOINTS ? 40 : 130);
			}
		}

		private void snap(String youDo, Skill... menusOf) throws Exception
		{
			// The next game tick, at most 0.6 seconds away. The side panel's message follows those
			t.tick();
			final List<String> says = new ArrayList<>();
			for (Skill skill : menusOf)
			{
				// RuneLite shows the last one added at the top
				final List<String> menu = t.rightClick(skill).stream().map(o -> o.replaceAll("<[^>]*>", "")).collect(Collectors.toList());
				Collections.reverse(menu);
				says.add("Right-click " + skill.getName() + ": " + String.join(", ", menu));
			}
			t.notified.forEach(n -> says.add("Notification: " + n));
			final BufferedImage canvas = canvas();
			step(youDo, (canvas == null ? "Nothing on the canvas. " : "") + String.join(". ", says), canvas);
			if (style == CanvasBox.ONE_BOX && !t.skillsInPanel().isEmpty())
			{
				step(youDo + ", side panel", "The side panel", t.drawPanel(true));
			}
		}

		private void step(String youDo, String shows, BufferedImage picture) throws Exception
		{
			final Map<String, Object> step = new LinkedHashMap<>();
			step.put("flow", flow);
			step.put("do", youDo + " (" + style + ")");
			step.put("shows", shows.trim().isEmpty() ? "The canvas" : shows.trim());
			step.put("why", "");
			if (picture != null)
			{
				final String file = flow + " " + youDo.replaceAll("[^\\w ]", "") + " " + style + ".png";
				ImageIO.write(picture, "png", Files.createDirectories(FOLDER).resolve(file).toFile());
				step.put("picture", file);
			}
			// Each step in every style, before the next step
			steps.computeIfAbsent(youDo, k -> new ArrayList<>()).add(step);
		}

		private BufferedImage canvas()
		{
			if (style == CanvasBox.CLASSIC)
			{
				return t.overlays.isEmpty() ? null : t.drawCanvas(GAME);
			}
			Dimension size = new Dimension(300, 300);
			BufferedImage image = null;
			// RuneLite draws every frame, and a box only settles into place after its first
			for (int frame = 0; frame < 3 && size != null; frame++)
			{
				image = new BufferedImage(size.width + 8, size.height + 8, BufferedImage.TYPE_INT_RGB);
				final Graphics2D graphics = image.createGraphics();
				graphics.setColor(GAME);
				graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
				graphics.translate(4, 4);
				size = t.canvasBoxOverlay.render(graphics);
				graphics.dispose();
			}
			return size == null || size.width == 0 ? null : image;
		}
	}

	private void flow(String name, Play play) throws Exception
	{
		for (CanvasBox style : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS, CanvasBox.CLASSIC})
		{
			play.play(new Run(name, style));
		}
		final List<Map<String, Object>> all = steps.values().stream().flatMap(List::stream).collect(Collectors.toList());
		Files.write(Files.createDirectories(FOLDER).resolve(name + ".json"), new GsonBuilder().disableHtmlEscaping().create().toJson(all).getBytes(StandardCharsets.UTF_8));
	}

	/** Trains one skill up to an XP, ten seconds a drop. */
	private static void trainTo(Run r, int xp)
	{
		while (r.t.xp.get(FISHING) < xp)
		{
			r.pass(10 * SECOND);
			r.drop(FISHING);
		}
	}

	private static void close(Run r) throws Exception
	{
		r.t.logout();
		r.t.send(new net.runelite.client.events.ClientShutdown());
		later(r);
	}

	/** Opens RuneLite again the next day. */
	private static void later(Run r) throws Exception
	{
		com.goalxptracker.compare.FakeClock.set(com.goalxptracker.compare.FakeClock.now() + 14 * 60 * (long) MINUTE);
		r.t.launch().login().pass(10 * SECOND);
		r.t.tick();
	}

	@Test
	public void from70To75() throws Exception
	{
		flow("1 From 70 to 75", r ->
		{
			r.t.setXp(FISHING, AT_70);
			r.t.panelMenu(null, "Reset All");
			r.t.typeTarget(FISHING, "75");
			r.snap("Set Fishing's target to 75", FISHING);
			for (int level = 70; level < 75; level++)
			{
				final int from = Experience.getXpForLevel(level);
				final int half = (from + Experience.getXpForLevel(level + 1)) / 2;
				if (level > 70)
				{
					trainTo(r, from);
					r.snap("Reach level " + level, FISHING);
				}
				if (level == 72)
				{
					trainTo(r, half);
					r.snap("Get halfway through level 72, then close RuneLite", FISHING);
					r.t.logout();
					r.t.send(new net.runelite.client.events.ClientShutdown());
					// Back the next day
					final long later = com.goalxptracker.compare.FakeClock.now() + 14 * 60 * (long) MINUTE;
					com.goalxptracker.compare.FakeClock.set(later);
					r.t.launch().login().pass(10 * SECOND);
					r.snap("Open RuneLite the next day", FISHING);
					r.drop(FISHING);
					r.snap("Catch your first fish", FISHING);
				}
			}
			trainTo(r, Experience.getXpForLevel(75) - 1300);
			r.snap("Nearly there", FISHING);
			trainTo(r, Experience.getXpForLevel(75));
			r.snap("Reach 75", FISHING);
			r.train(5, FISHING);
			r.snap("Keep fishing for 5 minutes", FISHING);
			r.train(6, FISHING);
			r.snap("11 minutes after reaching it", FISHING);
			r.train(30, FISHING);
			r.snap("41 minutes after reaching it", FISHING);
			for (int minute = 1; minute <= 4; minute++)
			{
				r.pass(MINUTE);
				r.snap("Stop, minute " + minute, FISHING);
			}
			r.drop(FISHING);
			r.snap("Start fishing again", FISHING);
		});
	}

	@Test
	public void logInWithTargetsSet() throws Exception
	{
		flow("2 Log in with targets set", r ->
		{
			r.t.typeTarget(STRENGTH, "80");
			r.t.typeTarget(SLAYER, "75");
			if (r.t.rightClick(FISHING).stream().anyMatch(o -> o.startsWith("Add")))
			{
				r.t.choose(FISHING, "Add to canvas");
			}
			r.train(10, STRENGTH, SLAYER, FISHING);
			r.snap("Train Strength and Slayer with targets, and Fishing that you added", STRENGTH, SLAYER, FISHING);
			close(r);
			r.snap("Close RuneLite and open it the next day", STRENGTH, SLAYER, FISHING);
			r.pass(30 * SECOND);
			r.drop(STRENGTH);
			r.snap("Train Strength", STRENGTH, SLAYER, FISHING);
		});
	}

	@Test
	public void trainOnMobileInBetween() throws Exception
	{
		flow("3 Train on mobile in between", r ->
		{
			r.t.typeTarget(STRENGTH, "80");
			r.train(10, STRENGTH);
			r.snap("Train Strength, target 80", STRENGTH);
			r.t.logout();
			r.t.send(new net.runelite.client.events.ClientShutdown());
			r.t.xp.merge(STRENGTH, 300_000, Integer::sum);
			later(r);
			r.snap("Gain 300K XP on mobile, then open RuneLite", STRENGTH);
			r.t.logout();
			r.t.send(new net.runelite.client.events.ClientShutdown());
			r.t.xp.put(STRENGTH, Experience.getXpForLevel(80) + 5000);
			later(r);
			r.snap("Reach 80 on mobile, then open RuneLite", STRENGTH);
			r.drop(STRENGTH);
			r.snap("Train Strength", STRENGTH);
		});
	}

	@Test
	public void trainWithNoTarget() throws Exception
	{
		flow("4 Train with no target", r ->
		{
			r.train(10, FISHING);
			r.snap("Fish for 10 minutes", FISHING);
			r.t.choose(FISHING, r.t.rightClick(FISHING).stream().anyMatch(o -> o.startsWith("Add")) ? "Add to canvas" : "Remove from canvas");
			r.snap("Right-click Fishing and pick the canvas option", FISHING);
			r.train(5, FISHING);
			r.snap("Keep fishing", FISHING);
		});
	}

	@Test
	public void setTrainPauseReach() throws Exception
	{
		flow("5 Set, train, pause, reach", r ->
		{
			r.t.choose(FISHING, "Set target");
			r.step("Right-click Fishing, Set target", "Asks: " + r.t.promptText, null);
			r.t.answer("72");
			r.snap("Set Fishing's target to 72", FISHING);
			r.train(10, FISHING);
			r.snap("Fish for 10 minutes", FISHING);
			r.t.panelMenu(FISHING, "Pause");
			r.snap("Pause it", FISHING);
			r.t.setXp(FISHING, Experience.getXpForLevel(72) - 50);
			r.pass(10 * SECOND);
			r.drop(FISHING);
			r.snap("Reach 72", FISHING);
			r.train(5, FISHING);
			r.snap("Keep fishing for 5 minutes", FISHING);
			r.train(6, FISHING);
			r.snap("Keep fishing for 6 more", FISHING);
			r.pass(4 * MINUTE);
			r.snap("Stop for 4 minutes", FISHING);
		});
	}

	@Test
	public void clearATarget() throws Exception
	{
		flow("6 Clear a target", r ->
		{
			r.t.typeTarget(FISHING, "75");
			r.train(10, FISHING);
			r.snap("Fish with a target of 75", FISHING);
			r.t.choose(FISHING, "Clear target");
			r.snap("Clear the target", FISHING);
			r.train(2, FISHING);
			r.snap("Keep fishing", FISHING);
		});
	}

	@Test
	public void threeTargetsShowOne() throws Exception
	{
		flow("7 Three targets, show one", r ->
		{
			r.t.settings.put("skillsToShow", 1);
			r.t.typeTarget(STRENGTH, "80");
			r.t.typeTarget(FISHING, "75");
			r.t.typeTarget(SLAYER, "75");
			r.train(5, STRENGTH);
			r.snap("Train Strength", STRENGTH, FISHING, SLAYER);
			r.pass(5 * SECOND);
			r.drop(SLAYER);
			r.snap("Get one Slayer drop", STRENGTH, FISHING, SLAYER);
			r.pass(5 * SECOND);
			r.drop(STRENGTH);
			r.pass(30 * SECOND);
			r.drop(FISHING);
			r.snap("Go fishing", STRENGTH, FISHING, SLAYER);
			r.pass(30 * SECOND);
			r.drop(STRENGTH);
			r.snap("Go back to Strength", STRENGTH, FISHING, SLAYER);
		});
	}

	@Test
	public void showOneAndRemoveIt() throws Exception
	{
		flow("8 Show one, and remove it", r ->
		{
			r.t.settings.put("skillsToShow", 1);
			r.t.typeTarget(STRENGTH, "80");
			r.t.typeTarget(FISHING, "75");
			r.train(3, FISHING);
			r.pass(30 * SECOND);
			r.train(3, STRENGTH);
			r.snap("Strength and Fishing have targets", STRENGTH, FISHING);
			r.t.choose(STRENGTH, "Remove from canvas");
			r.snap("Remove Strength", STRENGTH, FISHING);
			r.pass(30 * SECOND);
			r.drop(FISHING);
			r.snap("Train Fishing", STRENGTH, FISHING);
		});
	}

	@Test
	public void targetOnOneAddAnother() throws Exception
	{
		flow("9 Target on one, add another", r ->
		{
			r.t.settings.put("skillsToShow", 0);
			r.t.typeTarget(STRENGTH, "80");
			r.train(5, STRENGTH, HITPOINTS);
			r.snap("Train Strength, target 80", STRENGTH, FISHING, HITPOINTS);
			if (r.t.rightClick(FISHING).stream().anyMatch(o -> o.startsWith("Add")))
			{
				r.t.choose(FISHING, "Add to canvas");
			}
			r.snap("Add Fishing", STRENGTH, FISHING, HITPOINTS);
			r.pass(30 * SECOND);
			r.train(5, FISHING);
			r.snap("Go fishing", STRENGTH, FISHING, HITPOINTS);
		});
	}

	@Test
	public void theSameShowingOne() throws Exception
	{
		flow("10 The same, showing one", r ->
		{
			r.t.settings.put("skillsToShow", 1);
			r.t.typeTarget(STRENGTH, "80");
			r.train(5, STRENGTH, HITPOINTS);
			r.snap("Train Strength, target 80", STRENGTH, FISHING, HITPOINTS);
			if (r.t.rightClick(FISHING).stream().anyMatch(o -> o.startsWith("Add")))
			{
				r.t.choose(FISHING, "Add to canvas");
			}
			r.snap("Add Fishing", STRENGTH, FISHING, HITPOINTS);
			r.pass(30 * SECOND);
			r.train(5, FISHING);
			r.snap("Go fishing", STRENGTH, FISHING, HITPOINTS);
		});
	}

	@Test
	public void showOneRemoveItAndAddItBack() throws Exception
	{
		flow("11 Show one, remove it and add it back", r ->
		{
			r.t.settings.put("skillsToShow", 1);
			r.t.typeTarget(STRENGTH, "80");
			r.t.typeTarget(FISHING, "75");
			r.train(3, STRENGTH);
			r.t.choose(STRENGTH, "Remove from canvas");
			r.t.choose(STRENGTH, "Add to canvas");
			r.pass(30 * SECOND);
			r.train(3, FISHING);
			r.snap("Remove Strength, add it back, then go fishing", STRENGTH, FISHING);
			if (r.t.rightClick(STRENGTH).stream().anyMatch(o -> o.startsWith("Remove")))
			{
				r.t.choose(STRENGTH, "Remove from canvas");
			}
			r.t.typeTarget(STRENGTH, "80");
			r.pass(30 * SECOND);
			r.drop(FISHING);
			r.snap("Remove Strength and set its target again", STRENGTH, FISHING);
		});
	}

	@Test
	public void showAnySkillYouTrain() throws Exception
	{
		flow("12 Show any skill you train", r ->
		{
			r.t.settings.put("showTrainedSkills", true);
			r.train(10, FISHING);
			r.snap("Turn it on and fish for 10 minutes", FISHING);
		});
	}

	@Test
	public void addASkillBeforeTrainingIt() throws Exception
	{
		flow("13 Add a skill before training it", r ->
		{
			r.t.choose(FISHING, "Add to canvas");
			r.snap("Add Fishing", FISHING);
		});
	}

	@Test
	public void removeRestartAddBack() throws Exception
	{
		flow("14 Remove, restart, add back", r ->
		{
			r.t.typeTarget(STRENGTH, "80");
			r.t.typeTarget(FISHING, "75");
			r.train(5, STRENGTH);
			r.train(5, FISHING);
			r.snap("Strength and Fishing have targets", FISHING);
			r.t.choose(FISHING, "Remove from canvas");
			r.snap("Remove Fishing", FISHING);
			r.train(5, FISHING);
			r.snap("Train Fishing", FISHING);
			r.t.restart();
			r.pass(10 * SECOND);
			r.snap("Restart RuneLite", STRENGTH, FISHING);
			r.drop(STRENGTH);
			r.pass(10 * SECOND);
			r.drop(FISHING);
			r.snap("Train both", STRENGTH, FISHING);
			if (r.t.rightClick(FISHING).stream().anyMatch(o -> o.startsWith("Add")))
			{
				r.t.choose(FISHING, "Add to canvas");
			}
			r.snap("Add Fishing back", STRENGTH, FISHING);
		});
	}

	@Test
	public void resetEverything() throws Exception
	{
		flow("15 Reset everything", r ->
		{
			r.t.typeTarget(STRENGTH, "80");
			r.train(10, STRENGTH);
			if (r.t.rightClick(FISHING).stream().anyMatch(o -> o.startsWith("Add")))
			{
				r.t.choose(FISHING, "Add to canvas");
			}
			r.train(3, FISHING);
			r.snap("Strength has a target, and you added Fishing", STRENGTH, FISHING);
			r.t.panelMenu(null, "Reset All");
			r.snap("Reset All", STRENGTH, FISHING);
			r.pass(30 * SECOND);
			r.drop(STRENGTH);
			r.snap("Train Strength", STRENGTH, FISHING);
			r.pass(10 * SECOND);
			r.drop(FISHING);
			r.snap("Train Fishing", STRENGTH, FISHING);
			r.t.restart();
			r.pass(10 * SECOND);
			r.drop(STRENGTH, FISHING);
			r.snap("Restart RuneLite and train both", STRENGTH, FISHING);
		});
	}

	@Test
	public void removeASkillThenReset() throws Exception
	{
		flow("16 Remove a skill, then reset", r ->
		{
			r.t.typeTarget(STRENGTH, "80");
			r.train(5, STRENGTH);
			r.t.choose(STRENGTH, "Remove from canvas");
			r.snap("Remove Strength", STRENGTH);
			r.t.panelMenu(null, "Reset All");
			r.pass(30 * SECOND);
			r.drop(STRENGTH);
			r.snap("Reset All, then train Strength", STRENGTH);
			r.t.restart();
			r.pass(10 * SECOND);
			r.drop(STRENGTH);
			r.snap("Restart RuneLite and train Strength", STRENGTH);
		});
	}
}
