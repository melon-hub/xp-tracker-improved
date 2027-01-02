/*
 * Copyright (c) 2018, Jasper Ketelaar <Jasper0781@gmail.com>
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

import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import lombok.AccessLevel;
import lombok.Getter;
import net.runelite.api.Experience;
import net.runelite.api.MenuAction;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.FontManager;
import static net.runelite.client.ui.overlay.OverlayManager.OPTION_CONFIGURE;
import net.runelite.client.ui.overlay.OverlayPanel;
import net.runelite.client.ui.overlay.components.ComponentConstants;
import net.runelite.client.ui.overlay.components.ComponentOrientation;
import net.runelite.client.ui.overlay.components.ImageComponent;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.PanelComponent;
import net.runelite.client.ui.overlay.components.ProgressBarComponent;
import net.runelite.client.ui.overlay.components.SplitComponent;

class XpInfoBoxOverlay extends OverlayPanel
{
	private static final int BORDER_SIZE = 2;
	private static final int XP_AND_PROGRESS_BAR_GAP = 2;
	private static final int XP_AND_ICON_GAP = 4;
	private static final Rectangle XP_AND_ICON_COMPONENT_BORDER = new Rectangle(2, 1, 4, 0);

	private final PanelComponent iconXpSplitPanel = new PanelComponent();
	private final GoalXpTrackerPlugin plugin;
	private final XpTrackerConfig config;

	@Getter(AccessLevel.PACKAGE)
	private final Skill skill;
	private final SkillIconManager iconManager;
	private int widerBy;
	/** The size it had the frame before, as RuneLite does for its own background. */
	private Dimension size = new Dimension();

	XpInfoBoxOverlay(
		GoalXpTrackerPlugin plugin,
		XpTrackerConfig config,
		Skill skill,
		SkillIconManager iconManager)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		this.skill = skill;
		this.iconManager = iconManager;
		panelComponent.setGap(new Point(0, XP_AND_PROGRESS_BAR_GAP));
		iconXpSplitPanel.setBorder(XP_AND_ICON_COMPONENT_BORDER);
		iconXpSplitPanel.setBackgroundColor(null);
		addMenuEntry(MenuAction.RUNELITE_OVERLAY, OPTION_CONFIGURE, "XP Tracker Improved", e -> plugin.openSettings());
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		if (isStopped())
		{
			// The box stays in RuneLite's list, so it comes back in the same place.
			return null;
		}

		iconXpSplitPanel.getChildren().clear();

		//Setting the font to rs small font so that the overlay isn't huge
		graphics.setFont(FontManager.getRunescapeSmallFont());

		final XpSnapshotSingle snapshot = getSnapshot();

		final String leftStr = config.canvasStat1().getKey(snapshot);
		final String rightNum = config.canvasStat1().getValueFunc().apply(snapshot);

		final LineComponent xpLine = LineComponent.builder()
			.left(leftStr.isEmpty() ? "" : leftStr + ":")
			.right(rightNum)
			.build();

		final String bottomLeftStr = config.canvasStat2().getKey(snapshot);
		final String bottomRightNum = config.canvasStat2().getValueFunc().apply(snapshot);

		final LineComponent xpLineBottom = LineComponent.builder()
				.left(bottomLeftStr.isEmpty() ? "" : bottomLeftStr + ":")
				.right(bottomRightNum)
				.build();

		final SplitComponent xpSplit = SplitComponent.builder()
				.first(xpLine)
				.second(xpLineBottom)
				.orientation(ComponentOrientation.VERTICAL)
				.build();

		// With a level between the start and the goal, the bar's ends don't say which one you're on.
		final boolean showLevel = config.showCurrentLevel()
			&& snapshot.getStartLevel() < Experience.MAX_VIRT_LEVEL
			&& Experience.getXpForLevel(snapshot.getStartLevel() + 1) < snapshot.getEndGoalXp();
		final BufferedImage icon = iconManager.getSkillImage(skill);
		final ImageComponent imageComponent = showLevel
			? new LevelIcon(icon, Experience.getLevelForXp(snapshot.getEndGoalXp() - snapshot.getXpRemainingToGoal()))
			: new ImageComponent(icon);
		final SplitComponent iconXpSplit = SplitComponent.builder()
				.first(imageComponent)
				.second(xpSplit)
				.orientation(ComponentOrientation.HORIZONTAL)
				.gap(new Point(XP_AND_ICON_GAP, 0))
				.build();

		iconXpSplitPanel.getChildren().add(iconXpSplit);

		// Worked out in the same order as RuneLite's tracker. The snapshot's progress can be a hair off that, which is
		// enough to show another percentage or fill one pixel less.
		final double xpGoal = snapshot.getEndGoalXp() - snapshot.getStartGoalXp();
		double progress = (xpGoal - snapshot.getXpRemainingToGoal()) / xpGoal * 100;
		// The bar rounds to one decimal, so it would say 100% just before the target is reached.
		if (progress < 100 && progress > 99.9 && plugin.getTarget(skill) != null)
		{
			progress = 99.9;
		}

		final ProgressBarComponent progressBarComponent = new LevelMarkerBar(
			plugin.getBarColor(skill, snapshot.getSkillProgressToGoal() / 100),
			plugin.getEmptyBarColor(BarColor.EMPTY),
			plugin.getBoxColor(),
			progress,
			XpInfoBox.intermediateLevels(config, snapshot),
			String.valueOf(snapshot.getStartLevel()),
			snapshot.getEndGoalXp() == Experience.MAX_SKILL_XP
			? "200M"
			: XpInfoBox.isXpGoal(snapshot)
			? CanvasRow.goalLabel(snapshot.getEndGoalXp())
			: String.valueOf(snapshot.getEndLevel()));

		panelComponent.getChildren().add(iconXpSplitPanel);
		panelComponent.getChildren().add(progressBarComponent);

		final GameFrame frame = plugin.getGameFrame();
		final int border = BORDER_SIZE + getEdge();
		panelComponent.setBorder(new Rectangle(border, border, border, border));
		panelComponent.setPreferredSize(new Dimension(ComponentConstants.STANDARD_WIDTH + widerBy + 2 * getEdge(), 0));
		panelComponent.setBackgroundColor(frame == null ? ComponentConstants.STANDARD_BACKGROUND_COLOR : null);
		if (frame != null)
		{
			frame.draw(graphics, new Rectangle(size));
		}
		size = super.render(graphics);
		return size;
	}

	/**
	 * Leaves room after the text for the arrows in the settings preview.
	 */
	void leaveRoomAfterText(int width)
	{
		final Rectangle border = XP_AND_ICON_COMPONENT_BORDER;
		iconXpSplitPanel.setBorder(new Rectangle(border.x, border.y, border.width + width, border.height));
		widerBy = width;
	}

	/** The room between the game's frame and everything in it. */
	int getEdge()
	{
		return plugin.getGameFrame() == null ? 0 : GameFrame.EDGE;
	}

	/**
	 * The distance from the box's left edge to its text.
	 */
	int getTextLeft()
	{
		return BORDER_SIZE + getEdge() + XP_AND_ICON_COMPONENT_BORDER.x + iconManager.getSkillImage(skill).getWidth() + XP_AND_ICON_GAP;
	}

	/** RuneLite calls this right after drawing the box, while the mouse is on it. */
	@Override
	public void onMouseOver()
	{
		plugin.showDetails(skill);
	}

	boolean isStopped()
	{
		return plugin.isStopped(skill);
	}

	XpSnapshotSingle getSnapshot()
	{
		return plugin.getSkillSnapshot(skill);
	}

	@Override
	public String getName()
	{
		// RuneLite's XP Tracker uses the name without "Goal". A different one lets each box keep its own place.
		return "Goal" + super.getName() + skill.getName();
	}
}
