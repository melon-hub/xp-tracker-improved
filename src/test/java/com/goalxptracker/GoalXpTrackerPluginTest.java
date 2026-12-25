package com.goalxptracker;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/**
 * Starts RuneLite with the plugin loaded: ./gradlew run
 */
public class GoalXpTrackerPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(GoalXpTrackerPlugin.class);
		RuneLite.main(args);
	}
}
