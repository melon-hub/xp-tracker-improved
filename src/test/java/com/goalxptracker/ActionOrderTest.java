package com.goalxptracker;

import com.goalxptracker.compare.FakeClock;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;
import static com.goalxptracker.ReplicaTracker.find;
import static com.goalxptracker.ReplicaTracker.press;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.FISHING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;

/**
 * Things that happen in another order than they were asked for, and a few states the game can be in meanwhile.
 */
public class ActionOrderTest
{
	private static final int LEVEL_66 = 496_254;
	private static final int LEVEL_67 = 547_953;
	private static final int LEVEL_70 = 737_627;

	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void logIn() throws Exception
	{
		tracker.xp.put(ATTACK, LEVEL_66);
		tracker.launch().login().pass(1000);
	}

	private boolean hasSavedTarget()
	{
		return tracker.saved.keySet().stream().anyMatch(k -> k.contains("target_ATTACK"));
	}

	private void showsGoal(int start, int end)
	{
		String shown = tracker.read(ATTACK);
		assertTrue(shown, shown.contains("startGoalXp=" + start + ", endGoalXp=" + end + ","));
	}

	@Test
	public void promptStillOpeningWhenTurnedOffDoesNotStay() throws Exception
	{
		tracker.delayClientThread = true;
		tracker.choose(ATTACK, "Set target");
		tracker.plugin.shutDown();
		tracker.runClientThread();
		assertFalse(tracker.isPromptOpen());
	}

	@Test
	public void turningOffLeavesAPromptThatReplacedOurs() throws Exception
	{
		tracker.choose(ATTACK, "Set target");
		tracker.delayClientThread = true;
		tracker.openForeignPrompt();
		tracker.plugin.shutDown();
		tracker.runClientThread();
		assertTrue(tracker.isForeignPromptOpen());
	}

	@Test
	public void turningOffClosesOurOpenPrompt() throws Exception
	{
		tracker.choose(ATTACK, "Set target");
		tracker.delayClientThread = true;
		tracker.plugin.shutDown();
		tracker.runClientThread();
		assertFalse(tracker.isPromptOpen());
	}

	@Test
	public void promptFromAnotherWorldTypeSavesNothing()
	{
		tracker.choose(ATTACK, "Set target");
		tracker.hopTo(WorldType.SEASONAL);
		assertTrue("closes", tracker.answer("70"));
		assertFalse(tracker.saved.toString(), hasSavedTarget());
	}

	@Test
	public void targetEnteredJustBeforeAWorldTypeChangeIsDropped()
	{
		tracker.choose(ATTACK, "Set target");
		tracker.delayClientThread = true;
		assertTrue(tracker.answer("70"));
		tracker.delayClientThread = false;
		tracker.hopTo(WorldType.SEASONAL);
		tracker.runClientThread();
		assertFalse(tracker.saved.toString(), hasSavedTarget());
	}

	@Test
	public void popupFromAnotherWorldTypeSetsNothing()
	{
		tracker.gain(ATTACK, 100);
		TargetPopup popup = tracker.popup(ATTACK);
		tracker.hopTo(WorldType.SEASONAL);
		press(find(popup, "99"));
		assertFalse(tracker.saved.toString(), hasSavedTarget());
	}

	@Test
	public void popupFromAnotherWorldTypeClearsNothing()
	{
		tracker.gain(ATTACK, 100);
		tracker.typeTarget(ATTACK, "75");
		tracker.pass(1000);
		TargetPopup popup = tracker.popup(ATTACK);
		tracker.hopTo(WorldType.SEASONAL);
		tracker.typeTarget(ATTACK, "99");
		press(find(popup, "Clear target"));
		assertEquals(2, tracker.saved.keySet().stream().filter(k -> k.contains("target_ATTACK")).count());
	}

	/** The click was for one world type, but the game only got to it on another. */
	@Test
	public void popupClickJustBeforeAWorldTypeChangeIsDropped()
	{
		tracker.gain(ATTACK, 100);
		tracker.delayClientThread = true;
		press(find(tracker.popup(ATTACK), "99"));
		tracker.delayClientThread = false;
		tracker.hopTo(WorldType.SEASONAL);
		tracker.runClientThread();
		assertFalse(tracker.saved.toString(), hasSavedTarget());

		tracker.gain(ATTACK, 100);
		tracker.typeTarget(ATTACK, "75");
		TargetPopup popup = tracker.popup(ATTACK);
		tracker.delayClientThread = true;
		press(find(popup, "Clear target"));
		tracker.delayClientThread = false;
		tracker.hopTo(WorldType.MEMBERS);
		tracker.gain(ATTACK, 100);
		tracker.typeTarget(ATTACK, "99");
		tracker.runClientThread();
		assertEquals(2, tracker.saved.keySet().stream().filter(k -> k.contains("target_ATTACK")).count());
	}

	/** Rows are drawn on Swing's thread, so XP from just before a reset can still be waiting when it runs. */
	@Test
	public void xpWaitingToBeDrawnDoesNotUndoAReset() throws Exception
	{
		for (String reset : new String[]{"Reset All", "Reset", "Reset others"})
		{
			tracker.gain(FISHING, 10);
			tracker.gain(ATTACK, 10);
			SwingUtilities.invokeAndWait(() ->
			{
				final int xp = tracker.xp.merge(ATTACK, 100, Integer::sum);
				tracker.send(new StatChanged(ATTACK, xp, 1, 1));
				reset(reset);
			});
			tracker.pass(1000);
			assertEquals(reset, reset.equals("Reset All") ? List.of() : List.of(FISHING), tracker.skillsInPanel());
			tracker.gain(ATTACK, 42);
			assertTrue(reset, tracker.skillsInPanel().contains(ATTACK));
			assertTrue(reset + tracker.panelText(), tracker.panelText().contains("XP Gained: <") && tracker.panelText().contains(">42<"));
			tracker.panelMenu(null, "Reset All");
		}
	}

	@Test
	public void resetWhileAnXpDropIsHandledLeavesNoRowOrBox() throws Exception
	{
		for (String reset : new String[]{"Reset All", "Reset", "Reset others"})
		{
			resetDuringDrop(reset, click ->
			{
				// The plugin reads this setting between counting the XP and adding the skill to the canvas, so the reset lands there
				tracker.whenRead.put("prioritizeRecentXpSkills", click);
				tracker.gain(ATTACK, 100);
				tracker.whenRead.clear();
			});
		}
	}

	@Test
	public void resetJustBeforeARowIsQueuedToBeDrawnLeavesNoRowOrBox() throws Exception
	{
		final XpPanel panel = (XpPanel) tracker.panel();
		for (String reset : new String[]{"Reset All", "Reset", "Reset others"})
		{
			resetDuringDrop(reset, click ->
			{
				final XpPanel spy = Mockito.spy(panel);
				Mockito.doAnswer(i ->
				{
					// The XP to draw has already been read
					click.run();
					return i.callRealMethod();
				}).when(spy).updateSkillExperience(anyBoolean(), anyBoolean(), any(), any());
				tracker.plugin.setXpPanel(spy);
				tracker.gain(ATTACK, 100);
				tracker.plugin.setXpPanel(panel);
			});
		}
	}

	/** Clicks a reset on Swing's thread at the moment {@code drop} picks, while the client thread is handling an XP drop. */
	private void resetDuringDrop(String reset, Consumer<Runnable> drop) throws Exception
	{
		tracker.gain(FISHING, 10);
		tracker.gain(ATTACK, 10);
		tracker.delayClientThread = true;
		drop.accept(() -> onSwing(() -> reset(reset)));
		tracker.delayClientThread = false;
		tracker.runClientThread();
		tracker.pass(1000);

		final List<Skill> left = reset.equals("Reset All") ? List.of() : List.of(FISHING);
		assertEquals(reset + ", rows and boxes", List.of(left, left), List.of(tracker.skillsInPanel(), tracker.plugin.getCanvasRows().stream().map(CanvasRow::getSkill).collect(Collectors.toList())));
		tracker.gain(ATTACK, 42);
		assertTrue(reset, tracker.skillsInPanel().contains(ATTACK));
		assertTrue(reset + tracker.panelText(), tracker.panelText().contains(">42<"));
		tracker.panelMenu(null, "Reset All");
	}

	private static void onSwing(Runnable work)
	{
		try
		{
			SwingUtilities.invokeAndWait(work);
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
	}

	private void reset(String reset)
	{
		switch (reset)
		{
			case "Reset All":
				tracker.plugin.resetAndInitState();
				break;
			case "Reset":
				tracker.plugin.resetSkillState(ATTACK);
				break;
			default:
				tracker.plugin.resetOtherSkillState(FISHING);
		}
	}

	/** XP that overtakes a target between Enter and the client thread saving it leaves no target behind. */
	@Test
	public void targetPassedWhileWaitingIsNotSaved()
	{
		tracker.choose(ATTACK, "Set target");
		tracker.delayClientThread = true;
		assertTrue(tracker.answer("67"));
		tracker.setXp(ATTACK, LEVEL_67 + 1);
		tracker.runClientThread();
		assertFalse(hasSavedTarget());
	}

	/** The goal is read and written in one go on the client thread, so it can't put an older one back. */
	@Test
	public void addingFromThePanelTouchesTheGoalOnlyOnTheClientThread()
	{
		tracker.gain(ATTACK, 100);
		tracker.saved.put("goal-xp-tracker.profile1[MEMBERS].target_ATTACK", LEVEL_66 + "," + LEVEL_70);
		tracker.delayClientThread = true;
		tracker.panelMenu(ATTACK, "Add to canvas");
		showsGoal(LEVEL_66, LEVEL_67);
		// The target is cleared first, then the waiting work runs
		tracker.saved.remove("goal-xp-tracker.profile1[MEMBERS].target_ATTACK");
		tracker.runClientThread();
		showsGoal(LEVEL_66, LEVEL_67);
	}

	@Test
	public void timeTurnedOffDoesNotCountTowardsTheRate() throws Exception
	{
		tracker.gain(ATTACK, 1000);
		tracker.pass(60_000);
		tracker.autosave();
		tracker.plugin.shutDown();
		FakeClock.set(FakeClock.now() + 3_600_000);
		tracker.plugin.startUp();
		tracker.send(new GameTick());
		tracker.send(new GameTick());
		tracker.pass(1000);
		// 1,000 XP in the 61 seconds it was on
		String shown = tracker.read(ATTACK);
		assertTrue(shown, shown.contains("xpPerHour=" + 1000 * 3600 / 61 + ","));
	}
}
