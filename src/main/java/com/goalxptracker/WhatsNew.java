/*
 * Copyright (c) 2026, melon-hub
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *
 * * Redistributions of source code must retain the above copyright notice, this
 *   list of conditions and the following disclaimer.
 *
 * * Redistributions in binary form must reproduce the above copyright notice,
 *   this list of conditions and the following disclaimer in the documentation
 *   and/or other materials provided with the distribution.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
 * DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
 * SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
 * OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
 * OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.goalxptracker;

import java.awt.Color;
import javax.inject.Inject;
import javax.inject.Singleton;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.Text;

/** One line in the chat the first time you log in after an update, saying what changed. */
@Singleton
class WhatsNew
{
	/** The version LINE is about. An update with only small fixes leaves both alone, so whoever skipped this one still gets its line. */
	static final String VERSION = "1.2.3";

	/** What a player can do now, in one sentence. */
	static final String LINE = "Skill icons match your resource pack, you can hide combat skills, plus various fixes.";

	/** The version whose line somebody had last, saved in their RuneLite profile. It's no setting, so nobody sees it. */
	static final String SEEN = "whatsNewSeen";

	private static final Color ORANGE = new Color(0xef6b15), DARK_ORANGE = new Color(0x9c3e00);

	@Inject
	private Client client;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ChatMessageManager chatMessageManager;

	private boolean checked, said;

	/**
	 * Called when the plugin starts or the RuneLite profile changes, which has its own saved version. 1.2.3 is the first that saves one.
	 *
	 * @param usedBefore whether an earlier version saved something in this profile. Otherwise it's a new install
	 */
	void start(boolean usedBefore)
	{
		checked = false;
		if (configManager.getConfiguration(GoalXpTrackerPlugin.CONFIG_GROUP, SEEN) == null)
		{
			configManager.setConfiguration(GoalXpTrackerPlugin.CONFIG_GROUP, SEEN, usedBefore ? "1.2.2" : VERSION);
		}
	}

	/** On every game tick, because those only come while you're logged in. It looks once. */
	void loggedIn()
	{
		loggedIn(VERSION, LINE);
	}

	void loggedIn(String version, String line)
	{
		if (checked)
		{
			return;
		}
		checked = true;
		String seen = configManager.getConfiguration(GoalXpTrackerPlugin.CONFIG_GROUP, SEEN);
		if (seen == null || !isNewer(version, seen))
		{
			return;
		}
		configManager.setConfiguration(GoalXpTrackerPlugin.CONFIG_GROUP, SEEN, version);
		if (!said)
		{
			said = true;
			boolean seeThrough = client.isResized() && client.getVarbitValue(VarbitID.CHATBOX_TRANSPARENCY) == 1;
			chatMessageManager.queue(QueuedMessage.builder().type(ChatMessageType.GAMEMESSAGE)
				.runeLiteFormattedMessage(ColorUtil.wrapWithColorTag(Text.escapeJagex("XP Tracker Improved " + version + ": " + line), seeThrough ? ORANGE : DARK_ORANGE))
				.build());
		}
	}

	/** 1.10 is newer than 1.9, and going back to an older one isn't news. */
	private static boolean isNewer(String version, String than)
	{
		String[] a = version.split("\\."), b = than.split("\\.");
		for (int i = 0; i < Math.max(a.length, b.length); i++)
		{
			int difference = (i < a.length ? Integer.parseInt(a[i]) : 0) - (i < b.length ? Integer.parseInt(b[i]) : 0);
			if (difference != 0)
			{
				return difference > 0;
			}
		}
		return false;
	}
}
