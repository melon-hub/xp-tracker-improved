package com.goalxptracker;

import java.awt.Color;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Units;
import org.junit.Test;
import org.mockito.Mockito;

/** The settings tables in GUIDE.md come from the plugin. When one is out of date, build/GUIDE.md has the right ones. */
public class GuideTest
{
	private static final Pattern TABLE = Pattern.compile("(<!-- settings: (.+?) -->\n).*?(<!-- end -->)", Pattern.DOTALL);
	private static final Path GUIDE = Paths.get("GUIDE.md");
	/** In words, for a sentence. */
	private static final int LONGEST = 25;

	/** RuneLite spells this one differently from the game. */
	private static final Map<Courses, String> NAMES = Map.of(Courses.RELLEKA, "rellekka");

	private static String guide() throws Exception
	{
		return new String(Files.readAllBytes(GUIDE), "UTF-8").replace("\r\n", "\n");
	}

	private static List<Method> settings()
	{
		return Arrays.stream(XpTrackerConfig.class.getMethods()).filter(m -> m.isAnnotationPresent(ConfigItem.class))
			.sorted(Comparator.comparingInt((Method m) -> item(m).position()).thenComparing(m -> item(m).name())).collect(Collectors.toList());
	}

	private static ConfigItem item(Method setting)
	{
		return setting.getAnnotation(ConfigItem.class);
	}

	/** Its name, without the small grey line under it. */
	private static String name(Method setting)
	{
		return item(setting).name().replaceAll("^<html>|<br>.*", "");
	}

	/** The small grey line, such as 0 = off. */
	private static String line(Method setting)
	{
		final String[] lines = item(setting).name().split("<br>");
		return lines.length < 2 ? "" : " " + lines[1].replaceAll("<[^>]+>", "") + ".";
	}

	private static String startsAs(Method setting) throws Exception
	{
		final Object value = setting.invoke(Mockito.mock(XpTrackerConfig.class, Mockito.CALLS_REAL_METHODS));
		if (value instanceof Boolean || value instanceof Notification)
		{
			return value.equals(true) || value instanceof Notification && ((Notification) value).isEnabled() ? "On" : "Off";
		}
		if (value instanceof Integer)
		{
			final boolean minutes = setting.isAnnotationPresent(Units.class);
			return value.equals(0) ? minutes ? "0 (off)" : "0 (all)" : value + (minutes ? " minutes" : "");
		}
		if (value instanceof Color)
		{
			assertEquals("Say what this one is called", new Color(36, 32, 27), value);
			return "Dark brown";
		}
		return value.toString();
	}

	private static String does(Method setting)
	{
		final String hover = item(setting).description().replace("<br>", " ") + line(setting);
		if (setting.getReturnType() == XpPanelLabel.class)
		{
			return "Any of [the stats below](#the-stats-you-can-choose)";
		}
		final Object[] choices = setting.getReturnType().getEnumConstants();
		if (choices == null || Arrays.stream(choices).allMatch(c -> hover.contains(c.toString())))
		{
			return hover;
		}
		final String names = Arrays.stream(choices).map(Object::toString).collect(Collectors.joining(", ")).replaceAll(", ([^,]+)$", " or $1");
		return ("Choose " + names + ". " + hover).trim();
	}

	private static String table(String section) throws Exception
	{
		String key = null;
		for (Field field : XpTrackerConfig.class.getFields())
		{
			if (field.isAnnotationPresent(ConfigSection.class) && field.getAnnotation(ConfigSection.class).name().equals(section))
			{
				key = (String) field.get(null);
			}
		}
		assertTrue("The plugin has no settings under " + section, key != null);
		final StringBuilder table = new StringBuilder("| Setting | Starts as | What it does |\n|---|---|---|\n");
		for (Method setting : settings())
		{
			if (item(setting).section().equals(key))
			{
				table.append("| ").append(name(setting)).append(" | ").append(startsAs(setting)).append(" | ").append(does(setting)).append(" |\n");
			}
		}
		return table.toString();
	}

	@Test
	public void settingsTablesMatchThePlugin() throws Exception
	{
		final Matcher table = TABLE.matcher(guide());
		final StringBuffer right = new StringBuffer();
		int tables = 0;
		for (; table.find(); tables++)
		{
			table.appendReplacement(right, Matcher.quoteReplacement(table.group(1) + table(table.group(2)) + table.group(3)));
		}
		table.appendTail(right);
		Files.createDirectories(Paths.get("build"));
		Files.write(Paths.get("build/GUIDE.md"), right.toString().getBytes("UTF-8"));
		assertEquals("A setting changed. Copy build/GUIDE.md over GUIDE.md and read it", right.toString(), guide());
		assertEquals("Sections of settings in the guide",
			Arrays.stream(XpTrackerConfig.class.getFields()).filter(f -> f.isAnnotationPresent(ConfigSection.class)).count(), tables);
	}

	@Test
	public void explainsEverySettingStatAndCourse() throws Exception
	{
		final String guide = guide();
		for (Method setting : settings())
		{
			assertTrue("The guide doesn't have " + name(setting), guide.contains(name(setting)));
		}
		for (XpPanelLabel stat : XpPanelLabel.values())
		{
			assertTrue("The guide doesn't say what " + stat + " is", guide.contains("| " + stat + " |"));
		}
		for (Courses course : Courses.values())
		{
			assertTrue("The guide doesn't have " + course, guide.toLowerCase().contains(NAMES.getOrDefault(course, course.name().replaceAll("_(BASIC|ADVANCED)", "").replace('_', ' ').toLowerCase())));
		}
	}

	/** Leaves out the tables, as those words are the plugin's own. */
	private static List<String> sentences(String page)
	{
		final String words = page.replaceAll("(?m)^(\\||<|!\\[|#).*$", "").replaceAll("\\]\\([^)]*\\)", "]").replaceAll("(?m)^(?:- |\\d+\\. )", "\n\n").replaceAll("[*`\\[\\]]", "");
		return Arrays.stream(words.split("(?<=[.?:!])\\s|\n\\s*\n")).map(s -> s.replaceAll("\\s+", " ").trim()).filter(s -> !s.isEmpty()).collect(Collectors.toList());
	}

	@Test
	public void sentencesAreShort() throws Exception
	{
		assertEquals(List.of("one two"), sentences("# a title\n**one** [two](#three)\n| a | b |\n"));
		assertEquals("Split these", List.of(), sentences(guide()).stream().filter(s -> s.split(" ").length > LONGEST).collect(Collectors.toList()));
	}

	/** A target is ours and a goal is the game's, so a goal always says so. */
	@Test
	public void goalsAreTheGames() throws Exception
	{
		assertEquals(List.of(), sentences(guide()).stream().filter(s -> s.matches("(?i).*\\bgoals?\\b.*") && !s.contains("game")).collect(Collectors.toList()));
	}

	/** Players don't know what it means for time to count. Say what happens to their XP/hr. The guide has every hover too. */
	@Test
	public void neverSaysTimeCounts() throws Exception
	{
		final Pattern counts = Pattern.compile("(?i)\\b(minutes?|time|breaks?|waiting)\\b[^.:]*\\bcount(s|ed)?\\b(?! to\\b)|\\bcount(s|ed)?\\b[^.:]*\\b(minutes|XP/hr|XP per hour)");
		assertTrue(counts.matcher("Only the first 10 minutes count").find());
		assertTrue(counts.matcher("It doesn't count towards your XP/hr").find());
		for (String page : List.of("GUIDE.md", "README.md", "CHANGELOG.md"))
		{
			final String text = new String(Files.readAllBytes(Paths.get(page)), "UTF-8");
			assertEquals(page, List.of(), sentences(text).stream().filter(s -> counts.matcher(s).find()).collect(Collectors.toList()));
		}
	}
}
