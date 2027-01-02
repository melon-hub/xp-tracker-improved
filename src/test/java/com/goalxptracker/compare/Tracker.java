package com.goalxptracker.compare;

import com.google.gson.Gson;
import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.awt.Canvas;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.util.stream.Collectors;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import net.runelite.api.Client;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.MenuEntry;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Skill;
import net.runelite.api.SpritePixels;
import net.runelite.api.WorldType;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.StatChanged;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.Notifier;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.config.Notification;
import net.runelite.client.config.RuneLiteConfig;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.game.SkillIconManager;
import net.runelite.client.game.SpriteManager;
import net.runelite.client.chat.ChatMessageManager;
import net.runelite.client.chat.QueuedMessage;
import net.runelite.client.game.chatbox.ChatboxInput;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.game.chatbox.ChatboxTextInput;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.DragAndDropReorderPane;
import net.runelite.client.ui.components.ProgressBar;
import net.runelite.client.ui.laf.RuneLiteLAF;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayManager;
import org.mockito.MockSettings;
import org.mockito.Mockito;

/**
 * One XP tracker, RuneLite's or ours, running against a pretend game. Both are driven only through the events
 * RuneLite sends and the buttons and menus a player uses, then read back from what they put on screen.
 */
public abstract class Tracker
{
	// The game
	/** This tracker's own time, so two can be played one after the other as if at once. */
	public long clock = 1_700_000_000_000L;
	public final Map<Skill, Integer> xp = new EnumMap<>(Skill.class);
	protected final Map<Integer, Integer> varps = new HashMap<>();
	private GameState gameState = GameState.LOGIN_SCREEN;
	private EnumSet<WorldType> worldType = EnumSet.of(WorldType.MEMBERS);
	private long account = 1;
	// RuneLite
	public final Map<String, Object> settings = new HashMap<>();
	/** Runs each time the tracker reads the setting with this name, to make something happen in the middle of its work. */
	public final Map<String, Runnable> whenRead = new HashMap<>();
	public final Map<String, String> saved = new LinkedHashMap<>();
	/** What RuneLite was asked to notify, when the setting that came with it is on. */
	public final List<String> notified = new ArrayList<>();
	/** What the plugin wrote in the chat. */
	public final List<String> chat = new ArrayList<>();
	public boolean resized;
	public final List<Overlay> overlays = new ArrayList<>();
	/** Ours for the skills tab's hover box, which RuneLite's doesn't have. Null when it's not on. */
	public Overlay hoverOverlay;
	/** Ours that shows every skill together, which RuneLite's doesn't have. Null when it's not on. */
	public Overlay canvasBoxOverlay;
	/** The box the game shows when hovering a skill, null when it doesn't. */
	public Widget hoverBox;
	public boolean menuOpen;
	public Point mouse = new Point(0, 0);
	public Dimension canvas = new Dimension(765, 503);
	private final Map<String, Consumer<MenuEntry>> menu = new LinkedHashMap<>();
	private final List<String> submitted = new ArrayList<>();
	/** Settings written through ConfigManager, such as each skill's bar colour. */
	public final Map<String, String> configured = new HashMap<>();
	private NavigationButton navButton;
	/** The last button whose panel the tracker opened by itself. */
	public NavigationButton opened;
	/** Every button this tracker has on RuneLite's sidebar now. */
	public final List<NavigationButton> sidebar = new ArrayList<>();
	private Predicate<String> prompt;
	/** What the open prompt says above what's typed. */
	public String promptText;
	private final Canvas gameCanvas = new Canvas();
	private Injector injector;
	/** The game's own artwork, and what a resource pack replaces. */
	public final Map<Integer, BufferedImage> sprites = new HashMap<>();
	public final Map<Integer, SpritePixels> pack = new HashMap<>();
	public final RuneLiteConfig runeLiteConfig = Mockito.mock(RuneLiteConfig.class, Mockito.CALLS_REAL_METHODS);
	/** Set to have work for the client thread wait for {@link #runClientThread}, as when another thread asks for it. */
	public boolean delayClientThread;
	private final Deque<Runnable> waiting = new ArrayDeque<>();
	/** The chatbox has another plugin's prompt in it. */
	private boolean foreignPrompt;
	/** Set for an account RuneLite hasn't saved anything for yet, which has no RuneScape profile. */
	public boolean noProfile;
	/** Runs once, halfway through saving the session, after it was read but before it's written. */
	public Runnable whileSaving;
	/** RuneLite only sends a plugin events once it has started. */
	private boolean starting;

	public static final Color GAME = new Color(70, 90, 45);
	private static final Gson GSON = new Gson();
	private static final SkillIconManager ICONS = new SkillIconManager();
	private static final Map<Method, MethodHandle> DEFAULTS = new ConcurrentHashMap<>();

	static
	{
		// The pictures are drawn in Swing's own look
		if (UIManager.getLookAndFeel() instanceof RuneLiteLAF)
		{
			UIManager.put("LabelUI", LazyLabelUI.class.getName());
		}
	}

	protected abstract Class<?> configClass();

	/** What reports your name to RuneLite after a session, or null when this tracker leaves that to RuneLite's. */
	protected abstract Class<?> xpClientClass();

	/** Makes a fresh plugin, as when RuneLite is started. */
	protected abstract void create(Injector injector);

	protected abstract void startUp() throws Exception;

	protected abstract void shutDown() throws Exception;

	protected abstract void send(Object event);

	protected abstract void tickSkillTimes();

	protected abstract void tickStateSave();

	protected abstract void moved(Skill skill, int position);

	protected abstract Skill skillOf(Component box);

	protected abstract String snapshot(Skill skill);

	/** Whether a session that the tracker saves now is kept. If not, the one saved before it goes too. */
	protected boolean saves()
	{
		return true;
	}

	/** Whether the tracker gets to see this saved session. */
	protected boolean restores(Object session)
	{
		return true;
	}

	/** What RuneLite calls an item of a skill's menu in the side panel, or null when it doesn't have it. */
	protected String originalItem(String item)
	{
		return item;
	}

	protected Tracker()
	{
		for (Skill skill : Skill.values())
		{
			xp.put(skill, skill == Skill.HITPOINTS ? 1154 : 0);
		}
	}

	private static MockSettings answering(org.mockito.stubbing.Answer<?> answer)
	{
		return Mockito.withSettings().stubOnly().defaultAnswer(answer);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private Object setting(Object config, Method method, Object[] args) throws Throwable
	{
		whenRead.getOrDefault(method.getName(), () ->
		{
		}).run();
		Object value = settings.getOrDefault(method.getName(), configured.get(method.getName()));
		if (value == null)
		{
			return DEFAULTS.computeIfAbsent(method, Tracker::defaultOf).bindTo(config).invokeWithArguments(args == null ? new Object[0] : args);
		}
		return method.getReturnType().isEnum() ? Enum.valueOf((Class) method.getReturnType(), (String) value) : value;
	}

	/** Runs what a settings interface itself answers when nothing's been set. */
	private static MethodHandle defaultOf(Method method)
	{
		try
		{
			Class<?> type = method.getDeclaringClass();
			return MethodHandles.privateLookupIn(type, MethodHandles.lookup()).unreflectSpecial(method, type);
		}
		catch (IllegalAccessException e)
		{
			throw new AssertionError(e);
		}
	}

	/** Where the player stands. */
	public WorldPoint location = new WorldPoint(3222, 3218, 0);
	public final Map<Integer, Integer> varbits = new HashMap<>();

	private Player player()
	{
		return (Player) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Player.class},
			(p, m, a) -> m.getName().equals("getName") ? "Player " + account : m.getName().equals("getWorldLocation") ? location : null);
	}

	public void configChanged(String key, String value)
	{
		ConfigChanged event = new ConfigChanged();
		event.setGroup("goal-xp-tracker");
		event.setKey(key);
		event.setOldValue(value == null ? configured.remove(key) : configured.put(key, value));
		event.setNewValue(value);
		if (!starting)
		{
			send(event);
		}
	}

	private Object game(String method, Object[] args)
	{
		switch (method)
		{
			case "getSkillExperience":
				return xp.get((Skill) args[0]);
			case "getOverallExperience":
				return xp.values().stream().mapToLong(Integer::longValue).sum();
			case "getVarpValue":
				return varps.getOrDefault((Integer) args[0], 0);
			case "getWidget":
				return (int) args[0] == InterfaceID.Stats.TOOLTIP ? hoverBox : null;
			case "isMenuOpen":
				return menuOpen;
			case "getMouseCanvasPosition":
				return mouse;
			case "getCanvas":
				return gameCanvas;
			case "getCanvasWidth":
				return canvas.width;
			case "getCanvasHeight":
				return canvas.height;
			case "getGameState":
				return gameState;
			case "getWorldType":
				return worldType;
			case "getAccountHash":
				return account;
			case "getVarbitValue":
				return varbits.getOrDefault((Integer) args[0], 0);
			case "getRealSkillLevel":
				return Experience.getLevelForXp(xp.get((Skill) args[0]));
			case "getLocalPlayer":
				return player();
			case "createMenuEntry":
				return menuEntry();
			case "isResized":
				return resized;
			case "getSpriteOverrides":
				return pack;
			default:
				throw new UnsupportedOperationException(method);
		}
	}

	private MenuEntry menuEntry()
	{
		String[] text = new String[2];
		return (MenuEntry) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{MenuEntry.class}, (p, m, a) ->
		{
			switch (m.getName())
			{
				case "setOption":
					text[0] = (String) a[0];
					return p;
				case "setTarget":
					text[1] = (String) a[0];
					return p;
				case "setType":
					return p;
				case "onClick":
					@SuppressWarnings("unchecked") Consumer<MenuEntry> onClick = (Consumer<MenuEntry>) a[0];
					menu.put(text[0] + " " + text[1], onClick);
					return p;
				default:
					throw new UnsupportedOperationException(m.getName());
			}
		});
	}

	private String profile()
	{
		return noProfile ? null : "profile" + account + worldType;
	}

	/** Starts RuneLite. Saved settings and state are still there, everything else is new. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public Tracker launch() throws Exception
	{
		FakeClock.install();
		overlays.clear();
		Client client = (Client) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Client.class},
			(p, m, a) -> game(m.getName(), a));
		// Not a mock: the trackers read their settings all the time, and Mockito looks up the caller of every call
		Object config = Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{configClass()}, this::setting);

		ClientThread clientThread = Mockito.mock(ClientThread.class, answering(i ->
		{
			if (i.getArgument(0) instanceof Runnable)
			{
				onClientThread(i.getArgument(0));
			}
			return null;
		}));
		OverlayManager overlayManager = Mockito.mock(OverlayManager.class, answering(i ->
		{
			switch (i.getMethod().getName())
			{
				case "add":
					if (i.getArgument(0).getClass().getSimpleName().equals("TargetHoverOverlay"))
					{
						hoverOverlay = i.getArgument(0);
						return true;
					}
					if (i.getArgument(0).getClass().getSimpleName().equals("CanvasBoxOverlay"))
					{
						canvasBoxOverlay = i.getArgument(0);
						return true;
					}
					return overlays.add(i.getArgument(0));
				case "remove":
					boolean removed = hoverOverlay == i.getArgument(0) || canvasBoxOverlay == i.getArgument(0);
					hoverOverlay = hoverOverlay == i.getArgument(0) ? null : hoverOverlay;
					canvasBoxOverlay = canvasBoxOverlay == i.getArgument(0) ? null : canvasBoxOverlay;
					return removed;
				case "removeIf":
					return overlays.removeIf(i.<Predicate<Overlay>>getArgument(0));
				case "anyMatch":
					return overlays.stream().anyMatch(i.<Predicate<Overlay>>getArgument(0));
				default:
					throw new UnsupportedOperationException(i.getMethod().getName());
			}
		}));
		ConfigManager configManager = Mockito.mock(ConfigManager.class, answering(i ->
		{
			Object[] a = i.getArguments();
			switch (i.getMethod().getName())
			{
				case "getConfigDescriptor":
					return i.callRealMethod();
				case "getProfile":
					return Mockito.mock(ConfigProfile.class);
				case "getRSProfileKey":
					return profile();
				case "setConfiguration":
					if (a.length == 3)
					{
						configChanged((String) a[1], (String) a[2]);
						return null;
					}
					if (!saves())
					{
						saved.remove(a[0] + "." + a[1] + "." + a[2]);
						return null;
					}
					final Runnable meanwhile = whileSaving;
					whileSaving = null;
					if (meanwhile != null)
					{
						meanwhile.run();
					}
					saved.put(a[0] + "." + a[1] + "." + a[2], GSON.toJson(a[3]));
					return null;
				case "unsetConfiguration":
					if (a.length == 2)
					{
						configChanged((String) a[1], null);
						return null;
					}
					saved.remove(a[0] + "." + a[1] + "." + a[2]);
					return null;
				case "getConfiguration":
					if (a.length == 2)
					{
						return configured.get((String) a[1]);
					}
					if (a.length == 3)
					{
						return a[2] instanceof String ? saved.get(a[0] + "." + a[1] + "." + a[2]) : null;
					}
					final Object session = GSON.fromJson(saved.get(a[0] + "." + a[1] + "." + a[2]), (Class<?>) a[3]);
					if (session != null && !restores(session))
					{
						saved.remove(a[0] + "." + a[1] + "." + a[2]);
						return null;
					}
					return session;
				case "getRSProfileConfiguration":
					return saved.get(a[0] + "." + profile() + "." + a[1]);
				case "setRSProfileConfiguration":
					saved.put(a[0] + "." + profile() + "." + a[1], (String) a[2]);
					return null;
				case "unsetRSProfileConfiguration":
					saved.remove(a[0] + "." + profile() + "." + a[1]);
					return null;
				default:
					throw new UnsupportedOperationException(i.getMethod().getName());
			}
		}));
		ChatMessageManager chatMessageManager = Mockito.mock(ChatMessageManager.class, answering(i ->
		{
			chat.add(i.<QueuedMessage>getArgument(0).getRuneLiteFormattedMessage());
			return null;
		}));
		Notifier notifier = Mockito.mock(Notifier.class, answering(i ->
		{
			if (i.<Notification>getArgument(0).isEnabled())
			{
				notified.add(i.getArgument(1));
			}
			return null;
		}));
		ClientToolbar toolbar = Mockito.mock(ClientToolbar.class, answering(i ->
		{
			if (i.getMethod().getName().equals("openPanel"))
			{
				opened = i.getArgument(0);
				opened.getPanel().onActivate();
				return null;
			}
			if (i.getMethod().getName().equals("addNavigation"))
			{
				sidebar.add(i.getArgument(0));
			}
			else
			{
				sidebar.remove(i.<NavigationButton>getArgument(0));
			}
			navButton = i.getMethod().getName().equals("addNavigation") ? i.getArgument(0) : null;
			return null;
		}));
		List<Predicate<String>> built = new ArrayList<>();
		ChatboxTextInput input = Mockito.mock(ChatboxTextInput.class, answering(i ->
		{
			if (i.getMethod().getName().equals("onDone"))
			{
				built.add(i.getArgument(0));
				prompt = delayClientThread ? prompt : i.getArgument(0);
			}
			// The real one opens on the client thread
			if (i.getMethod().getName().equals("build") && delayClientThread)
			{
				Predicate<String> opening = built.get(built.size() - 1);
				onClientThread(() ->
				{
					prompt = opening;
					foreignPrompt = false;
				});
			}
			if (i.getMethod().getName().equals("prompt"))
			{
				promptText = i.getArgument(0);
			}
			return i.getMock();
		}));
		ChatboxPanelManager chatbox = Mockito.mock(ChatboxPanelManager.class, answering(i ->
		{
			switch (i.getMethod().getName())
			{
				case "openTextInput":
					promptText = i.getArgument(0);
					return input;
				case "getCurrentInput":
					return foreignPrompt ? Mockito.mock(ChatboxInput.class) : prompt == null ? null : input;
				default:
					// Closing waits for the client thread too
					onClientThread(() ->
					{
						prompt = null;
						foreignPrompt = false;
					});
					return null;
			}
		}));
		Object xpClient = xpClientClass() == null ? null : Mockito.mock(xpClientClass(), answering(i ->
		{
			submitted.add(i.getArgument(0));
			return null;
		}));

		// No other plugins; BothTrackersTest has RuneLite's and ours on together
		PluginManager pluginManager = Mockito.mock(PluginManager.class, answering(i -> Collections.emptyList()));

		SpriteManager spriteManager = Mockito.mock(SpriteManager.class, answering(i -> sprites.get(i.<Integer>getArgument(0))));

		injector = Guice.createInjector(new AbstractModule()
		{
			@Override
			protected void configure()
			{
				bind(Client.class).toInstance(client);
				bind((Class) configClass()).toInstance(config);
				if (xpClient != null)
				{
					bind((Class) xpClientClass()).toInstance(xpClient);
				}
				bind(ClientThread.class).toInstance(clientThread);
				bind(SpriteManager.class).toInstance(spriteManager);
				bind(RuneLiteConfig.class).toInstance(runeLiteConfig);
				bind(OverlayManager.class).toInstance(overlayManager);
				bind(ConfigManager.class).toInstance(configManager);
				bind(ClientToolbar.class).toInstance(toolbar);
				bind(ChatboxPanelManager.class).toInstance(chatbox);
				bind(SkillIconManager.class).toInstance(ICONS);
				bind(Notifier.class).toInstance(notifier);
				bind(ChatMessageManager.class).toInstance(chatMessageManager);
				bind(PluginManager.class).toInstance(pluginManager);
			}
		});
		create(injector);
		start();
		return this;
	}

	private void start() throws Exception
	{
		starting = true;
		startUp();
		starting = false;
	}

	// What RuneLite and the game do

	private void onClientThread(Runnable work)
	{
		if (delayClientThread)
		{
			waiting.add(work);
		}
		else
		{
			work.run();
		}
	}

	/** Runs what's waiting for the client thread, in the order it was asked for. */
	public void runClientThread()
	{
		while (!waiting.isEmpty())
		{
			waiting.poll().run();
		}
	}

	public boolean isClientThreadWaiting()
	{
		return !waiting.isEmpty();
	}

	/** Another plugin opens a prompt of its own. */
	public void openForeignPrompt()
	{
		onClientThread(() ->
		{
			prompt = typed -> true;
			foreignPrompt = true;
		});
	}

	public boolean isForeignPromptOpen()
	{
		return foreignPrompt;
	}

	/** Hops to another kind of world, which has its own RuneScape profile. */
	public void hopTo(WorldType world, WorldType... more)
	{
		String before = profile();
		worldType = EnumSet.of(world, more);
		send(new RuneScapeProfileChanged(before, profile()));
		hop();
	}

	public void state(GameState state)
	{
		gameState = state;
		GameStateChanged event = new GameStateChanged();
		event.setGameState(state);
		send(event);
	}

	public Tracker login()
	{
		state(GameState.LOGGING_IN);
		state(GameState.LOADING);
		state(GameState.LOGGED_IN);
		return synced();
	}

	public void hop()
	{
		state(GameState.HOPPING);
		state(GameState.LOADING);
		state(GameState.LOGGED_IN);
		synced();
	}

	private Tracker synced()
	{
		for (Skill skill : Skill.values())
		{
			stat(skill);
		}
		tick();
		tick();
		return this;
	}

	public void logout()
	{
		state(GameState.LOGIN_SCREEN);
	}

	public void switchTo(long account, WorldType world)
	{
		changeProfile(account, world);
		login();
	}

	/** The first half of {@link #switchTo}: RuneLite already knows the other account, but it isn't logged in yet. */
	public void changeProfile(long account, WorldType world)
	{
		logout();
		String before = profile();
		noProfile = false;
		this.account = account;
		this.worldType = EnumSet.of(world);
		send(new RuneScapeProfileChanged(before, profile()));
	}

	/** RuneLite saves something for an account for the first time. */
	public void createProfile()
	{
		noProfile = false;
		send(new RuneScapeProfileChanged(null, profile()));
	}

	/** Closes RuneLite normally and starts it again. */
	public void restart() throws Exception
	{
		logout();
		send(new net.runelite.client.events.ClientShutdown());
		launch();
		login();
	}

	public void toggleOffAndOn() throws Exception
	{
		shutDown();
		start();
		// RuneLite starts plugins mid-session without a login, so the next ticks set it up
		tick();
		tick();
	}

	/**
	 * When XP was lost while away, a tick in RuneLite's both queues rows for Swing and takes all rows out straight away. Which
	 * are left would depend on how quick Swing is, so it waits for the tick here.
	 */
	public void tick()
	{
		CountDownLatch done = new CountDownLatch(1);
		SwingUtilities.invokeLater(() ->
		{
			try
			{
				done.await();
			}
			catch (InterruptedException e)
			{
				throw new AssertionError(e);
			}
		});
		try
		{
			send(new GameTick());
		}
		finally
		{
			done.countDown();
		}
	}

	private void stat(Skill skill)
	{
		int now = xp.get(skill);
		int level = now < 0 ? 1 : Math.min(99, net.runelite.api.Experience.getLevelForXp(now));
		send(new StatChanged(skill, now, level, level));
		flush(); // Drops are far enough apart in the game for the panel to catch up
	}

	public Tracker setXp(Skill skill, int total)
	{
		xp.put(skill, total);
		stat(skill);
		return this;
	}

	public void gain(Skill skill, int amount)
	{
		setXp(skill, xp.get(skill) + amount);
	}

	/** Lets time pass; the plugin's own timer runs at each step. */
	public Tracker pass(long... steps)
	{
		for (long step : steps)
		{
			FakeClock.set(FakeClock.now() + step);
			tickSkillTimes();
		}
		return this;
	}

	public void autosave()
	{
		tickStateSave();
	}

	public Tracker inGameGoal(Skill skill, int start, int end)
	{
		varps.put(varp(skill, "START"), start);
		varps.put(varp(skill, "END"), end);
		return this;
	}

	protected static int varp(Skill skill, String end)
	{
		try
		{
			return VarPlayerID.class.getField("XPDROPS_" + skill.name() + "_" + end).getInt(null);
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	// What the player does

	/** Right-clicks a skill in the skills tab and returns the options the tracker added. */
	/** The game draws many times between two clicks. */
	protected void nextFrame()
	{
	}

	public List<String> rightClick(Skill skill)
	{
		nextFrame();
		menu.clear();
		MenuEntry guide = (MenuEntry) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{MenuEntry.class}, (p, m, a) ->
		{
			switch (m.getName())
			{
				case "getOption":
					return "View <col=ff981f>" + skill.getName() + "</col> guide";
				case "getParam1":
					return InterfaceID.Stats.ATTACK;
				default:
					throw new UnsupportedOperationException(m.getName());
			}
		});
		send(new MenuEntryAdded(guide));
		return new ArrayList<>(menu.keySet());
	}

	public Tracker choose(Skill skill, String option)
	{
		rightClick(skill);
		return click(skill, option);
	}

	/** Picks from the menu that's already open. */
	public Tracker click(Skill skill, String option)
	{
		String of = " <col=ff981f>" + skill.getName() + "</col>";
		// One and the same, called by what it does right now
		menu.getOrDefault(option + of, option.equals("Set target") ? menu.get("Change target" + of) : null).accept(null);
		return this;
	}

	/** Right-clicks, picks "Set target" and types. Returns false when the prompt stayed open. */
	public boolean typeTarget(Skill skill, String typed)
	{
		choose(skill, "Set target");
		return answer(typed);
	}

	public boolean isPromptOpen()
	{
		return prompt != null;
	}

	/** Types into the open prompt and presses Enter. */
	public boolean answer(String typed)
	{
		boolean accepted = prompt.test(typed);
		if (accepted)
		{
			prompt = null;
		}
		return accepted;
	}

	/** Picks from the right-click menu of a skill's box in the side panel, or of the totals when skill is null. */
	public void panelMenu(Skill skill, String item)
	{
		for (JMenuItem shown : openPanelMenu(skill))
		{
			if (shown.getText().equals(item) || item.equals(originalItem(shown.getText())))
			{
				shown.doClick(0);
				return;
			}
		}
		throw new AssertionError("no menu item " + item);
	}

	/** The words in a side panel right-click menu, as they are right now. */
	public List<String> panelMenuItems(Skill skill)
	{
		return openPanelMenu(skill).stream().map(JMenuItem::getText).collect(Collectors.toList());
	}

	/** Same, with a line between groups as "-" and what can't be picked now in brackets. */
	public List<String> panelMenuAsDrawn(Skill skill)
	{
		openPanelMenu(skill);
		List<String> drawn = new ArrayList<>();
		for (Component c : ((JComponent) ((Container) box(skill)).getComponent(0)).getComponentPopupMenu().getComponents())
		{
			if (c.isVisible())
			{
				String text = c instanceof JMenuItem ? ((JMenuItem) c).getText() : "-";
				drawn.add(c.isEnabled() ? text : "(" + text + ")");
			}
		}
		return drawn;
	}

	/** What a skill's side panel menu can do, in RuneLite's words and order. */
	public List<String> panelMenuInOriginalWords(Skill skill)
	{
		List<String> order = Arrays.asList("Open Wise Old Man", "Reset", "Reset others", "Reset/hr", "Pause", "Unpause", "Add to canvas", "Remove from canvas");
		return panelMenuItems(skill).stream().map(this::originalItem).filter(Objects::nonNull)
			.sorted(Comparator.comparing(order::indexOf)).collect(Collectors.toList());
	}

	private List<JMenuItem> openPanelMenu(Skill skill)
	{
		nextFrame();
		Component where = skill == null ? overallPanel() : ((Container) box(skill)).getComponent(0);
		JPopupMenu popup = ((JComponent) where).getComponentPopupMenu();
		for (PopupMenuListener listener : popup.getPopupMenuListeners())
		{
			if (listener.getClass().getName().startsWith("javax.swing"))
			{
				continue; // Swing's own, for keyboard focus
			}
			listener.popupMenuWillBecomeVisible(new PopupMenuEvent(popup));
		}
		List<JMenuItem> items = new ArrayList<>();
		for (Component c : popup.getComponents())
		{
			if (c instanceof JMenuItem && c.isVisible())
			{
				items.add((JMenuItem) c);
			}
		}
		return items;
	}

	/** Clicks a skill's box in the side panel, which folds or unfolds it. */
	public void clickBox(Skill skill)
	{
		Component container = ((Container) box(skill)).getComponent(0);
		MouseEvent click = new MouseEvent(container, MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false, MouseEvent.BUTTON1);
		for (MouseListener listener : container.getMouseListeners())
		{
			listener.mouseClicked(click);
		}
	}

	/** Drags a skill's box to another place in the side panel. */
	public void drag(Skill skill, int position)
	{
		Component box = box(skill);
		((DragAndDropReorderPane) box.getParent()).setPosition(box, position);
		moved(skill, position);
	}

	// What's on screen

	/** What the sidebar button opens. */
	public PluginPanel sidebarPanel()
	{
		return navButton.getPanel();
	}

	/** The part of it that tracks skills. */
	public JComponent panel()
	{
		return navButton.getPanel();
	}

	private Component overallPanel()
	{
		return ((Container) panel().getComponent(0)).getComponent(0);
	}

	public Container boxes()
	{
		final Container layout = (Container) panel().getComponent(0);
		return (Container) layout.getComponent(layout.getComponentCount() - 1);
	}

	public List<Skill> skillsInPanel()
	{
		flush();
		List<Skill> skills = new ArrayList<>();
		for (Component box : boxes().getComponents())
		{
			skills.add(skillOf(box));
		}
		return skills;
	}

	protected Component box(Skill skill)
	{
		flush();
		for (Component box : boxes().getComponents())
		{
			if (skillOf(box) == skill)
			{
				return box;
			}
		}
		throw new AssertionError(skill + " isn't in the panel");
	}

	protected static void flush()
	{
		try
		{
			SwingUtilities.invokeAndWait(() ->
			{
			});
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
	}

	/** Every number and word this tracker shows or saves. */
	public String read()
	{
		flush();
		StringBuilder out = new StringBuilder();
		for (Skill skill : Skill.values())
		{
			out.append(skill).append(' ').append(snapshot(skill)).append('\n');
		}
		describe(panel(), out);
		out.append("menu ").append(rightClick(Skill.ATTACK)).append('\n');
		out.append("panel menu all ").append(panelMenuItems(null)).append('\n');
		for (Skill skill : skillsInPanel())
		{
			out.append("panel menu ").append(skill).append(' ').append(panelMenuInOriginalWords(skill)).append('\n');
		}
		out.append("saved ").append(saved).append('\n');
		out.append("submitted ").append(submitted).append('\n');
		out.append("canvas");
		for (Overlay overlay : overlays)
		{
			out.append(' ').append(overlay.getName());
		}
		out.append('\n');
		return out.toString();
	}

	public String read(Skill skill)
	{
		return snapshot(skill);
	}

	/** Labels and tooltips, one per line, as they'd be read off the side panel. */
	public String panelText()
	{
		flush();
		StringBuilder out = new StringBuilder();
		describe(panel(), out);
		return out.toString();
	}

	private static void describe(Component c, StringBuilder out)
	{
		if (!c.isVisible() || "shrinkAll".equals(c.getName()))
		{
			return;
		}
		if (c instanceof JLabel && ((JLabel) c).getText() != null)
		{
			out.append(((JLabel) c).getText()).append('\n');
		}
		if (c instanceof JComponent && ((JComponent) c).getToolTipText() != null)
		{
			out.append("hover: ").append(((JComponent) c).getToolTipText()).append('\n');
		}
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				describe(child, out);
			}
		}
	}

	public boolean onCanvas(Skill skill)
	{
		return overlays.stream().anyMatch(o -> o.getName().endsWith("XpInfoBoxOverlay" + skill.getName()));
	}

	/** The words on the boxes on the game screen, in the order they're drawn. */
	public List<String> canvasWords()
	{
		return overlays.stream().flatMap(o -> words(o).stream()).collect(Collectors.toList());
	}

	/** What an overlay writes, without the shadows and outlines that repeat it. */
	public static List<String> words(Overlay overlay)
	{
		Graphics2D real = new BufferedImage(400, 400, BufferedImage.TYPE_INT_ARGB).createGraphics();
		List<String> words = new ArrayList<>();
		Graphics2D spy = Mockito.mock(Graphics2D.class, answering(i ->
		{
			if (i.getMethod().getName().equals("drawString"))
			{
				String word = i.getArgument(0).toString();
				if (words.isEmpty() || !words.get(words.size() - 1).equals(word))
				{
					words.add(word);
				}
			}
			return i.getMethod().invoke(real, i.getArguments());
		}));
		overlay.render(spy);
		return words;
	}

	/** Draws the boxes on the game screen, under each other. */
	public BufferedImage drawCanvas()
	{
		return drawCanvas(GAME);
	}

	public BufferedImage drawCanvas(Color background)
	{
		return drawCanvas(background, (overlay, graphics) -> graphics);
	}

	/** The same, with each box drawing through something that can change what it writes. */
	public BufferedImage drawCanvas(Color background, BiFunction<Overlay, Graphics2D, Graphics2D> through)
	{
		BufferedImage image = null;
		// RuneLite draws every frame, and a box only settles into place after its first
		for (int frame = 0; frame < 3; frame++)
		{
			image = new BufferedImage(137, 60 * Math.max(1, overlays.size()), BufferedImage.TYPE_INT_RGB);
			Graphics2D graphics = image.createGraphics();
			graphics.setColor(background);
			graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
			int y = 0;
			for (Overlay overlay : overlays)
			{
				Graphics2D g = (Graphics2D) graphics.create(4, y + 4, 133, 56);
				overlay.render(through.apply(overlay, g));
				g.dispose();
				y += 60;
			}
			graphics.dispose();
		}
		return image;
	}

	/** Draws the side panel at the width it has in RuneLite. */
	public BufferedImage drawPanel()
	{
		return drawPanel(false);
	}

	/** Off screen, the bar's text is only half drawn unless Swing thinks it's showing. The comparisons leave it out and read it. */
	public BufferedImage drawPanel(boolean barText)
	{
		flush();
		JComponent panel = panel();
		BufferedImage[] image = new BufferedImage[1];
		try
		{
			SwingUtilities.invokeAndWait(() ->
			{
				if (barText)
				{
					navButton.getPanel().addNotify();
				}
				Dimension size = new Dimension(net.runelite.client.ui.PluginPanel.PANEL_WIDTH, 0);
				for (int pass = 0; pass < 3; pass++)
				{
					forgetSizes(panel);
					size.height = Math.max(60, panel.getPreferredSize().height);
					panel.setSize(size);
					layOut(panel);
				}
				image[0] = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
				Graphics2D graphics = image[0].createGraphics();
				if (!barText)
				{
					showBarText(panel, false);
				}
				panel.printAll(graphics);
				graphics.dispose();
				showBarText(panel, true);
				if (barText)
				{
					// Mouse events can't cope with a panel that's showing without a window
					((net.runelite.client.ui.PluginPanel) panel).getWrappedPanel().removeNotify();
				}
			});
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
		return image[0];
	}

	private static void showBarText(Component c, boolean visible)
	{
		if (c instanceof JLabel && SwingUtilities.getAncestorOfClass(ProgressBar.class, c) != null)
		{
			c.setVisible(visible);
		}
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				showBarText(child, visible);
			}
		}
	}

	/**
	 * Swing wraps html labels depending on the sizes they had before, which varies from run to run even for the
	 * same tracker, so give each one its text afresh and measure everything again.
	 */
	private static void forgetSizes(Component c)
	{
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				forgetSizes(child);
			}
		}
		if (c instanceof JLabel && ((JLabel) c).getText() != null)
		{
			String text = ((JLabel) c).getText();
			((JLabel) c).setText(null);
			((JLabel) c).setText(text);
		}
		c.invalidate();
	}

	protected static void layOut(Container container)
	{
		container.doLayout();
		for (Component child : container.getComponents())
		{
			if (child instanceof Container)
			{
				layOut((Container) child);
			}
		}
	}
}
