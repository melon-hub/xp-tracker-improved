package com.goalxptracker;

import com.google.gson.Gson;
import com.google.inject.Guice;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.concurrent.ScheduledExecutorService;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import net.runelite.client.RuneLite;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.http.api.RuneLiteAPI;

/**
 * The settings panel in a window of its own, without the game. Settings are RuneLite's real ones, kept in memory.
 */
public class SettingsWindow
{
	final EventBus eventBus = new EventBus();
	final ConfigManager configManager;
	final GoalXpTrackerPlugin plugin = new GoalXpTrackerPlugin();
	final SettingsPanel panel;

	SettingsWindow() throws Exception
	{
		// How RuneLite saves a notification's settings
		RuneLite.setInjector(Guice.createInjector(binder -> binder.bind(Gson.class).toInstance(RuneLiteAPI.GSON)));
		final ScheduledExecutorService executor = (ScheduledExecutorService) Proxy.newProxyInstance(
			getClass().getClassLoader(), new Class<?>[]{ScheduledExecutorService.class}, (p, m, a) -> null);
		final Constructor<?> constructor = ConfigManager.class.getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		configManager = (ConfigManager) constructor.newInstance(null, executor, eventBus, null, new Gson(), null, null, null);

		final Field profile = ConfigManager.class.getDeclaredField("configProfile");
		profile.setAccessible(true);
		final Constructor<?> data = profile.getType().getDeclaredConstructors()[0];
		data.setAccessible(true);
		profile.set(configManager, data.newInstance(new File("settings-window-not-saved.properties")));

		final XpTrackerConfig config = configManager.getConfig(XpTrackerConfig.class);
		configManager.setDefaultConfiguration(config, false);

		inject(plugin, "configManager", configManager);
		inject(plugin, "xpTrackerConfig", config);
		inject(plugin, "runeLiteConfig", configManager.getConfig(RuneLiteConfig.class));
		inject(plugin, "gameFrame", new GameFrame(null, null));
		panel = new SettingsPanel(plugin, config, configManager, null, new SkillIconManager());
		// As GoalXpTrackerPlugin does
		eventBus.register(ConfigChanged.class, e -> panel.refreshSoon(), 0);
		SwingUtilities.invokeAndWait(panel::onActivate);
	}

	private static void inject(GoalXpTrackerPlugin plugin, String name, Object value) throws ReflectiveOperationException
	{
		final Field field = GoalXpTrackerPlugin.class.getDeclaredField(name);
		field.setAccessible(true);
		field.set(plugin, value);
	}

	public static void main(String[] args) throws Exception
	{
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
		final SettingsWindow window = new SettingsWindow();
		SwingUtilities.invokeLater(() ->
		{
			final JFrame frame = new JFrame("XP Tracker Improved settings");
			frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
			frame.add(window.panel.getWrappedPanel());
			frame.setSize(260, 760);
			frame.setLocation(40, 20);
			frame.setVisible(true);
		});
	}
}
