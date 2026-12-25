/*
 * Copyright (c) 2026, melon-hub
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * 1. Redistributions of source code must retain the above copyright notice, this
 *    list of conditions and the following disclaimer.
 * 2. Redistributions in binary form must reproduce the above copyright notice,
 *    this list of conditions and the following disclaimer in the documentation
 *    and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.goalxptracker;

import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.xptracker.XpTrackerPlugin;

/**
 * Checks whether RuneLite's own XP Tracker adds the same canvas option to skills. Players are only told to turn that option
 * off, because XP Globes, Agility and others get their numbers from that plugin.
 */
@Singleton
class OriginalTrackerWarning
{
	static final String ORIGINAL_CONFIG_GROUP = "xpTracker";
	// Both trackers use this key. It's on unless it's been unticked.
	static final String CANVAS_OPTION = "skillTabOverlayMenuOptions";

	@Inject
	private PluginManager pluginManager;

	@Inject
	private ConfigManager configManager;

	private boolean isOriginalOn()
	{
		for (Plugin plugin : pluginManager.getPlugins())
		{
			if (plugin instanceof XpTrackerPlugin)
			{
				return pluginManager.isPluginActive(plugin);
			}
		}
		return false;
	}

	boolean isOptionDoubled()
	{
		return isOriginalOn()
			&& isCanvasOptionOn(ORIGINAL_CONFIG_GROUP)
			&& isCanvasOptionOn(GoalXpTrackerPlugin.CONFIG_GROUP);
	}

	private boolean isCanvasOptionOn(String configGroup)
	{
		return !"false".equals(configManager.getConfiguration(configGroup, CANVAS_OPTION));
	}
}
