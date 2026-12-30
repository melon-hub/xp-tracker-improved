package com.goalxptracker;

import com.google.common.hash.Hasher;
import com.google.common.hash.Hashing;
import com.google.common.io.ByteStreams;
import com.google.common.reflect.ClassPath;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.client.plugins.xptracker.XpTrackerPlugin;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class UpstreamTest
{
	private static final String PACKAGE = "net/runelite/client/plugins/xptracker/";

	/** RuneLite 1.13.10's. The game's own version of the skills tab hover script counts too. */
	@Test
	public void xpTrackerIsTheOneWeCopied() throws Exception
	{
		final TreeMap<String, byte[]> files = new TreeMap<>();
		for (ClassPath.ResourceInfo file : ClassPath.from(XpTrackerPlugin.class.getClassLoader()).getResources())
		{
			final String name = file.getResourceName();
			// OriginalTracker is ours
			if (name.startsWith(PACKAGE) && name.endsWith(".class") && !name.contains("OriginalTracker") || name.equals("runelite/12/395.hash"))
			{
				try (InputStream in = file.url().openStream())
				{
					files.put(name, ByteStreams.toByteArray(in));
				}
			}
		}
		final Hasher hasher = Hashing.sha256().newHasher();
		files.values().forEach(hasher::putBytes);
		assertEquals("RuneLite's XP Tracker or the skills tab hover script has changed: run update_from_runelite.py,"
			+ " look at RuneLite's SkillTabBuilder script too, then put the new hash in this test. MAINTAINING.md says more.",
			"c2583b5b2ce4aa0e6dd8ef1b13ff6d3f90d12a739baba51618881ad21837d287", hasher.hash().toString());
	}

	/** RuneLite 1.13.10's. Courses is a copy, and laps are counted like its session does. */
	@Test
	public void agilityLapsAreTheOnesWeCopied() throws Exception
	{
		final Hasher hasher = Hashing.sha256().newHasher();
		for (String name : new String[]{"Courses", "AgilitySession"})
		{
			try (InputStream in = XpTrackerPlugin.class.getResourceAsStream("/net/runelite/client/plugins/agility/" + name + ".class"))
			{
				hasher.putBytes(ByteStreams.toByteArray(in));
			}
		}
		assertEquals("RuneLite's Agility courses have changed: copy Courses again, look at what changed in AgilitySession and"
			+ " AgilityPlugin, then put the new hash in this test.", "8495a25a6d96b762fddc506110ffc8cbbc11c40c99134f92bf5f781a4066f335", hasher.hash().toString());
	}

	@Test
	public void theLicenceNamesEveryoneTheCopiedFilesDo() throws IOException
	{
		final Pattern line = Pattern.compile("Copyright \\(c\\) [^\\r\\n]+");
		final Set<String> missing = new TreeSet<>();
		final String licence = read(new File("LICENSE"));
		for (File file : new File("src/main/java/com/goalxptracker").listFiles())
		{
			final Matcher matcher = line.matcher(read(file));
			while (matcher.find())
			{
				if (!licence.contains(matcher.group().trim()))
				{
					missing.add(matcher.group().trim());
				}
			}
		}
		assertEquals("", String.join("\n", missing));
	}

	private static String read(File file) throws IOException
	{
		return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
	}
}
