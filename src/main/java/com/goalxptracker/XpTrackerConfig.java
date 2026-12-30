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

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Units;

@ConfigGroup(GoalXpTrackerPlugin.CONFIG_GROUP)
public interface XpTrackerConfig extends Config
{
	String ACTIONS_HINT = "Actions stay blank for Attack, Strength, Defence, Ranged and Hitpoints.";
	String CANVAS_ACTIONS_HINT = "In One box and Slim bars, actions stay blank for Attack, Strength, Defence, Ranged and Hitpoints.";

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
		name = "Pausing and saving",
		description = "When a skill's time stops, and what's kept when you close RuneLite.",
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
		description = "One box puts all your skills together, with a full bar for the target you're training. Without one, the skill you're training gets it."
			+ "<br>Slim bars gives each skill its own thin bar."
			+ "<br>Classic looks like RuneLite's original, with a box for each skill you add or set a target for.",
		section = gameScreenSection
	)
	default CanvasBox canvasBox()
	{
		return CanvasBox.ONE_BOX;
	}

	@ConfigItem(
		position = 1,
		keyName = "skillsToShow",
		name = "Max targets shown",
		description = "The most targets One box and Slim bars show at once. 0 shows them all."
			+ "<br>If there are more, you'll see the ones you're training. Skills you added yourself always show too."
			+ "<br>With \"Show any skill you train\" on, those skills count as well.",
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
		position = 4,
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
		position = 5,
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
		position = 6,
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
		position = 7,
		keyName = "notifyTarget",
		name = "Notify at target",
		description = "By default, RuneLite only notifies you while you're in another window."
			+ "<br>To change that or the sound, tick this and click the cog next to it on RuneLite's settings page.",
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
		position = 12,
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

	@ConfigItem(
		position = 12,
		keyName = "logoutPausing",
		name = "Pause on logout",
		description = "With this off, the time you're logged out counts towards your XP/hr.",
		section = pausingSection
	)
	default boolean pauseOnLogout()
	{
		return true;
	}

	@ConfigItem(
		position = 13,
		keyName = "pauseSkillAfter",
		name = "Pause if idle for",
		description = "Pauses a skill after this many minutes without XP. 0 turns this off.",
		section = pausingSection
	)
	@Units(Units.MINUTES)
	default int pauseSkillAfter()
	{
		return 0;
	}

	@ConfigItem(
		position = 14,
		keyName = "resetSkillRateAfter",
		name = "Reset XP/hr if idle",
		description = "Starts a skill's XP/hr again after this many minutes without XP. Time logged out counts too. 0 turns this off.",
		section = pausingSection
	)
	@Units(Units.MINUTES)
	default int resetSkillRateAfter()
	{
		return 0;
	}

	@ConfigItem(
		position = 15,
		keyName = "idleAfter",
		name = "Show as idle after",
		description = "Greys out a skill in One box and Slim bars and moves it down after this many minutes without XP. 0 turns this off."
			+ "<br>Its time keeps running. To stop that too, use Pause if idle for.",
		section = pausingSection
	)
	@Units(Units.MINUTES)
	default int idleAfter()
	{
		return 3;
	}

	@ConfigItem(
		position = 16,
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
		position = 17,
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
