/*
 * Copyright (c) 2018, Adam <Adam@sigterm.info>
 * Copyright (c) 2018, Psikoi <https://github.com/psikoi>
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

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.GraphicsConfiguration;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JSeparator;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import lombok.AccessLevel;
import lombok.Getter;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.components.MouseDragEventForwarder;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.QuantityFormatter;

class XpInfoBox extends JPanel
{
	/** The property that changes when the row is shrunk or opened. */
	static final String COMPACT = "compact";

	static final DecimalFormat TWO_DECIMAL_FORMAT = new DecimalFormat("0.00");

	static
	{
		TWO_DECIMAL_FORMAT.setRoundingMode(RoundingMode.DOWN);
	}

	// Templates
	private static final String PROGRESS_BAR_TOOLTIP =
		"<html>%s Actions done<br/>"
			+ "%s Actions/hr<br/>"
			+ "%s till goal lvl</html>";
	private static final String PROGRESS_BAR_TOOLTIP_NO_ACTIONS =
		"<html>%s till goal lvl</html>";
	private static final String HTML_LABEL_TEMPLATE =
		"<html><body style='color:%s'>%s<span style='color:white'>%s</span></body></html>";

	private static final String REMOVE_STATE = "Remove from canvas";
	private static final String ADD_STATE = "Add to canvas";

	private static final EmptyBorder DEFAULT_PROGRESS_WRAPPER_BORDER = new EmptyBorder(0, 7, 7, 7);
	private static final EmptyBorder COMPACT_PROGRESS_WRAPPER_BORDER = new EmptyBorder(5, 1, 5, 5);

	// Instance members
	private final JComponent panel;

	@Getter(AccessLevel.PACKAGE)
	private final Skill skill;

	/* The tracker's wrapping container */
	private final JPanel container = new JPanel();

	/* Contains the skill icon and the stats panel */
	private final JPanel headerPanel = new JPanel();

	/* Contains all the skill information (exp gained, per hour, etc) */
	@Getter(AccessLevel.PACKAGE)
	private final JPanel statsPanel = new JPanel();

	// Contains progress bar and compact-view icon
	private final JPanel progressWrapper = new JPanel();

	@Getter(AccessLevel.PACKAGE)
	private final JLabel headerSkillIcon;

	// Contains skill icon
	private final JLabel compactSkillIcon;
	private final SkillIconManager iconManager;

	private final LevelMarkerPanelBar progressBar = new LevelMarkerPanelBar();

	private final RowButtons buttons;

	private final JLabel topLeftStat = new JLabel();
	private final JLabel bottomLeftStat = new JLabel();
	private final JLabel topRightStat = new JLabel();
	private final JLabel bottomRightStat = new JLabel();
	private final JMenuItem pauseSkill = new JMenuItem("Pause");
	private final JMenuItem canvasItem = new JMenuItem(ADD_STATE);

	private final GoalXpTrackerPlugin xpTrackerPlugin;
	private final Client client;
	private final XpTrackerConfig xpTrackerConfig;

	private boolean paused = false;
	/** The event time of the click or key that closed the target popup. */
	private long popupClosedAt;
	private double progress;

	XpInfoBox(GoalXpTrackerPlugin xpTrackerPlugin, XpTrackerConfig xpTrackerConfig, Client client, JComponent panel, Skill skill, SkillIconManager iconManager)
	{
		this.xpTrackerPlugin = xpTrackerPlugin;
		this.client = client;
		this.xpTrackerConfig = xpTrackerConfig;
		this.panel = panel;
		this.skill = skill;
		this.iconManager = iconManager;

		setLayout(new BorderLayout());
		setBorder(new EmptyBorder(5, 0, 0, 0));

		container.setLayout(new BorderLayout());
		container.setBackground(ColorScheme.DARKER_GRAY_COLOR);

		// Create reset menu
		final JMenuItem reset = new JMenuItem("Reset");
		reset.addActionListener(e -> xpTrackerPlugin.resetSkillState(skill));

		// Create reset others menu
		final JMenuItem resetOthers = new JMenuItem("Reset other skills");
		resetOthers.addActionListener(e -> xpTrackerPlugin.resetOtherSkillState(skill));

		// Create reset per hour menu
		final JMenuItem resetPerHour = new JMenuItem("Reset XP/hr");
		resetPerHour.addActionListener(e -> xpTrackerPlugin.resetSkillPerHourState(skill));

		// Create reset others menu
		pauseSkill.addActionListener(e -> xpTrackerPlugin.pauseSkill(skill, !paused));

		final JMenuItem setTarget = new JMenuItem(GoalXpTrackerPlugin.MENUOP_SET_TARGET);
		setTarget.addActionListener(e -> openTargetPopup());
		final JMenuItem clearTarget = new JMenuItem(GoalXpTrackerPlugin.MENUOP_CLEAR_TARGET);
		clearTarget.addActionListener(e -> xpTrackerPlugin.clearTarget(xpTrackerPlugin.session(), skill));

		final JSeparator belowTarget = new JPopupMenu.Separator();

		// Create popup menu
		final JPopupMenu popupMenu = new JPopupMenu();
		popupMenu.setBorder(new EmptyBorder(5, 5, 5, 5));
		popupMenu.add(setTarget);
		popupMenu.add(clearTarget);
		popupMenu.add(belowTarget);
		popupMenu.add(pauseSkill);
		popupMenu.add(reset);
		popupMenu.add(resetPerHour);
		popupMenu.add(resetOthers);
		popupMenu.addSeparator();
		popupMenu.add(canvasItem);
		popupMenu.addPopupMenuListener(new PopupMenuListener()
		{
			@Override
			public void popupMenuWillBecomeVisible(PopupMenuEvent popupMenuEvent)
			{
				final boolean loggedIn = client.getGameState() == GameState.LOGGED_IN;
				final boolean hasTarget = xpTrackerPlugin.getTarget(skill) != null;
				setTarget.setText(hasTarget ? GoalXpTrackerPlugin.MENUOP_CHANGE_TARGET : GoalXpTrackerPlugin.MENUOP_SET_TARGET);
				setTarget.setVisible(xpTrackerPlugin.canSetTarget(skill));
				setTarget.setEnabled(loggedIn);
				clearTarget.setVisible(hasTarget);
				clearTarget.setEnabled(loggedIn);
				belowTarget.setVisible(setTarget.isVisible() || clearTarget.isVisible());
				canvasItem.setText(xpTrackerPlugin.hasOverlay(skill) ? REMOVE_STATE : ADD_STATE);
			}

			@Override
			public void popupMenuWillBecomeInvisible(PopupMenuEvent popupMenuEvent)
			{
			}

			@Override
			public void popupMenuCanceled(PopupMenuEvent popupMenuEvent)
			{
			}
		});

		canvasItem.addActionListener(e ->
		{
			if (canvasItem.getText().equals(REMOVE_STATE))
			{
				xpTrackerPlugin.removeOverlay(skill);
			}
			else
			{
				xpTrackerPlugin.addOverlay(skill);
			}
		});

		headerPanel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		headerPanel.setLayout(new BorderLayout());

		statsPanel.setLayout(new StatsLayout());
		statsPanel.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		statsPanel.setBorder(new EmptyBorder(9, 2, 9, 2));

		topLeftStat.setFont(FontManager.getRunescapeSmallFont());
		bottomLeftStat.setFont(FontManager.getRunescapeSmallFont());
		topRightStat.setFont(FontManager.getRunescapeSmallFont());
		bottomRightStat.setFont(FontManager.getRunescapeSmallFont());

		statsPanel.add(topLeftStat);     // top left
		statsPanel.add(topRightStat);    // top right
		statsPanel.add(bottomLeftStat);  // bottom left
		statsPanel.add(bottomRightStat); // bottom right

		headerSkillIcon = getSkillIcon(35, 35);
		headerPanel.add(headerSkillIcon, BorderLayout.WEST);
		headerPanel.add(statsPanel, BorderLayout.CENTER);

		progressWrapper.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		progressWrapper.setLayout(new BorderLayout());
		progressWrapper.setInheritsPopupMenu(true);
		progressWrapper.setBorder(DEFAULT_PROGRESS_WRAPPER_BORDER);

		progressBar.setMaximumValue(100);
		updateBarColor();
		progressBar.setDimmedText("Paused");

		compactSkillIcon = getSkillIcon(25, 16);
		compactSkillIcon.setVisible(false);
		updateIcons();

		progressWrapper.add(compactSkillIcon, BorderLayout.WEST);
		progressWrapper.add(progressBar, BorderLayout.CENTER);
		buttons = new RowButtons(container, this::openTargetPopup, this::toggleCompactView);
		buttons.watch(progressBar);
		progressWrapper.add(buttons, BorderLayout.EAST);

		container.add(headerPanel, BorderLayout.NORTH);
		container.add(progressWrapper, BorderLayout.SOUTH);

		container.setComponentPopupMenu(popupMenu);
		progressBar.setComponentPopupMenu(popupMenu);

		// forward mouse drag events to parent panel for drag and drop reordering
		MouseDragEventForwarder mouseDragEventForwarder = new MouseDragEventForwarder(panel);
		container.addMouseListener(mouseDragEventForwarder);
		container.addMouseMotionListener(mouseDragEventForwarder);
		progressBar.addMouseListener(mouseDragEventForwarder);
		progressBar.addMouseMotionListener(mouseDragEventForwarder);

		// collapse/expand on mouse click
		final MouseAdapter clickToggleCompact = new MouseAdapter()
		{
			@Override
			public void mouseClicked(MouseEvent e)
			{
				if (e.getButton() == MouseEvent.BUTTON1)
				{
					toggleCompactView();
				}
			}
		};
		container.addMouseListener(clickToggleCompact);
		progressBar.addMouseListener(clickToggleCompact);

		add(container, BorderLayout.NORTH);
	}

	void reset()
	{
		// Queued behind any XP update still waiting to be drawn, because drawing that update afterwards would bring the row back.
		SwingUtilities.invokeLater(() ->
		{
			canvasItem.setText(ADD_STATE);
			setCompactView(false);
			buttons.setVisible(false);
			panel.remove(this);
			panel.revalidate();
		});
	}

	void update(boolean updated, boolean paused, XpSnapshotSingle xpSnapshotSingle)
	{
		SwingUtilities.invokeLater(() -> rebuildAsync(updated, paused, xpSnapshotSingle));
	}

	JComponent getProgressBar()
	{
		return progressBar;
	}

	/** Top left, top right, bottom left and bottom right. */
	List<JComponent> getStats()
	{
		return List.of(topLeftStat, topRightStat, bottomLeftStat, bottomRightStat);
	}

	boolean isCompact()
	{
		return !headerPanel.isVisible();
	}

	private void toggleCompactView()
	{
		changeCompactView(!isCompact());
	}

	/** Does the same as the player shrinking or opening it, so it's saved. */
	void changeCompactView(boolean compact)
	{
		setCompactView(compact);
		xpTrackerPlugin.setSkillCompactViewState(skill, compact);
	}

	private void openTargetPopup()
	{
		if (EventQueue.getMostRecentEventTime() == popupClosedAt)
		{
			// The same click on the cog just closed the popup, so don't open it again.
			return;
		}

		final TargetPopup popup = createTargetPopup();
		final GraphicsConfiguration screen = getGraphicsConfiguration();
		final int bottom = screen.getBounds().y + screen.getBounds().height - getToolkit().getScreenInsets(screen).bottom;
		final int height = popup.getPreferredSize().height;
		final boolean fitsBelow = getLocationOnScreen().y + getHeight() + height <= bottom;
		popup.show(this, 0, fitsBelow ? getHeight() : -height);
	}

	TargetPopup createTargetPopup()
	{
		return new TargetPopup(xpTrackerPlugin, client, skill, getWidth(), () -> popupClosedAt = EventQueue.getMostRecentEventTime());
	}

	void updateIcons()
	{
		headerSkillIcon.setIcon(new ImageIcon(iconManager.getSkillImage(skill)));
		compactSkillIcon.setIcon(new ImageIcon(iconManager.getSkillImage(skill, true)));
	}

	void updateBarColor()
	{
		progressBar.setForeground(xpTrackerPlugin.getBarColor(skill, progress));
		// Swing doesn't clear what's behind a see-through background, so mix the two colours instead.
		progressBar.setBackground(BarColor.over(xpTrackerPlugin.getEmptyBarColor(BarColor.EMPTY), ColorScheme.DARKER_GRAY_COLOR));
	}

	private void setCompactView(final boolean compact)
	{
		final boolean before = isCompact();
		progressWrapper.setBorder(compact ? COMPACT_PROGRESS_WRAPPER_BORDER : DEFAULT_PROGRESS_WRAPPER_BORDER);
		headerPanel.setVisible(!compact);
		compactSkillIcon.setVisible(compact);
		buttons.setCompact(compact);
		firePropertyChange(COMPACT, before, compact);
	}

	private static JLabel getSkillIcon(int width, int height)
	{
		JLabel skillIcon = new JLabel();

		skillIcon.setPreferredSize(new Dimension(width, height));
		skillIcon.setHorizontalAlignment(SwingConstants.CENTER);
		skillIcon.setVerticalAlignment(SwingConstants.CENTER);

		return skillIcon;
	}

	/**
	 * Shows a changed goal if the skill already has a row. No XP was gained, so it isn't added or moved to the top.
	 */
	void updateGoal(XpSnapshotSingle xpSnapshotSingle)
	{
		SwingUtilities.invokeLater(() ->
		{
			if (getParent() == panel)
			{
				rebuildAsync(true, paused, xpSnapshotSingle);
			}
		});
	}

	/** Where each level between the start and the goal goes on the bar, in percent. */
	static List<Integer> intermediateLevels(XpTrackerConfig config, XpSnapshotSingle snapshot)
	{
		if (!config.showIntermediateLevels() || snapshot.getEndLevel() <= snapshot.getStartLevel())
		{
			return Collections.emptyList();
		}

		final List<Integer> positions = new ArrayList<>();
		for (int level = snapshot.getStartLevel() + 1; level <= snapshot.getEndLevel() && Experience.getXpForLevel(level) < snapshot.getEndGoalXp(); level++)
		{
			double relativeStartExperience = Experience.getXpForLevel(level) - snapshot.getStartGoalXp();
			double relativeEndExperience = snapshot.getEndGoalXp() - snapshot.getStartGoalXp();
			positions.add((int) (relativeStartExperience / relativeEndExperience * 100));
		}
		return positions;
	}

	/** Whether the goal is between two levels, so the bar ends with an amount instead of a level. */
	static boolean isXpGoal(XpSnapshotSingle snapshot)
	{
		return snapshot.getEndGoalXp() > 0 && !CanvasRow.isLevel(snapshot.getEndGoalXp());
	}

	private void rebuildAsync(boolean updated, boolean skillPaused, XpSnapshotSingle xpSnapshotSingle)
	{
		if (updated)
		{
			if (getParent() != panel)
			{
				panel.add(this);
				panel.revalidate();
			}

			paused = skillPaused;

			// Update progress bar
			progressBar.setValue((int) xpSnapshotSingle.getSkillProgressToGoal());
			progress = xpSnapshotSingle.getSkillProgressToGoal() / 100;
			updateBarColor();
			progressBar.setCenterLabel(xpTrackerConfig.progressBarLabel().getValueFunc().apply(xpSnapshotSingle));
			progressBar.setLeftLabel("Lvl. " + xpSnapshotSingle.getStartLevel());
			progressBar.setRightLabel(xpSnapshotSingle.getEndGoalXp() == Experience.MAX_SKILL_XP
				? "200M"
				: isXpGoal(xpSnapshotSingle)
				? CanvasRow.goalLabel(xpSnapshotSingle.getEndGoalXp())
				: "Lvl. " + xpSnapshotSingle.getEndLevel());

			progressBar.setPositions(intermediateLevels(xpTrackerConfig, xpSnapshotSingle));

			final String timeLeft = XpProgressBarLabel.TIME_TO_LEVEL.getValueFunc().apply(xpSnapshotSingle);

			if (isCombatSkill(skill))
			{
				progressBar.setToolTipText(String.format(
					PROGRESS_BAR_TOOLTIP_NO_ACTIONS,
					timeLeft));
			}
			else
			{
				progressBar.setToolTipText(String.format(
					XpPanelLabel.inLaps(PROGRESS_BAR_TOOLTIP, xpSnapshotSingle.getLapXp() > 0),
					xpSnapshotSingle.getActionsInSession(),
					xpSnapshotSingle.getActionsPerHour() == Integer.MAX_VALUE ? "N/A" : xpSnapshotSingle.getActionsPerHour(),
					timeLeft));
			}

			progressBar.setDimmed(skillPaused);

			setCompactView(xpSnapshotSingle.isCompactView());
		}
		else if (!paused && skillPaused)
		{
			// React to the skill state now being paused
			progressBar.setDimmed(true);
			paused = true;
			pauseSkill.setText("Unpause");
		}
		else if (paused && !skillPaused)
		{
			// React to the skill being unpaused (without update)
			progressBar.setDimmed(false);
			paused = false;
			pauseSkill.setText("Pause");
		}

		// Update information labels
		// Update exp per hour separately, every time (not only when there's an update)
		topLeftStat.setText(htmlLabel(xpTrackerConfig.xpPanelLabel1(), xpSnapshotSingle));
		topRightStat.setText(htmlLabel(xpTrackerConfig.xpPanelLabel2(), xpSnapshotSingle));
		bottomLeftStat.setText(htmlLabel(xpTrackerConfig.xpPanelLabel3(), xpSnapshotSingle));
		bottomRightStat.setText(htmlLabel(xpTrackerConfig.xpPanelLabel4(), xpSnapshotSingle));
	}

	private String htmlLabel(XpPanelLabel panelLabel, XpSnapshotSingle xpSnapshotSingle)
	{
		// hide actions for combat skills
		if (panelLabel == XpPanelLabel.NOTHING || panelLabel.isActions() && isCombatSkill(skill))
		{
			return "";
		}

		String key = panelLabel.getKey(xpSnapshotSingle) + ": ";
		String value = panelLabel.getValueFunc().apply(xpSnapshotSingle);
		return htmlLabel(key, value);
	}

	static boolean isCombatSkill(Skill skill)
	{
		return skill == Skill.ATTACK || skill == Skill.STRENGTH || skill == Skill.DEFENCE || skill == Skill.HITPOINTS || skill == Skill.RANGED;
	}

	static String htmlLabel(String key, int value)
	{
		String valueStr = QuantityFormatter.quantityToRSDecimalStack(value, true);
		return htmlLabel(key, valueStr);
	}

	static String htmlLabel(String key, String valueStr)
	{
		return String.format(HTML_LABEL_TEMPLATE, ColorUtil.toHexColor(ColorScheme.LIGHT_GRAY_COLOR), key, valueStr);
	}

	/** Two long numbers fill the row, so the left one would touch the label beside it. The columns then use the space at the edges. */
	static class StatsLayout extends DynamicGridLayout
	{
		private static final int GAP = 4;

		StatsLayout()
		{
			super(2, 2);
		}

		@Override
		public void layoutContainer(Container stats)
		{
			super.layoutContainer(stats);
			if (isTight(stats.getComponent(0)) || isTight(stats.getComponent(2)))
			{
				for (int i = 0; i < stats.getComponentCount(); i++)
				{
					final Component stat = stats.getComponent(i);
					stat.setLocation(stat.getX() + (i % 2 == 0 ? -GAP / 2 : GAP / 2), stat.getY());
				}
			}
		}

		private static boolean isTight(Component stat)
		{
			return stat.getWidth() - stat.getPreferredSize().width < GAP;
		}
	}
}
