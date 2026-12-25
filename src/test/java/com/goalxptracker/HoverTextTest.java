package com.goalxptracker;

import com.google.common.io.ByteStreams;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import net.runelite.client.RuneLite;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class HoverTextTest
{
	/** Script 395 fills the box the game shows when hovering a skill. RuneLite has its own copy, in the jar. */
	@Test
	public void theGameStillWritesXpAfterTheSkill() throws Exception
	{
		try (InputStream in = RuneLite.class.getResourceAsStream("/runelite/12/395"))
		{
			final String script = new String(ByteStreams.toByteArray(in), StandardCharsets.ISO_8859_1);
			// A text starts after the number 3 and ends with a 0. Without those, "Remaining XP:" would do too.
			assertTrue("The hover box no longer says \"Attack XP:\", so change SKILL_LINE in TargetHoverOverlay to what it says now.",
				script.contains("\0\3 XP:\0"));
		}
	}
}
