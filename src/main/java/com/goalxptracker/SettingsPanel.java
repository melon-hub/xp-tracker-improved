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

import com.google.common.base.MoreObjects;
import com.google.common.base.Splitter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.LayoutManager;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import javax.swing.text.DefaultFormatterFactory;
import lombok.RequiredArgsConstructor;
import net.runelite.api.Client;
import net.runelite.client.config.ConfigDescriptor;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigSectionDescriptor;
import net.runelite.client.config.Units;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.ColorScheme;
import net.runelite.client.ui.DynamicGridLayout;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.overlay.OverlayUtil;
import net.runelite.client.ui.overlay.components.TextComponent;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.LinkBrowser;
import net.runelite.client.util.SwingUtil;

/**
 * The Settings tab of the side panel, with a preview you can click. Its settings are also on RuneLite's own page.
 */
class SettingsPanel extends PluginPanel
{
	private static final String GROUP = GoalXpTrackerPlugin.CONFIG_GROUP;
	private static final String HIDE_COMBAT = "hideCombatSkills";
	private static final List<String> NOT_FOR_CLASSIC = List.of("skillsToShow", "idleAfter", "showTrainedSkills", HIDE_COMBAT);
	private static final int RESET_CONFIRM_MILLIS = 4000;
	static final int TICK = 11;
	private static final int SQUARE = 10;
	private static final Dimension CHOICE = new Dimension(50, 20);
	private static final String OPEN_SECTIONS = "settingsSections";
	/** Lighter than the headers, so the sections stand out. */
	private static final Color SECTION = new Color(52, 52, 52);
	private static final int SIDE = 5;
	private static final Icon CLOSED;
	private static final Icon OPEN;

	static
	{
		final BufferedImage arrow = ImageUtil.loadImageResource(SettingsPanel.class, "arrow_right.png");
		CLOSED = new ImageIcon(arrow);
		OPEN = new ImageIcon(ImageUtil.rotateImage(arrow, Math.PI / 2));
	}

	/** The settings a preset changes. */
	static final List<String> LOOKS = List.of("xpPanelLabel1", "xpPanelLabel2", "xpPanelLabel3", "xpPanelLabel4", "progressBarLabel");

	/** Each preset has a value for each of {@link #LOOKS}. */
	private static final Map<String, List<String>> PRESETS = new LinkedHashMap<>();

	static
	{
		PRESETS.put("Time left", List.of("TIME_TO_LEVEL", "XP_LEFT", "XP_HOUR", "ACTIONS_LEFT", "TIME_TO_LEVEL"));
		PRESETS.put("XP rates", List.of("XP_HOUR", "XP_GAINED", "ACTIONS_HOUR", "ACTIONS_DONE", "PERCENTAGE"));
		PRESETS.put("Actions", List.of("ACTIONS_LEFT", "ACTIONS_HOUR", "ACTIONS_DONE", "TIME_TO_LEVEL", "PERCENTAGE"));
	}

	private final GoalXpTrackerPlugin plugin;
	private final XpTrackerConfig config;
	private final ConfigManager configManager;
	private final Client client;
	private final SkillIconManager iconManager;

	private SettingsPreview preview;
	private final Map<String, JButton> presetButtons = new LinkedHashMap<>();
	private final JButton undo = new JButton("Undo");
	/** The settings before a preset was picked, for undo, and the ones the preset set. */
	private List<String> lookBefore;
	private List<String> lookPicked;
	/** Each of these sets a control to its saved value. */
	private final List<Runnable> controls = new ArrayList<>();
	/** Each of these drops something unfinished, such as a half-typed number or an unconfirmed reset. */
	private final List<Runnable> dropUnfinished = new ArrayList<>();
	private final AtomicBoolean refreshQueued = new AtomicBoolean();

	SettingsPanel(GoalXpTrackerPlugin plugin, XpTrackerConfig config, ConfigManager configManager, Client client, SkillIconManager iconManager)
	{
		this.plugin = plugin;
		this.config = config;
		this.configManager = configManager;
		this.client = client;
		this.iconManager = iconManager;

		setBorder(new EmptyBorder(0, 0, SIDE, 0));
		setLayout(new DynamicGridLayout(0, 1, 0, 8));
		textButton(undo);
		undo.addActionListener(e ->
		{
			final List<String> before = lookBefore;
			lookBefore = null;
			setLook(before);
		});
	}

	@Override
	public void onActivate()
	{
		if (preview == null)
		{
			rebuild();
			return;
		}
		dropUnfinished.forEach(Runnable::run);
		refresh();
	}

	void profileChanged()
	{
		// Undo would bring back the other profile's settings.
		lookBefore = null;
		if (preview != null)
		{
			// Each profile has its own open sections, and an unconfirmed reset mustn't carry over.
			rebuild();
		}
	}

	/** Many settings can change at once, on any thread, and one refresh shows them all. */
	void refreshSoon()
	{
		if (refreshQueued.compareAndSet(false, true))
		{
			SwingUtilities.invokeLater(() ->
			{
				// Cleared first, so a setting that changes during the refresh gets another one.
				refreshQueued.set(false);
				refresh();
			});
		}
	}

	void refresh()
	{
		if (preview == null)
		{
			return;
		}

		controls.forEach(Runnable::run);
		preview.update();
		final List<String> look = look();
		if (!look.equals(lookPicked) || look.equals(lookBefore))
		{
			// Forget undo if the settings changed after the preset, or are already back to what they were.
			lookBefore = null;
		}
		presetButtons.forEach((name, button) -> markPicked(button, PRESETS.get(name).equals(look)));
		undo.setVisible(lookBefore != null);
	}

	private static void textButton(JButton button)
	{
		SwingUtil.removeButtonDecorations(button);
		button.setForeground(ColorScheme.BRAND_ORANGE);
		button.setFont(FontManager.getRunescapeSmallFont());
		button.setCursor(new Cursor(Cursor.HAND_CURSOR));
	}

	static void markPicked(JButton button, boolean picked)
	{
		button.setForeground(picked ? ColorScheme.BRAND_ORANGE : Color.WHITE);
		button.setBorder(new CompoundBorder(
			new LineBorder(picked ? ColorScheme.BRAND_ORANGE : ColorScheme.MEDIUM_GRAY_COLOR), new EmptyBorder(5, 0, 5, 0)));
	}

	private void rebuild()
	{
		// Drop half-typed numbers first, or they're saved when their boxes are removed.
		dropUnfinished.forEach(Runnable::run);
		dropUnfinished.clear();
		controls.clear();
		removeAll();

		preview = new SettingsPreview(plugin, config, configManager, client, iconManager);
		// The sections, names and descriptions come from the config, so they match RuneLite's page.
		final ConfigDescriptor settings = configManager.getConfigDescriptor(config);
		for (ConfigSectionDescriptor section : settings.getSections())
		{
			final List<ConfigItemDescriptor> items = settings.getItems().stream()
				.filter(item -> section.key().equals(item.getItem().section())).collect(Collectors.toList());
			final JPanel contents = clear(new DynamicGridLayout(0, 1, 0, 5));
			Component picked = null;
			switch (section.key())
			{
				case XpTrackerConfig.gameScreenSection:
					preview.addScreen(contents);
					break;
				case XpTrackerConfig.sidePanelSection:
					contents.add(presetsHeading());
					contents.add(presets());
					contents.add(SettingsPreview.caption("Or click a stat or the bar text"));
					preview.addSide(contents);
					break;
				case XpTrackerConfig.barSection:
					picked = new PickedColor();
					controls.add(picked::repaint);
					contents.add(SettingsPreview.caption("Default, unless a skill has its own"));
					final JLabel changes = SettingsPreview.caption("");
					controls.add(() -> changes.setText(config.defaultBarColor() == DefaultBarColor.RUNELITE
						? "One colour for each skill" : "Changes colour as the bar fills"));
					contents.add(changes);
					contents.add(barColors());
					break;
				default:
					// The other sections have no preview.
			}
			// Settings with a list of choices are picked on the preview.
			items.stream().filter(item -> !((Class<?>) item.getType()).isEnum()).forEach(item -> contents.add(NOT_FOR_CLASSIC.contains(item.key()) ? notForClassic(setting(item), item.key()) : setting(item)));
			add(section(section, contents, picked));
		}
		final JPanel reset = clear(new BorderLayout());
		reset.setBorder(new EmptyBorder(0, SIDE, 0, SIDE));
		reset.add(resetButton());
		add(reset);
		add(feedback());

		refresh();
		revalidate();
		repaint();
	}

	private Component presetsHeading()
	{
		final JPanel heading = clear(new BorderLayout());
		heading.add(SettingsPreview.caption("Pick a preset"), BorderLayout.CENTER);
		heading.add(undo, BorderLayout.EAST);
		// Keep the height when the undo button is hidden, so nothing below moves.
		undo.setVisible(true);
		heading.setPreferredSize(heading.getPreferredSize());
		return heading;
	}

	/** A see-through panel, so the section's background shows. */
	static JPanel clear(LayoutManager layout)
	{
		final JPanel panel = new JPanel(layout);
		panel.setOpaque(false);
		return panel;
	}

	private Component presets()
	{
		final JPanel buttons = clear(new GridLayout(1, 0, 4, 0));
		presetButtons.clear();
		PRESETS.forEach((name, look) ->
		{
			final JButton button = new JButton(name);
			button.setName(name);
			button.setFont(FontManager.getRunescapeSmallFont());
			button.addActionListener(e ->
			{
				final List<String> before = look();
				if (!before.equals(look))
				{
					// After trying a few presets in a row, undo still goes back to the player's own settings.
					lookBefore = lookBefore != null ? lookBefore : before;
					setLook(look);
				}
			});
			presetButtons.put(name, button);
			buttons.add(button);
		});
		return buttons;
	}

	private Component barColors()
	{
		final JPanel bars = clear(new GridLayout(0, 1, 0, 3));
		bars.setName("defaultBarColor");
		for (DefaultBarColor color : DefaultBarColor.values())
		{
			final BarColorChoice bar = new BarColorChoice(color, SettingsPreview.SKILL);
			bar.addActionListener(e -> configManager.setConfiguration(GROUP, "defaultBarColor", color));
			controls.add(() -> bar.setPicked(color == config.defaultBarColor()));
			bars.add(bar);
		}
		return bars;
	}

	private class PickedColor extends JComponent
	{
		private static final int WIDTH = 70;
		private static final int HEIGHT = 10;

		PickedColor()
		{
			setPreferredSize(new Dimension(WIDTH, 0));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			final int filled = getWidth() * 2 / 3;
			final int top = (getHeight() - HEIGHT) / 2;
			BarColorChoice.paintBar(g, config.defaultBarColor(), SettingsPreview.SKILL, new Rectangle(0, top, filled, HEIGHT));
			g.setColor(plugin.getEmptyBarColor(BarColor.EMPTY));
			g.fillRect(filled, top, getWidth() - filled, HEIGHT);
		}
	}

	/** Ticks the picked choice, so it doesn't rely on colour alone. */
	static void drawTick(Graphics graphics, int x, int y)
	{
		graphics.setColor(ColorScheme.BRAND_ORANGE);
		graphics.fillRect(x, y, TICK, TICK);
		graphics.setColor(Color.BLACK);
		for (int i = 0; i < 2; i++)
		{
			graphics.drawLine(x + 2, y + 5 + i, x + 4, y + 7 + i);
			graphics.drawLine(x + 4, y + 7 + i, x + 8, y + 3 + i);
		}
	}

	private List<String> look()
	{
		return LOOKS.stream().map(key -> configManager.getConfiguration(GROUP, key)).collect(Collectors.toList());
	}

	private void setLook(List<String> look)
	{
		lookPicked = look;
		for (int i = 0; i < LOOKS.size(); i++)
		{
			configManager.setConfiguration(GROUP, LOOKS.get(i), look.get(i));
		}
		refresh();
	}

	/**
	 * @param picked shown in the header, so it's visible while the section is closed, or null
	 */
	private Component section(ConfigSectionDescriptor descriptor, JPanel contents, Component picked)
	{
		final String name = descriptor.name();
		contents.setBorder(new EmptyBorder(8, SIDE, 8, SIDE));
		contents.setVisible(openSections().contains(descriptor.key()));

		final JButton header = new JButton(name, contents.isVisible() ? OPEN : CLOSED);
		header.setName(name);
		SwingUtil.removeButtonDecorations(header);
		header.setOpaque(true);
		header.setBackground(ColorScheme.DARKER_GRAY_COLOR);
		header.setHorizontalAlignment(SwingConstants.LEFT);
		header.setFont(FontManager.getRunescapeBoldFont());
		header.setForeground(ColorScheme.BRAND_ORANGE);
		header.setCursor(new Cursor(Cursor.HAND_CURSOR));
		header.setBorder(new EmptyBorder(7, SIDE, 7, SIDE));
		header.addActionListener(e ->
		{
			final boolean open = !contents.isVisible();
			contents.setVisible(open);
			header.setIcon(open ? OPEN : CLOSED);

			final Set<String> sections = openSections();
			if (open)
			{
				sections.add(descriptor.key());
			}
			else
			{
				sections.remove(descriptor.key());
			}
			configManager.setConfiguration(GROUP, OPEN_SECTIONS, String.join(",", sections));
		});

		if (picked != null)
		{
			// Fix the header at the size its text gives it, before adding the colour.
			header.setPreferredSize(header.getPreferredSize());
			header.setLayout(new BorderLayout());
			header.add(picked, BorderLayout.EAST);
		}

		final JPanel section = new JPanel(new BorderLayout());
		section.setBackground(SECTION);
		section.add(header, BorderLayout.NORTH);
		section.add(contents, BorderLayout.CENTER);
		return section;
	}

	/** The keys of the open sections, because the names on screen may change. */
	private Set<String> openSections()
	{
		final Collection<ConfigSectionDescriptor> sections = configManager.getConfigDescriptor(config).getSections();
		final String saved = configManager.getConfiguration(GROUP, OPEN_SECTIONS);
		if (saved != null)
		{
			final Set<String> open = new LinkedHashSet<>(Splitter.on(',').omitEmptyStrings().splitToList(saved));
			// A key that no longer exists means the sections changed, so start from their defaults.
			if (sections.stream().map(ConfigSectionDescriptor::key).collect(Collectors.toSet()).containsAll(open))
			{
				return open;
			}
		}
		return sections.stream()
			.filter(section -> !section.getSection().closedByDefault()).map(ConfigSectionDescriptor::key).collect(Collectors.toCollection(LinkedHashSet::new));
	}

	private Component resetButton()
	{
		final String text = "Reset all settings";
		final JButton button = new JButton(text);
		button.setName(text);
		button.setToolTipText("Resets bar colours too, but keeps your targets");
		final Timer changedMind = new Timer(RESET_CONFIRM_MILLIS, e -> button.setText(text));
		changedMind.setRepeats(false);
		dropUnfinished.add(() -> button.setText(text));
		button.addActionListener(e ->
		{
			if (button.getText().equals(text))
			{
				button.setText("Click again to confirm");
				changedMind.restart();
				return;
			}
			lookBefore = null;
			configManager.setDefaultConfiguration(config, true);
			plugin.saveBarColorForAll(null);
			rebuild();
		});
		return button;
	}

	private static Component feedback()
	{
		final JPanel buttons = clear(new GridLayout(1, 0, 4, 0));
		buttons.setBorder(new EmptyBorder(0, SIDE, 0, SIDE));
		buttons.add(link("Report a bug", () -> LinkBrowser.browse("https://github.com/melon-hub/xp-tracker-improved/issues/new?template=bug.yml")));
		buttons.add(link("Suggest an idea", () -> LinkBrowser.browse("https://github.com/melon-hub/xp-tracker-improved/issues/new?template=idea.yml")));
		return buttons;
	}

	private static Component link(String text, Runnable open)
	{
		final JButton button = new JButton(text);
		button.setName(text);
		button.setToolTipText("Opens GitHub in your browser");
		button.setFont(FontManager.getRunescapeSmallFont());
		markPicked(button, false);
		button.addActionListener(e -> open.run());
		return button;
	}

	private JPanel setting(ConfigItemDescriptor item)
	{
		final JPanel row = clear(new BorderLayout(4, 0));
		final JLabel name = new JLabel(item.name());
		name.setForeground(Color.WHITE);
		name.setToolTipText(hover(item));
		row.add(name, BorderLayout.CENTER);
		row.add(control(item), BorderLayout.EAST);
		return row;
	}

	/** Classic doesn't use these settings, and "Hide combat skills" needs "Show any skill you train", so they're greyed out then. Hiding them would move everything below. */
	private JPanel notForClassic(JPanel setting, String key)
	{
		controls.add(() ->
		{
			for (Component part : setting.getComponents())
			{
				part.setEnabled(config.canvasBox() != CanvasBox.CLASSIC && (!key.equals(HIDE_COMBAT) || config.showTrainedSkills()));
			}
		});
		return setting;
	}

	private static String hover(ConfigItemDescriptor item)
	{
		// Some descriptions have line breaks, which only show in HTML.
		return "<html>" + item.getItem().description() + "</html>";
	}

	private Component control(ConfigItemDescriptor item)
	{
		return item.getType() == boolean.class ? checkBox(item.key())
			: item.getType() == int.class ? spinner(item)
			: item.getType() == Color.class ? emptyBarColor(item)
			: notification(item.key());
	}

	private Component checkBox(String key)
	{
		final JCheckBox box = new JCheckBox();
		box.setName(key);
		controls.add(() -> box.setSelected(Boolean.parseBoolean(configManager.getConfiguration(GROUP, key))));
		box.addActionListener(e -> configManager.setConfiguration(GROUP, key, box.isSelected()));
		return box;
	}

	private Component emptyBarColor(ConfigItemDescriptor item)
	{
		final JButton standard = new EmptyBarChoice("Default", false);
		standard.setName("Default empty bar colour");
		standard.addActionListener(e -> plugin.resetEmptyBarColor());
		final JButton custom = new EmptyBarChoice("Custom", true);
		custom.setName(item.key());
		custom.addActionListener(e -> plugin.openEmptyBarColorPicker(item.name(), custom));

		final JPanel both = clear(new GridLayout(1, 0, 4, 0));
		// In line with the tick boxes
		both.setBorder(new EmptyBorder(0, 0, 0, 2));
		for (JButton choice : new JButton[]{standard, custom})
		{
			choice.getAccessibleContext().setAccessibleName(item.name() + ": " + choice.getText());
			choice.setToolTipText(hover(item));
			controls.add(choice::repaint);
			both.add(choice);
		}
		return both;
	}

	/** Custom shows the picked colour. */
	private class EmptyBarChoice extends JButton
	{
		private final boolean custom;

		EmptyBarChoice(String text, boolean custom)
		{
			super(text);
			this.custom = custom;
			setBorder(null);
			setContentAreaFilled(false);
			setPreferredSize(CHOICE);
			setCursor(new Cursor(Cursor.HAND_CURSOR));
		}

		@Override
		protected void paintComponent(Graphics g)
		{
			final Color color = config.emptyBarColor();
			final boolean customPicked = !BarColor.EMPTY_START.equals(color);
			final boolean picked = custom == customPicked;
			final boolean showColor = custom && customPicked;
			final Graphics2D graphics = (Graphics2D) g.create();
			graphics.setColor(picked ? ColorScheme.BRAND_ORANGE : getModel().isRollover() || isFocusOwner() ? Color.WHITE : ColorScheme.MEDIUM_GRAY_COLOR);
			graphics.fillRect(0, 0, getWidth(), getHeight());
			graphics.clipRect(1, 1, getWidth() - 2, getHeight() - 2);
			if (showColor)
			{
				// Squares behind it, as on RuneLite's page, so a see-through colour looks like one
				for (int x = 0; x < getWidth(); x += SQUARE)
				{
					for (int y = 0; y < getHeight(); y += SQUARE)
					{
						graphics.setColor((x + y) / SQUARE % 2 == 0 ? Color.LIGHT_GRAY : Color.WHITE);
						graphics.fillRect(x, y, SQUARE, SQUARE);
					}
				}
			}
			graphics.setColor(showColor ? color : ColorScheme.DARKER_GRAY_COLOR);
			graphics.fillRect(0, 0, getWidth(), getHeight());

			OverlayUtil.setGraphicProperties(graphics);
			graphics.setFont(FontManager.getRunescapeSmallFont());
			final TextComponent name = new TextComponent();
			name.setText(getText());
			// The outline keeps it readable on every colour.
			name.setOutline(showColor);
			name.setColor(picked && !showColor ? ColorScheme.BRAND_ORANGE : Color.WHITE);
			name.setPosition(new Point((getWidth() - graphics.getFontMetrics().stringWidth(getText())) / 2, 16));
			name.render(graphics);
			graphics.dispose();
		}
	}

	/** Only turns the notification on or off. What it does is set on RuneLite's page. */
	private Component notification(String key)
	{
		final JCheckBox box = new JCheckBox();
		box.setName(key);
		controls.add(() -> box.setSelected(config.notifyTarget().isEnabled()));
		box.addActionListener(e -> configManager.setConfiguration(GROUP, key, config.notifyTarget().withEnabled(box.isSelected())));
		return box;
	}

	private int number(String key)
	{
		return Math.max(MoreObjects.firstNonNull(configManager.getConfiguration(GROUP, key, int.class), 0), 0);
	}

	private Component spinner(ConfigItemDescriptor item)
	{
		final JSpinner spinner = new JSpinner(new SpinnerNumberModel(0, 0, Integer.MAX_VALUE, 1));
		spinner.setName(item.key());
		final JFormattedTextField field = ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField();
		field.setColumns(6);
		field.setToolTipText(hover(item));
		field.setFormatterFactory(new DefaultFormatterFactory(item.getUnits() == null ? new NumberOrWord("All", "") : new NumberOrWord("Off", Units.MINUTES)));
		spinner.setValue(number(item.key()));
		spinner.addChangeListener(e -> configManager.setConfiguration(GROUP, item.key(), spinner.getValue()));
		// Setting the value it already has leaves a half-typed number alone.
		controls.add(() ->
		{
			spinner.setValue(number(item.key()));
		});
		dropUnfinished.add(() -> field.setValue(spinner.getValue()));
		return spinner;
	}

	/**
	 * Shows a number with its unit, or a word for 0.
	 */
	@RequiredArgsConstructor
	private static class NumberOrWord extends JFormattedTextField.AbstractFormatter
	{
		private final String zero;
		private final String units;

		@Override
		public Object stringToValue(String text) throws ParseException
		{
			if (text.trim().equalsIgnoreCase(zero))
			{
				return 0;
			}
			try
			{
				final int number = Integer.parseInt(text.replace(units.trim(), "").trim());
				if (number >= 0)
				{
					return number;
				}
			}
			catch (NumberFormatException ignored)
			{
			}
			throw new ParseException(text, 0);
		}

		@Override
		public String valueToString(Object value)
		{
			return value == null || value.equals(0) ? zero : value + units;
		}
	}
}
