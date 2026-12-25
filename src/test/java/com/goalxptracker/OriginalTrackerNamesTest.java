package com.goalxptracker;

import java.lang.reflect.Field;
import java.util.Arrays;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.plugins.xptracker.XpTrackerPlugin;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** What the warning about RuneLite's own XP Tracker looks for, against RuneLite's. */
public class OriginalTrackerNamesTest
{
	private static final Class<?> CONFIG = net.runelite.client.plugins.xptracker.XpTrackerConfig.class;

	@Test
	public void setting()
	{
		assertEquals(OriginalTrackerWarning.ORIGINAL_CONFIG_GROUP, CONFIG.getAnnotation(ConfigGroup.class).value());
		assertTrue(Arrays.stream(CONFIG.getMethods())
			.map(m -> m.getAnnotation(ConfigItem.class))
			.anyMatch(item -> item != null && item.keyName().equals(OriginalTrackerWarning.CANVAS_OPTION)));
	}

	@Test
	public void menuOption() throws Exception
	{
		assertEquals(addToCanvas(XpTrackerPlugin.class), addToCanvas(GoalXpTrackerPlugin.class));
	}

	private static Object addToCanvas(Class<?> plugin) throws ReflectiveOperationException
	{
		final Field option = plugin.getDeclaredField("MENUOP_ADD_CANVAS_TRACKER");
		option.setAccessible(true);
		return option.get(null);
	}
}
