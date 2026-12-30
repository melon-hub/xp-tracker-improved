package com.goalxptracker;

import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.AbstractButton;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import org.junit.Test;

/**
 * That the README, guide, gallery, changelog and hovers only name things the plugin has, and that no style or colour is missing from the
 * README or the bug form. Whether the pictures are up to date is checked by pictures.py --check.
 */
public class DocsTest
{
	private static final Path SOURCE = Paths.get("src/main/java/com/goalxptracker");
	private static final Path TESTS = Paths.get("src/test/java/com/goalxptracker");
	private static final Path PICTURES = Paths.get("src/pictures/java/com/goalxptracker");
	/** "Quoted", 'quoted', *slanted*, **bold** or <b>bold</b>. Bold that ends in a colon is a heading. */
	private static final Pattern NAMED = Pattern.compile("[\"\u201c]([^\"\u201c\u201d\n]+)[\"\u201d]|(?<!\\w)'([^'\n]+)'(?!\\w)|(?<!\\*)\\*{1,2}([^*\\s][^*\n]*[^*:\n])\\*{1,2}|<(?:b|strong|i|em)>([^<]+)<");
	private static final Pattern RENAMED = Pattern.compile("\"([^\"\n]+)\" is now \"([^\"\n]+)\"");

	/** Every name in some text that isn't in the plugin. */
	static List<String> unknown(String text, Set<String> known)
	{
		final List<String> unknown = new ArrayList<>();
		final Matcher renamed = RENAMED.matcher(text);
		while (renamed.find())
		{
			if (known.contains(renamed.group(1)))
			{
				unknown.add(renamed.group(1) + " (it still has its old name)");
			}
		}
		final Matcher named = NAMED.matcher(RENAMED.matcher(text).replaceAll("\"$2\""));
		while (named.find())
		{
			final String name = Stream.of(1, 2, 3, 4).map(named::group).filter(g -> g != null).findFirst().get();
			if (!known.contains(name))
			{
				unknown.add(name);
			}
		}
		return unknown;
	}

	/** What players can read on the settings screens and in the skills tab's menu. */
	private static Set<String> namesInPlugin() throws Exception
	{
		final Set<String> names = new HashSet<>(Arrays.asList(GoalXpTrackerPlugin.MENUOP_SET_TARGET, GoalXpTrackerPlugin.MENUOP_CHANGE_TARGET,
			GoalXpTrackerPlugin.MENUOP_CLEAR_TARGET, GoalXpTrackerPlugin.MENUOP_ADD_CANVAS_TRACKER, GoalXpTrackerPlugin.MENUOP_REMOVE_CANVAS_TRACKER, GoalXpTrackerPlugin.MENUOP_PAUSE));
		for (ConfigItem setting : settings())
		{
			// Without the grey line under it
			names.add(setting.name().replaceAll("<html>|<br>.*", ""));
		}
		for (java.lang.reflect.Field field : XpTrackerConfig.class.getFields())
		{
			if (field.isAnnotationPresent(ConfigSection.class))
			{
				names.add(field.getAnnotation(ConfigSection.class).name());
			}
		}
		for (Enum<?>[] choices : new Enum<?>[][]{CanvasBox.values(), DefaultBarColor.values(), XpPanelLabel.values(), XpProgressBarLabel.values()})
		{
			Arrays.stream(choices).map(Enum::toString).forEach(names::add);
		}
		addButtons(new SettingsWindow().panel, names);
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.launch().login().pass(1000);
		tracker.gain(Skill.FISHING, 100);
		names.addAll(tracker.panelMenuItems(Skill.FISHING));
		return names;
	}

	private static List<ConfigItem> settings()
	{
		return Arrays.stream(XpTrackerConfig.class.getMethods()).filter(m -> m.isAnnotationPresent(ConfigItem.class))
			.map((Method m) -> m.getAnnotation(ConfigItem.class)).collect(Collectors.toList());
	}

	private static void addButtons(Container in, Set<String> names)
	{
		for (Component child : in.getComponents())
		{
			if (child instanceof AbstractButton && ((AbstractButton) child).getText() != null)
			{
				names.add(((AbstractButton) child).getText());
			}
			if (child instanceof Container)
			{
				addButtons((Container) child, names);
			}
		}
	}

	private static String read(Path file) throws IOException
	{
		return new String(Files.readAllBytes(file), "UTF-8");
	}

	private static String read(String file) throws IOException
	{
		return read(Paths.get(file));
	}

	/** The changelog's entry for this version. Older ones keep the names from back then. */
	private static String newestChanges() throws IOException
	{
		final String[] entries = read("CHANGELOG.md").split("(?m)^## ");
		final Matcher version = Pattern.compile("(?m)^version=(.+)$").matcher(read("runelite-plugin.properties"));
		assertTrue(version.find());
		assertEquals("CHANGELOG.md starts with this version", version.group(1).trim(), entries[1].split("\n")[0].trim());
		return entries[1];
	}

	@Test
	public void onlyNamesWhatThePluginHas() throws Exception
	{
		final Set<String> names = namesInPlugin();
		assertEquals("README.md", List.of(), unknown(read("README.md").replaceAll("<img[^>]*>|<(?:p|td|th|tr) [^>]*>", ""), names));
		assertEquals("GALLERY.md", List.of(), unknown(read("GALLERY.md"), names));
		assertEquals("GUIDE.md", List.of(), unknown(read("GUIDE.md").replaceAll("<(?:img|source)[^>]*>", ""), names));
		assertEquals("CHANGELOG.md", List.of(), unknown(newestChanges(), names));
		final String pages = read("README.md") + read("GALLERY.md") + read("GUIDE.md") + read(".github/ISSUE_TEMPLATE/bug.yml") + read(".github/ISSUE_TEMPLATE/idea.yml")
			+ settings().stream().map(ConfigItem::description).collect(Collectors.joining());
		final Matcher renamed = RENAMED.matcher(read("CHANGELOG.md"));
		while (renamed.find())
		{
			assertFalse("A page still says " + renamed.group(1), pages.contains(renamed.group(1)));
		}
		for (ConfigItem setting : settings())
		{
			assertEquals("The hover of " + setting.name(), List.of(), unknown(setting.description(), names));
		}
	}

	@Test
	public void theCheckNoticesWrongNames()
	{
		final Set<String> names = Set.of("Targets to show", "Add to canvas", "One box");
		assertEquals(List.of(), unknown("Set \"Targets to show\", choose **Add to canvas** or 'One box'. You've **a heading:** <b>One box</b>", names));
		assertEquals(List.of("Skills to show", "Add to screen", "Two box", "Hide"),
			unknown("Set \"Skills to show\", choose **Add to screen** or 'Two box' or <b>Hide</b>", names));
		assertEquals(List.of("Two box", "Hide", "Show"), unknown("\u201cTwo box\u201d, *Hide* and <strong>Show</strong>, 5 * 4 * 3", names));
		assertEquals(List.of(), unknown("\"Skills to show\" is now \"Targets to show\"", names));
		assertEquals(List.of("One box (it still has its old name)", "Boxes"), unknown("\"One box\" is now \"Boxes\"", names));
	}

	@Test
	public void showsEveryStyleAndColour() throws Exception
	{
		final String readme = read("README.md");
		final String form = read(".github/ISSUE_TEMPLATE/bug.yml");
		for (CanvasBox style : CanvasBox.values())
		{
			assertTrue("README.md has no picture of " + style, readme.contains("<br>" + style + "</td>"));
			assertTrue("bug.yml can't be about " + style, form.contains("\"On the game screen: " + style + "\""));
		}
		assertEquals("Styles in bug.yml", CanvasBox.values().length, form.split("On the game screen: ").length - 1);
		for (DefaultBarColor color : DefaultBarColor.values())
		{
			assertTrue("README.md has no picture of " + color, color == DefaultBarColor.RUNELITE || readme.contains("<br>" + color + "</td>"));
		}
	}

	@Test
	public void pagesLinkToFilesThatExist() throws Exception
	{
		final Matcher link = Pattern.compile("(?:src(?:set)?=\"|\\]\\()([^\")\\s]+)").matcher(read("README.md") + read("GALLERY.md") + read("GUIDE.md"));
		final Set<String> linked = new HashSet<>();
		while (link.find())
		{
			if (!link.group(1).startsWith("http") && !link.group(1).startsWith("#"))
			{
				assertTrue(link.group(1) + " is missing", Files.exists(Paths.get(link.group(1))));
				linked.add(link.group(1));
			}
		}
		try (Stream<Path> images = Files.walk(Paths.get("images")))
		{
			images.filter(Files::isRegularFile).map(p -> p.toString().replace('\\', '/'))
				.forEach(p -> assertTrue("No page shows " + p, linked.contains(p)));
		}
		final Matcher form = Pattern.compile("template=([\\w.]+)").matcher(read(SOURCE.resolve("SettingsPanel.java")));
		int forms = 0;
		for (; form.find(); forms++)
		{
			assertTrue(form.group(1), Files.exists(Paths.get(".github/ISSUE_TEMPLATE", form.group(1))));
		}
		assertEquals(2, forms);
	}

	@Test
	public void saysHowLongReachedShows() throws Exception
	{
		final String minutes = CanvasSkills.REACHED_FOR / 60_000 + " minutes";
		assertTrue(read("GALLERY.md").contains("show it for " + minutes));
		assertTrue(read("GUIDE.md").contains("in gold for " + minutes));
	}

	/** The tests start from RuneLite's settings, so pictures drawn with those show something a new player doesn't get. */
	@Test
	public void picturesUseOurOwnSettings() throws Exception
	{
		int trackers = 0;
		try (Stream<Path> files = Files.list(PICTURES))
		{
			for (Path file : files.collect(Collectors.toList()))
			{
				trackers += read(file).split("new ReplicaTracker\\(\\)", -1).length - 1;
			}
		}
		assertEquals("Only in Pictures.asInstalled()", 1, trackers);
		assertTrue(read(PICTURES.resolve("Pictures.java")).contains("tracker.settings.clear();"));
	}

	@Test
	public void maintainersPagesAreComplete() throws Exception
	{
		final String maintaining = read("MAINTAINING.md");
		final Matcher prefix = Pattern.compile("KEY_PREFIX = \"(\\w+)\"").matcher(read(SOURCE.resolve("GoalXpTrackerPlugin.java")));
		int prefixes = 0;
		for (; prefix.find(); prefixes++)
		{
			assertTrue("MAINTAINING.md doesn't have " + prefix.group(1), maintaining.contains("`" + prefix.group(1) + "`"));
		}
		assertTrue(prefixes >= 3);

		final List<Pattern> listed = new ArrayList<>();
		final Matcher name = Pattern.compile("`([\\w*]+Test)`").matcher(read("TESTS.md"));
		while (name.find())
		{
			listed.add(Pattern.compile(name.group(1).replace("*", "\\w*")));
		}
		assertFalse(listed.isEmpty());
		try (Stream<Path> tests = Files.list(TESTS))
		{
			// GoalXpTrackerPluginTest starts RuneLite with the plugin. It isn't a test
			tests.map(p -> p.getFileName().toString().replace(".java", "")).filter(t -> t.endsWith("Test") && !t.equals("GoalXpTrackerPluginTest"))
				.forEach(t -> assertTrue("TESTS.md doesn't have " + t, listed.stream().anyMatch(p -> p.matcher(t).matches())));
		}
	}
}
