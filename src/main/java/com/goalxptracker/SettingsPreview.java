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

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.OverlayUtil;

/**
 * The canvas box and side panel row with the current settings, for a made-up Fishing target from 95 to 99.
 * They're drawn by the tracker's own classes. Clicking a boxed part changes what it shows.
 */
class SettingsPreview
{
	static final Skill SKILL = Skill.FISHING;
	private static final Color GRASS_TOP = new Color(86, 104, 52);
	private static final Color GRASS_BOTTOM = new Color(58, 74, 38);
	private static final int CANVAS_PADDING = 10;
	private static final int ICON_WIDTH = 26;
	private static final int EMPTY_WIDTH = 44;
	private static final int STAT_GAP = 2;
	/** The gap before the arrow, plus the arrow and the gap after it. */
	private static final int AFTER_STAT = STAT_GAP + SettingsChoice.ARROW;
	private static final Dimension PICTURE = new Dimension(64, 40);

	/** How far a Classic box extends below and above its text. */
	private static final int BOX_BELOW_TEXT = 20;
	private static final int BOX_ABOVE_TEXT = 3;

	private final ConfigManager configManager;
	private final GoalXpTrackerPlugin plugin;
	private final XpTrackerConfig config;
	private final XpSnapshotSingle snapshot = sampleSnapshot();
	private final XpInfoBoxOverlay classicBox;
	private final CanvasBoxOverlay canvasBox;
	private final Canvas canvas = new Canvas();
	private final Map<CanvasBox, JButton> boxButtons = new EnumMap<>(CanvasBox.class);
	/** True while working out the size that fits every box style. */
	private boolean measuring;
	private final JLabel boxDescription = caption("");
	private final XpInfoBox infoBox;

	/** Left blank when it isn't needed, so nothing below moves. */
	private final JLabel actionsNote = caption(" ");
	private final List<SettingsChoice> statChoices = new ArrayList<>();
	private final List<SettingsChoice> canvasChoices = new ArrayList<>();

	private final Clickable screen;
	private final Clickable side;

	SettingsPreview(GoalXpTrackerPlugin plugin, XpTrackerConfig config, ConfigManager configManager, Client client, SkillIconManager iconManager)
	{
		this.plugin = plugin;
		this.config = config;
		this.configManager = configManager;
		classicBox = new XpInfoBoxOverlay(plugin, config, SKILL, iconManager)
		{
			@Override
			XpSnapshotSingle getSnapshot()
			{
				return snapshot;
			}

			@Override
			boolean isStopped()
			{
				return false;
			}
		};
		classicBox.leaveRoomAfterText(SettingsChoice.ARROW);
		// A part is drawn at the size it had the time before, so it takes a few rounds to settle.
		for (int i = 0; i < 3; i++)
		{
			canvas.size(CanvasBox.CLASSIC);
		}
		canvasBox = new CanvasBoxOverlay(plugin, config, client, iconManager, null)
		{
			@Override
			List<CanvasRow> getRows()
			{
				return sampleRows(snapshot);
			}

			@Override
			List<CanvasRow> fit(List<CanvasRow> rows)
			{
				final int most = config.skillsToShow();
				return measuring || most <= 0 || most >= rows.size() ? rows : rows.subList(0, most);
			}

			@Override
			long getIdle(CanvasRow row)
			{
				return 0;
			}
		};
		canvasBox.leaveRoomAfterStats(AFTER_STAT);

		// The row's menu and clicks would act on the real tracker, so keep the mouse away from it.
		final JPanel row = new JPanel(new BorderLayout())
		{
			@Override
			public boolean contains(int x, int y)
			{
				return false;
			}
		};
		infoBox = new XpInfoBox(plugin, config, client, row, SKILL, iconManager);
		row.setOpaque(false);
		infoBox.setOpaque(false);

		screen = new Clickable(canvas);
		canvasChoices.add(screen.choice("canvasStat1", XpPanelLabel.class, () -> canvas.stat(0)));
		canvasChoices.add(screen.choice("canvasStat2", XpPanelLabel.class, () -> canvas.stat(1)));

		side = new Clickable(row);
		final List<JComponent> stats = infoBox.getStats();
		// Leave room for a box and an arrow around each stat.
		final JPanel statsPanel = infoBox.getStatsPanel();
		statsPanel.setLayout(new DynamicGridLayout(2, 2, 1, 3));
		statsPanel.setBorder(new EmptyBorder(6, 0, 6, 0));
		final JLabel icon = infoBox.getHeaderSkillIcon();
		icon.setPreferredSize(new Dimension(ICON_WIDTH, icon.getPreferredSize().height));
		stats.forEach(stat -> stat.setBorder(new EmptyBorder(2, 1, 2, SettingsChoice.ARROW - 1)));
		for (int i = 0; i < stats.size(); i++)
		{
			final JComponent stat = stats.get(i);
			statChoices.add(side.choice("xpPanelLabel" + (i + 1), XpPanelLabel.class, () -> boundsIn(stat, side)));
		}
		side.choice("progressBarLabel", XpProgressBarLabel.class, () ->
		{
			final Rectangle bar = boundsIn(infoBox.getProgressBar(), side);
			// Only the middle of the bar, clear of the levels at its ends
			return new Rectangle(bar.x + bar.width / 4, bar.y, bar.width / 2, bar.height);
		});

		screen.setName("screen");
		side.setName("side");

		update();
	}

	void addScreen(JPanel section)
	{
		section.add(caption("Choose your style"));
		section.add(boxButtons());
		section.add(caption("Click a stat to change it"));
		section.add(screen);
		section.add(boxDescription);
	}

	void addSide(JPanel section)
	{
		section.add(side);
		section.add(actionsNote);
	}

	void update()
	{
		boxButtons.forEach((box, button) ->
		{
			button.setIcon(new ImageIcon(canvas.picture(box, box == config.canvasBox())));
			SettingsPanel.markPicked(button, box == config.canvasBox());
		});
		final int most = config.skillsToShow();
		boxDescription.setText(config.canvasBox() == CanvasBox.CLASSIC ? config.canvasBox().getDescription()
			: most > 0 ? "Up to " + most + (most == 1 ? " skill" : " skills")
			: config.showTrainedSkills() ? config.hideCombatSkills() ? "Skills you train show up, except combat" : "Skills show up when you train them" : config.canvasBox().getDescription());
		final List<XpPanelLabel> onCanvas = List.of(config.canvasStat1(), config.canvasStat2());
		for (int i = 0; i < onCanvas.size(); i++)
		{
			// Classic shows actions for every skill.
			canvasChoices.get(i).showHint(onCanvas.get(i).isActions() && config.canvasBox() != CanvasBox.CLASSIC ? XpTrackerConfig.ACTIONS_HINT : "");
		}
		infoBox.updateIcons();
		infoBox.update(true, false, snapshot);
		final List<XpPanelLabel> picked = List.of(config.xpPanelLabel1(), config.xpPanelLabel2(), config.xpPanelLabel3(), config.xpPanelLabel4());
		for (int i = 0; i < picked.size(); i++)
		{
			final JComponent stat = infoBox.getStats().get(i);
			// The tracker gives an empty stat no room, but here it has to stay clickable.
			stat.setPreferredSize(picked.get(i) != XpPanelLabel.NOTHING ? null
				: new Dimension(EMPTY_WIDTH, stat.getFontMetrics(stat.getFont()).getHeight() + stat.getInsets().top + stat.getInsets().bottom));
			statChoices.get(i).showHint(picked.get(i).isActions() ? XpTrackerConfig.ACTIONS_HINT : "");
		}
		// The preview shows Fishing, so it can't show that these are blank.
		actionsNote.setText(picked.stream().anyMatch(XpPanelLabel::isActions) ? "No actions for melee, Ranged or HP" : " ");
		// The row redraws later on Swing's thread, so wait for it.
		SwingUtilities.invokeLater(() ->
		{
			for (JComponent part : new JComponent[]{screen, side})
			{
				part.revalidate();
				part.repaint();
			}
		});
	}

	private Component boxButtons()
	{
		final JPanel buttons = SettingsPanel.clear(new GridLayout(1, 0, 4, 0));
		buttons.setName("canvasBox");
		for (CanvasBox box : CanvasBox.values())
		{
			final JButton button = new JButton(box.getName());
			button.setName(box.getName());
			button.setFont(FontManager.getRunescapeSmallFont());
			button.setHorizontalTextPosition(SwingConstants.CENTER);
			button.setVerticalTextPosition(SwingConstants.BOTTOM);
			button.setIconTextGap(4);
			button.setToolTipText(box == CanvasBox.ONE_BOX
				? "<html>" + box.getDescription() + "<br>The target you're training gets a full bar. Without one, the skill you're training gets it.</html>" : box.getDescription());
			button.addActionListener(e -> configManager.setConfiguration(GoalXpTrackerPlugin.CONFIG_GROUP, "canvasBox", box));
			boxButtons.put(box, button);
			buttons.add(button);
		}
		return buttons;
	}

	private ConfigItemDescriptor setting(String key)
	{
		return configManager.getConfigDescriptor(config).getItems().stream()
			.filter(item -> item.key().equals(key)).findFirst().orElseThrow(IllegalStateException::new);
	}


	private static Rectangle boundsIn(JComponent part, JComponent parent)
	{
		return SwingUtilities.convertRectangle(part.getParent(), part.getBounds(), parent);
	}

	static JLabel caption(String text)
	{
		final JLabel label = new JLabel(text);
		label.setFont(FontManager.getRunescapeSmallFont());
		label.setForeground(ColorScheme.LIGHT_GRAY_COLOR);
		return label;
	}

	/**
	 * 1 hour and 18 minutes at 87k XP/hr, in a session of 2 hours. That leaves over a day to go, so the days and hours choices look different.
	 */
	private static XpSnapshotSingle sampleSnapshot()
	{
		final int startXp = 10_626_000;
		final int dropXp = 120;
		final int drops = 950;

		final XpStateSingle state = new XpStateSingle(startXp);
		for (int i = 1; i <= drops; i++)
		{
			state.update(startXp + i * dropXp);
		}
		state.setSkillTime(4_702_500);
		state.setSessionTime(7_200_000);
		state.updateGoals(state.getCurrentXp(), Experience.getXpForLevel(95), Experience.getXpForLevel(99));
		return state.snapshot();
	}

	/**
	 * Barbarian fishing, which also trains Strength and Agility.
	 */
	private static List<CanvasRow> sampleRows(XpSnapshotSingle fishing)
	{
		final List<CanvasRow> rows = new ArrayList<>();
		rows.add(CanvasRow.of(SKILL, fishing, true, null, false, 0, false));
		rows.add(new CanvasRow(Skill.STRENGTH, 1_160_000, 1_096_278, 1_210_421, false, false, false, 0, false, 8_700, 6_000, 24_000, 4_200, 2_000, 727, 0, 8_700, 3_600));
		rows.add(new CanvasRow(Skill.AGILITY, 520_000, 496_254, 547_953, false, false, false, 0, false, 8_700, 6_000, 24_000, 2_330, 2_000, 727, 0, 8_700, 3_600));
		return rows;
	}

	/**
	 * Lays buttons over the parts of the preview that can be changed.
	 */
	private class Clickable extends JPanel
	{
		private final JComponent content;
		private final Map<SettingsChoice, Supplier<Rectangle>> choices = new LinkedHashMap<>();

		Clickable(JComponent content)
		{
			super(null);
			this.content = content;
			setOpaque(false);
			add(content);
		}

		SettingsChoice choice(String key, Class<? extends Enum<?>> type, Supplier<Rectangle> bounds)
		{
			final String title = setting(key).name();
			final SettingsChoice choice = new SettingsChoice(configManager, key, title, type, snapshot);
			choices.put(choice, bounds);
			add(choice, 0);
			return choice;
		}

		@Override
		public boolean isOptimizedDrawingEnabled()
		{
			// The buttons overlap the content, so Swing has to repaint them together.
			return false;
		}

		@Override
		public Dimension getPreferredSize()
		{
			return content.getPreferredSize();
		}

		@Override
		public void doLayout()
		{
			content.setBounds(0, 0, getWidth(), getHeight());
			content.validate();
			choices.forEach((choice, bounds) -> choice.setBounds(bounds.get()));
		}
	}

	/**
	 * Draws the canvas box on a patch of grass.
	 */
	private class Canvas extends JPanel
	{
		private Dimension render(Graphics2D graphics, CanvasBox look)
		{
			classicBox.setPreferredColor(plugin.getOverlayColor());
			return look == CanvasBox.CLASSIC ? classicBox.render(graphics) : canvasBox.render(graphics, look);
		}

		private Dimension size(CanvasBox look)
		{
			final Graphics2D graphics = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB).createGraphics();
			final Dimension size = render(graphics, look);
			graphics.dispose();
			return size;
		}

		/** A small picture of the box, for the style buttons. */
		BufferedImage picture(CanvasBox look, boolean picked)
		{
			final Dimension size = size(look);
			final BufferedImage full = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
			final Graphics2D box = full.createGraphics();
			OverlayUtil.setGraphicProperties(box);
			render(box, look);
			box.dispose();

			final BufferedImage picture = new BufferedImage(PICTURE.width, PICTURE.height, BufferedImage.TYPE_INT_ARGB);
			final Graphics2D graphics = picture.createGraphics();
			graphics.setPaint(new GradientPaint(0, 0, GRASS_TOP, 0, PICTURE.height, GRASS_BOTTOM));
			graphics.fillRect(0, 0, PICTURE.width, PICTURE.height);
			final double scale = Math.min((PICTURE.width - 4d) / size.width, (PICTURE.height - 4d) / size.height);
			final int width = (int) (size.width * scale);
			final int height = (int) (size.height * scale);
			graphics.drawImage(full.getScaledInstance(width, height, Image.SCALE_AREA_AVERAGING),
				(PICTURE.width - width) / 2, (PICTURE.height - height) / 2, null);
			if (picked)
			{
				SettingsPanel.drawTick(graphics, PICTURE.width - SettingsPanel.TICK, 0);
			}
			graphics.dispose();
			return picture;
		}

		private Rectangle box()
		{
			final Dimension size = size(config.canvasBox());
			return new Rectangle(new Point((getWidth() - size.width) / 2, (getHeight() - size.height) / 2), size);
		}

		/** Where to click for the first or second stat. In One box and Slim bars that's on the top skill. */
		Rectangle stat(int index)
		{
			final Rectangle box = box();
			if (config.canvasBox() != CanvasBox.CLASSIC)
			{
				final Rectangle area = sideBySide(index);
				area.translate(box.x, box.y);
				return area;
			}
			final int edge = classicBox.getEdge();
			final int height = (box.height - 2 * edge - BOX_ABOVE_TEXT - BOX_BELOW_TEXT) / 2;
			final int left = classicBox.getTextLeft();
			return new Rectangle(box.x + left - 2, box.y + edge + BOX_ABOVE_TEXT + index * height,
				box.width - edge - left + 2 - BOX_ABOVE_TEXT, height);
		}

		private Rectangle sideBySide(int index)
		{
			final Rectangle room = canvasBox.getStatRoom();
			final Rectangle text = canvasBox.getStatSpots()[index];
			final Rectangle other = canvasBox.getStatSpots()[1 - index];
			int left = text.x - STAT_GAP;
			int right = text.x + text.width + AFTER_STAT;
			if (text.isEmpty() && index == 0)
			{
				left = room.x;
				right = Math.min(left + EMPTY_WIDTH, other.isEmpty() ? Integer.MAX_VALUE : other.x - STAT_GAP - 1);
			}
			else if (text.isEmpty())
			{
				right = room.x + room.width;
				left = Math.max(right - EMPTY_WIDTH, other.isEmpty() ? 0 : other.x + other.width + AFTER_STAT + 1);
			}
			return new Rectangle(left, room.y - 2, right - left, room.height + 4);
		}

		@Override
		public Dimension getPreferredSize()
		{
			// Use the same height for all three styles, so nothing below moves when another is picked.
			measuring = true;
			final Rectangle all = new Rectangle();
			for (CanvasBox look : CanvasBox.values())
			{
				all.add(new Rectangle(size(look)));
			}
			measuring = false;
			return new Dimension(all.width + 2 * CANVAS_PADDING, all.height + 2 * CANVAS_PADDING);
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			final Graphics2D graphics = (Graphics2D) g.create();
			graphics.setPaint(new GradientPaint(0, 0, GRASS_TOP, 0, getHeight(), GRASS_BOTTOM));
			graphics.fillRect(0, 0, getWidth(), getHeight());
			OverlayUtil.setGraphicProperties(graphics);
			final Rectangle box = box();
			graphics.translate(box.x, box.y);
			render(graphics, config.canvasBox());
			graphics.dispose();
		}
	}
}
