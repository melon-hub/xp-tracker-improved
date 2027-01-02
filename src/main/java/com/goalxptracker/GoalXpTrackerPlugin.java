/*
 * Copyright (c) 2017, Cameron <moberg@tuta.io>
 * Copyright (c) 2018, Levi <me@levischuck.com>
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

import com.google.common.annotations.VisibleForTesting;
import static com.google.common.base.MoreObjects.firstNonNull;
import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Component;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.AccessLevel;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.MenuAction;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.annotations.Varp;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.api.widgets.WidgetUtil;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextInput;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import static com.goalxptracker.XpWorldType.NORMAL;
import net.runelite.client.task.Schedule;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.components.PanelComponent;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import net.runelite.client.util.QuantityFormatter;
import net.runelite.client.util.ImageUtil;
import net.runelite.client.util.Text;

@PluginDescriptor(
	name = "XP Tracker Improved",
	description = "An improved XP tracker with your own targets. Right-click a skill to set one",
	tags = {"experience", "levels", "panel", "goal", "target"}
)
@Slf4j
public class GoalXpTrackerPlugin extends Plugin
{
	static final String CONFIG_GROUP = "goal-xp-tracker";
	private static final String TARGET_KEY_PREFIX = "target_";
	/** Saved per account for each skill the player added to or removed from the canvas. */
	private static final String CANVAS_CHOICE_KEY_PREFIX = "canvas_";
	private static final String ADDED = "added";
	private static final String REMOVED = "removed";
	private static final Set<Skill> COMBAT_SKILLS = EnumSet.of(
		Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE, Skill.HITPOINTS, Skill.RANGED, Skill.MAGIC, Skill.PRAYER);
	private static final String BAR_COLOR_KEY_PREFIX = "barColor_";
	static final String MENUOP_SET_TARGET = "Set target";
	static final String MENUOP_CHANGE_TARGET = "Change target";
	static final String MENUOP_CLEAR_TARGET = "Clear target";
	private static final String SAVED_SESSION_KEY = "state";
	private static final String NEW_RESET_TIME_KEY = "newResetTime";
	/** When "Show as idle after" is off, XP after this many minutes without any counts as starting to train again. */
	private static final int STARTS_AFTER_MINUTES = 3;
	/** A skill added to the game later has no in-game goal here until its varp is listed. */
	private static final int NO_VARP = -1;
	static final String MENUOP_PAUSE = "Pause";
	static final String MENUOP_ADD_CANVAS_TRACKER = "Add to canvas";
	static final String MENUOP_REMOVE_CANVAS_TRACKER = "Remove from canvas";
	// Used while RuneLite's own XP Tracker adds the two options above as well.
	static final String IMPROVED = " (Improved)";

	@Inject
	private ClientToolbar clientToolbar;

	@Inject
	private Client client;

	@Inject
	private ClientThread clientThread;

	@Inject
	private SkillIcons skillIcons;

	@Inject
	private XpTrackerConfig xpTrackerConfig;

	@Inject
	private RuneLiteConfig runeLiteConfig;

	@Inject
	private GameFrame gameFrame;

	@Inject
	private OverlayManager overlayManager;

	@Inject
	private XpState xpState;

	@Inject
	private ConfigManager configManager;

	@Inject
	private ColorPickerManager colorPickerManager;

	@Inject
	private ChatboxPanelManager chatboxPanelManager;

	@Inject
	private OriginalTrackerOption originalTrackerOption;

	@Inject
	private TooltipManager tooltipManager;

	@Inject
	private Notifier notifier;

	@Inject
	private WhatsNew whatsNew;

	private final CanvasSkills canvasSkills = new CanvasSkills();
	/** The box style in use, to tell when the setting changes. */
	private volatile CanvasBox canvasBox;
	private CanvasBoxOverlay canvasBoxOverlay;
	private final PanelComponent classicDetails = new PanelComponent();
	/** Which skills had a Classic box, to put them back when the player returns to that style. */
	private final Set<Skill> classicSkills = EnumSet.noneOf(Skill.class);
	private TargetHoverOverlay targetHoverOverlay;
	private ChatboxTextInput targetInput;
	/** These settings only show once a side panel row is redrawn. The stats redraw every second by themselves. */
	private static final Set<String> ROW_SETTINGS = Set.of("progressBarLabel", "intermediateLevelMarkers");

	private volatile boolean started;
	private RuneliteColorPicker barColorPicker;
	private boolean pickingEmptyBar;
	private NavigationButton navButton;
	@Setter(AccessLevel.PACKAGE)
	@VisibleForTesting
	private SettingsPanel settingsPanel;
	private SidebarPanel sidebarPanel;
	/** True until the Settings tab has opened. Resetting RuneLite's page also changes the setting that opens it. */
	private volatile boolean openingSettings;
	@Setter(AccessLevel.PACKAGE)
	@VisibleForTesting
	private XpPanel xpPanel;
	private XpWorldType lastWorldType;
	private long lastAccount;
	/** The RuneScape profile whose XP is being tracked. RuneLite's current profile changes before the XP does, so it can be the next account's. */
	private volatile String sessionProfile;
	/** Skills added to or removed from the canvas before the account's profile was known. They're saved once it is. */
	private final Map<Skill, String> choicesAtLogin = new ConcurrentHashMap<>();
	/** Kept from the last tick in game, because the setting can change on the login screen. */
	private volatile boolean playedWithSavingOff;
	private long lastTickMillis = 0;
	/** The target popup reads this on Swing's thread. */
	private volatile int initializeTracker;
	/** True from logging out until the next login is set up. A world hop doesn't count. */
	private boolean loggedOut;

	private final XpPauseState xpPauseState = new XpPauseState();

	@Provides
	XpTrackerConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(XpTrackerConfig.class);
	}

	@Override
	protected void startUp() throws Exception
	{
		started = true;
		// Don't count the time the plugin was turned off as training. 0 means it hasn't run yet.
		if (lastTickMillis != 0)
		{
			lastTickMillis = System.currentTimeMillis();
		}
		useNewResetTime();
		xpPanel = new XpPanel(this, xpTrackerConfig, client, skillIcons);
		settingsPanel = new SettingsPanel(this, xpTrackerConfig, configManager, client, skillIcons);
		sidebarPanel = new SidebarPanel(xpPanel, settingsPanel);

		navButton = NavigationButton.builder()
			.tooltip("XP Tracker Improved")
			.icon(ImageUtil.loadImageResource(GoalXpTrackerPlugin.class, "icon.png"))
			.priority(2)
			.panel(sidebarPanel)
			.build();

		clientToolbar.addNavigation(navButton);

		targetHoverOverlay = new TargetHoverOverlay(client, this);
		overlayManager.add(targetHoverOverlay);

		canvasBox = xpTrackerConfig.canvasBox();
		canvasBoxOverlay = new CanvasBoxOverlay(this, xpTrackerConfig, client, skillIcons, tooltipManager);
		overlayManager.add(canvasBoxOverlay);

		// Initialize the tracker if already logged in
		initializeTracker = 2;
		lastAccount = -1L;
		clientThread.invokeLater(() ->
		{
			updateGameFrame();
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				lastAccount = client.getAccountHash();
				lastWorldType = worldSetToType(client.getWorldType());
			}
		});
	}

	@Override
	protected void shutDown() throws Exception
	{
		try
		{
			saveSession();
		}
		finally
		{
			started = false;
			final ChatboxTextInput input = targetInput;
			targetInput = null;
			// Runs later on the client thread, so it catches a prompt that was still opening, and leaves one that replaced it.
			clientThread.invokeLater(() ->
			{
				if (input != null && chatboxPanelManager.getCurrentInput() == input)
				{
					chatboxPanelManager.close();
				}
			});
			classicSkills.clear();
			SwingUtilities.invokeLater(this::closeBarColorPicker);
			overlayManager.removeIf(e -> e instanceof XpInfoBoxOverlay);
			overlayManager.remove(targetHoverOverlay);
			overlayManager.remove(canvasBoxOverlay);
			canvasSkills.resetAll();
			canvasSkills.forgetProfiles();
			xpState.reset();
			clientToolbar.removeNavigation(navButton);
		}
	}

	/**
	 * "Reset XP/hr if idle" was off by default before 1.2.1. RuneLite saves defaults, so players from before would keep that. This
	 * turns it on once in each RuneLite profile, so it stays off for anyone who turns it off after that.
	 */
	private void useNewResetTime()
	{
		// 1.2.1 and 1.2.2 saved this too. Look before it's saved below.
		whatsNew.start(configManager.getConfiguration(CONFIG_GROUP, NEW_RESET_TIME_KEY) != null);
		if (configManager.getConfiguration(CONFIG_GROUP, NEW_RESET_TIME_KEY) == null)
		{
			configManager.setConfiguration(CONFIG_GROUP, NEW_RESET_TIME_KEY, "true");
			if ("0".equals(configManager.getConfiguration(CONFIG_GROUP, "resetSkillRateAfter")))
			{
				configManager.setConfiguration(CONFIG_GROUP, "resetSkillRateAfter", "10");
			}
		}
	}

	@Subscribe
	public void onProfileChanged(ProfileChanged event)
	{
		useNewResetTime();
		SwingUtilities.invokeLater(this::closeBarColorPicker);
		SwingUtilities.invokeLater(settingsPanel::profileChanged);
		SwingUtilities.invokeLater(xpPanel::updateBarColors);
		clientThread.invoke(this::updateGameFrame);
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged event)
	{
		// A new profile sets the default, which shouldn't open the side panel. A click on RuneLite's page is on Swing's thread, and
		// switching or syncing a profile isn't.
		if (CONFIG_GROUP.equals(event.getGroup()) && "openVisualSettings".equals(event.getKey()) && event.getOldValue() != null
			&& SwingUtilities.isEventDispatchThread())
		{
			openSettings();
		}
		// Targets and the saved session are saved per RuneScape profile, and the settings page doesn't show them.
		if (CONFIG_GROUP.equals(event.getGroup()) && event.getProfile() == null && !SAVED_SESSION_KEY.equals(event.getKey()))
		{
			settingsPanel.refreshSoon();
			if (ROW_SETTINGS.contains(event.getKey()))
			{
				clientThread.invoke(this::refreshRows);
			}
			if (event.getKey().startsWith(BAR_COLOR_KEY_PREFIX) || event.getKey().equals("defaultBarColor")
				|| event.getKey().equals("emptyBarColor"))
			{
				SwingUtilities.invokeLater(xpPanel::updateBarColors);
			}
			if (event.getKey().equals("emptyBarColor"))
			{
				SwingUtilities.invokeLater(this::closeOldEmptyBarPicker);
			}
			clientThread.invoke(this::updateCanvasBox);
			if (event.getKey().equals("matchResourcePack"))
			{
				clientThread.invoke(this::updateGameFrame);
			}
			if (event.getKey().equals("skillTabOverlayMenuOptions"))
			{
				clientThread.invoke(this::addClassicBoxes);
			}
			if (event.getKey().equals("hideMaxed"))
			{
				clientThread.invoke(this::updateAllMaxed);
			}
		}
	}

	/** Applies "Don't track level 99 skills" straight away, instead of at each skill's next XP drop. */
	private void updateAllMaxed()
	{
		if (!isTargetReady())
		{
			// Targets can't be trusted yet, so a skill with one could lose its XP. Logging in checks every skill again.
			return;
		}
		for (Skill skill : Skill.values())
		{
			updateMaxed(skill);
		}
	}

	private void updateMaxed(Skill skill)
	{
		final int xp = client.getSkillExperience(skill);
		if (!xpState.isInitialized(skill) || xp < Experience.getXpForLevel(Experience.MAX_REAL_LEVEL))
		{
			return;
		}
		if (isHiddenMaxed(skill))
		{
			// Forget its XP so far, or it would come back after a restart or with a new target.
			resetSkillState(skill);
		}
	}

	/** A row normally redraws at its next XP drop, so without this a changed setting would seem to do nothing. */
	private void refreshRows()
	{
		for (Skill skill : Skill.values())
		{
			refreshRow(skill);
		}
	}

	private void refreshRow(Skill skill)
	{
		final XpSnapshotSingle snapshot = getSkillSnapshot(skill);
		// A skill has no goal after a reset or losing XP, until its next XP drop.
		if (snapshot.getEndGoalXp() > 0)
		{
			xpPanel.updateGoal(skill, snapshot);
		}
	}

	/** Opens the Settings tab in the side panel, from any thread. */
	void openSettings()
	{
		openingSettings = true;
		SwingUtilities.invokeLater(() ->
		{
			if (openingSettings && started)
			{
				sidebarPanel.showSettings();
				clientToolbar.openPanel(navButton);
			}
			openingSettings = false;
		});
	}

	/** RuneLite calls this after its own page has reset every setting. */
	@Override
	public void resetConfiguration()
	{
		openingSettings = false;
		// Colours picked for single skills aren't on RuneLite's page, but the reset on the Settings tab clears them, so this does too.
		saveBarColorForAll(null);
	}

	/**
	 * Carries the skills over when another box style is picked.
	 */
	private void updateCanvasBox()
	{
		final CanvasBox before = canvasBox;
		canvasBox = xpTrackerConfig.canvasBox();
		if (before == canvasBox)
		{
			return;
		}

		if (canvasBox == CanvasBox.CLASSIC)
		{
			classicSkills.forEach(this::addClassicBox);
			addClassicBoxes();
		}
		else if (before == CanvasBox.CLASSIC)
		{
			classicSkills.clear();
			Arrays.stream(Skill.values()).filter(this::hasClassicBox).forEach(classicSkills::add);
			overlayManager.removeIf(e -> e instanceof XpInfoBoxOverlay);
			canvasSkills.addWanted();
		}
	}

	private void updateGameFrame()
	{
		if (xpTrackerConfig.matchResourcePack() && gameFrame.update())
		{
			settingsPanel.refreshSoon();
		}
		if (skillIcons.update())
		{
			settingsPanel.refreshSoon();
			SwingUtilities.invokeLater(xpPanel::updateIcons);
		}
	}

	/** What to draw behind the canvas boxes, or null for RuneLite's background. */
	GameFrame getGameFrame()
	{
		return xpTrackerConfig.matchResourcePack() && gameFrame.isReady() ? gameFrame : null;
	}

	/** Classic only gets the skills the player picked. */
	private void addClassicBoxes()
	{
		if (canvasBox == CanvasBox.CLASSIC)
		{
			final boolean forTargets = xpTrackerConfig.skillTabOverlayMenuOptions();
			canvasSkills.get(this::hasGoal, this::isPicked).stream()
				.filter(s -> !hasClassicBox(s) && (canvasSkills.isAdded(s) || forTargets && hasTargetOrReached(s)))
				.forEach(this::addClassicBox);
		}
	}

	private boolean hasTargetOrReached(Skill skill)
	{
		return getTarget(skill) != null || canvasSkills.hasReached(skill);
	}

	/** Whether One box and Slim bars show a skill, if it's on the canvas and there's room. */
	private boolean isPicked(Skill skill)
	{
		return showsWhenTrained(skill) || isPickedByHand(skill);
	}

	private boolean isPickedByHand(Skill skill)
	{
		return canvasSkills.isAdded(skill) || hasTargetOrReached(skill);
	}

	private boolean showsWhenTrained(Skill skill)
	{
		return xpTrackerConfig.showTrainedSkills() && !(xpTrackerConfig.hideCombatSkills() && COMBAT_SKILLS.contains(skill));
	}

	/** Whether a removed skill comes back after a break. Classic doesn't use "Show any skill you train". */
	private boolean removedComesBack()
	{
		return xpTrackerConfig.showTrainedSkills() && canvasBox != CanvasBox.CLASSIC;
	}

	/** Whether it's hidden because it hasn't been trained for a while. */
	boolean isStopped(Skill skill)
	{
		return canvasSkills.isStopped(skill, hideAfter());
	}

	private long hideAfter()
	{
		return xpTrackerConfig.hideAfter() * 60_000L;
	}

	List<CanvasRow> getCanvasRows()
	{
		// Leave out skills whose XP isn't known. One can be added before that.
		return canvasSkills.get(this::hasGoal, this::isPicked).stream().filter(s -> isPicked(s) && !isStopped(s) && xpState.isInitialized(s)).map(this::canvasRow).collect(Collectors.toList());
	}

	/** Gives Classic boxes the same hover as the other styles. */
	void showDetails(Skill skill)
	{
		if (xpState.isInitialized(skill))
		{
			// Classic doesn't show passed targets, because it moves straight on to the next goal.
			tooltipManager.add(CanvasBoxOverlay.details(classicDetails, canvasRow(skill, null), xpTrackerConfig));
		}
	}

	List<CanvasRow> fitCanvasRows(List<CanvasRow> rows)
	{
		return canvasSkills.fit(rows, xpTrackerConfig.skillsToShow(), hideAfter());
	}

	/** Milliseconds since its last XP, or 0 when it has none. */
	long getIdle(Skill skill)
	{
		return canvasSkills.idle(skill);
	}

	private boolean isTraining(CanvasRow row)
	{
		return canvasSkills.isTraining(row);
	}

	private boolean hasGoal(Skill skill)
	{
		return xpState.isInitialized(skill) && canvasRow(skill).isGoal();
	}

	private CanvasRow canvasRow(Skill skill)
	{
		return canvasRow(skill, canvasSkills.getReached(skill));
	}

	private CanvasRow canvasRow(Skill skill, Target reached)
	{
		final long idle = canvasSkills.idle(skill);
		final long idleAfter = xpTrackerConfig.idleAfter() * 60_000L;
		return CanvasRow.of(skill, getSkillSnapshot(skill), getTarget(skill) != null, reached,
			xpPauseState.isPaused(skill), idleAfter > 0 && idle >= idleAfter ? idle : 0, canvasSkills.isWaiting(skill));
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state == GameState.LOGGED_IN)
		{
			// LOGGED_IN is triggered between region changes too.
			// Check that the username changed or the world type changed.
			XpWorldType type = worldSetToType(client.getWorldType());

			if (client.getAccountHash() != lastAccount || lastWorldType != type)
			{
				// Reset
				log.debug("World change: {} -> {}, {} -> {}",
					lastAccount, client.getAccountHash(),
					firstNonNull(lastWorldType, "<unknown>"),
					firstNonNull(type, "<unknown>"));

				lastAccount = client.getAccountHash();
				lastWorldType = type;
				resetState();
				// Must be set from hitting the LOGGING_IN or HOPPING case below
				assert initializeTracker > 0;
			}
		}
		else if (state == GameState.LOGGING_IN || state == GameState.HOPPING)
		{
			initializeTracker = 2;
		}
		else if (state == GameState.LOGIN_SCREEN)
		{
			loggedOut = true;
		}
	}

	@Subscribe
	public void onRuneScapeProfileChanged(RuneScapeProfileChanged event)
	{
		saveSession();
	}

	@Subscribe
	public void onClientShutdown(ClientShutdown event)
	{
		saveSession();
	}

	private XpWorldType worldSetToType(EnumSet<WorldType> types)
	{
		XpWorldType xpType = NORMAL;
		for (WorldType type : types)
		{
			XpWorldType t = XpWorldType.of(type);
			if (t != NORMAL)
			{
				xpType = t;
			}
		}
		return xpType;
	}

	/**
	 * Adds an overlay to the canvas for tracking a specific skill.
	 *
	 * @param skill the skill for which the overlay should be added
	 */
	void addOverlay(Skill skill)
	{
		if (isHiddenMaxed(skill))
		{
			// The skill was hidden after the menu was opened.
			return;
		}
		clientThread.invoke(() ->
		{
			giveGoal(skill);
			showTarget(skill);
		});
		canvasSkills.add(skill);
		saveCanvasChoice(skill, ADDED);
		if (canvasBox == CanvasBox.CLASSIC)
		{
			addClassicBox(skill);
		}
	}

	private boolean hasPassedGoal(Skill skill)
	{
		final int goal = xpState.isInitialized(skill) ? getSkillSnapshot(skill).getEndGoalXp() : 0;
		// At 200M there's nothing left to count to.
		return goal > 0 && goal < Experience.MAX_SKILL_XP && client.getSkillExperience(skill) >= goal;
	}

	/** A skill that hasn't been trained yet has no goal, so its box would have nothing to count to. */
	private void giveGoal(Skill skill)
	{
		if (xpState.isInitialized(skill) && getSkillSnapshot(skill).getEndGoalXp() == 0)
		{
			updateGoals(skill);
			xpPanel.updateGoal(skill, getSkillSnapshot(skill));
		}
	}

	private void addClassicBox(Skill skill)
	{
		clientThread.invoke(() -> showTarget(skill));
		removeClassicBox(skill);
		overlayManager.add(new XpInfoBoxOverlay(this, xpTrackerConfig, skill, skillIcons));
	}

	/**
	 * Removes an overlay from the overlayManager if it's present.
	 *
	 * @param skill the skill for which the overlay should be removed.
	 */
	void removeOverlay(Skill skill)
	{
		if (removedComesBack())
		{
			canvasSkills.removeForNow(skill);
		}
		else
		{
			canvasSkills.remove(skill);
		}
		saveCanvasChoice(skill, REMOVED);
		classicSkills.remove(skill);
		removeClassicBox(skill);
	}

	private void saveCanvasChoice(Skill skill, String choice)
	{
		final String key = CANVAS_CHOICE_KEY_PREFIX + skill.name();
		if (isTargetReady())
		{
			// This also makes a profile for an account that doesn't have one yet.
			configManager.setRSProfileConfiguration(CONFIG_GROUP, key, choice);
		}
		else if (client.getGameState() == GameState.LOGGED_IN)
		{
			choicesAtLogin.put(skill, choice);
		}
		else if (sessionProfile != null)
		{
			configManager.setConfiguration(CONFIG_GROUP, sessionProfile, key, choice);
		}
	}

	private void loadCanvasChoices()
	{
		choicesAtLogin.forEach(this::saveCanvasChoice);
		choicesAtLogin.clear();
		final String profile = isTargetReady() ? configManager.getRSProfileKey() : sessionProfile;
		if (profile == null)
		{
			return;
		}
		canvasSkills.setProfile(profile);
		for (Skill skill : Skill.values())
		{
			final String choice = configManager.getConfiguration(CONFIG_GROUP, profile, CANVAS_CHOICE_KEY_PREFIX + skill.name());
			if (REMOVED.equals(choice))
			{
				canvasSkills.remove(skill);
			}
			else if (ADDED.equals(choice))
			{
				canvasSkills.addOnceTrained(skill);
			}
		}
	}

	private void removeClassicBox(Skill skill)
	{
		overlayManager.removeIf(e -> e instanceof XpInfoBoxOverlay && ((XpInfoBoxOverlay) e).getSkill() == skill);
	}

	/**
	 * Check if there is an overlay on the canvas for the skill.
	 *
	 * @param skill the skill which should have an overlay.
	 * @return true if the skill has an overlay.
	 */
	boolean hasOverlay(final Skill skill)
	{
		return !isStopped(skill) && (canvasBox == CanvasBox.CLASSIC ? hasClassicBox(skill) : isPicked(skill) && canvasSkills.isShown(skill, xpTrackerConfig.skillsToShow()));
	}

	private boolean hasClassicBox(Skill skill)
	{
		return overlayManager.anyMatch(o -> o instanceof XpInfoBoxOverlay && ((XpInfoBoxOverlay) o).getSkill() == skill);
	}

	/**
	 * Reset internal state and re-initialize all skills with XP currently cached by the RS client
	 * This is called by the user manually clicking resetSkillState in the UI.
	 * It reloads the current skills from the client after resetting internal state.
	 */
	void resetAndInitState()
	{
		// On the client thread, so it can't land in the middle of an XP drop or a save, which would bring some of it back.
		clientThread.invoke(() ->
		{
			resetState();

			for (Skill skill : Skill.values())
			{
				long currentXp = client.getSkillExperience(skill);
				xpState.initializeSkill(skill, currentXp);
				resetOverlay(skill);
			}

			xpState.initializeOverall(client.getOverallExperience());
			clearSaveState(sessionProfile);
			loadCanvasChoices();
		});
	}

	/**
	 * Throw out everything, the user has chosen a different account or world type.
	 * This resets both the internal state and UI elements
	 */
	private void resetState()
	{
		xpState.reset();
		xpPanel.resetAllInfoBoxes();
		xpPanel.updateTotal(new XpSnapshotSingle.XpSnapshotSingleBuilder().build());
		overlayManager.removeIf(e -> e instanceof XpInfoBoxOverlay);
		classicSkills.clear();
		canvasSkills.resetAll();
		choicesAtLogin.clear();
	}

	private void resetOverlay(Skill skill)
	{
		removeClassicBox(skill);
		classicSkills.remove(skill);
		canvasSkills.reset(skill);
	}

	/**
	 * Reset an individual skill with the client's current known state of the skill
	 * Will also clear the skill from the UI.
	 *
	 * @param skill Skill to reset
	 */
	void resetSkillState(Skill skill)
	{
		// On the client thread, so it can't land in the middle of an XP drop, which would bring the skill back with no XP.
		clientThread.invoke(() ->
		{
			int currentXp = client.getSkillExperience(skill);
			xpState.initializeSkill(skill, currentXp);
			xpState.removeFromOrder(skill);
			xpPanel.resetSkill(skill);
			resetOverlay(skill);
		});
	}

	/**
	 * Reset all skills except for the one provided
	 *
	 * @param skill Skill to ignore during reset
	 */
	void resetOtherSkillState(Skill skill)
	{
		for (Skill s : Skill.values())
		{
			if (skill != s)
			{
				resetSkillState(s);
			}
		}
		clientThread.invoke(canvasSkills::giveUpEmptyPlaces);
	}

	/**
	 * Reset the xp gained since last reset of the skill
	 * Does not clear the skill from the UI.
	 *
	 * @param skill Skill to reset per hour rate
	 */
	void resetSkillPerHourState(Skill skill)
	{
		xpState.resetSkillPerHour(skill);
		refreshRow(skill);
	}

	/**
	 * Reset the xp gained since last reset of all skills including OVERALL
	 * Does not clear the UI.
	 */
	void resetAllSkillsPerHourState()
	{
		for (Skill skill : Skill.values())
		{
			xpState.resetSkillPerHour(skill);
		}
		xpState.resetOverallPerHour();
		refreshRows();
	}

	/**
	 * Update the stored order of a skill, following a drag-and-drop operation that has moved it in the UI.
	 *
	 * @param skill       Skill that has been moved
	 * @param newPosition New 0-indexed position of this skill
	 */
	void updateSkillOrderState(Skill skill, int newPosition)
	{
		xpState.setOrder(skill, newPosition);
	}

	/**
	 * Update the stored 'compact view' state of a skill, following it being toggled via the UI.
	 *
	 * @param skill       Skill that has been toggled
	 * @param compactView New 'compact view' flag
	 */
	void setSkillCompactViewState(Skill skill, boolean compactView)
	{
		xpState.setCompactView(skill, compactView);
	}

	@Subscribe
	public void onStatChanged(StatChanged statChanged)
	{
		final Skill skill = statChanged.getSkill();
		final int currentXp = statChanged.getXp();

		if (initializeTracker > 0)
		{
			// This is the XP sync on login, wait until after login to begin counting
			return;
		}

		final Target reached = findReachedTarget(skill, currentXp);
		if (reached != null)
		{
			final int endXp = reached.getEndXp();
			notifier.notify(xpTrackerConfig.notifyTarget(), skill.getName() + " target reached: "
				+ (CanvasRow.isLevel(endXp) ? "level " + CanvasRow.goalLabel(endXp) : QuantityFormatter.formatNumber(endXp) + " XP"));
		}
		forgetPassedTarget(skill);

		if (reached == null && isHiddenMaxed(skill))
		{
			resetSkillState(skill);
			// Its XP still counts in the total, which leaves out any that's first seen at login.
			xpState.updateOverall(client.getOverallExperience());
			return;
		}

		final XpUpdateResult updateResult = xpState.updateSkill(skill, currentXp, startGoalXp(skill), endGoalXp(skill));
		final boolean toTop = updateResult == XpUpdateResult.UPDATED && xpTrackerConfig.prioritizeRecentXpSkills()
			&& canvasSkills.isStarting(skill, (xpTrackerConfig.idleAfter() > 0 ? xpTrackerConfig.idleAfter() : STARTS_AFTER_MINUTES) * 60_000L);
		if (updateResult == XpUpdateResult.UPDATED)
		{
			if (skill == Skill.AGILITY)
			{
				updateLaps();
			}
			if (canvasSkills.comesBack(skill, removedComesBack()))
			{
				configManager.unsetRSProfileConfiguration(CONFIG_GROUP, CANVAS_CHOICE_KEY_PREFIX + skill.name());
			}
			canvasSkills.gained(skill, canvasBox != CanvasBox.CLASSIC);
			if (reached != null)
			{
				canvasSkills.reached(skill, reached);
			}
			// After a reset, this brings back the Classic boxes of targets.
			addClassicBoxes();
		}
		else if (updateResult == XpUpdateResult.INITIALIZED)
		{
			showTarget(skill);
		}
		xpPanel.updateSkillExperience(updateResult == XpUpdateResult.UPDATED, xpPauseState.isPaused(skill), skill, getSkillSnapshot(skill));
		if (toTop)
		{
			// Only when training starts. On every XP drop, two skills trained together would keep swapping and undo any dragging.
			updateSkillOrderState(skill, 0);
			xpPanel.moveToTop(skill);
		}

		// Also update the total experience
		xpState.updateOverall(client.getOverallExperience());
		xpPanel.updateTotal(xpState.getTotalSnapshot());
	}

	/** Finds the end of a lap like RuneLite's Agility plugin does. */
	private void updateLaps()
	{
		final WorldPoint player = client.getLocalPlayer().getWorldLocation();
		final Courses course = Courses.getCourse(player.getRegionID());
		final XpStateSingle agility = xpState.getSkill(Skill.AGILITY);
		if (course != null && Arrays.asList(course.getCourseEndWorldPoints()).contains(player))
		{
			agility.finishLap(course, client);
		}
		else if (agility.getLaps() != null && agility.getLaps().isAway(player))
		{
			agility.setLaps(null);
		}
	}

	/** The Colossal Wyrm courses count their obstacles, so there the end isn't a place. */
	@Subscribe
	public void onVarbitChanged(VarbitChanged event)
	{
		if (initializeTracker > 0 || event.getValue() != 6)
		{
			return;
		}
		if (event.getVarbitId() == VarbitID.VARLAMORE_WYRM_AGILITY_ADVANCED_PROGRESS)
		{
			xpState.getSkill(Skill.AGILITY).finishLap(Courses.COLOSSAL_WYRM_ADVANCED, client);
		}
		else if (event.getVarbitId() == VarbitID.VARLAMORE_WYRM_AGILITY_BASIC_PROGRESS)
		{
			xpState.getSkill(Skill.AGILITY).finishLap(Courses.COLOSSAL_WYRM_BASIC, client);
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		whatsNew.loggedIn();
		updateGameFrame();
		// With "Don't track level 99 skills" on, a skill at 99 is hidden once its "reached!" message is gone.
		if (isTargetReady())
		{
			for (Skill skill : canvasSkills.takeOldReached())
			{
				if (isReachedForGood(skill))
				{
					setTarget(skill, null);
				}
				updateMaxed(skill);
			}
		}
		canvasSkills.forgetStopped(skill -> isTraining(canvasRow(skill)));
		if (isTargetReady())
		{
			// One that reached its target stays while it's trained, as in the other styles.
			overlayManager.removeIf(e -> e instanceof XpInfoBoxOverlay && !isPickedByHand(((XpInfoBoxOverlay) e).getSkill()));
		}

		if (initializeTracker > 0 && --initializeTracker == 0)
		{
			final String profile = configManager.getRSProfileKey();
			if (sessionProfile != null && !sessionProfile.equals(profile))
			{
				// Beta and speedrunning worlds have their own profile too, but no XpWorldType of their own.
				resetState();
			}
			sessionProfile = profile;

			XpSave save;
			// Restore from saved state
			if (!xpState.isOverallInitialized() && xpTrackerConfig.saveState() && (save = loadSession(profile)) != null)
			{
				log.debug("Loading xp state from save");
				xpState.restore(save);

				// xpsave doesn't save or restore xp goals, fetch them from the client
				// and apply them to the xpstate
				for (Skill skill : save.skills.keySet())
				{
					updateGoals(skill);
				}

				// apply state to the panel
				for (Skill skill : save.skills.keySet())
				{
					canvasSkills.restored(skill);
					xpPanel.updateSkillExperience(true, false, skill, getSkillSnapshot(skill));
				}
				xpPanel.updateTotal(xpState.getTotalSnapshot());
			}

			// Check for xp gained while logged out
			for (Skill skill : Skill.values())
			{
				if (!xpState.isInitialized(skill))
				{
					continue;
				}

				XpStateSingle skillState = xpState.getSkill(skill);
				final int currentXp = client.getSkillExperience(skill);
				if (skillState.getCurrentXp() != currentXp)
				{
					if (currentXp < skillState.getCurrentXp())
					{
						log.debug("Xp is going backwards! {} {} -> {}", skill, skillState.getCurrentXp(), currentXp);
						resetState();
						clearSaveState(configManager.getRSProfileKey());
						break;
					}

					log.debug("Skill xp for {} changed when offline: {} -> {}", skill, skillState.getCurrentXp(), currentXp);
					// Offset start xp for offline gains
					long diff = currentXp - skillState.getCurrentXp();
					skillState.setStartXp(skillState.getStartXp() + diff);
				}
			}

			// Initialize the tracker with the initial xp if not already initialized
			for (Skill skill : Skill.values())
			{
				if (!xpState.isInitialized(skill))
				{
					final int currentXp = client.getSkillExperience(skill);
					// goal exps are not necessary for skill initialization
					XpUpdateResult xpUpdateResult = xpState.updateSkill(skill, currentXp, -1, -1);
					assert xpUpdateResult == XpUpdateResult.INITIALIZED;
				}
			}

			for (Skill skill : Skill.values())
			{
				// XP can pass a target or a level while logged out, so update the goal and row now instead of at the next XP drop.
				final boolean passed = loadTarget(skill) != null || hasPassedGoal(skill);
				if (isReachedForGood(skill))
				{
					configManager.unsetRSProfileConfiguration(CONFIG_GROUP, TARGET_KEY_PREFIX + skill.name());
				}
				forgetPassedTarget(skill);
				if (passed)
				{
					updateGoals(skill);
					xpPanel.updateGoal(skill, getSkillSnapshot(skill));
				}
				updateMaxed(skill);
			}

			// Initialize the overall xp
			final long overallXp = client.getOverallExperience();
			if (xpState.isOverallInitialized())
			{
				xpState.skipOverallTo(overallXp);
			}
			else
			{
				log.debug("Initializing XP tracker with {} overall exp", overallXp);
				xpState.initializeOverall(overallXp);
			}

			loadCanvasChoices();
			for (Skill skill : Skill.values())
			{
				// Hopping doesn't bring back one that was just reset.
				if ((getTarget(skill) != null || canvasSkills.isWanted(skill)) && !isHiddenMaxed(skill) && (loggedOut || !canvasSkills.isReset(skill)))
				{
					giveGoal(skill);
					canvasSkills.showAtLogin(skill, loggedOut);
				}
			}
			loggedOut = false;
			// Classic may have been picked before the targets were loaded.
			addClassicBoxes();
		}

		if (isTargetReady())
		{
			playedWithSavingOff = !xpTrackerConfig.saveState();
		}
	}

	@Subscribe
	public void onMenuEntryAdded(final MenuEntryAdded event)
	{
		int widgetID = event.getActionParam1();

		if (WidgetUtil.componentToInterface(widgetID) != InterfaceID.STATS
			|| !event.getOption().startsWith("View"))
		{
			return;
		}

		// Get skill from menu option, eg. "View <col=ff981f>Attack</col> guide"
		final String skillText = event.getOption().split(" ")[1];
		final Skill skill;
		try
		{
			skill = Skill.valueOf(Text.removeTags(skillText).toUpperCase());
		}
		catch (IllegalArgumentException ignored)
		{
			return;
		}

		final boolean hasTarget = getTarget(skill) != null;
		if (hasTarget)
		{
			client.createMenuEntry(-1)
				.setTarget(skillText)
				.setOption(MENUOP_CLEAR_TARGET)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> clearTarget(skill));
		}

		if (canSetTarget(skill))
		{
			client.createMenuEntry(-1)
				.setTarget(skillText)
				.setOption(hasTarget ? MENUOP_CHANGE_TARGET : MENUOP_SET_TARGET)
				.setType(MenuAction.RUNELITE)
				.onClick(e -> promptTarget(skill));
		}

		if (!xpTrackerConfig.skillTabOverlayMenuOptions() || isHiddenMaxed(skill))
		{
			return;
		}

		// Checked now, because the skill can appear by itself while the menu is open.
		final boolean remove = hasOverlay(skill);
		client.createMenuEntry(-1)
			.setTarget(skillText)
			.setOption((remove ? MENUOP_REMOVE_CANVAS_TRACKER : MENUOP_ADD_CANVAS_TRACKER) + (originalTrackerOption.isOptionDoubled() ? IMPROVED : ""))
			.setType(MenuAction.RUNELITE)
			.onClick(e ->
			{
				if (remove)
				{
					removeOverlay(skill);
				}
				else
				{
					addOverlay(skill);
				}
			});
	}

	/** Runs last, because another plugin may put back the options it saw when the menu opened. */
	@Subscribe(priority = -1)
	public void onMenuOpened(MenuOpened event)
	{
		originalTrackerOption.removeFrom(client.getMenu());
	}

	/**
	 * Whether the XP and the saved targets belong to the same account and world. They may not until a login or hop is over.
	 */
	boolean isTargetReady()
	{
		return started && client.getGameState() == GameState.LOGGED_IN && initializeTracker == 0;
	}

	/** Why a target can't be set right now. */
	String notReady()
	{
		return client.getGameState() == GameState.LOGGED_IN ? "Still logging in, try again" : "Log in first";
	}

	boolean canSetTarget(Skill skill)
	{
		return client.getSkillExperience(skill) < Experience.MAX_SKILL_XP;
	}

	/**
	 * @param session whose target it is, as the account may have changed since the click
	 * @param onDone told whether it was saved, which fails if XP has passed it or the account or login has changed
	 */
	void changeTargetFromPanel(String session, Skill skill, int endXp, Consumer<Boolean> onDone)
	{
		clientThread.invoke(() ->
		{
			final boolean saved = changeTarget(session, skill, endXp);
			SwingUtilities.invokeLater(() -> onDone.accept(saved));
		});
	}

	void clearTarget(String session, Skill skill)
	{
		clientThread.invoke(() ->
		{
			if (session.equals(session()) && isTargetReady())
			{
				clearTarget(skill);
			}
		});
	}

	/** Identifies the account and its RuneScape profile. A prompt or popup opened in another session is out of date. */
	String session()
	{
		return lastAccount + " " + configManager.getRSProfileKey();
	}

	void promptTarget(Skill skill)
	{
		final String session = session();
		final ChatboxTextInput prompt = chatboxPanelManager.openTextInput(skill.getName() + " target: " + Target.howTo(client.getSkillExperience(skill)));
		// Returning false keeps the prompt open, so the player can correct what they typed.
		final Predicate<String> onDone = input ->
		{
			if (isTargetReady() && !session.equals(session()))
			{
				return true;
			}
			final int currentXp = client.getSkillExperience(skill);
			final int endXp = Target.parse(input, currentXp);
			if (endXp < 0 || !isTargetReady())
			{
				prompt.prompt(skill.getName() + " target: " + (isTargetReady() ? Target.refusal(input, currentXp) : notReady()));
				return false;
			}
			// The braces matter. Without them RuneLite reads a returned false as "not yet" and runs this again.
			clientThread.invoke(() ->
			{
				changeTarget(session, skill, endXp);
			});
			return true;
		};
		targetInput = prompt.onDone(onDone);
		targetInput.build();
	}

	/**
	 * A new target starts at the current XP. Changing one that hasn't been reached keeps its start.
	 *
	 * @return whether it was saved
	 */
	private boolean changeTarget(String session, Skill skill, int endXp)
	{
		final int currentXp = client.getSkillExperience(skill);
		if (!session.equals(session()) || !isTargetReady() || endXp <= currentXp)
		{
			// The account, login or XP can change just as the target is entered.
			return false;
		}

		final Target active = getTarget(skill);
		int startXp = currentXp;
		if (active != null && active.getEndXp() > currentXp)
		{
			startXp = Math.min(active.getStartXp(), currentXp);
		}
		setTarget(skill, new Target(startXp, endXp));
		if (canvasSkills.isRemoved(skill))
		{
			configManager.unsetRSProfileConfiguration(CONFIG_GROUP, CANVAS_CHOICE_KEY_PREFIX + skill.name());
		}
		canvasSkills.show(skill);
		// With the skills tab option off, a skill without a side panel row would have no way to remove its box.
		if (canvasBox == CanvasBox.CLASSIC && xpTrackerConfig.skillTabOverlayMenuOptions() && !hasClassicBox(skill))
		{
			addClassicBox(skill);
		}
		return true;
	}

	private void clearTarget(Skill skill)
	{
		setTarget(skill, null);
		if (!canvasSkills.isAdded(skill))
		{
			classicSkills.remove(skill);
			removeClassicBox(skill);
		}
	}

	private void setTarget(Skill skill, Target target)
	{
		final String key = TARGET_KEY_PREFIX + skill.name();
		if (target == null)
		{
			configManager.unsetRSProfileConfiguration(CONFIG_GROUP, key);
			canvasSkills.forgetReached(skill);
		}
		else
		{
			configManager.setRSProfileConfiguration(CONFIG_GROUP, key, target.save());
		}

		updateMaxed(skill);
		if (xpState.isInitialized(skill) && (target == null || !isHiddenMaxed(skill)))
		{
			updateGoals(skill);
			xpPanel.updateGoal(skill, getSkillSnapshot(skill));
		}
	}

	/**
	 * Shows a target straight away, instead of at the next XP drop.
	 */
	private void showTarget(Skill skill)
	{
		if (xpState.isInitialized(skill) && getTarget(skill) != null && !isHiddenMaxed(skill))
		{
			updateGoals(skill);
		}
	}

	private Target findReachedTarget(Skill skill, int currentXp)
	{
		final Target target = loadTarget(skill);
		// The tracked XP is still from before this drop, so a target that was already passed doesn't count.
		return target != null && xpState.isInitialized(skill) && xpState.getSkill(skill).getCurrentXp() < target.getEndXp()
			&& currentXp >= target.getEndXp() ? target : null;
	}

	/**
	 * Clears a target once it's passed, so it doesn't come back if XP is lost later.
	 */
	private void forgetPassedTarget(Skill skill)
	{
		final Target target = loadTarget(skill);
		final int currentXp = client.getSkillExperience(skill);
		if (target == null || currentXp <= target.getEndXp())
		{
			if (target != null && currentXp < target.getStartXp())
			{
				// On some worlds XP starts over, so the target starts from there too.
				configManager.setRSProfileConfiguration(CONFIG_GROUP, TARGET_KEY_PREFIX + skill.name(), new Target(currentXp, target.getEndXp()).save());
			}
			return;
		}
		configManager.unsetRSProfileConfiguration(CONFIG_GROUP, TARGET_KEY_PREFIX + skill.name());
	}

	/** Whether its XP is exactly at a target it reached a while ago. More XP clears it, but at 200M there is none. */
	private boolean isReachedForGood(Skill skill)
	{
		final Target target = loadTarget(skill);
		return target != null && client.getSkillExperience(skill) == target.getEndXp() && !canvasSkills.hasJustReached(skill);
	}

	private Target loadTarget(Skill skill)
	{
		return Target.load(configManager.getRSProfileConfiguration(CONFIG_GROUP, TARGET_KEY_PREFIX + skill.name()));
	}

	/**
	 * The skill's target, or null when it has none or it's been passed.
	 */
	Target getTarget(Skill skill)
	{
		final Target target = loadTarget(skill);
		return target != null && client.getSkillExperience(skill) <= target.getEndXp() ? target : null;
	}

	/** RuneLite's "Overlay color", which resource packs can change. RuneLite only hands it to overlays that are an OverlayPanel. */
	Color getOverlayColor()
	{
		return runeLiteConfig.overlayBackgroundColor();
	}

	/**
	 * @param progress how far to the goal, from 0 to 1
	 */
	Color getBarColor(Skill skill, double progress)
	{
		return BarColor.of(skill, getPickedBarColor(skill), progress);
	}

	/** @param own the bar's own colour, for when the player hasn't picked one */
	Color getEmptyBarColor(Color own)
	{
		return BarColor.empty(xpTrackerConfig.emptyBarColor(), own);
	}

	/** Roughly what's behind a bar on the canvas. */
	Color getBoxColor()
	{
		final GameFrame frame = getGameFrame();
		// RuneLite's is see-through, and the game behind it can be anything from a cave to snow
		return frame == null ? BarColor.over(getOverlayColor(), Color.GRAY) : frame.getColor();
	}

	/** The colour or {@link DefaultBarColor} picked for the skill, or else the default. Null means RuneLite's own. */
	String getPickedBarColor(Skill skill)
	{
		final String saved = configManager.getConfiguration(CONFIG_GROUP, BAR_COLOR_KEY_PREFIX + skill.name());
		final String picked = saved == null ? xpTrackerConfig.defaultBarColor().name() : saved;
		return DefaultBarColor.RUNELITE.name().equals(picked) ? null : picked;
	}

	/**
	 * @param color null for RuneLite's own
	 */
	void saveBarColor(Skill skill, String color)
	{
		final String key = BAR_COLOR_KEY_PREFIX + skill.name();
		if (Objects.equals(color == null ? DefaultBarColor.RUNELITE.name() : color, xpTrackerConfig.defaultBarColor().name()))
		{
			// Don't save it when it's the default, so the skill follows if the default changes.
			configManager.unsetConfiguration(CONFIG_GROUP, key);
		}
		else
		{
			configManager.setConfiguration(CONFIG_GROUP, key, color == null ? DefaultBarColor.RUNELITE.name() : color);
		}
	}

	void saveBarColorForAll(String color)
	{
		// The open colour picker still shows the old colour.
		closeBarColorPicker();
		if (color == null || DefaultBarColor.find(color) != null)
		{
			configManager.setConfiguration(CONFIG_GROUP, "defaultBarColor", color == null ? DefaultBarColor.RUNELITE.name() : color);
		}
		for (Skill skill : Skill.values())
		{
			saveBarColor(skill, color);
		}
	}

	void openBarColorPicker(Skill skill, Component near)
	{
		openColorPicker(near, getBarColor(skill, 0), skill.getName() + " bar colour", true, color -> saveBarColor(skill, BarColor.save(color)));
	}

	void openEmptyBarColorPicker(String title, Component near)
	{
		openColorPicker(near, xpTrackerConfig.emptyBarColor(), title, false, this::saveEmptyBarColor);
		pickingEmptyBar = true;
	}

	void resetEmptyBarColor()
	{
		// The open colour picker still shows the old colour.
		closeBarColorPicker();
		saveEmptyBarColor(BarColor.EMPTY_START);
	}

	/** RuneLite's picker saves its colour when it's closed, so it would undo a reset on RuneLite's own page. */
	private void closeOldEmptyBarPicker()
	{
		if (pickingEmptyBar && barColorPicker != null && !Objects.equals(xpTrackerConfig.emptyBarColor(), barColorPicker.getSelectedColor()))
		{
			closeBarColorPicker();
		}
	}

	private void saveEmptyBarColor(Color color)
	{
		configManager.setConfiguration(CONFIG_GROUP, "emptyBarColor", color);
	}

	private void openColorPicker(Component near, Color now, String title, boolean alphaHidden, Consumer<Color> save)
	{
		pickingEmptyBar = false;
		barColorPicker = colorPickerManager.create(near, now, title, alphaHidden);
		final long profile = configManager.getProfile().getId();
		barColorPicker.setOnColorChange(color ->
		{
			// RuneLite may have switched profile by the time Swing runs this.
			if (configManager.getProfile().getId() == profile)
			{
				save.accept(color);
			}
		});
		barColorPicker.setLocationRelativeTo(near);
		barColorPicker.setVisible(true);
	}

	private void closeBarColorPicker()
	{
		if (barColorPicker != null)
		{
			// A drag that has already started can still send colours.
			barColorPicker.setOnColorChange(null);
			barColorPicker.dispose();
			barColorPicker = null;
		}
	}

	boolean isHiddenMaxed(Skill skill)
	{
		return xpTrackerConfig.hideMaxed() && Experience.getLevelForXp(client.getSkillExperience(skill)) >= Experience.MAX_REAL_LEVEL
			&& !hasTargetToShow(skill);
	}

	/** Whether it has a target it hasn't reached, or reached one within the last 10 minutes. */
	private boolean hasTargetToShow(Skill skill)
	{
		final Target target = getTarget(skill);
		return target != null && client.getSkillExperience(skill) < target.getEndXp() || canvasSkills.hasJustReached(skill);
	}

	private int startGoalXp(Skill skill)
	{
		final Target target = getTarget(skill);
		return target != null ? target.getStartXp() : inGameGoal(startGoalVarpForSkill(skill));
	}

	private int endGoalXp(Skill skill)
	{
		final Target target = getTarget(skill);
		return target != null ? target.getEndXp() : inGameGoal(endGoalVarpForSkill(skill));
	}

	private int inGameGoal(@Varp int varp)
	{
		return varp == NO_VARP ? -1 : client.getVarpValue(varp);
	}

	private void updateGoals(Skill skill)
	{
		final XpStateSingle x = xpState.getSkill(skill);
		x.updateGoals(x.getCurrentXp(), startGoalXp(skill), endGoalXp(skill));
	}

	XpSnapshotSingle getSkillSnapshot(Skill skill)
	{
		return xpState.getSkillSnapshot(skill);
	}

	private static @Varp int startGoalVarpForSkill(final Skill skill)
	{
		switch (skill)
		{
			case ATTACK:
				return VarPlayerID.XPDROPS_ATTACK_START;
			case MINING:
				return VarPlayerID.XPDROPS_MINING_START;
			case WOODCUTTING:
				return VarPlayerID.XPDROPS_WOODCUTTING_START;
			case DEFENCE:
				return VarPlayerID.XPDROPS_DEFENCE_START;
			case MAGIC:
				return VarPlayerID.XPDROPS_MAGIC_START;
			case RANGED:
				return VarPlayerID.XPDROPS_RANGED_START;
			case HITPOINTS:
				return VarPlayerID.XPDROPS_HITPOINTS_START;
			case AGILITY:
				return VarPlayerID.XPDROPS_AGILITY_START;
			case STRENGTH:
				return VarPlayerID.XPDROPS_STRENGTH_START;
			case PRAYER:
				return VarPlayerID.XPDROPS_PRAYER_START;
			case SLAYER:
				return VarPlayerID.XPDROPS_SLAYER_START;
			case FISHING:
				return VarPlayerID.XPDROPS_FISHING_START;
			case RUNECRAFT:
				return VarPlayerID.XPDROPS_RUNECRAFT_START;
			case HERBLORE:
				return VarPlayerID.XPDROPS_HERBLORE_START;
			case FIREMAKING:
				return VarPlayerID.XPDROPS_FIREMAKING_START;
			case CONSTRUCTION:
				return VarPlayerID.XPDROPS_CONSTRUCTION_START;
			case HUNTER:
				return VarPlayerID.XPDROPS_HUNTER_START;
			case COOKING:
				return VarPlayerID.XPDROPS_COOKING_START;
			case FARMING:
				return VarPlayerID.XPDROPS_FARMING_START;
			case CRAFTING:
				return VarPlayerID.XPDROPS_CRAFTING_START;
			case SMITHING:
				return VarPlayerID.XPDROPS_SMITHING_START;
			case THIEVING:
				return VarPlayerID.XPDROPS_THIEVING_START;
			case FLETCHING:
				return VarPlayerID.XPDROPS_FLETCHING_START;
			case SAILING:
				return VarPlayerID.XPDROPS_SAILING_START;
			default:
				return NO_VARP;
		}
	}

	private static @Varp int endGoalVarpForSkill(final Skill skill)
	{
		switch (skill)
		{
			case ATTACK:
				return VarPlayerID.XPDROPS_ATTACK_END;
			case MINING:
				return VarPlayerID.XPDROPS_MINING_END;
			case WOODCUTTING:
				return VarPlayerID.XPDROPS_WOODCUTTING_END;
			case DEFENCE:
				return VarPlayerID.XPDROPS_DEFENCE_END;
			case MAGIC:
				return VarPlayerID.XPDROPS_MAGIC_END;
			case RANGED:
				return VarPlayerID.XPDROPS_RANGED_END;
			case HITPOINTS:
				return VarPlayerID.XPDROPS_HITPOINTS_END;
			case AGILITY:
				return VarPlayerID.XPDROPS_AGILITY_END;
			case STRENGTH:
				return VarPlayerID.XPDROPS_STRENGTH_END;
			case PRAYER:
				return VarPlayerID.XPDROPS_PRAYER_END;
			case SLAYER:
				return VarPlayerID.XPDROPS_SLAYER_END;
			case FISHING:
				return VarPlayerID.XPDROPS_FISHING_END;
			case RUNECRAFT:
				return VarPlayerID.XPDROPS_RUNECRAFT_END;
			case HERBLORE:
				return VarPlayerID.XPDROPS_HERBLORE_END;
			case FIREMAKING:
				return VarPlayerID.XPDROPS_FIREMAKING_END;
			case CONSTRUCTION:
				return VarPlayerID.XPDROPS_CONSTRUCTION_END;
			case HUNTER:
				return VarPlayerID.XPDROPS_HUNTER_END;
			case COOKING:
				return VarPlayerID.XPDROPS_COOKING_END;
			case FARMING:
				return VarPlayerID.XPDROPS_FARMING_END;
			case CRAFTING:
				return VarPlayerID.XPDROPS_CRAFTING_END;
			case SMITHING:
				return VarPlayerID.XPDROPS_SMITHING_END;
			case THIEVING:
				return VarPlayerID.XPDROPS_THIEVING_END;
			case FLETCHING:
				return VarPlayerID.XPDROPS_FLETCHING_END;
			case SAILING:
				return VarPlayerID.XPDROPS_SAILING_END;
			default:
				return NO_VARP;
		}
	}

	@Schedule(
		period = 1,
		unit = ChronoUnit.SECONDS
	)
	public void tickSkillTimes()
	{
		int pauseSkillAfter = xpTrackerConfig.pauseSkillAfter();
		// Adjust unpause states
		for (Skill skill : Skill.values())
		{
			long skillExperience = client.getSkillExperience(skill);
			xpPauseState.tickXp(skill, skillExperience, pauseSkillAfter);
		}
		xpPauseState.tickOverall(client.getOverallExperience(), pauseSkillAfter);

		final boolean loggedIn = client.getGameState().getState() >= GameState.LOADING.getState();
		xpPauseState.tickLogout(xpTrackerConfig.pauseOnLogout(), loggedIn);

		if (lastTickMillis == 0)
		{
			lastTickMillis = System.currentTimeMillis();
			return;
		}

		final long nowMillis = System.currentTimeMillis();
		final long tickDelta = nowMillis - lastTickMillis;
		lastTickMillis = nowMillis;

		for (Skill skill : Skill.values())
		{
			final boolean idle = xpPauseState.isPausedByIdling(skill);
			if (idle || !xpPauseState.isPaused(skill))
			{
				xpState.tick(skill, tickDelta, idle);
			}
		}
		if (!xpPauseState.isOverallPaused())
		{
			xpState.tickOverall(tickDelta);
		}

		rebuildSkills();
	}

	@Schedule(
		period = 1,
		unit = ChronoUnit.MINUTES
	)
	public void tickStateSave()
	{
		// Only save while logged in, or an idle login screen could overwrite a newer session from another computer.
		if (isTargetReady())
		{
			saveSession();
		}
	}

	private void rebuildSkills()
	{
		// Rebuild calculated values like xp/hr in panel
		for (Skill skill : Skill.values())
		{
			xpPanel.updateSkillExperience(false, xpPauseState.isPaused(skill), skill, getSkillSnapshot(skill));
		}

		xpPanel.updateTotal(xpState.getTotalSnapshot());
	}

	void pauseSkill(Skill skill, boolean pause)
	{
		if (!pause && xpPauseState.isPaused(skill) && !xpPauseState.isPausedByIdling(skill))
		{
			xpState.getSkill(skill).unpaused();
		}
		if (pause ? xpPauseState.pauseSkill(skill) : xpPauseState.unpauseSkill(skill))
		{
			xpPanel.updateSkillExperience(false, xpPauseState.isPaused(skill), skill, getSkillSnapshot(skill));
		}
	}

	void pauseAllSkills(boolean pause)
	{
		for (Skill skill : Skill.values())
		{
			pauseSkill(skill, pause);
		}
		if (pause)
		{
			xpPauseState.pauseOverall();
		}
		else
		{
			xpPauseState.unpauseOverall();
		}
	}

	private void saveSession()
	{
		if (sessionProfile == null && isTargetReady())
		{
			// RuneLite only gives a new account a profile once something is saved for it.
			sessionProfile = configManager.getRSProfileKey();
		}
		final XpSave save = xpState.save();
		if (save == null || sessionProfile == null)
		{
			return;
		}
		if (xpTrackerConfig.saveState())
		{
			saveSaveState(sessionProfile, save);
		}
		else if (playedWithSavingOff)
		{
			// Without this, turning saving on again could load the session from before it was off, including skills reset since then.
			clearSaveState(sessionProfile);
		}
	}

	private void saveSaveState(String profile, XpSave state)
	{
		configManager.setConfiguration(CONFIG_GROUP, profile, SAVED_SESSION_KEY, state);
	}

	private void clearSaveState(String profile)
	{
		configManager.unsetConfiguration(CONFIG_GROUP, profile, SAVED_SESSION_KEY);
	}

	/** The saved session, or null when there is none, it's damaged or XP has been lost since. */
	private XpSave loadSession(String profile)
	{
		final XpSave save = loadSaveState(profile);
		if (save == null || !SavedSession.isWhole(save))
		{
			return null;
		}
		// The total includes skills that were reset, which aren't saved themselves.
		if (client.getOverallExperience() < SavedSession.xp(save.overall)
			|| save.skills.entrySet().stream().anyMatch(s -> client.getSkillExperience(s.getKey()) < SavedSession.xp(s.getValue())))
		{
			// XP was lost since it was saved. This is checked before restoring, because restoring already adds rows to the side panel.
			clearSaveState(profile);
			return null;
		}
		return save;
	}

	private XpSave loadSaveState(String profile)
	{
		return configManager.getConfiguration(CONFIG_GROUP, profile, SAVED_SESSION_KEY, XpSave.class);
	}
}
