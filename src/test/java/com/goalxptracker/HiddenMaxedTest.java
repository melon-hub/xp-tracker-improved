package com.goalxptracker;

import java.util.*;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.GameTick;
import net.runelite.client.config.Notification;
import org.junit.Test;
import static net.runelite.api.Skill.*;
import static org.junit.Assert.*;

/** "Don't track level 99 skills" with targets. */
public class HiddenMaxedTest
{
	private static final int L99 = 13_034_431;
	private ReplicaTracker t = new ReplicaTracker();

	private void start(int xp, String box) throws Exception
	{
		t.settings.put("canvasBox", box);
		t.settings.put("notifyTarget", Notification.ON);
		for (Skill s : new Skill[]{ATTACK, STRENGTH})
		{
			t.xp.put(s, xp);
		}
		t.launch().login().pass(1000);
	}

	private void setHideMaxed(boolean hide)
	{
		t.settings.put("hideMaxed", hide);
		t.configChanged("hideMaxed", "" + hide);
	}

	private CanvasRow row(Skill s)
	{
		return t.canvasRows().stream().filter(r -> r.getSkill() == s).findFirst().orElseThrow(() -> new AssertionError(s + " not shown"));
	}

	private List<Skill> canvas()
	{
		return t.canvasRows().stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	private void tick()
	{
		t.send(new GameTick());
		flush();
	}

	private void flush()
	{
		try
		{
			javax.swing.SwingUtilities.invokeAndWait(() -> { });
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
	}

	/** XP first seen at login is left out of the total, so this has to be counted before. */
	@Test
	public void hidden99StillCountsInTheTotalAfterAHop() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		setHideMaxed(true);
		t.gain(COOKING, 100);
		t.gain(ATTACK, 5000);
		t.hop();
		t.pass(1000);
		t.gain(COOKING, 100);
		assertEquals("Gained: 5200", SessionTest.total(t));
	}

	@Test
	public void hopDoesNotBringBackALeftOut99() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.gain(ATTACK, 5000);
		setHideMaxed(true);
		t.hop();
		t.pass(1000);
		assertEquals(List.of(), t.skillsInPanel());
		assertEquals(List.of(), canvas());
	}

	@Test
	public void reached99LeavesOnAnOrdinaryTick() throws Exception
	{
		for (String box : new String[]{"ONE_BOX", "SLIM_BARS", "CLASSIC"})
		{
			t = new ReplicaTracker();
			start(14_000_000, box);
			setHideMaxed(true);
			t.typeTarget(ATTACK, "15m");
			t.gain(ATTACK, 10);
			t.setXp(ATTACK, 15_000_000);
			tick();
			assertEquals(box, List.of(ATTACK), t.skillsInPanel());
			t.pass(9 * 60_000);
			tick();
			assertEquals(box, List.of(ATTACK), t.skillsInPanel());
			t.pass(2 * 60_000);
			tick();
			assertEquals(box, List.of(), t.skillsInPanel());
			assertEquals(box, List.of(), canvas());
			assertFalse(box, t.onCanvas(ATTACK));
		}
	}

	@Test
	public void reachedAbove99KeepsItsNumbersWithTheSettingOff() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.typeTarget(ATTACK, "15m");
		t.gain(ATTACK, 10);
		t.setXp(ATTACK, 15_000_100);
		for (int i = 0; i < 12; i++)
		{
			t.pass(60_000);
			t.gain(ATTACK, 10);
			tick();
		}
		assertEquals(1_000_100 + 120, row(ATTACK).getXpGained());
		assertEquals(1, t.notified.size());
	}

	@Test
	public void targetOnALeftOut99ShowsInEveryStyle() throws Exception
	{
		for (String box : new String[]{"ONE_BOX", "SLIM_BARS", "CLASSIC"})
		{
			t = new ReplicaTracker();
			start(14_000_000, box);
			setHideMaxed(true);
			t.gain(ATTACK, 5000);
			assertTrue(t.typeTarget(ATTACK, "200m"));
			assertEquals(box, List.of(ATTACK), canvas());
			assertEquals(box, 0, row(ATTACK).getXpGained());
			assertEquals(box, 14_005_000, row(ATTACK).getXp());
			assertEquals(box, "200M", row(ATTACK).getGoalLabel());
			if (box.equals("CLASSIC"))
			{
				assertTrue(t.onCanvas(ATTACK));
				assertTrue(t.canvasWords().toString(), t.canvasWords().toString().contains("200M"));
				assertTrue(t.classicHover(ATTACK), t.classicHover(ATTACK).contains("XP left"));
			}
			t.gain(ATTACK, 10);
			t.pass(1000);
			assertEquals(box, List.of(ATTACK), t.skillsInPanel());
			assertTrue(t.panelText(), t.panelText().contains("200M"));
			t.pickCanvasBox(CanvasBox.CLASSIC);
			assertTrue(box, t.onCanvas(ATTACK));
			t.pickCanvasBox(CanvasBox.SLIM_BARS);
			assertEquals(box, List.of(ATTACK), canvas());
			t.panelMenu(ATTACK, "Clear target");
			t.pass(1000);
			assertEquals(box, List.of(), t.skillsInPanel());
			assertEquals(box, List.of(), canvas());
			t.pickCanvasBox(CanvasBox.CLASSIC);
			assertFalse(box, t.onCanvas(ATTACK));
		}
	}

	@Test
	public void aGameGoalDoesNotKeepA99() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.inGameGoal(ATTACK, 14_000_000, 20_000_000);
		setHideMaxed(true);
		t.gain(ATTACK, 10);
		assertEquals(List.of(), t.skillsInPanel());
		assertEquals(List.of(), canvas());
		t.typeTarget(ATTACK, "15m");
		t.gain(ATTACK, 10);
		assertEquals(List.of(ATTACK), t.skillsInPanel());
		t.choose(ATTACK, "Clear target");
		t.gain(ATTACK, 10);
		assertEquals(List.of(), t.skillsInPanel());
		assertEquals(List.of(), canvas());
	}

	@Test
	public void anotherAccountsTargetDoesNotKeepMy99() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		setHideMaxed(true);
		t.typeTarget(ATTACK, "15m");
		t.gain(ATTACK, 10);
		assertEquals(List.of(ATTACK), t.skillsInPanel());
		t.switchTo(2, WorldType.MEMBERS);
		t.pass(1000);
		t.gain(ATTACK, 10);
		assertEquals(List.of(), t.skillsInPanel());
		assertEquals(List.of(), canvas());
		assertNull(t.plugin.getTarget(ATTACK));
		t.switchTo(1, WorldType.MEMBERS);
		t.pass(1000);
		t.gain(ATTACK, 10);
		assertEquals(List.of(ATTACK), t.skillsInPanel());
		assertEquals("its own saved session plus 10", 20, row(ATTACK).getXpGained());
		assertEquals(List.of(), t.notified);
	}

	@Test
	public void reaching99WithALaterTargetStaysTracked() throws Exception
	{
		start(L99 - 1000, "ONE_BOX");
		setHideMaxed(true);
		t.typeTarget(ATTACK, "100");
		t.gain(ATTACK, 500);
		t.gain(ATTACK, 600);
		assertEquals(List.of(ATTACK), t.skillsInPanel());
		assertEquals(1100, row(ATTACK).getXpGained());
		t.gain(STRENGTH, 500);
		t.gain(STRENGTH, 600);
		assertEquals(List.of(ATTACK), t.skillsInPanel());
		assertEquals(List.of(ATTACK), canvas());
	}

	@Test
	public void resetsOnA99WithATarget() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		setHideMaxed(true);
		t.typeTarget(ATTACK, "15m");
		t.gain(ATTACK, 100);
		t.panelMenu(ATTACK, "Reset");
		t.pass(1000);
		assertEquals(List.of(), t.skillsInPanel());
		assertNotNull("a reset keeps the target", t.plugin.getTarget(ATTACK));
		t.gain(ATTACK, 10);
		assertEquals(List.of(ATTACK), t.skillsInPanel());
		assertEquals(10, row(ATTACK).getXpGained());
		assertEquals(14_000_000, t.plugin.getTarget(ATTACK).getStartXp());
		t.gain(STRENGTH, 10);
		assertEquals(List.of(ATTACK), t.skillsInPanel());
	}

	@Test
	public void a200mTargetReachedLeavesWithTheSettingOn() throws Exception
	{
		start(199_999_000, "ONE_BOX");
		setHideMaxed(true);
		t.typeTarget(ATTACK, "200m");
		t.gain(ATTACK, 10);
		t.setXp(ATTACK, 200_000_000);
		assertEquals(List.of("Attack target reached: 200,000,000 XP"), t.notified);
		assertTrue(row(ATTACK).isReached());
		t.pass(11 * 60_000);
		tick();
		assertEquals(List.of(), t.skillsInPanel());
		assertEquals(List.of(), canvas());
		assertFalse(t.rightClick(ATTACK).toString(), t.rightClick(ATTACK).toString().contains("Set target"));
	}

	@Test
	public void tickedWhileLoggedOut() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.gain(ATTACK, 5000);
		t.typeTarget(STRENGTH, "200m");
		t.gain(STRENGTH, 50);
		t.logout();
		setHideMaxed(true);
		t.login();
		t.pass(1000);
		assertEquals(List.of(STRENGTH), t.skillsInPanel());
		assertEquals(List.of(STRENGTH), canvas());
		assertEquals(50, row(STRENGTH).getXpGained());
	}

	/** Logged out, targets can't be read. */
	@Test
	public void tickedWhileLoggedOutKeepsTheXpOfA99WithATarget() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.typeTarget(ATTACK, "15m");
		t.gain(ATTACK, 5000);
		t.logout();
		t.noProfile = true;
		setHideMaxed(true);
		t.noProfile = false;
		t.login();
		t.pass(1000);
		assertEquals(List.of(ATTACK), t.skillsInPanel());
		assertEquals(5000, row(ATTACK).getXpGained());
	}
}
