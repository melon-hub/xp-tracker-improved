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

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import lombok.Value;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.util.QuantityFormatter;

/**
 * One skill in the canvas box, and the text made from its numbers.
 */
@Value
class CanvasRow
{
	Skill skill;
	int xp;
	int startXp;
	int goalXp;
	/** Whether it has a target or an in-game goal. Without one it counts to the next level. */
	boolean goal;
	boolean reached;
	boolean paused;
	/** Milliseconds without XP, or 0 until that's long enough to count as idle. */
	long idle;
	/** Whether it's only shown because the player logged in, and hasn't been trained since. */
	boolean waiting;
	int xpPerHour;
	int sessionXpPerHour;
	int xpGained;
	/** Integer.MAX_VALUE when it's unknown. */
	int actionsLeft;
	int actionsDone;
	/** Integer.MAX_VALUE when it's unknown. */
	int actionsPerHour;
	/** Above 0 when the actions are laps of an Agility course. */
	double lapXp;
	/** The time left is worked out from these two, because XP/hr is rounded. */
	int rateXp;
	long rateSeconds;

	static CanvasRow of(Skill skill, XpSnapshotSingle snapshot, boolean target, Target passed, boolean paused, long idle, boolean waiting)
	{
		final int xp = snapshot.getEndGoalXp() - snapshot.getXpRemainingToGoal();
		int start = snapshot.getStartGoalXp();
		int end = snapshot.getEndGoalXp();
		final int level = Experience.getLevelForXp(xp);
		final int nextLevelXp = level < Experience.MAX_VIRT_LEVEL ? Experience.getXpForLevel(level + 1) : Experience.MAX_SKILL_XP;
		int actionsLeft = snapshot.getActionsRemainingToGoal();
		if (end <= 0 || !target && xp > end)
		{
			// The tracker has no goal until the first XP drop, or after one was passed while logged out. Count to the next level until then.
			actionsLeft = Integer.MAX_VALUE;
			start = Experience.getXpForLevel(level);
			end = nextLevelXp;
		}
		final boolean goal = target || end != nextLevelXp || start != Experience.getXpForLevel(level);
		final boolean showPassed = passed != null && !target;
		return new CanvasRow(skill, xp,
			showPassed ? passed.getStartXp() : start, showPassed ? passed.getEndXp() : end,
			goal || showPassed, showPassed || target && xp >= end, paused, idle, waiting,
			snapshot.getXpPerHour(), snapshot.getSessionXpPerHour(), snapshot.getXpGainedInSession(), actionsLeft,
			snapshot.getActionsInSession(), snapshot.getActionsPerHour(), snapshot.getLapXp(),
			snapshot.getRateXp(), snapshot.getRateSeconds());
	}

	int getLevel()
	{
		return Experience.getLevelForXp(xp);
	}

	int getStartLevel()
	{
		return Experience.getLevelForXp(startXp);
	}

	/** Whether there's a level between the start and the goal. The bar's ends don't say which level you're on then. */
	boolean isLevelBetween()
	{
		return getStartLevel() < Experience.MAX_VIRT_LEVEL && Experience.getXpForLevel(getStartLevel() + 1) < goalXp;
	}

	double getProgress()
	{
		return goalXp <= startXp ? 0 : Math.max(0, Math.min(1, (double) (xp - startXp) / (goalXp - startXp)));
	}

	/** Rounded down, so it never says 100% early. */
	String getPercent()
	{
		// Whole numbers, because 57 of 100 comes out as 56% with doubles.
		final long thousandths = goalXp <= startXp ? 0 : Math.max(0, Math.min(1000, 1000L * (xp - startXp) / (goalXp - startXp)));
		// Below 10% it has a decimal, or a long goal would say 0% for hours.
		return thousandths / 10 + (thousandths > 0 && thousandths < 100 ? "." + thousandths % 10 : "") + "%";
	}

	String getGoalLabel()
	{
		return goalLabel(goalXp);
	}

	static String goalLabel(int goalXp)
	{
		if (goalXp >= Experience.MAX_SKILL_XP)
		{
			return "200M";
		}
		if (isLevel(goalXp))
		{
			return String.valueOf(Experience.getLevelForXp(goalXp));
		}
		if (goalXp < 10_000)
		{
			return String.valueOf(goalXp);
		}
		// Three digits at most, such as "2.5M", "13M" or "750K", to fit in a slim bar.
		final boolean millions = goalXp >= 1_000_000;
		return new BigDecimal(goalXp).round(new MathContext(3, RoundingMode.DOWN)).movePointLeft(millions ? 6 : 3)
			.stripTrailingZeros().toPlainString() + (millions ? "M" : "K");
	}

	/** The whole number when the label had to shorten it. */
	private String exactGoal()
	{
		final boolean cut = new BigDecimal(goalXp).round(new MathContext(3, RoundingMode.DOWN)).intValue() != goalXp;
		return cut ? QuantityFormatter.formatNumber(goalXp) : getGoalLabel();
	}

	static boolean isLevel(int goalXp)
	{
		return goalXp < Experience.MAX_SKILL_XP && Experience.getXpForLevel(Experience.getLevelForXp(goalXp)) == goalXp;
	}

	boolean isResting()
	{
		return !reached && (paused || waiting || idle > 0);
	}

	/** Says it's reached, paused or idle, or gives its XP/hr. */
	String getStatus()
	{
		if (reached)
		{
			return getGoalLabel() + " reached!";
		}
		if (paused)
		{
			return "Paused";
		}
		if (idle > 0 && !waiting)
		{
			final long minutes = idle / 60_000;
			return "Idle " + (minutes < 60 ? minutes + "m" : minutes / 60 + "h");
		}
		return getStat(XpPanelLabel.XP_HOUR, true);
	}

	/**
	 * A stat for the canvas box, or an empty string when it's unknown.
	 *
	 * @param words whether to say what the number is, or leave that out to save room
	 */
	String getStat(XpPanelLabel stat, boolean words)
	{
		// XP per hit varies too much to count actions, so RuneLite's side panel leaves these out for combat skills too.
		if (stat.isActions() && (XpInfoBox.isCombatSkill(skill) || actionsDone == 0 && stat != XpPanelLabel.ACTIONS_LEFT
			|| (stat == XpPanelLabel.ACTIONS_LEFT ? actionsLeft : stat == XpPanelLabel.ACTIONS_HOUR ? actionsPerHour : 0) == Integer.MAX_VALUE))
		{
			return "";
		}
		switch (stat)
		{
			case TIME_TO_LEVEL:
				return getTimeLeft();
			case XP_GAINED:
				return "+" + amount(xpGained) + (words ? " XP" : "");
			case XP_HOUR:
				return amount(xpPerHour) + "/hr";
			case SESSION_HOUR:
				// Always with a word, or it looks the same as XP/hr beside it
				return words ? amount(sessionXpPerHour) + "/hr avg" : "avg " + amount(sessionXpPerHour);
			case XP_LEFT:
				return amount(goalXp - xp) + (words ? " left" : "");
			case ACTIONS_LEFT:
				return amount(actionsLeft) + (words ? unit(actionsLeft) : "") + (isLaps() ? " left" : "");
			case ACTIONS_HOUR:
				return amount(actionsPerHour) + (words ? unit(actionsPerHour) : "") + "/hr";
			case ACTIONS_DONE:
				return amount(actionsDone) + (words ? " done" : "");
			default:
				return "";
		}
	}

	boolean isLaps()
	{
		return lapXp > 0;
	}

	private String unit(int amount)
	{
		return !isLaps() ? " acts" : amount == 1 ? " lap" : " laps";
	}

	/** Whether the status goes in place of the first stat, because it has reached its target, is paused or is idle. */
	boolean hasStatus()
	{
		return reached || paused || idle > 0 && !waiting;
	}

	/** The first stat, or the status. */
	String getFirst(XpPanelLabel stat, boolean words)
	{
		return hasStatus() ? getStatus() : getStat(stat, words);
	}

	String getTimeLeft()
	{
		return timeTo(goalXp);
	}

	private String timeTo(int goal)
	{
		if (rateXp <= 0)
		{
			return "\u221e";
		}
		final long seconds = Math.max(0, goal - xp) * rateSeconds / rateXp;
		final long minutes = seconds / 60;
		final long hours = minutes / 60;
		final long days = hours / 24;
		if (days >= 100)
		{
			return days + "d";
		}
		if (days > 0)
		{
			return days + "d " + hours % 24 + "h";
		}
		if (hours > 0)
		{
			return String.format("%dh %02dm", hours, minutes % 60);
		}
		return minutes >= 10 ? minutes + "m" : String.format("%dm %02ds", minutes, seconds % 60);
	}

	/** Shorter than RuneLite's above a million, to fit beside the time. Rounded down. */
	static String amount(int xp)
	{
		if (xp < 10_000)
		{
			return String.valueOf(xp);
		}
		return xp < 1_000_000
			? new BigDecimal(xp / 100).movePointLeft(1).stripTrailingZeros().toPlainString() + "K"
			: new BigDecimal(xp / 10_000).movePointLeft(2).stripTrailingZeros().toPlainString() + "M";
	}

	/** The hover's lines, as label and value. Actions per hour and actions done are only included when they're picked for the canvas. */
	List<String[]> getDetails(XpTrackerConfig config)
	{
		final List<String[]> lines = new ArrayList<>();
		final int nextLevel = getLevel() + 1;
		final boolean levelFirst = nextLevel <= Experience.MAX_VIRT_LEVEL && Experience.getXpForLevel(nextLevel) < goalXp;
		if (!reached)
		{
			if (levelFirst)
			{
				lines.add(new String[]{"Level " + nextLevel + " in", timeTo(Experience.getXpForLevel(nextLevel))});
			}
			lines.add(new String[]{(isLevel(goalXp) ? "Level " + getGoalLabel() : exactGoal() + " XP") + " in", getTimeLeft()});
			lines.add(new String[]{"XP left", QuantityFormatter.formatNumber(goalXp - xp)});
		}
		lines.add(new String[]{"XP gained", QuantityFormatter.formatNumber(xpGained)});
		lines.add(new String[]{"XP/hr", QuantityFormatter.formatNumber(xpPerHour)});
		lines.add(new String[]{"Session XP/hr", QuantityFormatter.formatNumber(sessionXpPerHour)});
		if (!reached && actionsLeft != Integer.MAX_VALUE && !XpInfoBox.isCombatSkill(skill))
		{
			if (levelFirst && isLaps())
			{
				lines.add(new String[]{"Laps to " + nextLevel, QuantityFormatter.formatNumber(AgilityLaps.count(Experience.getXpForLevel(nextLevel) - xp, lapXp))});
			}
			lines.add(new String[]{!isLaps() ? "Actions left" : levelFirst ? "Laps to " + getGoalLabel() : "Laps left", QuantityFormatter.formatNumber(actionsLeft)});
		}
		for (XpPanelLabel stat : new XpPanelLabel[]{XpPanelLabel.ACTIONS_HOUR, XpPanelLabel.ACTIONS_DONE})
		{
			if ((config.canvasStat1() == stat || config.canvasStat2() == stat) && !getStat(stat, false).isEmpty())
			{
				lines.add(new String[]{XpPanelLabel.inLaps(stat.getName(), isLaps()), QuantityFormatter.formatNumber(stat == XpPanelLabel.ACTIONS_HOUR ? actionsPerHour : actionsDone)});
			}
		}
		return lines;
	}
}
