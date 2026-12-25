package com.goalxptracker;

import com.google.gson.Gson;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.ScheduledExecutorService;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.GameStateChanged;
import net.runelite.client.RuneLite;
import net.runelite.client.account.SessionManager;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.ProfileManager;
import net.runelite.client.eventbus.EventBus;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.task.Schedule;
import net.runelite.http.api.RuneLiteAPI;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import org.junit.Test;
import org.mockito.Mockito;

/** The session is saved and comes back through RuneLite's own events and settings, not the tests' stand-ins for them. */
public class SessionSavingTest
{
	private final RealSaving tracker = new RealSaving();

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	private void train() throws Exception
	{
		tracker.launch().login();
		// The first thing saved for an account gives it a RuneScape profile
		tracker.typeTarget(Skill.ATTACK, "50");
		tracker.gain(Skill.ATTACK, 500);
	}

	private int gained()
	{
		return tracker.plugin.getSkillSnapshot(Skill.ATTACK).getXpGainedInSession();
	}

	@Test
	public void savedWhenSwitchingAccounts() throws Exception
	{
		train();
		tracker.switchTo(2, WorldType.MEMBERS);
		assertEquals(0, gained());
		tracker.switchTo(1, WorldType.MEMBERS);
		assertEquals(500, gained());
	}

	@Test
	public void savedWhenRuneLiteCloses() throws Exception
	{
		train();
		tracker.restart();
		assertEquals(500, gained());
	}

	@Test
	public void savedEveryMinute() throws Exception
	{
		final Schedule save = GoalXpTrackerPlugin.class.getMethod("tickStateSave").getAnnotation(Schedule.class);
		assertEquals(1, save.period());
		assertEquals(ChronoUnit.MINUTES, save.unit());
		assertFalse("it has to run on the game's thread", save.asynchronous());
		final Schedule time = GoalXpTrackerPlugin.class.getMethod("tickSkillTimes").getAnnotation(Schedule.class);
		assertEquals(1, time.period());
		assertEquals(ChronoUnit.SECONDS, time.unit());
	}

	/**
	 * RuneLite gives an account a profile for each kind of world once its player is seen there. When that is isn't in its
	 * source, so this tries it before, between and after the two game ticks that the tracker waits for.
	 */
	@Test
	public void firstTimeOnAnotherKindOfWorldStartsClean() throws Exception
	{
		for (int seenAfter = 0; seenAfter <= 2; seenAfter++)
		{
			final RealSaving tracker = new RealSaving();
			tracker.playerSeenAfter = seenAfter;
			tracker.launch().login();
			tracker.typeTarget(Skill.ATTACK, "50");
			tracker.gain(Skill.ATTACK, 500);
			tracker.hopTo(WorldType.BETA_WORLD);
			assertEquals("after tick " + seenAfter, 0, tracker.plugin.getSkillSnapshot(Skill.ATTACK).getXpGainedInSession());
			assertNull("after tick " + seenAfter, tracker.plugin.getTarget(Skill.ATTACK));
			tracker.gain(Skill.ATTACK, 10);
			tracker.hopTo(WorldType.MEMBERS);
			assertEquals("after tick " + seenAfter, 500, tracker.plugin.getSkillSnapshot(Skill.ATTACK).getXpGainedInSession());
			assertNotNull("after tick " + seenAfter, tracker.plugin.getTarget(Skill.ATTACK));
		}
	}

	/** Our tracker on RuneLite's real EventBus and ConfigManager. What goes to disk is a temporary file. */
	static class RealSaving extends ReplicaTracker
	{
		private final EventBus eventBus = new EventBus(e ->
		{
			throw new AssertionError(e);
		});
		ConfigManager configManager;
		/** Only needed to switch RuneLite profiles. */
		ProfileManager profiles;
		SessionManager sessions;
		/** How many game ticks after a login or hop the game shows the player, or never when negative. */
		int playerSeenAfter = -1;
		private int ticks;

		private void playerSeen()
		{
			if (ticks == playerSeenAfter)
			{
				// What RuneLite does then
				configManager.setRSProfileConfiguration(ConfigManager.RSPROFILE_GROUP, ConfigManager.RSPROFILE_DISPLAY_NAME, "Player");
			}
		}

		@Override
		public void tick()
		{
			super.tick();
			ticks++;
			playerSeen();
		}

		@Override
		protected void create(Injector injector)
		{
			super.create(injector);
			try
			{
				if (configManager == null)
				{
					configManager = configManager(injector.getInstance(Client.class));
				}
				set(GoalXpTrackerPlugin.class, plugin, "configManager", configManager);
			}
			catch (ReflectiveOperationException | IOException e)
			{
				throw new AssertionError(e);
			}
		}

		/** As RuneLite makes it, but without its profile files and the server they can be kept on. */
		private ConfigManager configManager(Client client) throws ReflectiveOperationException, IOException
		{
			// How RuneLite finds what turns a session into text
			RuneLite.setInjector(Guice.createInjector(binder -> binder.bind(Gson.class).toInstance(RuneLiteAPI.GSON)));
			final Constructor<?> constructor = ConfigManager.class.getDeclaredConstructors()[0];
			constructor.setAccessible(true);
			final ConfigManager made = (ConfigManager) constructor.newInstance(
				null, Mockito.mock(ScheduledExecutorService.class), eventBus, client, RuneLiteAPI.GSON, null, profiles, sessions);
			// Switching profiles does save them
			final File file = File.createTempFile("profile", ".properties");
			file.deleteOnExit();
			for (String name : new String[]{"configProfile", "rsProfileConfigProfile"})
			{
				final Constructor<?> data = ConfigManager.class.getDeclaredField(name).getType().getDeclaredConstructor(File.class);
				data.setAccessible(true);
				set(ConfigManager.class, made, name, data.newInstance(file));
			}
			return made;
		}

		private static void set(Class<?> type, Object in, String name, Object value) throws ReflectiveOperationException
		{
			final Field field = type.getDeclaredField(name);
			field.setAccessible(true);
			field.set(in, value);
		}

		@Override
		protected void startUp() throws Exception
		{
			super.startUp();
			eventBus.register(plugin);
		}

		@Override
		public void restart() throws Exception
		{
			final GoalXpTrackerPlugin closed = plugin;
			logout();
			send(new net.runelite.client.events.ClientShutdown());
			eventBus.unregister(closed);
			launch();
			login();
		}

		@Override
		protected void send(Object event)
		{
			if (!(event instanceof RuneScapeProfileChanged))
			{
				eventBus.post(event);
				if (event instanceof GameStateChanged && ((GameStateChanged) event).getGameState() == GameState.LOGGED_IN)
				{
					ticks = 0;
					playerSeen();
				}
				return;
			}
			try
			{
				// RuneLite sends this one itself, when it sees the account has changed
				final Method update = ConfigManager.class.getDeclaredMethod("updateRSProfile");
				update.setAccessible(true);
				update.invoke(configManager);
			}
			catch (ReflectiveOperationException e)
			{
				throw new AssertionError(e);
			}
		}
	}
}
