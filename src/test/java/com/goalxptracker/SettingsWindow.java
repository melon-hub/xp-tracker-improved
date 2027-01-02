package com.goalxptracker;

import com.google.gson.Gson;
import com.google.inject.Guice;
import java.awt.Color;
import java.awt.Component;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import net.runelite.client.RuneLite;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.http.api.RuneLiteAPI;
import org.mockito.Mockito;

/**
 * The settings panel in a window of its own, without the game. Settings are RuneLite's real ones, kept in memory.
 */
public class SettingsWindow
{
	final EventBus eventBus = new EventBus();
	final ConfigManager configManager;
	final GoalXpTrackerPlugin plugin = new GoalXpTrackerPlugin();
	final SettingsPanel panel;
	/** Opens a picker that picks {@link #PICKED} and closes again, or only closes. */
	final ColorPickerManager pickers = Mockito.mock(ColorPickerManager.class);
	static final Color PICKED = new Color(0x40204080, true);
	boolean onlyOpenAndClose;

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

		final Field current = ConfigManager.class.getDeclaredField("profile");
		current.setAccessible(true);
		current.set(configManager, Mockito.mock(ConfigProfile.class));

		final XpTrackerConfig config = configManager.getConfig(XpTrackerConfig.class);
		configManager.setDefaultConfiguration(config, false);

		inject(plugin, "configManager", configManager);
		inject(plugin, "xpTrackerConfig", config);
		inject(plugin, "runeLiteConfig", configManager.getConfig(RuneLiteConfig.class));
		inject(plugin, "gameFrame", new GameFrame(null, null));
		Mockito.when(pickers.create(Mockito.nullable(Component.class), Mockito.any(), Mockito.any(), Mockito.anyBoolean())).thenAnswer(i -> picker(i.getArgument(1)));
		inject(plugin, "colorPickerManager", pickers);
		panel = new SettingsPanel(plugin, config, configManager, null, new SkillIconManager());
		// As GoalXpTrackerPlugin does
		eventBus.register(ConfigChanged.class, e -> panel.refreshSoon(), 0);
		SwingUtilities.invokeAndWait(panel::onActivate);
	}

	private RuneliteColorPicker picker(Color before)
	{
		final RuneliteColorPicker picker = Mockito.mock(RuneliteColorPicker.class);
		final List<Consumer<Color>> onChange = new ArrayList<>();
		final List<Consumer<Color>> onClose = new ArrayList<>();
		final Color after = onlyOpenAndClose ? before : PICKED;
		Mockito.when(picker.getSelectedColor()).thenReturn(after);
		Mockito.doAnswer(i -> onChange.add(i.getArgument(0))).when(picker).setOnColorChange(Mockito.any());
		Mockito.doAnswer(i -> onClose.add(i.getArgument(0))).when(picker).setOnClose(Mockito.any());
		Mockito.doAnswer(i ->
		{
			if (!onlyOpenAndClose)
			{
				onChange.forEach(change -> change.accept(after));
			}
			onClose.forEach(close -> close.accept(after));
			return null;
		}).when(picker).setVisible(true);
		return picker;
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
