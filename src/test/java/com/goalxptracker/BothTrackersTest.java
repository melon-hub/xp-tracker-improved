package com.goalxptracker;

import com.goalxptracker.compare.FakeClock;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.util.Modules;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Menu;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.MenuOpened;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.RuneLite;
import net.runelite.client.RuneLiteModule;
import net.runelite.client.RuntimeConfig;
import net.runelite.client.RuntimeConfigLoader;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.plugins.agility.AgilityPlugin;
import net.runelite.client.plugins.cooking.CookingPlugin;
import net.runelite.client.plugins.fishing.FishingPlugin;
import net.runelite.client.plugins.mining.MiningPlugin;
import net.runelite.client.plugins.smelting.SmeltingPlugin;
import net.runelite.client.plugins.xpglobes.XpGlobesPlugin;
import net.runelite.client.plugins.xptracker.XpTrackerPlugin;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.ui.overlay.tooltip.Tooltip;
import net.runelite.client.ui.overlay.tooltip.TooltipManager;
import net.runelite.client.util.GameEventManager;
import okhttp3.OkHttpClient;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * RuneLite's XP Tracker and ours on at once, started by RuneLite's own plugin manager together with every
 * built-in plugin that reads numbers from XP Tracker.
 */
public class BothTrackersTest
{
	private static final File OUT = new File(System.getProperty("boxes", "build/both"));
	private static final String CANVAS_OPTION = "xpTracker.skillTabOverlayMenuOptions";
	private static final List<Class<?>> READERS = Arrays.asList(XpGlobesPlugin.class, AgilityPlugin.class,
		FishingPlugin.class, MiningPlugin.class, CookingPlugin.class, SmeltingPlugin.class);
	/** What those plugins draw with the tracker's numbers. */
	private static final List<String> READER_OVERLAYS = Arrays.asList("XpGlobesOverlay", "LapCounterOverlay",
		"FishingOverlay", "MiningOverlay", "CookingOverlay", "SmeltingOverlay");

	private final Map<String, String> settings = new HashMap<>();
	private final Map<Skill, Integer> xp = new HashMap<>();
	private final List<Overlay> overlays = new ArrayList<>();
	private final List<BooleanSupplier> later = new ArrayList<>();
	/** What a right-click showed, and what each option does. */
	private final Map<String, Consumer<MenuEntry>> menu = new LinkedHashMap<>();
	private final List<MenuEntry> entries = new ArrayList<>();
	/** Adds options to the menu before the trackers do, or after them. */
	private Runnable before = () -> { };
	private Runnable after = () -> { };
	private GameState state = GameState.STARTING;
	private Injector injector;
	private PluginManager plugins;
	private EventBus events;
	private PluginPanel ourSidebar;
	private int ourButtons;
	private final List<String> requests = Collections.synchronizedList(new ArrayList<>());
	private long clock = 1_700_000_000_000L;

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	private Object setting(org.mockito.invocation.InvocationOnMock i) throws Throwable
	{
		ConfigGroup group = i.getMethod().getDeclaringClass().getAnnotation(ConfigGroup.class);
		ConfigItem item = i.getMethod().getAnnotation(ConfigItem.class);
		String set = group == null || item == null ? null : settings.get(group.value() + "." + item.keyName());
		if (set != null && i.getMethod().getReturnType() == boolean.class)
		{
			return Boolean.valueOf(set);
		}
		return i.getMethod().isDefault() ? i.callRealMethod() : Mockito.RETURNS_DEFAULTS.answer(i);
	}

	private MenuEntry menuEntry()
	{
		String[] text = {"", ""};
		MenuAction[] type = {MenuAction.CC_OP};
		List<Consumer<MenuEntry>> click = new ArrayList<>();
		return Mockito.mock(MenuEntry.class, i ->
		{
			switch (i.getMethod().getName())
			{
				case "getOption":
					return text[0];
				case "getTarget":
					return text[1];
				case "getType":
					return type[0];
				case "onClick":
					if (i.getArguments().length == 0)
					{
						return click.isEmpty() ? null : click.get(0);
					}
					click.add(i.getArgument(0));
					break;
				case "setOption":
					text[0] = i.getArgument(0);
					break;
				case "setTarget":
					text[1] = i.getArgument(0);
					break;
				case "setType":
					type[0] = i.getArgument(0);
					break;
				case "hashCode":
				case "equals":
				case "toString":
					return Mockito.RETURNS_DEFAULTS.answer(i);
			}
			return i.getMock();
		});
	}

	/** An option from the game or another plugin. */
	private void addEntry(MenuAction type, String option, String target)
	{
		MenuEntry entry = menuEntry().setType(type).setOption(option).setTarget(target);
		entry.onClick(e ->
		{
		});
		entries.add(entry);
	}

	private MenuEntry createEntry()
	{
		MenuEntry entry = menuEntry();
		entries.add(entry);
		return entry;
	}

	/** Opens RuneLite with these plugins on, up to the login screen. */
	private void open(boolean original, boolean ours) throws Exception
	{
		FakeClock.install();
		FakeClock.set(clock);
		for (Skill skill : Skill.values())
		{
			xp.put(skill, 273_742);
		}

		Player player = Mockito.mock(Player.class);
		Mockito.when(player.getName()).thenReturn("Player");
		Mockito.when(player.getWorldLocation()).thenReturn(new WorldPoint(2484, 3437, 0));
		Menu openMenu = Mockito.mock(Menu.class);
		Mockito.when(openMenu.getMenuEntries()).thenAnswer(i -> entries.toArray(new MenuEntry[0]));
		Mockito.doAnswer(i ->
		{
			assertTrue(entries.remove(i.<MenuEntry>getArgument(0)));
			return null;
		}).when(openMenu).removeMenuEntry(Mockito.any());
		Client client = (Client) Mockito.mock(Component.class, Mockito.withSettings().extraInterfaces(Client.class).stubOnly().defaultAnswer(i ->
		{
			switch (i.getMethod().getName())
			{
				case "getGameState":
					return state;
				case "getLocalPlayer":
					return player;
				case "getSkillExperience":
					return xp.get(i.<Skill>getArgument(0));
				case "getOverallExperience":
					return xp.values().stream().mapToLong(Integer::longValue).sum();
				case "getWorldType":
					return EnumSet.of(WorldType.MEMBERS);
				case "getAccountHash":
					return 1L;
				case "getMouseCanvasPosition":
					return new net.runelite.api.Point(20, 20);
				case "createMenuEntry":
					return createEntry();
				case "getMenu":
					return openMenu;
				default:
					return Mockito.RETURNS_DEFAULTS.answer(i);
			}
		}));
		ConfigManager config = Mockito.mock(ConfigManager.class, Mockito.withSettings().stubOnly().defaultAnswer(i ->
		{
			Object[] a = i.getArguments();
			switch (i.getMethod().getName())
			{
				case "getConfig":
					return Mockito.mock((Class<?>) a[0], Mockito.withSettings().stubOnly().defaultAnswer(this::setting));
				case "getConfiguration":
					if (a.length == 3 && a[2] == int.class && settings.containsKey(a[0] + "." + a[1]))
					{
						return Integer.valueOf(settings.get(a[0] + "." + a[1]));
					}
					return a.length == 2 ? settings.get(a[0] + "." + a[1]) : null;
				case "setConfiguration":
					settings.put(a[0] + "." + a[1], String.valueOf(a[2]));
					return null;
				case "getConfigDescriptor":
					return i.callRealMethod();
				case "getRSProfileKey":
					return "profile";
				case "getRSProfileConfiguration":
					return settings.get(a[0] + ".profile." + a[1]);
				default:
					return Mockito.RETURNS_DEFAULTS.answer(i);
			}
		}));
		ClientThread clientThread = Mockito.mock(ClientThread.class, Mockito.withSettings().stubOnly().defaultAnswer(i ->
		{
			if (i.getArgument(0) instanceof BooleanSupplier)
			{
				later.add(i.getArgument(0));
			}
			else
			{
				((Runnable) i.getArgument(0)).run();
			}
			return null;
		}));
		OverlayManager overlayManager = Mockito.mock(OverlayManager.class, Mockito.withSettings().stubOnly().defaultAnswer(i ->
		{
			switch (i.getMethod().getName())
			{
				case "add":
					return overlays.add(i.getArgument(0));
				case "remove":
					return overlays.remove(i.<Overlay>getArgument(0));
				case "removeIf":
					return overlays.removeIf(i.<Predicate<Overlay>>getArgument(0));
				case "anyMatch":
					return overlays.stream().anyMatch(i.<Predicate<Overlay>>getArgument(0));
				default:
					return null;
			}
		}));
		ClientToolbar toolbar = Mockito.mock(ClientToolbar.class, Mockito.withSettings().stubOnly().defaultAnswer(i ->
		{
			NavigationButton button = i.getArgument(0);
			if (button.getPanel() instanceof SidebarPanel)
			{
				ourSidebar = i.getMethod().getName().equals("addNavigation") ? button.getPanel() : null;
				ourButtons += ourSidebar != null ? 1 : -1;
			}
			return null;
		}));
		OkHttpClient offline = new OkHttpClient.Builder().addInterceptor(chain ->
		{
			requests.add(chain.request().url().encodedPath());
			throw new IOException("offline");
		}).build();
		RuntimeConfigLoader runtime = Mockito.mock(RuntimeConfigLoader.class);
		Mockito.when(runtime.get()).thenReturn(Mockito.mock(RuntimeConfig.class));
		Constructor<?> module = RuneLiteModule.class.getDeclaredConstructors()[0];
		module.setAccessible(true);
		injector = Guice.createInjector(Modules.override((com.google.inject.Module) module.newInstance(offline,
			(Supplier<Client>) () -> null, runtime, true, false, false, RuneLite.DEFAULT_SESSION_FILE, null, null, false, false)).with(b ->
		{
			b.bind(Client.class).toInstance(client);
			b.bind(ConfigManager.class).toInstance(config);
			b.bind(ClientThread.class).toInstance(clientThread);
			b.bind(ChatMessageManager.class).toInstance(Mockito.mock(ChatMessageManager.class));
			b.bind(OverlayManager.class).toInstance(overlayManager);
			b.bind(ClientToolbar.class).toInstance(toolbar);
			b.bind(GameEventManager.class).toInstance(Mockito.mock(GameEventManager.class));
		}));
		RuneLite.setInjector(injector);
		events = injector.getInstance(EventBus.class);
		plugins = injector.getInstance(PluginManager.class);

		List<Class<?>> all = new ArrayList<>(READERS);
		all.add(XpTrackerPlugin.class);
		all.add(GoalXpTrackerPlugin.class);
		plugins.loadPlugins(all, null);
		for (Plugin plugin : plugins.getPlugins())
		{
			plugins.setPluginEnabled(plugin, true);
		}
		plugins.setPluginEnabled(plugin(XpTrackerPlugin.class), original);
		plugins.setPluginEnabled(plugin(GoalXpTrackerPlugin.class), ours);
		for (Plugin plugin : plugins.getPlugins())
		{
			start(plugin);
		}
		frame();
		state(GameState.LOGIN_SCREEN);
	}

	private Plugin plugin(Class<?> type)
	{
		return plugins.getPlugins().stream().filter(type::isInstance).findFirst().get();
	}

	private void start(Plugin plugin) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			try
			{
				plugins.startPlugin(plugin);
			}
			catch (Exception e)
			{
				throw new AssertionError(e);
			}
		});
	}

	private void toggle(Class<?> type, boolean on) throws Exception
	{
		Plugin plugin = plugin(type);
		plugins.setPluginEnabled(plugin, on);
		SwingUtilities.invokeAndWait(() ->
		{
			try
			{
				assertTrue(on ? plugins.startPlugin(plugin) : plugins.stopPlugin(plugin));
			}
			catch (Exception e)
			{
				throw new AssertionError(e);
			}
		});
		frame();
	}

	private void frame() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
		});
		List<BooleanSupplier> now = new ArrayList<>(later);
		later.clear();
		now.stream().filter(task -> !task.getAsBoolean()).forEach(later::add);
		SwingUtilities.invokeAndWait(() ->
		{
		});
	}

	private void state(GameState to) throws Exception
	{
		state = to;
		GameStateChanged event = new GameStateChanged();
		event.setGameState(to);
		events.post(event);
		frame();
	}

	private void logIn() throws Exception
	{
		state(GameState.LOGGING_IN);
		state(GameState.LOADING);
		state(GameState.LOGGED_IN);
		for (Skill skill : Skill.values())
		{
			stat(skill);
		}
		events.post(new GameTick());
		events.post(new GameTick());
	}

	private void stat(Skill skill)
	{
		int level = Experience.getLevelForXp(xp.get(skill));
		events.post(new StatChanged(skill, xp.get(skill), level, level));
	}

	/** Four actions in each skill, ten seconds apart, with the messages the game sends for them. */
	private void train() throws Exception
	{
		Map<Skill, String> messages = new LinkedHashMap<>();
		messages.put(Skill.AGILITY, null);
		messages.put(Skill.FISHING, "You catch a lobster.");
		messages.put(Skill.MINING, "You swing your pick at the rock.");
		messages.put(Skill.COOKING, "You successfully cook a lobster.");
		messages.put(Skill.SMITHING, "You retrieve a bar of iron.");
		for (int i = 0; i < 4; i++)
		{
			for (Map.Entry<Skill, String> action : messages.entrySet())
			{
				if (action.getValue() != null)
				{
					ChatMessage message = new ChatMessage();
					message.setType(ChatMessageType.SPAM);
					message.setMessage(action.getValue());
					events.post(message);
				}
				xp.merge(action.getKey(), 90, Integer::sum);
				stat(action.getKey());
			}
			events.post(new GameTick());
			for (int second = 0; second < 10; second++)
			{
				clock += 1000;
				FakeClock.set(clock);
				if (plugins.isPluginActive(plugin(XpTrackerPlugin.class)))
				{
					((XpTrackerPlugin) plugin(XpTrackerPlugin.class)).tickSkillTimes();
				}
				if (plugins.isPluginActive(plugin(GoalXpTrackerPlugin.class)))
				{
					((GoalXpTrackerPlugin) plugin(GoalXpTrackerPlugin.class)).tickSkillTimes();
				}
			}
		}
		frame();
	}

	private List<String> rightClick(String skill)
	{
		entries.clear();
		before.run();
		MenuEntry entry = Mockito.mock(MenuEntry.class);
		Mockito.when(entry.getOption()).thenReturn("View <col=ff981f>" + skill + "</col> guide");
		Mockito.when(entry.getParam1()).thenReturn(InterfaceID.Stats.UNIVERSE);
		events.post(new MenuEntryAdded(entry));
		after.run();
		events.post(new MenuOpened());
		menu.clear();
		for (MenuEntry shown : entries)
		{
			menu.put(shown.getOption(), shown.onClick());
		}
		return entries.stream().map(MenuEntry::getOption).collect(Collectors.toList());
	}

	private List<String> canvasOptions(String skill)
	{
		return rightClick(skill).stream().filter(o -> o.contains("canvas")).collect(Collectors.toList());
	}

	/** RuneLite's Cooking box says you stopped after 3 real seconds, which a slow computer can take to get here. */
	private void keepCooking() throws Exception
	{
		final Field session = CookingPlugin.class.getDeclaredField("session");
		session.setAccessible(true);
		final Field last = session.getType().getDeclaredField("lastCookingAction");
		last.setAccessible(true);
		last.set(session.get(plugin(CookingPlugin.class)), Instant.now().plusSeconds(3600));
	}

	/** What each plugin that reads from XP Tracker draws, by overlay name, and the XP Globes hover box. */
	private Map<String, BufferedImage> readers() throws Exception
	{
		Map<String, BufferedImage> drawn = new LinkedHashMap<>();
		for (String name : READER_OVERLAYS)
		{
			for (Overlay overlay : overlays)
			{
				if (overlay.getClass().getSimpleName().equals(name))
				{
					overlay.setBounds(new Rectangle(0, 0, 250, 100));
					drawn.put(name, draw(g -> overlay.render(g)));
				}
			}
		}
		TooltipManager tooltips = injector.getInstance(TooltipManager.class);
		for (Tooltip tooltip : tooltips.getTooltips())
		{
			drawn.put("XpGlobesHover", draw(g -> tooltip.getComponent().render(g)));
		}
		tooltips.clear();
		return drawn;
	}

	private interface Drawing
	{
		Dimension on(Graphics2D graphics);
	}

	private static BufferedImage draw(Drawing drawing)
	{
		BufferedImage image = null;
		for (int frame = 0; frame < 3; frame++)
		{
			image = new BufferedImage(300, 100, BufferedImage.TYPE_INT_RGB);
			Graphics2D g = image.createGraphics();
			g.setColor(new Color(70, 90, 45));
			g.fillRect(0, 0, 300, 100);
			g.setFont(FontManager.getRunescapeSmallFont());
			assertNotNull(drawing.on(g));
			g.dispose();
		}
		return image;
	}

	private static boolean same(BufferedImage a, BufferedImage b)
	{
		return Arrays.equals(a.getRGB(0, 0, 300, 100, null, 0, 300), b.getRGB(0, 0, 300, 100, null, 0, 300));
	}

	private static Map<String, BufferedImage> trained(boolean original, boolean ours, String save) throws Exception
	{
		BothTrackersTest run = new BothTrackersTest();
		run.settings.put(CANVAS_OPTION, "false");
		run.settings.put("agility.lapsPerHour", "false"); // Agility times those itself, off the real clock
		run.open(original, ours);
		run.logIn();
		run.train();
		run.keepCooking();
		Map<String, BufferedImage> drawn = run.readers();
		OUT.mkdirs();
		BufferedImage sheet = new BufferedImage(300, 100 * drawn.size(), BufferedImage.TYPE_INT_RGB);
		int y = 0;
		for (BufferedImage image : drawn.values())
		{
			sheet.createGraphics().drawImage(image, 0, y, null);
			y += 100;
		}
		ImageIO.write(sheet, "png", new File(OUT, "readers-" + save + ".png"));
		return drawn;
	}

	@Test
	public void otherPluginsKeepTheirNumbersWithBothOn() throws Exception
	{
		Map<String, BufferedImage> alone = trained(true, false, "original-only");
		Map<String, BufferedImage> both = trained(true, true, "both-option-off");
		Map<String, BufferedImage> off = trained(false, true, "original-off");
		assertEquals(READERS.size() + 1, alone.size());
		assertEquals(alone.keySet(), both.keySet());
		for (String name : alone.keySet())
		{
			assertTrue(name + " changed with ours on", same(alone.get(name), both.get(name)));
			assertFalse(name + " should lose its numbers with RuneLite's off", off.containsKey(name) && same(alone.get(name), off.get(name)));
		}
	}

	/** Ticks or unticks RuneLite's option as a player would, in its settings. */
	private void setOriginalsOption(boolean on) throws Exception
	{
		settings.put(CANVAS_OPTION, String.valueOf(on));
		ConfigChanged event = new ConfigChanged();
		event.setGroup("xpTracker");
		event.setKey("skillTabOverlayMenuOptions");
		event.setNewValue(String.valueOf(on));
		events.post(event);
		frame();
		frame();
	}

	private void openTab(String name) throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			ourSidebar.onActivate();
			ReplicaTracker.mouse(ReplicaTracker.find(ourSidebar, name), MouseEvent.MOUSE_PRESSED, 1, 1);
		});
	}

	private SettingsPanel openSettings() throws Exception
	{
		openTab("Settings");
		SettingsPanel settings = ReplicaTracker.find(ourSidebar, SettingsPanel.class);
		assertNotNull(settings);
		return settings;
	}

	@Test
	public void oneSidebarButtonAndNothingLeftWhenTurnedOff() throws Exception
	{
		open(true, true);
		assertEquals(1, ourButtons);
		openSettings();
		assertFalse(contains(ourSidebar, XpPanel.class));
		openTab("Tracker");
		assertFalse(contains(ourSidebar, SettingsPanel.class));
		assertTrue(contains(ourSidebar, XpPanel.class));
		openSettings();
		toggle(GoalXpTrackerPlugin.class, false);
		assertEquals(0, ourButtons);
		toggle(GoalXpTrackerPlugin.class, true);
		assertEquals(1, ourButtons);
		assertFalse("starts on the tracker", contains(ourSidebar, SettingsPanel.class));
	}

	private static boolean contains(Container in, Class<?> type)
	{
		return Arrays.stream(in.getComponents()).anyMatch(c -> type.isInstance(c) || c instanceof Container && contains((Container) c, type));
	}

	@Test
	public void untickingTheOptionLeavesOneCanvasOption() throws Exception
	{
		open(true, true);
		logIn();
		setOriginalsOption(false);
		assertEquals("ours never changes RuneLite's settings", "false", settings.get(CANVAS_OPTION));
		for (Skill skill : Skill.values())
		{
			assertEquals(Arrays.asList("Add to canvas"), canvasOptions(skill.getName()));
		}
		assertTrue("RuneLite's stays on", plugins.isPluginActive(plugin(XpTrackerPlugin.class)));
	}

	@Test
	public void ourOwnOptionOff() throws Exception
	{
		settings.put("goal-xp-tracker.skillTabOverlayMenuOptions", "false");
		open(true, true);
		logIn();
		assertEquals(Arrays.asList("Add to canvas"), canvasOptions("Attack"));
	}

	/** RuneLite's own tracker reports a finished session to RuneLite's website. Ours doesn't. */
	@Test
	public void onlyRuneLitesTrackerGoesOnline() throws Exception
	{
		for (boolean original : new boolean[]{true, false})
		{
			requests.clear();
			open(original, true);
			logIn();
			xp.put(Skill.ATTACK, xp.get(Skill.ATTACK) + 50_000);
			stat(Skill.ATTACK);
			state(GameState.LOGIN_SCREEN);
			for (int i = 0; i < 50 && original && requests.isEmpty(); i++)
			{
				Thread.sleep(20);
			}
			Thread.sleep(200);
			assertEquals("RuneLite's on: " + original, original ? 1 : 0, requests.stream().filter(r -> r.contains("xp")).count());
		}
	}

	/** The session is saved every minute, in our group. */
	@Test
	public void savingTheSessionLeavesAHalfTypedSettingAlone() throws Exception
	{
		open(true, true);
		SettingsPanel ourSettings = openSettings();
		JTextField typing = ((JSpinner.DefaultEditor) named(ourSettings, JSpinner.class, "pauseSkillAfter").getEditor()).getTextField();
		SwingUtilities.invokeAndWait(() -> typing.setText("12"));
		AtomicInteger refreshes = SettingsChangesTest.countRefreshes(ourSettings);

		ConfigChanged saved = new ConfigChanged();
		saved.setGroup("goal-xp-tracker");
		saved.setKey("state");
		saved.setProfile("profile");
		events.post(saved);
		saved.setKey("target_ATTACK");
		events.post(saved);
		saved.setKey("state");
		saved.setProfile(null); // As when logged out
		events.post(saved);
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals("12", typing.getText());
		assertEquals("the session and targets aren't settings", 0, refreshes.get());

		ConfigChanged setting = new ConfigChanged();
		setting.setGroup("goal-xp-tracker");
		setting.setKey("pauseSkillAfter");
		settings.put("goal-xp-tracker.pauseSkillAfter", "9");
		events.post(setting);
		SwingUtilities.invokeAndWait(() -> { });
		SwingUtilities.invokeAndWait(() -> { });
		assertEquals("a changed setting still shows", "9 mins", typing.getText());
		assertEquals(1, refreshes.get());
	}

	private static <T extends Component> T named(Container in, Class<T> type, String name)
	{
		for (Component child : in.getComponents())
		{
			T found = type.isInstance(child) && name.equals(child.getName()) ? type.cast(child)
				: child instanceof Container ? named((Container) child, type, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	/** The name players see can change. What their settings, targets and on/off switch are saved under can't. */
	@Test
	public void renamedWithoutLosingWhatsSaved() throws Exception
	{
		open(true, true);
		assertEquals("XP Tracker", plugin(XpTrackerPlugin.class).getName());
		assertEquals("XP Tracker Improved", plugin(GoalXpTrackerPlugin.class).getName());
		toggle(GoalXpTrackerPlugin.class, false);
		assertEquals("false", settings.get("runelite.goalxptrackerplugin"));
		assertEquals("goal-xp-tracker", XpTrackerConfig.class.getAnnotation(ConfigGroup.class).value());
	}

	private boolean hasRuneLitesBox(String skill)
	{
		return overlays.stream().anyMatch(o -> o.getPlugin() instanceof XpTrackerPlugin && o.getName().endsWith("XpInfoBoxOverlay" + skill));
	}

	private boolean hasOurBox(Skill skill)
	{
		return ((GoalXpTrackerPlugin) plugin(GoalXpTrackerPlugin.class)).hasOverlay(skill);
	}

	/** With both trackers as they come, and whichever of the two adds its option first. */
	@Test
	public void oneCanvasOptionThatIsOurs() throws Exception
	{
		for (Class<?> last : Arrays.asList(null, XpTrackerPlugin.class, GoalXpTrackerPlugin.class))
		{
			BothTrackersTest run = new BothTrackersTest();
			run.open(true, true);
			if (last != null)
			{
				run.toggle(last, false);
				run.toggle(last, true);
			}
			run.logIn();
			for (Skill skill : Skill.values())
			{
				assertEquals(Arrays.asList("Add to canvas"), run.canvasOptions(skill.getName()));
				run.menu.get("Add to canvas").accept(null);
				assertTrue(run.hasOurBox(skill));
				assertFalse(run.hasRuneLitesBox(skill.getName()));
				assertEquals(Arrays.asList("Remove from canvas"), run.canvasOptions(skill.getName()));
				run.menu.get("Remove from canvas").accept(null);
				assertFalse(run.hasOurBox(skill));
			}
			assertEquals("RuneLite's settings", null, run.settings.get(CANVAS_OPTION));
		}
	}

	/** Its box can be there from before ours was turned on. */
	@Test
	public void runeLitesBoxCanStillBeTakenOff() throws Exception
	{
		open(true, false);
		logIn();
		canvasOptions("Attack");
		menu.get("Add to canvas").accept(null);
		assertTrue(hasRuneLitesBox("Attack"));
		toggle(GoalXpTrackerPlugin.class, true);
		events.post(new GameTick());
		events.post(new GameTick());
		assertEquals(Set.of("Remove from canvas", "Add to canvas (Improved)"), Set.copyOf(canvasOptions("Attack")));
		menu.get("Remove from canvas").accept(null);
		assertFalse(hasRuneLitesBox("Attack"));
		assertEquals(Arrays.asList("Add to canvas"), canvasOptions("Attack"));
	}

	@Test
	public void everyOtherOptionStays() throws Exception
	{
		open(true, true);
		logIn();
		Runnable others = () ->
		{
			addEntry(MenuAction.CANCEL, "Cancel", "");
			addEntry(MenuAction.CC_OP, "Add to canvas", "<col=ff981f>Attack</col>");
			addEntry(MenuAction.RUNELITE, "Add to canvas", "<col=ff981f>Strength</col>");
			addEntry(MenuAction.RUNELITE, "Lookup", "<col=ff981f>Attack</col>");
		};
		int count = rightClick("Attack").size();
		before = others;
		assertEquals(count + 4, rightClick("Attack").size());
		after = others;
		assertEquals(count + 8, rightClick("Attack").size());
		// A menu without a skill
		entries.clear();
		others.run();
		events.post(new MenuOpened());
		assertEquals(4, entries.size());
	}

}
