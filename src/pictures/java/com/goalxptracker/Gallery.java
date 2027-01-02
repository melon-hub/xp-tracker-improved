package com.goalxptracker;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.ui.components.ProgressBar;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.ui.overlay.Overlay;

/**
 * Draws what the canvas and the bars look like in every state, from the plugin itself.
 * <pre>
 * ./gradlew gallery                               the pictures GALLERY.md shows
 * ./gradlew gallery -Pto=folder                   all of them, also the extreme ones, and each box on its own
 * ./gradlew gallery -Pto=folder -Pagainst=other   and what's different from the boxes in another folder
 * </pre>
 */
public class Gallery
{
	private static final Color GAME = new Color(70, 90, 45);
	private static final Color PAGE = new Color(30, 30, 30);
	private static final Color NAME = new Color(255, 210, 90);
	private static final Color CHANGED = new Color(255, 80, 200);
	private static final int ZOOM = 2;
	private static final int MARGIN = 10;
	private static final int[] WIDTHS = {160, 184, 141, 207};
	private static final String[] COLUMNS = {"One box", "Slim bars", "Classic", "Side panel bar"};
	private static final String[] FOLDERS = {"one-box", "slim-bars", "classic", "side-panel-bar"};
	/** What the parts are called, and where they are in target-5-levels: from the left, from the top. */
	private static final Object[][][] PARTS = {
		{{"current-level", 14, 13}, {"first-stat", 50, 13}, {"second-stat", 140, 13},
			{"icon", 24, 28}, {"start-level", 47, 34}, {"bar-fill", 70, 34}, {"percent", 94, 34}, {"level-marker", 0, 34}, {"bar-empty", 132, 34}, {"target", 144, 34}},
		{{"icon", 15, 14}, {"current-level", 35, 13}, {"first-stat", 80, 13}, {"second-stat", 122, 13}, {"target", 172, 13},
			{"bar-fill", 40, 22}, {"level-marker", 0, 22}, {"bar-empty", 150, 22}},
		{{"icon", 12, 26}, {"current-level", 14, 12}, {"first-stat", 48, 13}, {"second-stat", 48, 25},
			{"start-level", 17, 41}, {"bar-fill", 38, 41}, {"percent", 67, 41}, {"level-marker", 0, 41}, {"bar-empty", 107, 41}, {"target", 122, 41}},
		{{"start-level", 20, 8}, {"percent", 97, 8}, {"target", 184, 8},
			{"bar-fill", 45, 14}, {"bar-empty", 135, 14}, {"level-marker", 0, 14}},
	};
	private static final int PARTS_ZOOM = 6;
	/** The side panel's bars have their own pictures in the README. */
	private static final int PUBLIC_COLUMNS = 3;

	private static final int AT_70 = 737_627;
	private static final Skill SKILL = Skill.FISHING;

	private interface Play
	{
		void play(ReplicaTracker tracker) throws Exception;
	}

	private final Map<String, BufferedImage[]> rows = new LinkedHashMap<>();
	private final Map<String, String> descriptions = new LinkedHashMap<>();
	private final File publicFolder;
	private final File folder;

	private Gallery(File publicFolder, File folder)
	{
		this.publicFolder = publicFolder;
		this.folder = folder;
	}

	public static void main(String[] args) throws Exception
	{
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
		final Gallery gallery = new Gallery(folder(args[0]), folder(args[1]));
		gallery.training();
		gallery.targets();
		gallery.resting();
		gallery.high();
		gallery.colors();
		gallery.together();
		if (gallery.folder != null)
		{
			gallery.stats();
			gallery.switches();
			gallery.extremes();
			if (args.length > 2 && !args[2].isEmpty())
			{
				compare(new File(args[2]), gallery.folder);
			}
		}
		System.exit(0);
	}

	private static File folder(String path)
	{
		return path.isEmpty() ? null : new File(path);
	}

	private void training() throws Exception
	{
		row("no-target", "No target, on the way to the next level", from(770_000, t -> train(t, 800, 30)));
		row("target-next-level", "Target: the next level", target(AT_70, "71", 770_000, t -> train(t, 800, 30)));
		row("target-5-levels", "Target: 5 levels away", target(AT_70, "75", 900_000, t -> train(t, 800, 30)));
		row("target-29-levels", "Target: 29 levels away", target(AT_70, "99", 5_000_000, t -> train(t, 1000, 30)));
		if (folder != null)
		{
			parts(rows.get("target-5-levels"));
		}
		sheet("training", true);
	}

	private void targets() throws Exception
	{
		row("xp-target-this-level", "Target in XP: before the next level", target(AT_70, "800000", 760_000, t -> train(t, 800, 30)));
		row("xp-target-7-levels", "Target in XP: 7 levels away", target(AT_70, "1500000", 1_000_000, t -> train(t, 800, 30)));
		row("target-no-xp-yet", "Target just set, no XP yet", from(AT_70, t -> t.typeTarget(SKILL, "75")));
		row("target-almost-reached", "Almost there", target(AT_70, "75", 1_185_000, t -> train(t, 800, 30)));
		row("target-reached", "Target reached", target(AT_70, "75", Experience.getXpForLevel(75) - 24_200, t -> train(t, 800, 30)));
		row("xp-target-reached", "XP target reached", target(AT_70, "925000", 900_800, t -> train(t, 800, 30)));
		sheet("targets", true);
	}

	private void resting() throws Exception
	{
		row("idle", "Idle, with a target", target(AT_70, "75", 900_000, t ->
		{
			train(t, 800, 30);
			t.pass(4 * 60_000);
		}));
		row("idle-no-target", "Idle, no target", from(770_000, t ->
		{
			train(t, 800, 30);
			t.pass(4 * 60_000);
		}));
		row("paused", "Paused, with a target", target(AT_70, "75", 900_000, t ->
		{
			train(t, 800, 30);
			t.panelMenu(SKILL, "Pause");
		}));
		sheet("idle-and-paused", true);
	}

	private void high() throws Exception
	{
		row("98-no-target", "98, on the way to 99", from(12_500_000, t -> train(t, 1000, 30)));
		row("99-no-target", "99, no target", from(13_500_000, t -> train(t, 1000, 30)));
		row("200m-target", "99 to 200M", target(13_034_431, "200000000", 60_000_000, t -> train(t, 1500, 30)));
		row("126-no-target", "126, no target", from(190_000_000, t -> train(t, 1500, 30)));
		row("200m-target-reached", "200M reached", target(13_034_431, "200000000", 199_954_000, t -> train(t, 1500, 30)));
		sheet("99-and-up", true);
	}

	private void colors() throws Exception
	{
		final Map<String, String> colors = new LinkedHashMap<>();
		colors.put("RuneLite", null);
		colors.put("Metals", "METALS");
		colors.put("Heat up", "HEAT_UP");
		colors.put("Traffic light", "TRAFFIC_LIGHT");
		colors.put("Your own, light", "#FFE680");
		colors.put("Your own, dark", "#7A1FA2");
		for (Map.Entry<String, String> color : colors.entrySet())
		{
			for (int percent : new int[]{15, 50, 85})
			{
				final int xp = AT_70 + (Experience.getXpForLevel(80) - AT_70) / 100 * percent;
				row("colour-" + color.getKey().toLowerCase().replaceAll("[^a-z]+", "-") + "-" + percent, color.getKey() + ", " + percent + "%", target(AT_70, "80", xp, t ->
				{
					if (color.getValue() != null)
					{
						t.configured.put("barColor_" + SKILL.name(), color.getValue());
					}
				}, t -> train(t, 100, 5)));
			}
		}
		final Map<String, Color> empty = new LinkedHashMap<>();
		empty.put("Your own colour for the empty part", new Color(38, 66, 110));
		empty.put("See-through empty part", new Color(0, 0, 0, 0));
		for (Map.Entry<String, Color> color : empty.entrySet())
		{
			row("colour-" + color.getKey().toLowerCase().replaceAll("[^a-z]+", "-"), color.getKey(),
				target(AT_70, "80", AT_70 + (Experience.getXpForLevel(80) - AT_70) / 2, t -> t.settings.put("emptyBarColor", color.getValue()), t -> train(t, 100, 5)));
		}
		sheet("bar-colours", true);
	}

	private void together() throws Exception
	{
		final Play several = t ->
		{
			for (int minute = 0; minute < 30; minute++)
			{
				t.gain(Skill.STRENGTH, 803);
				t.gain(Skill.HITPOINTS, 268);
				t.gain(Skill.SLAYER, 200);
				t.pass(60_000);
			}
			t.gain(Skill.STRENGTH, 1);
			t.gain(Skill.HITPOINTS, 1);
			t.gain(Skill.SLAYER, 1);
		};
		final Play start = t ->
		{
			t.xp.put(Skill.STRENGTH, 1_741_800);
			t.xp.put(Skill.HITPOINTS, 1_423_900);
			t.xp.put(Skill.SLAYER, 846_000);
		};
		row("three-skills", "Three skills, no target", new Scene(start, several));
		row("three-skills-one-target", "Three skills, Strength has a target", new Scene(start, t ->
		{
			t.typeTarget(Skill.STRENGTH, "80");
			several.play(t);
		}));
		row("three-skills-one-idle", "Three skills, one idle", new Scene(start, t ->
		{
			t.typeTarget(Skill.STRENGTH, "80");
			several.play(t);
			for (int minute = 0; minute < 5; minute++)
			{
				t.pass(60_000);
				t.gain(Skill.STRENGTH, 803);
				t.gain(Skill.HITPOINTS, 268);
			}
		}));
		sheet("several-skills", true);
	}

	private void stats() throws Exception
	{
		final Map<String, String> stats = new LinkedHashMap<>();
		stats.put("TIME_TO_LEVEL", "Time left");
		stats.put("XP_GAINED", "XP gained");
		stats.put("XP_HOUR", "XP per hour");
		stats.put("XP_LEFT", "XP left");
		stats.put("ACTIONS_LEFT", "Actions left");
		stats.put("ACTIONS_HOUR", "Actions per hour");
		stats.put("ACTIONS_DONE", "Actions done");
		stats.put("NOTHING", "Nothing");
		final Play play = t -> train(t, 800, 30);
		for (Map.Entry<String, String> stat : stats.entrySet())
		{
			final String name = stat.getValue().toLowerCase().replace(' ', '-');
			row("first-stat-" + name, stat.getValue() + " as the first stat",
				target(AT_70, "75", 900_000, t -> t.settings.put("canvasStat1", stat.getKey()), play));
			row("second-stat-" + name, stat.getValue() + " as the second stat",
				target(AT_70, "75", 900_000, t -> t.settings.put("canvasStat2", stat.getKey()), play));
		}
		sheet("each-stat", false);
	}

	private void switches() throws Exception
	{
		final Play play = t -> train(t, 800, 30);
		row("level-markers-off", "Level markers off", target(AT_70, "75", 900_000, t -> t.settings.put("showIntermediateLevels", false), play));
		row("current-level-off", "Current level off", target(AT_70, "75", 900_000, t -> t.settings.put("showCurrentLevel", false), play));
		row("in-game-goal", "Goal set in the game", from(900_000, t ->
		{
			t.inGameGoal(SKILL, AT_70, Experience.getXpForLevel(75));
			train(t, 800, 30);
		}));
		sheet("switches", false);
	}

	private void extremes() throws Exception
	{
		row("level-1", "Level 1, first drop", from(0, t -> train(t, 10, 1)));
		row("0-percent", "0%", target(AT_70, "99", AT_70, t -> t.gain(SKILL, 1)));
		row("99-99-percent", "Just short: 99.99%", target(AT_70, "75", 1_210_300, t -> t.gain(SKILL, 100)));
		row("right-on-target", "Right on the target", target(AT_70, "75", 1_210_000, t -> t.gain(SKILL, 421)));
		row("past-target", "Past the target, one more drop", target(AT_70, "75", 1_210_000, t ->
		{
			t.gain(SKILL, 421);
			t.gain(SKILL, 100);
		}));
		row("fast-1m-an-hour", "Fast: 1.2M XP an hour", target(AT_70, "200000000", 900_000, t -> train(t, 20_000, 30)));
		row("drop-100k", "One big drop: 100K at once", target(AT_70, "200000000", 900_000, t -> t.gain(SKILL, 100_000)));
		row("drop-500k", "One big drop: 500K at once", target(AT_70, "200000000", 900_000, t -> t.gain(SKILL, 500_000)));
		row("drop-100m", "Not possible: 100M at once", target(AT_70, "200000000", 900_000, t -> t.gain(SKILL, 100_000_000)));
		row("one-xp-short-of-200m", "199,999,999 XP", target(13_034_431, "200000000", 199_999_000, t -> t.gain(SKILL, 999)));
		row("200m-no-target", "200M, no target", from(199_999_000, t -> t.gain(SKILL, 1000)));
		row("slow-60-an-hour", "Very slow: 60 XP an hour", target(AT_70, "200000000", AT_70, t -> train(t, 1, 30)));
		row("idle-25-hours", "Idle for 25 hours", target(AT_70, "75", 900_000, t ->
		{
			train(t, 800, 30);
			t.pass(25 * 3_600_000L);
		}));
		sheet("extremes", false);
	}

	private static void train(ReplicaTracker tracker, int xpPerMinute, int minutes)
	{
		for (int minute = 0; minute < minutes; minute++)
		{
			tracker.gain(SKILL, xpPerMinute);
			tracker.pass(60_000);
		}
		tracker.gain(SKILL, xpPerMinute);
	}

	private static class Scene
	{
		private final Play before;
		private final Play play;

		private Scene(Play before, Play play)
		{
			this.before = before;
			this.play = play;
		}
	}

	private static Scene from(int xp, Play play)
	{
		return new Scene(t -> t.xp.put(SKILL, xp), play);
	}

	private static Scene target(int start, String target, int xp, Play play)
	{
		return target(start, target, xp, t ->
		{
		}, play);
	}

	/** A target set at one XP, and a session that starts further on. */
	private static Scene target(int start, String target, int xp, Play settings, Play play)
	{
		return new Scene(t ->
		{
			settings.play(t);
			t.xp.put(SKILL, start);
			t.launch().login().pass(1000);
			t.typeTarget(SKILL, target);
			t.logout();
			t.xp.put(SKILL, xp);
		}, play);
	}

	/**
	 * @param name one or more words with dashes. It's what people call this picture, so it stays the same.
	 */
	private void row(String name, String description, Scene scene) throws Exception
	{
		if (!name.matches("[a-z0-9-]+") || descriptions.put(name, description) != null)
		{
			throw new IllegalStateException("not a name, or there already: " + name);
		}
		final BufferedImage[] cells = new BufferedImage[folder == null ? PUBLIC_COLUMNS : COLUMNS.length];
		for (int i = 0; i < cells.length; i++)
		{
			final ReplicaTracker tracker = Pictures.asInstalled();
			tracker.settings.put("canvasBox", new String[]{"ONE_BOX", "SLIM_BARS", "CLASSIC", "CLASSIC"}[i]);
			scene.before.play(tracker);
			tracker.launch().login().pass(1000);
			scene.play.play(tracker);
			if (i < 3)
			{
				addAll(tracker);
			}
			cells[i] = i < 2 ? box(tracker) : i == 2 ? tracker.drawCanvas(GAME) : bars(tracker);
		}
		rows.put(name, cells);
	}

	/** Null when it's run on a version without these styles, to compare it with this one. */
	private static BufferedImage box(ReplicaTracker tracker) throws Exception
	{
		final Overlay overlay;
		try
		{
			overlay = (Overlay) tracker.getClass().getField("canvasBoxOverlay").get(tracker);
		}
		catch (NoSuchFieldException e)
		{
			return null;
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
			size = overlay.render(graphics);
			graphics.dispose();
		}
		return size == null ? null : image;
	}

	/** Skills without a target are only on the canvas when the player adds them. */
	private static void addAll(ReplicaTracker tracker)
	{
		for (Skill skill : tracker.skillsInPanel())
		{
			if (tracker.panelMenuItems(skill).contains("Add to canvas"))
			{
				tracker.panelMenu(skill, "Add to canvas");
			}
		}
	}

	private static BufferedImage bars(ReplicaTracker tracker) throws Exception
	{
		final BufferedImage panel = tracker.drawPanel(true);
		final List<BufferedImage> bars = new ArrayList<>();
		SwingUtilities.invokeAndWait(() -> findBars(tracker.panel(), tracker.panel(), panel, bars));
		int height = 0;
		for (BufferedImage bar : bars)
		{
			height += bar.getHeight() + 4;
		}
		if (height == 0)
		{
			return null;
		}
		final BufferedImage image = new BufferedImage(bars.get(0).getWidth(), height - 4, BufferedImage.TYPE_INT_RGB);
		int y = 0;
		for (BufferedImage bar : bars)
		{
			image.getGraphics().drawImage(bar, 0, y, null);
			y += bar.getHeight() + 4;
		}
		return image;
	}

	private static void findBars(Container in, Component panel, BufferedImage drawn, List<BufferedImage> bars)
	{
		for (Component child : in.getComponents())
		{
			if (child instanceof ProgressBar)
			{
				final Rectangle at = SwingUtilities.convertRectangle(in, child.getBounds(), panel);
				if (at.width > 0 && at.height > 0)
				{
					bars.add(drawn.getSubimage(at.x, at.y, at.width, at.height));
				}
			}
			else if (child instanceof Container)
			{
				findBars((Container) child, panel, drawn, bars);
			}
		}
	}

	private void sheet(String name, boolean believable) throws Exception
	{
		if (publicFolder != null && believable)
		{
			final File page = new File("GALLERY.md");
			if (!page.isFile() || !new String(Files.readAllBytes(page.toPath()), "UTF-8").contains("/" + name + ".png"))
			{
				throw new IllegalStateException("GALLERY.md doesn't show " + name + ".png");
			}
			write(sheet(rows, PUBLIC_COLUMNS), new File(publicFolder, name + ".png"));
		}
		if (folder != null)
		{
			write(sheet(rows, COLUMNS.length), new File(folder, name + ".png"));
			for (Map.Entry<String, BufferedImage[]> row : rows.entrySet())
			{
				for (int i = 0; i < COLUMNS.length; i++)
				{
					if (row.getValue()[i] != null)
					{
						write(zoom(row.getValue()[i], ZOOM), new File(folder, "boxes/" + FOLDERS[i] + "/" + row.getKey() + ".png"));
					}
				}
			}
		}
		rows.clear();
	}

	private static void write(BufferedImage image, File file) throws Exception
	{
		file.getParentFile().mkdirs();
		ImageIO.write(image, "png", file);
	}

	private static BufferedImage zoom(BufferedImage image, int by)
	{
		final BufferedImage zoomed = new BufferedImage(image.getWidth() * by, image.getHeight() * by, BufferedImage.TYPE_INT_RGB);
		zoomed.createGraphics().drawImage(image, 0, 0, zoomed.getWidth(), zoomed.getHeight(), null);
		return zoomed;
	}

	private BufferedImage sheet(Map<String, BufferedImage[]> rows, int columns)
	{
		final int width = MARGIN + Arrays.stream(WIDTHS, 0, columns).map(w -> w + MARGIN).sum();
		int height = 26;
		for (BufferedImage[] cells : rows.values())
		{
			height += 20 + height(cells, columns) + 6;
		}
		final BufferedImage sheet = new BufferedImage(width * ZOOM, height * ZOOM, BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = page(sheet);
		int x = MARGIN;
		for (int i = 0; i < columns; i++)
		{
			text(graphics, FOLDERS[i] + "/", x, 17, Font.BOLD, Color.WHITE);
			x += WIDTHS[i] + MARGIN;
		}
		int y = 26;
		for (Map.Entry<String, BufferedImage[]> row : rows.entrySet())
		{
			text(graphics, row.getKey(), MARGIN, y + 14, Font.BOLD, NAME);
			text(graphics, descriptions.get(row.getKey()), MARGIN * 2 + graphics.getFontMetrics().stringWidth(row.getKey()), y + 14, Font.PLAIN, Color.LIGHT_GRAY);
			y += 20;
			x = MARGIN;
			for (int i = 0; i < columns; i++)
			{
				cell(graphics, row.getValue()[i], x, y);
				x += WIDTHS[i] + MARGIN;
			}
			y += height(row.getValue(), columns) + 6;
		}
		graphics.dispose();
		return sheet;
	}

	private static Graphics2D page(BufferedImage sheet)
	{
		final Graphics2D graphics = sheet.createGraphics();
		graphics.setColor(PAGE);
		graphics.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
		graphics.scale(ZOOM, ZOOM);
		graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		return graphics;
	}

	private static int height(BufferedImage[] cells, int columns)
	{
		return Arrays.stream(cells, 0, columns).mapToInt(c -> c == null ? 16 : c.getHeight()).max().orElse(0);
	}

	private static void text(Graphics2D graphics, String text, int x, int y, int style, Color color)
	{
		graphics.setFont(new Font(Font.SANS_SERIF, style, 12));
		graphics.setColor(color);
		graphics.drawString(text, x, y);
	}

	private static void cell(Graphics2D graphics, BufferedImage image, int x, int y)
	{
		if (image == null)
		{
			text(graphics, "nothing here", x, y + 12, Font.ITALIC, Color.GRAY);
			return;
		}
		graphics.drawImage(image, x, y, null);
	}

	/** The boxes on their own are saved zoomed in already. */
	private static void half(Graphics2D graphics, BufferedImage image, int x, int y)
	{
		if (image == null)
		{
			cell(graphics, null, x, y);
			return;
		}
		graphics.drawImage(image, x, y, image.getWidth() / ZOOM, image.getHeight() / ZOOM, null);
	}

	/** The same place in every style has the same name, so people can say which part they mean. */
	private void parts(BufferedImage[] cells) throws Exception
	{
		for (int i = 0; i < FOLDERS.length; i++)
		{
			final BufferedImage image = cells[i];
			if (image == null)
			{
				continue;
			}
			final int left = 90;
			final int top = 70;
			final int width = image.getWidth() * PARTS_ZOOM;
			final int height = image.getHeight() * PARTS_ZOOM;
			final BufferedImage sheet = new BufferedImage(width + left * 2, height + top * 2 + 30, BufferedImage.TYPE_INT_RGB);
			final Graphics2D graphics = page(sheet);
			graphics.scale(1d / ZOOM, 1d / ZOOM);
			graphics.drawImage(zoom(image, PARTS_ZOOM), left, top + 30, null);
			graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
			graphics.setColor(Color.WHITE);
			graphics.drawString("Parts of " + FOLDERS[i], MARGIN, 26);
			for (boolean above : new boolean[]{true, false})
			{
				final List<Object[]> parts = new ArrayList<>();
				for (Object[] part : PARTS[i])
				{
					if ((int) part[2] < image.getHeight() * 0.55 == above)
					{
						parts.add(part);
					}
				}
				for (int p = 0; p < parts.size(); p++)
				{
					final Object[] part = parts.get(p);
					final int spot = (int) part[1] > 0 ? (int) part[1] : lastMarker(image, (int) part[2]);
					if (spot < 0)
					{
						continue;
					}
					final int x = left + spot * PARTS_ZOOM + PARTS_ZOOM / 2;
					final int y = top + 30 + (int) part[2] * PARTS_ZOOM;
					final int nameX = sheet.getWidth() * (2 * p + 1) / (2 * parts.size());
					final int nameY = above ? top + 6 : top + 30 + height + 40;
					graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 17));
					graphics.setColor(NAME);
					graphics.setStroke(new BasicStroke(2));
					graphics.drawString((String) part[0], nameX - graphics.getFontMetrics().stringWidth((String) part[0]) / 2, nameY);
					graphics.drawLine(nameX, above ? nameY + 6 : nameY - 18, x, y);
					graphics.fillOval(x - 5, y - 5, 10, 10);
				}
			}
			graphics.dispose();
			write(sheet, new File(folder, "parts-" + FOLDERS[i] + ".png"));
		}
	}

	/** The last level marker in the empty part: on its own between two pixels of the same colour. -1 without one. */
	private static int lastMarker(BufferedImage image, int y)
	{
		for (int x = image.getWidth() - 12; x > 1; x--)
		{
			if (image.getRGB(x - 1, y) == image.getRGB(x + 1, y) && image.getRGB(x, y) != image.getRGB(x - 1, y)
				&& new Color(image.getRGB(x, y)).getBlue() - new Color(image.getRGB(x, y)).getRed() > 30)
			{
				return x;
			}
		}
		return -1;
	}

	/** Every box that's different between two folders, before and after. */
	private static void compare(File before, File after) throws Exception
	{
		final Map<String, File> old = boxes(before);
		final Map<String, File> now = boxes(after);
		final TreeSet<String> names = new TreeSet<>(old.keySet());
		names.addAll(now.keySet());
		final Map<String, BufferedImage[]> changed = new LinkedHashMap<>();
		int same = 0;
		for (String name : names)
		{
			final BufferedImage a = old.containsKey(name) ? ImageIO.read(old.get(name)) : null;
			final BufferedImage b = now.containsKey(name) ? ImageIO.read(now.get(name)) : null;
			if (a != null && b != null && same(a, b))
			{
				same++;
				continue;
			}
			changed.put(name, new BufferedImage[]{a, b});
		}
		final String title = before.getName() + " to " + after.getName() + ": " + changed.size() + " different, " + same + " the same";
		System.out.println(title);
		// Each look in its own column, before and after beside each other
		final int[] heights = new int[FOLDERS.length];
		int width = 0;
		for (int i = 0; i < FOLDERS.length; i++)
		{
			for (Map.Entry<String, BufferedImage[]> pair : changed.entrySet())
			{
				heights[i] += pair.getKey().startsWith(FOLDERS[i] + "/") ? 26 + height(pair.getValue(), 2) / ZOOM : 0;
			}
			width += 2 * WIDTHS[i] + 3 * MARGIN;
		}
		final int height = 60 + Arrays.stream(heights).max().orElse(0);
		final BufferedImage sheet = new BufferedImage(width * ZOOM, height * ZOOM, BufferedImage.TYPE_INT_RGB);
		final Graphics2D graphics = page(sheet);
		text(graphics, title + ". Pink: what's different", MARGIN, 17, Font.BOLD, Color.WHITE);
		int x = MARGIN;
		for (int i = 0; i < FOLDERS.length; i++)
		{
			final int right = x + WIDTHS[i] + MARGIN;
			text(graphics, "Before", x, 40, Font.BOLD, Color.WHITE);
			text(graphics, "After", right, 40, Font.BOLD, Color.WHITE);
			int y = 50;
			for (Map.Entry<String, BufferedImage[]> pair : changed.entrySet())
			{
				if (!pair.getKey().startsWith(FOLDERS[i] + "/"))
				{
					continue;
				}
				final BufferedImage a = pair.getValue()[0];
				final BufferedImage b = pair.getValue()[1];
				text(graphics, pair.getKey(), x, y + 14, Font.BOLD, NAME);
				y += 20;
				half(graphics, a, x, y);
				half(graphics, b, right, y);
				if (a != null && b != null)
				{
					final Rectangle where = difference(a, b);
					graphics.setColor(CHANGED);
					graphics.setStroke(new BasicStroke(1));
					graphics.drawRect(right + where.x / ZOOM - 1, y + where.y / ZOOM - 1, where.width / ZOOM + 1, where.height / ZOOM + 1);
				}
				y += height(pair.getValue(), 2) / ZOOM + 6;
			}
			x += 2 * WIDTHS[i] + 3 * MARGIN;
		}
		graphics.dispose();
		write(sheet, new File(after, "different-from-" + before.getName() + ".png"));
	}

	private static Map<String, File> boxes(File folder)
	{
		final Map<String, File> boxes = new TreeMap<>();
		final File[] sections = new File(folder, "boxes").listFiles();
		if (sections == null)
		{
			throw new IllegalArgumentException("No boxes in " + folder);
		}
		for (File section : sections)
		{
			for (File box : section.listFiles())
			{
				boxes.put(section.getName() + "/" + box.getName().replace(".png", ""), box);
			}
		}
		return boxes;
	}

	private static boolean same(BufferedImage a, BufferedImage b)
	{
		return a.getWidth() == b.getWidth() && a.getHeight() == b.getHeight() && difference(a, b) == null;
	}

	/** The smallest box around every pixel that isn't the same, or null. */
	private static Rectangle difference(BufferedImage a, BufferedImage b)
	{
		Rectangle found = null;
		for (int y = 0; y < Math.max(a.getHeight(), b.getHeight()); y++)
		{
			for (int x = 0; x < Math.max(a.getWidth(), b.getWidth()); x++)
			{
				final boolean inBoth = x < a.getWidth() && x < b.getWidth() && y < a.getHeight() && y < b.getHeight();
				if (!inBoth || a.getRGB(x, y) != b.getRGB(x, y))
				{
					final Rectangle pixel = new Rectangle(x, y, 1, 1);
					found = found == null ? pixel : found.union(pixel);
				}
			}
		}
		return found;
	}
}
