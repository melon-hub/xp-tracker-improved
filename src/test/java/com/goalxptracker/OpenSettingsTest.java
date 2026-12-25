package com.goalxptracker;

import java.awt.Color;
import java.awt.Component;
import java.awt.event.MouseEvent;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.client.account.SessionManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ConfigProfile;
import net.runelite.client.config.ProfileManager;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayMenuEntry;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * The ways to our settings from outside the side panel.
 */
public class OpenSettingsTest
{
	private static final String BOX = "openVisualSettings";

	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.launch().login().pass(1000);
	}

	/** RuneLite sends these. */
	@Test
	public void theBoxOnRuneLitesPage() throws Exception
	{
		tracker.configChanged(BOX, "false");
		settle();
		assertNull("only got its default, as in a new profile", tracker.opened);
		for (String clicked : new String[]{"true", "false", "true"})
		{
			SwingUtilities.invokeAndWait(() -> tracker.configChanged(BOX, clicked));
			opensOurSettings();
		}
	}

	/** RuneLite puts every setting back, then tells the plugin. */
	@Test
	public void resettingRuneLitesPageOpensNothing() throws Exception
	{
		tracker.configured.put(BOX, "true");
		SwingUtilities.invokeAndWait(() ->
		{
			tracker.configChanged(BOX, "false");
			tracker.plugin.resetConfiguration();
		});
		settle();
		assertNull(tracker.opened);
	}

	@Test
	public void configureOnTheCanvas() throws Exception
	{
		tracker.gain(Skill.FISHING, 100);
		tracker.typeTarget(Skill.FISHING, "50");
		configure(tracker.overlays.get(0));
		opensOurSettings();
		configure(tracker.canvasBoxOverlay);
		opensOurSettings();
	}

	/** Each tab is a button from edge to edge. The open one and the one under the mouse are lighter. */
	@Test
	public void tabsLookLikeButtons() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			final Component trackerTab = ReplicaTracker.find(tracker.sidebarPanel(), "Tracker");
			final Component settingsTab = ReplicaTracker.find(tracker.sidebarPanel(), "Settings");
			for (Component closed : new Component[]{settingsTab, trackerTab})
			{
				final Component open = closed == settingsTab ? trackerTab : settingsTab;
				final Color rest = closed.getBackground();
				assertTrue(closed.isOpaque() && open.isOpaque());
				assertTrue(brightness(open) > brightness(closed));
				ReplicaTracker.mouse(closed, MouseEvent.MOUSE_ENTERED, 1, 1);
				assertTrue(brightness(closed) > rest.getRed() && brightness(closed) < brightness(open));
				ReplicaTracker.mouse(closed, MouseEvent.MOUSE_EXITED, 1, 1);
				assertEquals(rest, closed.getBackground());

				final Color opened = open.getBackground();
				ReplicaTracker.mouse(closed, MouseEvent.MOUSE_ENTERED, 1, 1);
				ReplicaTracker.mouse(closed, MouseEvent.MOUSE_PRESSED, 1, 1);
				ReplicaTracker.mouse(closed, MouseEvent.MOUSE_EXITED, 1, 1);
				assertEquals(opened, closed.getBackground());
				assertEquals(rest, open.getBackground());
			}
		});
	}

	private static int brightness(Component tab)
	{
		return tab.getBackground().getRed();
	}

	private void opensOurSettings() throws Exception
	{
		settle();
		assertEquals(tracker.sidebar.get(0), tracker.opened);
		assertNotNull(tracker.page(SettingsPanel.class));
		tracker.opened = null;
		ReplicaTracker.press(ReplicaTracker.find(tracker.sidebarPanel(), "Tracker"));
		assertNull(tracker.page(SettingsPanel.class));
	}

	private static void settle() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> { });
	}

	/** As OverlayManager does when it's clicked. */
	@SuppressWarnings("unchecked")
	private static void configure(Overlay overlay) throws Exception
	{
		OverlayMenuEntry entry = overlay.getMenuEntries().stream().filter(e -> e.getOption().equals("Configure")).findFirst().get();
		Field callback = OverlayMenuEntry.class.getDeclaredField("callback");
		callback.setAccessible(true);
		((Consumer<Object>) callback.get(entry)).accept(null);
	}

	/** RuneLite changes each setting that differs, from a background thread, then says the profile changed. */
	@Test
	public void switchingProfileOpensNothing() throws Exception
	{
		tracker.configured.put(BOX, "false");
		for (String value : new String[]{"true", "false", null})
		{
			tracker.configChanged(BOX, value);
			// The side panel's thread can get a turn before the profile event
			settle();
			tracker.plugin.onProfileChanged(new ProfileChanged());
			settle();
			assertNull("opened by itself for " + value, tracker.opened);
		}
	}

	/** The whole way through RuneLite's own code: its profile list is clicked, and it decides which thread changes the settings. */
	@Test
	public void clickingAnotherProfileInRuneLiteOpensNothing() throws Exception
	{
		final SessionSavingTest.RealSaving real = onProfile1();

		// Clicking the box does open them, so the switch below could too
		real.configManager.setConfiguration("goal-xp-tracker", BOX, "false");
		SwingUtilities.invokeAndWait(() -> real.configManager.setConfiguration("goal-xp-tracker", BOX, "true"));
		settle();
		assertNotNull(real.opened);
		real.opened = null;

		final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
		final Class<?> type = Class.forName("net.runelite.client.plugins.config.ProfilePanel");
		final Object list = Mockito.mock(type, Mockito.CALLS_REAL_METHODS);
		field(type, "profileManager").set(list, real.profiles);
		field(type, "configManager").set(list, real.configManager);
		field(type, "executor").set(list, executor);
		final Method click = type.getDeclaredMethod("switchToProfile", long.class);
		click.setAccessible(true);
		SwingUtilities.invokeAndWait(() ->
		{
			try
			{
				click.invoke(list, 3L);
			}
			catch (ReflectiveOperationException e)
			{
				throw new AssertionError(e);
			}
		});
		executor.shutdown();
		assertTrue(executor.awaitTermination(10, TimeUnit.SECONDS));
		settle();
		assertNull("the box did change", real.configManager.getConfiguration("goal-xp-tracker", BOX));
		assertNull("opened by itself", real.opened);
	}

	/** The switch is on another thread, so a drag from just before it can still be waiting for Swing. */
	@Test
	public void draggingAColourNeverChangesTheNextProfile() throws Exception
	{
		final SessionSavingTest.RealSaving real = onProfile1();
		final AtomicReference<Consumer<Color>> drag = new AtomicReference<>();
		final RuneliteColorPicker picker = Mockito.mock(RuneliteColorPicker.class);
		Mockito.doAnswer(i ->
		{
			drag.set(i.getArgument(0));
			return null;
		}).when(picker).setOnColorChange(Mockito.any());
		final ColorPickerManager pickers = Mockito.mock(ColorPickerManager.class);
		Mockito.when(pickers.create(Mockito.nullable(Component.class), Mockito.any(), Mockito.any(), Mockito.anyBoolean())).thenReturn(picker);
		field(GoalXpTrackerPlugin.class, "colorPickerManager").set(real.plugin, pickers);

		SwingUtilities.invokeAndWait(() ->
		{
			real.plugin.openBarColorPicker(Skill.ATTACK, null);
			drag.get().accept(Color.RED);
		});
		assertEquals("#FF0000", real.configManager.getConfiguration("goal-xp-tracker", "barColor_ATTACK"));

		final CountDownLatch switched = new CountDownLatch(1);
		SwingUtilities.invokeLater(() ->
		{
			try
			{
				switched.await(10, TimeUnit.SECONDS);
			}
			catch (InterruptedException e)
			{
				throw new AssertionError(e);
			}
			if (drag.get() != null)
			{
				drag.get().accept(Color.BLUE);
			}
		});
		try
		{
			real.configManager.switchProfile(profile(3));
		}
		finally
		{
			switched.countDown();
		}
		settle();
		assertNull(real.configManager.getConfiguration("goal-xp-tracker", "barColor_ATTACK"));
		Mockito.verify(picker).dispose();
	}

	/** With RuneLite's own way of keeping settings, and a profile 3 to switch to. */
	private static SessionSavingTest.RealSaving onProfile1() throws Exception
	{
		final SessionSavingTest.RealSaving real = new SessionSavingTest.RealSaving();
		final ProfileManager.Lock lock = Mockito.mock(ProfileManager.Lock.class);
		real.profiles = Mockito.mock(ProfileManager.class);
		Mockito.when(real.profiles.lock()).thenReturn(lock);
		real.sessions = Mockito.mock(SessionManager.class);
		real.launch().login();
		field(ConfigManager.class, "profile").set(real.configManager, profile(1));
		field(ConfigManager.class, "rsProfile").set(real.configManager, profile(2));
		final ConfigProfile other = profile(3);
		Mockito.when(lock.findProfile(Mockito.anyLong())).thenAnswer(i -> i.<Long>getArgument(0) == 3 ? other : profile(i.getArgument(0)));
		return real;
	}

	private static ConfigProfile profile(long id) throws ReflectiveOperationException
	{
		final Constructor<ConfigProfile> constructor = ConfigProfile.class.getDeclaredConstructor(long.class);
		constructor.setAccessible(true);
		return constructor.newInstance(id);
	}

	private static Field field(Class<?> type, String name) throws ReflectiveOperationException
	{
		final Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
