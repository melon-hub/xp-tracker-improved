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

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.MenuAction;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import static net.runelite.client.ui.overlay.OverlayManager.OPTION_CONFIGURE;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.components.BackgroundComponent;
import net.runelite.client.ui.overlay.components.LineComponent;
import net.runelite.client.ui.overlay.components.PanelComponent;
import net.runelite.client.ui.overlay.components.TextComponent;
import net.runelite.client.ui.overlay.components.TitleComponent;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;

/**
 * The One box and Slim bars styles. Hovering a skill shows the rest of its numbers.
 */
class CanvasBoxOverlay extends Overlay
{
	/** Darker than RuneLite's, and with an edge, or the end of the bar is lost against the box. */
	static final Color EMPTY_BAR = BarColor.EMPTY_START;
	/** Below this, a line in the bar's own colour is hard to see in the empty part. */
	private static final double MIN_LINE_CONTRAST = 1.5;
	private static final Color BAR_EDGE = new Color(18, 16, 13);
	private static final Color RESTING_BAR = new Color(95, 90, 84);
	private static final Color REACHED_BAR = new Color(150, 115, 0);
	private static final Color QUIET = new Color(190, 190, 190);
	private static final Color REACHED = new Color(255, 200, 0);
	private static final float RESTING_ICON = 0.45f;
	/** The height of a number in RuneScape's small font, above its baseline. */
	private static final int NUMBER_HEIGHT = 10;
	private static final int TEXT_GAP = 4;

	private static final int BOX_WIDTH = 152;
	private static final int BOX_PADDING = 3;
	private static final int BOX_LEFT = 34;
	private static final int BOX_ICON = 17;
	private static final int FULL_HEIGHT = 36;
	private static final int SMALL_HEIGHT = 17;

	private static final int SLIM_WIDTH = 176;
	private static final int SLIM_HEIGHT = 25;
	private static final int SLIM_LEFT = 22;
	private static final int SLIM_GAP = 9;

	private static final int DETAILS_WIDTH = 150;
	/** Skills with XP within this many milliseconds of each other are being trained together. */
	private static final int TRAINED_TOGETHER = 60_000;

	private final GoalXpTrackerPlugin plugin;
	private final XpTrackerConfig config;
	private final Client client;
	private final SkillIconManager iconManager;
	private final TooltipManager tooltipManager;

	/** The skills drawn last, and the y each one ends at, to find the one under the mouse. */
	private List<CanvasRow> drawn = new ArrayList<>();
	private final List<Integer> bottoms = new ArrayList<>();
	private final PanelComponent details = new PanelComponent();
	/** The skills One box last gave the full bar. */
	private Set<Skill> fullBars = Set.of();
	private Skill menuSkill;
	private String menuSetTarget;
	private boolean menuPause;
	/** Where the top skill's two stats are, so the settings preview can make them clickable. An empty stat has no width. */
	@Getter(AccessLevel.PACKAGE)
	private final Rectangle[] statSpots = {new Rectangle(), new Rectangle()};
	/** The space the top skill's two stats can take up. */
	@Getter(AccessLevel.PACKAGE)
	private Rectangle statRoom = new Rectangle();
	private int afterStat;
	/** Null for RuneLite's background. */
	private GameFrame frame;
	/** The room between the frame and everything in it. */
	private int edge;
	/** For text that's less important. */
	private Color quiet = QUIET;

	CanvasBoxOverlay(GoalXpTrackerPlugin plugin, XpTrackerConfig config, Client client, SkillIconManager iconManager, TooltipManager tooltipManager)
	{
		super(plugin);
		this.plugin = plugin;
		this.config = config;
		this.client = client;
		this.iconManager = iconManager;
		this.tooltipManager = tooltipManager;
		setPosition(OverlayPosition.TOP_LEFT);
		addMenuEntry(MenuAction.RUNELITE_OVERLAY, OPTION_CONFIGURE, "XP Tracker Improved", e -> plugin.openSettings());
	}

	/** Leaves room after each stat for the arrows in the settings preview. */
	void leaveRoomAfterStats(int width)
	{
		afterStat = width;
	}

	List<CanvasRow> getRows()
	{
		return plugin.getCanvasRows();
	}

	/** The skills to show, from top to bottom. */
	List<CanvasRow> fit(List<CanvasRow> rows)
	{
		return plugin.fitCanvasRows(rows);
	}

	@Override
	public Dimension render(Graphics2D graphics)
	{
		return render(graphics, config.canvasBox());
	}

	Dimension render(Graphics2D graphics, CanvasBox look)
	{
		bottoms.clear();
		// Classic draws nothing here. It doesn't call fit() with an empty list, because that would forget the order of the other two styles.
		drawn = look == CanvasBox.CLASSIC ? new ArrayList<>() : fit(getRows());
		if (drawn.isEmpty())
		{
			return null;
		}

		frame = plugin.getGameFrame();
		edge = frame == null ? 0 : GameFrame.EDGE;
		quiet = frame != null && frame.isLight() ? Color.WHITE : QUIET;
		graphics.setFont(FontManager.getRunescapeSmallFont());
		graphics.translate(edge, edge);
		final Dimension size = look == CanvasBox.SLIM_BARS ? drawSlimBars(graphics) : drawOneBox(graphics);
		graphics.translate(-edge, -edge);
		return new Dimension(size.width + 2 * edge, size.height + 2 * edge);
	}

	private Dimension drawOneBox(Graphics2D graphics)
	{
		final Set<Skill> full = pickFullBars();
		int y = BOX_PADDING;
		for (CanvasRow row : drawn)
		{
			y += full.contains(row.getSkill()) ? FULL_HEIGHT : SMALL_HEIGHT;
			bottoms.add(y);
		}
		final Dimension size = new Dimension(BOX_WIDTH + 2 * afterStat, y + 1);
		drawBackground(graphics, 0, size);

		y = BOX_PADDING;
		for (int i = 0; i < drawn.size(); i++)
		{
			final CanvasRow row = drawn.get(i);
			if (full.contains(row.getSkill()))
			{
				drawFull(graphics, row, y);
			}
			else
			{
				drawSmall(graphics, row, y);
			}
			y = bottoms.get(i);
		}
		return size;
	}

	/**
	 * Which skills get the full bar: the goals trained last, or else one skill. It goes by the newest XP and not by the time
	 * since then, so the box keeps its size when training stops.
	 */
	private Set<Skill> pickFullBars()
	{
		final List<CanvasRow> trained = drawn.stream().filter(row -> !row.isPaused() && !row.isWaiting() && row.getXpGained() > 0).collect(Collectors.toList());
		if (!trained.isEmpty())
		{
			final long newest = trained.stream().mapToLong(this::getIdle).min().getAsLong();
			trained.removeIf(row -> !row.isReached() && getIdle(row) - newest > TRAINED_TOGETHER);
			fullBars = trained.stream().filter(CanvasRow::isGoal).map(CanvasRow::getSkill).collect(Collectors.toSet());
			if (fullBars.isEmpty())
			{
				// Hitpoints only gets it when it's the only skill being trained, because it gains XP alongside other combat skills.
				fullBars = Set.of(trained.stream().map(CanvasRow::getSkill).filter(skill -> skill != Skill.HITPOINTS).findFirst().orElse(Skill.HITPOINTS));
			}
		}
		else if (drawn.stream().noneMatch(row -> fullBars.contains(row.getSkill())))
		{
			fullBars = Set.of(drawn.stream().filter(CanvasRow::isGoal).findFirst().orElse(drawn.get(0)).getSkill());
		}
		return fullBars;
	}

	long getIdle(CanvasRow row)
	{
		return plugin.getIdle(row.getSkill());
	}

	private void drawFull(Graphics2D graphics, CanvasRow row, int y)
	{
		final int right = BOX_WIDTH + 2 * afterStat - BOX_PADDING - 2;

		drawIcon(graphics, row, false, BOX_ICON, y + FULL_HEIGHT / 2 - 1);
		if (config.showCurrentLevel() && row.isLevelBetween())
		{
			final TextComponent level = new TextComponent();
			level.setText(String.valueOf(row.getLevel()));
			level.setColor(Color.YELLOW);
			// The outline keeps the level readable on yellow skill icons.
			level.setOutline(true);
			level.setPosition(new Point(BOX_PADDING + 1, y + NUMBER_HEIGHT + 2));
			level.render(graphics);
		}

		final String[] stats = stats(graphics.getFontMetrics(), row, right - BOX_LEFT - TEXT_GAP - 2 * afterStat);
		drawStats(graphics, row, stats, BOX_LEFT, right - afterStat, y + 13, quiet);
		noteRoom(row, BOX_LEFT, right, y + 13);

		final Rectangle bar = new Rectangle(BOX_LEFT, y + 17, right - BOX_LEFT, 14);
		final Color barColor = barColor(row);
		drawBar(graphics, row, bar, barColor);
		final Color emptyBar = BarColor.over(plugin.getEmptyBarColor(EMPTY_BAR), plugin.getBoxColor());
		drawLevelLines(graphics, row, bar, BarColor.line(EMPTY_BAR, barColor), BarColor.lineAhead(barColor, emptyBar));
		final Color color = row.isResting() ? QUIET : Color.WHITE;
		final int baseline = bar.y + 13;
		draw(graphics, String.valueOf(row.getStartLevel()), bar.x + 3, baseline, color);
		draw(graphics, row.getPercent(), bar.x + bar.width / 2 - graphics.getFontMetrics().stringWidth(row.getPercent()) / 2, baseline, color);
		drawRight(graphics, row.getGoalLabel(), bar.x + bar.width - 2, baseline, color);
	}

	private void drawSmall(Graphics2D graphics, CanvasRow row, int y)
	{
		final FontMetrics font = graphics.getFontMetrics();
		final int right = BOX_WIDTH + 2 * afterStat - BOX_PADDING - 2;
		final String[] stats = stats(font, row, right - BOX_LEFT - TEXT_GAP - 2 * afterStat);
		final String level = row.getGoalLabel() + " in ";

		drawIcon(graphics, row, true, BOX_ICON, y + SMALL_HEIGHT / 2);
		drawBar(graphics, row, new Rectangle(BOX_LEFT, y + 13, right - BOX_LEFT, 2), barColor(row));
		drawStats(graphics, row, stats, BOX_LEFT, right - afterStat, y + 12, quiet);
		final int levelRight = right - afterStat - font.stringWidth(stats[1]);
		if (config.canvasStat2() == XpPanelLabel.TIME_TO_LEVEL
			&& levelRight - font.stringWidth(level) >= BOX_LEFT + font.stringWidth(stats[0]) + TEXT_GAP)
		{
			drawRight(graphics, level, levelRight, y + 12, quiet);
		}
	}

	private Dimension drawSlimBars(Graphics2D graphics)
	{
		final int boxWidth = SLIM_WIDTH + 2 * afterStat;
		int y = 0;
		for (CanvasRow row : drawn)
		{
			drawBackground(graphics, y, new Dimension(boxWidth, SLIM_HEIGHT));
			drawIcon(graphics, row, true, SLIM_LEFT / 2, y + SLIM_HEIGHT / 2);
			final Rectangle bar = new Rectangle(SLIM_LEFT, y + 17, boxWidth - SLIM_LEFT - 3, 4);
			drawBar(graphics, row, bar, barColor(row));
			// There's no text on this bar, so its lines don't have to be fainter.
			final Color emptyBar = BarColor.over(plugin.getEmptyBarColor(EMPTY_BAR), plugin.getBoxColor());
			final Color ahead = BarColor.contrast(barColor(row), emptyBar) < MIN_LINE_CONTRAST ? BarColor.lineAhead(barColor(row), emptyBar) : barColor(row);
			drawLevelLines(graphics, row, bar, EMPTY_BAR, ahead);
			drawSlimText(graphics, row, bar.x + 3, bar.x + bar.width - 3, y + 14);
			bottoms.add(y + SLIM_HEIGHT + edge + 1);
			y += SLIM_HEIGHT + 2 * edge + 1;
		}
		return new Dimension(boxWidth, y - 2 * edge - 1);
	}

	private void drawSlimText(Graphics2D graphics, CanvasRow row, int left, int right, int baseline)
	{
		final FontMetrics font = graphics.getFontMetrics();
		final boolean current = config.showCurrentLevel();
		final String level = String.valueOf(current ? row.getLevel() : row.getStartLevel());
		draw(graphics, level, left, baseline, current ? Color.YELLOW : Color.WHITE);
		drawRight(graphics, row.getGoalLabel(), right, baseline, Color.WHITE);

		// Centre both stats in what's left, with room between them and on both sides.
		final int from = left + font.stringWidth(level);
		final int to = right - font.stringWidth(row.getGoalLabel());
		final int center = (from + to) / 2;
		final int room = to - from - 2 * afterStat;
		final String[] stats = stats(font, row, room - 3 * TEXT_GAP);
		int words = font.stringWidth(stats[0]) + font.stringWidth(stats[1]);
		if (words > room)
		{
			// If both still don't fit without words, as with tens of millions in each, drop the second.
			stats[1] = "";
			words = font.stringWidth(stats[0]);
		}
		// Move them closer together when it's tight.
		final int between = stats[0].isEmpty() || stats[1].isEmpty() ? 0 : Math.min(SLIM_GAP, (room - words) / 3) + afterStat;
		final int width = words + between + afterStat;
		drawStats(graphics, row, stats, center - width / 2, center - width / 2 + width - afterStat, baseline, Color.WHITE);
		noteRoom(row, from + TEXT_GAP, to - TEXT_GAP, baseline);
	}

	/** The text of the two stats, with fewer words when they don't fit. */
	private String[] stats(FontMetrics font, CanvasRow row, int room)
	{
		String[] stats = null;
		for (int words = 2; words >= 0; words--)
		{
			stats = new String[]{row.getFirst(config.canvasStat1(), words > 0), row.isReached() ? "" : row.getStat(config.canvasStat2(), words > 1)};
			if (font.stringWidth(stats[0]) + font.stringWidth(stats[1]) <= room)
			{
				break;
			}
		}
		return stats;
	}

	private void drawStats(Graphics2D graphics, CanvasRow row, String[] stats, int left, int right, int baseline, Color first)
	{
		draw(graphics, stats[0], left, baseline, statusColor(row, first));
		drawRight(graphics, stats[1], right, baseline, row.isResting() ? quiet : Color.WHITE);
		if (row == drawn.get(0))
		{
			final int[] widths = {graphics.getFontMetrics().stringWidth(stats[0]), graphics.getFontMetrics().stringWidth(stats[1])};
			statSpots[0].setBounds(edge + left, edge + baseline - NUMBER_HEIGHT, widths[0], NUMBER_HEIGHT);
			statSpots[1].setBounds(edge + right - widths[1], edge + baseline - NUMBER_HEIGHT, widths[1], NUMBER_HEIGHT);
		}
	}

	private void noteRoom(CanvasRow row, int left, int right, int baseline)
	{
		if (row == drawn.get(0))
		{
			statRoom = new Rectangle(edge + left, edge + baseline - NUMBER_HEIGHT, right - left, NUMBER_HEIGHT);
		}
	}

	private Color statusColor(CanvasRow row, Color normal)
	{
		return row.isReached() ? REACHED : row.hasStatus() ? Color.ORANGE : row.isResting() ? quiet : normal;
	}

	private void drawBackground(Graphics2D graphics, int y, Dimension size)
	{
		if (frame != null)
		{
			frame.draw(graphics, new Rectangle(-edge, y - edge, size.width + 2 * edge, size.height + 2 * edge));
			return;
		}
		new BackgroundComponent(plugin.getOverlayColor(), new Rectangle(0, y, size.width, size.height), true).render(graphics);
	}

	private void drawIcon(Graphics2D graphics, CanvasRow row, boolean small, int centerX, int centerY)
	{
		final BufferedImage icon = iconManager.getSkillImage(row.getSkill(), small);
		final Composite before = graphics.getComposite();
		if (row.isResting())
		{
			graphics.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, RESTING_ICON));
		}
		graphics.drawImage(icon, centerX - icon.getWidth() / 2, centerY - icon.getHeight() / 2, null);
		graphics.setComposite(before);
	}

	private Color barColor(CanvasRow row)
	{
		return row.isReached() ? REACHED_BAR
			: row.isResting() ? RESTING_BAR
			: plugin.getBarColor(row.getSkill(), row.getProgress());
	}

	private void drawBar(Graphics2D graphics, CanvasRow row, Rectangle bar, Color color)
	{
		final int filled = (int) (bar.width * row.getProgress());
		graphics.setColor(BAR_EDGE);
		graphics.drawRect(bar.x - 1, bar.y - 1, bar.width + 1, bar.height + 1);
		graphics.setColor(plugin.getEmptyBarColor(EMPTY_BAR));
		graphics.fill(bar);
		graphics.setColor(color);
		graphics.fillRect(bar.x, bar.y, filled, bar.height);
	}

	private void drawLevelLines(Graphics2D graphics, CanvasRow row, Rectangle bar, Color passed, Color ahead)
	{
		if (!config.showIntermediateLevels() || row.isReached())
		{
			return;
		}

		final int filled = (int) (bar.width * row.getProgress());
		int last = 0;
		for (int level = row.getStartLevel() + 1; level <= Experience.MAX_VIRT_LEVEL && Experience.getXpForLevel(level) < row.getGoalXp(); level++)
		{
			final int x = (int) ((long) bar.width * (Experience.getXpForLevel(level) - row.getStartXp()) / (row.getGoalXp() - row.getStartXp()));
			if (x - last >= BarColor.LINE_GAP && x != filled)
			{
				graphics.setColor(x < filled ? passed : ahead);
				graphics.fillRect(bar.x + x, bar.y, 1, bar.height);
				last = x;
			}
		}
	}

	private void draw(Graphics2D graphics, String text, int x, int y, Color color)
	{
		if (text.isEmpty())
		{
			return;
		}
		final TextComponent component = new TextComponent();
		component.setText(text);
		component.setColor(color);
		component.setPosition(new Point(x, y));
		component.render(graphics);
	}

	private void drawRight(Graphics2D graphics, String text, int right, int y, Color color)
	{
		draw(graphics, text, right - graphics.getFontMetrics().stringWidth(text), y, color);
	}

	/** RuneLite calls this right after drawing the box, while the mouse is on it and no menu is open. */
	@Override
	public void onMouseOver()
	{
		final CanvasRow row = rowAt(client.getMouseCanvasPosition().getY() - getBounds().y);
		if (row == null)
		{
			return;
		}
		updateMenu(row.getSkill(), !row.isPaused());
		tooltipManager.add(details(details, row, config));
	}

	/**
	 * The tooltip with the rest of a skill's numbers.
	 *
	 * @param details has to be the same panel every frame, because its background is drawn at the size it had the frame before
	 */
	static Tooltip details(PanelComponent details, CanvasRow row, XpTrackerConfig config)
	{
		details.setPreferredSize(new Dimension(DETAILS_WIDTH, 0));
		details.getChildren().clear();
		details.getChildren().add(TitleComponent.builder().text(row.getSkill().getName() + " " + row.getLevel()).build());
		row.getDetails(config).forEach(line -> details.getChildren().add(LineComponent.builder().left(line[0]).right(line[1]).build()));
		return new Tooltip(details);
	}

	CanvasRow rowAt(int y)
	{
		for (int i = 0; i < bottoms.size(); i++)
		{
			if (y - edge < bottoms.get(i))
			{
				return drawn.get(i);
			}
		}
		return bottoms.isEmpty() ? null : drawn.get(drawn.size() - 1);
	}

	private void updateMenu(Skill skill, boolean canPause)
	{
		final String setTarget = !plugin.canSetTarget(skill) ? null
			: plugin.getTarget(skill) == null ? GoalXpTrackerPlugin.MENUOP_SET_TARGET : GoalXpTrackerPlugin.MENUOP_CHANGE_TARGET;
		if (skill == menuSkill && Objects.equals(setTarget, menuSetTarget) && canPause == menuPause)
		{
			return;
		}
		if (menuSkill != null)
		{
			if (menuSetTarget != null)
			{
				removeMenuEntry(MenuAction.RUNELITE_OVERLAY, menuSetTarget, menuSkill.getName());
			}
			if (menuPause)
			{
				removeMenuEntry(MenuAction.RUNELITE_OVERLAY, GoalXpTrackerPlugin.MENUOP_PAUSE, menuSkill.getName());
			}
			removeMenuEntry(MenuAction.RUNELITE_OVERLAY, GoalXpTrackerPlugin.MENUOP_REMOVE_CANVAS_TRACKER, menuSkill.getName());
		}
		menuSkill = skill;
		menuSetTarget = setTarget;
		menuPause = canPause;
		if (setTarget != null)
		{
			addMenuEntry(MenuAction.RUNELITE_OVERLAY, setTarget, skill.getName(), e -> plugin.promptTarget(skill));
		}
		// No option to unpause, because the next XP drop does that
		if (canPause)
		{
			addMenuEntry(MenuAction.RUNELITE_OVERLAY, GoalXpTrackerPlugin.MENUOP_PAUSE, skill.getName(), e -> plugin.pauseSkill(skill, true));
		}
		addMenuEntry(MenuAction.RUNELITE_OVERLAY, GoalXpTrackerPlugin.MENUOP_REMOVE_CANVAS_TRACKER, skill.getName(), e -> plugin.removeOverlay(skill));
	}

	@Override
	public String getName()
	{
		// One box and Slim bars share a name, so they share a place on screen.
		return "GoalXpCanvasBox";
	}
}
