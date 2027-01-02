/*
 * Copyright (c) 2018, Levi <me@levischuck.com>
 * Copyright (c) 2020, Anthony <https://github.com/while-loop>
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

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Units;

@ConfigGroup(GoalXpTrackerPlugin.CONFIG_GROUP)
public interface XpTrackerConfig extends Config
{
	String ACTIONS_HINT = "Actions stay blank for Attack, Strength, Defence, Ranged and Hitpoints.<br>On an Agility course, you'll see laps instead.";
	String CANVAS_ACTIONS_HINT = "In One box and Slim bars, actions stay blank for Attack, Strength, Defence, Ranged and Hitpoints."
		+ "<br>On an Agility course, you'll see laps instead.";

	@ConfigSection(
		name = "Canvas",
		description = "What shows on the game screen.",
		position = 0
	)
	String gameScreenSection = "gameScreen";

	@ConfigSection(
		name = "Side panel",
		description = "What each skill shows in the side panel.",
		position = 1
	)
	String sidePanelSection = "sidePanel";

	@ConfigSection(
		name = "Progress bars",
		description = "To give one skill its own colour, hover over it in the side panel and click the cog.",
		position = 2,
		closedByDefault = true
	)
	String barSection = "bars";

	@ConfigSection(
		name = "Idle and logout",
		description = "When a skill goes idle or leaves the canvas, when its time stops, and what's kept when you close RuneLite.",
		position = 3,
		closedByDefault = true
	)
	String pausingSection = "pausing";

	@ConfigItem(
		position = -1,
		keyName = "openVisualSettings",
		name = "<html>Open visual settings<br><font color=#a5a5a5>Click the box for a live preview</font>",
		description = "Opens the Settings tab in the side panel, whether the box is ticked or not."
	)
	default boolean openVisualSettings()
	{
		return false;
	}

	@ConfigItem(
		position = 0,
		keyName = "canvasBox",
		name = "Box style",
		description = "How your skills look on the canvas."
			+ "<br>One box: all together, with a full bar for the target you're training."
			+ "<br>Slim bars: a thin bar for each skill."
			+ "<br>Classic: RuneLite's original, a box for each skill.",
		section = gameScreenSection
	)
	default CanvasBox canvasBox()
	{
		return CanvasBox.ONE_BOX;
	}

	@ConfigItem(
		position = 1,
		keyName = "skillsToShow",
		name = "<html>Max skills shown<br><font color=#a5a5a5>0 = all</font>",
		description = "The most skills One box and Slim bars show at once. The ones you're training come first.",
		section = gameScreenSection
	)
	default int skillsToShow()
	{
		return 0;
	}

	@ConfigItem(
		position = 2,
		keyName = "showTrainedSkills",
		name = "Show any skill you train",
		description = "One box and Slim bars also show skills you're training that don't have a target."
			+ "<br>With this off, they only show skills you set a target for or add to the canvas.",
		section = gameScreenSection
	)
	default boolean showTrainedSkills()
	{
		return false;
	}

	@ConfigItem(
		position = 3,
		keyName = "hideCombatSkills",
		name = "Hide combat skills",
		description = "Combat skills don't show up when you train them."
			+ "<br>You'll still see any you add or set a target for.",
		section = gameScreenSection
	)
	default boolean hideCombatSkills()
	{
		return false;
	}

	@ConfigItem(
		position = 4,
		keyName = "currentLevelOnIcon",
		name = "Show current level",
		description = "Shows your current level in yellow. One box and Classic only show it if the bar covers more than one level.",
		section = gameScreenSection
	)
	default boolean showCurrentLevel()
	{
		return true;
	}

	@ConfigItem(
		position = 5,
		keyName = "matchResourcePack",
		name = "Match resource pack",
		description = "Draws your canvas boxes with your resource pack's artwork."
			+ "<br>Without a pack, nothing changes.",
		section = gameScreenSection
	)
	default boolean matchResourcePack()
	{
		return true;
	}

	@ConfigItem(
		position = 6,
		keyName = "canvasStat1",
		name = "First stat",
		description = CANVAS_ACTIONS_HINT,
		section = gameScreenSection
	)
	default XpPanelLabel canvasStat1()
	{
		return XpPanelLabel.XP_HOUR;
	}

	@ConfigItem(
		position = 7,
		keyName = "canvasStat2",
		name = "Second stat",
		description = CANVAS_ACTIONS_HINT,
		section = gameScreenSection
	)
	default XpPanelLabel canvasStat2()
	{
		return XpPanelLabel.TIME_TO_LEVEL;
	}

	@ConfigItem(
		position = 8,
		keyName = "skillTabOverlayMenuOptions",
		name = "Skills tab: Add to canvas",
		description = "Adds an option to show or hide a skill on the canvas when you right-click it in the skills tab."
			+ "<br>With this off, setting a target doesn't add a Classic box.",
		section = gameScreenSection
	)
	default boolean skillTabOverlayMenuOptions()
	{
		return true;
	}

	@ConfigItem(
		position = 9,
		keyName = "notifyTarget",
		name = "Notify at target",
		description = "Sends a RuneLite notification when you reach a target."
			+ "<br>By default you only get it while you're in another window. To change that or the sound, click the cog next to it on RuneLite's settings page.",
		section = gameScreenSection
	)
	default Notification notifyTarget()
	{
		return Notification.OFF;
	}

	@ConfigItem(
		position = 4,
		keyName = "xpPanelLabel1",
		name = "Top left",
		description = ACTIONS_HINT,
		section = sidePanelSection
	)
	default XpPanelLabel xpPanelLabel1()
	{
		return XpPanelLabel.XP_GAINED;
	}

	@ConfigItem(
		position = 5,
		keyName = "xpPanelLabel2",
		name = "Top right",
		description = ACTIONS_HINT,
		section = sidePanelSection
	)
	default XpPanelLabel xpPanelLabel2()
	{
		return XpPanelLabel.XP_LEFT;
	}

	@ConfigItem(
		position = 6,
		keyName = "xpPanelLabel3",
		name = "Bottom left",
		description = ACTIONS_HINT,
		section = sidePanelSection
	)
	default XpPanelLabel xpPanelLabel3()
	{
		return XpPanelLabel.XP_HOUR;
	}

	@ConfigItem(
		position = 7,
		keyName = "xpPanelLabel4",
		name = "Bottom right",
		description = ACTIONS_HINT,
		section = sidePanelSection
	)
	default XpPanelLabel xpPanelLabel4()
	{
		return XpPanelLabel.TIME_TO_LEVEL;
	}

	@ConfigItem(
		position = 8,
		keyName = "progressBarLabel",
		name = "Bar text",
		description = "",
		section = sidePanelSection
	)
	default XpProgressBarLabel progressBarLabel()
	{
		return XpProgressBarLabel.PERCENTAGE;
	}

	@ConfigItem(
		position = 9,
		keyName = "prioritizeRecentXpSkills",
		name = "Recently trained on top",
		description = "Moves a skill to the top of the side panel when you start training it, or start again after it's been idle."
			+ "<br>After that you can still drag it where you want.",
		section = sidePanelSection
	)
	default boolean prioritizeRecentXpSkills()
	{
		return false;
	}

	@ConfigItem(
		position = 13,
		keyName = "intermediateLevelMarkers",
		name = "Level markers",
		description = "Marks the levels along the bar, or as many as fit.",
		section = barSection
	)
	default boolean showIntermediateLevels()
	{
		return true;
	}

	@ConfigItem(
		position = 11,
		keyName = "defaultBarColor",
		name = "Default colour",
		description = "For every skill you haven't picked a colour for."
			+ "<br>RuneLite's has one colour for each skill. The others change as the bar fills."
			+ "<br>The Settings tab in the side panel shows what they look like.",
		section = barSection
	)
	default DefaultBarColor defaultBarColor()
	{
		return DefaultBarColor.RUNELITE;
	}

	/** Starts as a colour and not as nothing picked, because RuneLite's page saves black when its colour picker is opened and closed. */
	@Alpha
	@ConfigItem(
		position = 12,
		keyName = "emptyBarColor",
		name = "Empty bar colour",
		description = "The part of the bar you haven't filled yet. Lower the opacity to see through it.",
		section = barSection
	)
	default Color emptyBarColor()
	{
		return BarColor.EMPTY_START;
	}

	@ConfigItem(
		position = 12,
		keyName = "idleAfter",
		name = "<html>Show as idle after<br><font color=#a5a5a5>0 = off</font>",
		description = "Turns a skill grey and moves it down when you haven't gained XP for this many minutes. Only in One box and Slim bars.",
		section = pausingSection
	)
	@Units(Units.MINUTES)
	default int idleAfter()
	{
		return 3;
	}

	@ConfigItem(
		position = 13,
		keyName = "hideAfter",
		name = "<html>Hide if idle for<br><font color=#a5a5a5>0 = off</font>",
		description = "Takes a skill off the canvas when you haven't gained XP for this many minutes."
			+ "<br>It comes back when you train it, and you keep its target.",
		section = pausingSection
	)
	@Units(Units.MINUTES)
	default int hideAfter()
	{
		return 10;
	}

	@ConfigItem(
		position = 14,
		keyName = "pauseSkillAfter",
		name = "<html>Pause if idle for<br><font color=#a5a5a5>0 = off</font>",
		description = "Pauses a skill after this many minutes without XP.",
		section = pausingSection
	)
	@Units(Units.MINUTES)
	default int pauseSkillAfter()
	{
		return 0;
	}

	@ConfigItem(
		position = 15,
		keyName = "resetSkillRateAfter",
		name = "<html>Reset XP/hr if idle<br><font color=#a5a5a5>0 = off</font>",
		description = "Starts a skill's XP/hr again when you come back after this many minutes without XP, including time logged out."
			+ "<br>It doesn't do this for Farming or bird houses, because the wait is part of those.",
		section = pausingSection
	)
	@Units(Units.MINUTES)
	default int resetSkillRateAfter()
	{
		return 10;
	}

	@ConfigItem(
		position = 16,
		keyName = "logoutPausing",
		name = "Pause on logout",
		description = "Stops the clock while you're logged out, so your XP/hr doesn't drop.",
		section = pausingSection
	)
	default boolean pauseOnLogout()
	{
		return true;
	}

	@ConfigItem(
		position = 17,
		keyName = "saveState",
		name = "Save between sessions",
		description = "Keeps your XP gained and XP/hr when you close RuneLite."
			+ "<br>Playing with this off clears what was saved before.",
		section = pausingSection
	)
	default boolean saveState()
	{
		return true;
	}

	@ConfigItem(
		position = 18,
		keyName = "hideMaxed",
		name = "Don't track level 99 skills",
		description = "Leaves out skills that are level 99 or higher, unless you've set a target for them.",
		section = pausingSection
	)
	default boolean hideMaxed()
	{
		return false;
	}


}
