package com.goalxptracker;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import net.runelite.api.WorldType;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.events.ProfileChanged;
import org.junit.After;
import static org.junit.Assert.assertEquals;
import org.junit.Test;
import org.mockito.Mockito;

/** Who gets the line in the chat about an update, and who doesn't. */
public class WhatsNewTest
{
	private static final String SAID = "XP Tracker Improved " + WhatsNew.VERSION + ": " + WhatsNew.LINE + "</col>";
	private static final List<String> NOTHING = Collections.emptyList();
	private final ReplicaTracker tracker = new ReplicaTracker();

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	private void play() throws Exception
	{
		tracker.launch().login().pass(1000);
		tracker.tick();
		tracker.tick();
	}

	private String seen()
	{
		return tracker.configured.get(WhatsNew.SEEN);
	}

	@Test
	public void aNewInstallHearsNothing() throws Exception
	{
		play();
		assertEquals(NOTHING, tracker.chat);
		assertEquals(WhatsNew.VERSION, seen());
		tracker.restart();
		tracker.tick();
		assertEquals(NOTHING, tracker.chat);
	}

	/** RuneLite was closed before they logged in for the first time. */
	@Test
	public void aNewInstallThatNeverLoggedInHearsNothingEither() throws Exception
	{
		tracker.launch();
		play();
		assertEquals(NOTHING, tracker.chat);
	}

	/** 1.2.1 and 1.2.2 didn't save which version they were. */
	@Test
	public void somebodyFromBeforeHearsItOnce() throws Exception
	{
		tracker.configured.put("newResetTime", "true");
		tracker.launch();
		assertEquals("not before they log in", NOTHING, tracker.chat);
		play();
		final List<String> once = Collections.singletonList("<col=9c3e00>" + SAID);
		assertEquals(once, tracker.chat);
		tracker.hop();
		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.toggleOffAndOn();
		tracker.restart();
		tracker.tick();
		assertEquals("hopping, another account, off and on, a restart", once, tracker.chat);
		assertEquals(WhatsNew.VERSION, seen());
	}

	@Test
	public void itsBrighterOnTheSeeThroughChatbox() throws Exception
	{
		tracker.configured.put(WhatsNew.SEEN, "1.2.2");
		tracker.resized = true;
		tracker.varbits.put(VarbitID.CHATBOX_TRANSPARENCY, 1);
		play();
		assertEquals(Collections.singletonList("<col=ef6b15>" + SAID), tracker.chat);
	}

	@Test
	public void onlyANewerVersionIsNews() throws Exception
	{
		for (String seen : Arrays.asList(WhatsNew.VERSION, WhatsNew.VERSION + ".1", "1.10.0", "99", "1.2.2", "1.0", "0.20.9"))
		{
			tracker.chat.clear();
			tracker.configured.put(WhatsNew.SEEN, seen);
			play();
			final boolean older = seen.equals("1.2.2") || seen.startsWith("1.0") || seen.startsWith("0");
			assertEquals(seen, older ? 1 : 0, tracker.chat.size());
			assertEquals(older ? WhatsNew.VERSION : seen, seen());
		}
	}

	/** Each RuneLite profile has its own settings, and so its own saved version. */
	@Test
	public void anotherProfileDoesntHearItAgain() throws Exception
	{
		tracker.configured.put(WhatsNew.SEEN, "1.2.2");
		play();
		for (String saved : new String[]{"newResetTime", null})
		{
			tracker.configured.clear();
			if (saved != null)
			{
				tracker.configured.put(saved, "true");
			}
			tracker.plugin.onProfileChanged(new ProfileChanged());
			tracker.tick();
			assertEquals(1, tracker.chat.size());
			assertEquals(WhatsNew.VERSION, seen());
		}
	}
}
