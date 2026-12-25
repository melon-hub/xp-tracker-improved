package com.goalxptracker.compare;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.agent.ByteBuddyAgent;
import net.bytebuddy.asm.MemberSubstitution;
import net.bytebuddy.dynamic.loading.ClassReloadingStrategy;
import static net.bytebuddy.matcher.ElementMatchers.any;
import static net.bytebuddy.matcher.ElementMatchers.named;

/**
 * Swaps System.currentTimeMillis() for a clock the tests move, in both trackers, so they see exactly the same time.
 */
public class FakeClock
{
	private static long now = 1_700_000_000_000L;
	private static boolean installed;

	public static long now()
	{
		return now;
	}

	public static void set(long millis)
	{
		now = millis;
	}

	public static synchronized void install() throws ReflectiveOperationException
	{
		if (installed)
		{
			return;
		}
		ByteBuddyAgent.install();
		for (String name : new String[]{
			"net.runelite.client.plugins.xptracker.XpTrackerPlugin", "com.goalxptracker.GoalXpTrackerPlugin",
			"net.runelite.client.plugins.xptracker.XpState", "com.goalxptracker.XpState",
			"net.runelite.client.plugins.xptracker.XpStateSingle", "com.goalxptracker.XpStateSingle",
			"net.runelite.client.plugins.xptracker.XpPauseState", "com.goalxptracker.XpPauseState",
			"net.runelite.client.plugins.xptracker.XpPauseStateSingle", "com.goalxptracker.XpPauseStateSingle",
			"com.goalxptracker.CanvasSkills"})
		{
			Class<?> type = Class.forName(name);
			new ByteBuddy().redefine(type)
				.visit(MemberSubstitution.relaxed()
					.method(named("currentTimeMillis"))
					.replaceWith(FakeClock.class.getMethod("now"))
					.on(any()))
				.make()
				.load(type.getClassLoader(), ClassReloadingStrategy.fromInstalledAgent());
		}
		installed = true;
	}
}
