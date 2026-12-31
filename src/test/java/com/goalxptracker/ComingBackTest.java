package com.goalxptracker;

import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import net.runelite.api.GameState;
import net.runelite.api.widgets.Widget;
import net.runelite.client.events.ClientShutdown;
import org.junit.After;
import org.junit.Test;
import org.mockito.Mockito;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.MINING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Coming back after a hop, reconnect or restart: a target passed while away, a damaged saved session and lost XP.
 */
public class ComingBackTest
{
	private static final int LEVEL_60 = 273_742;
	private static final int LEVEL_66 = 496_254;
	private static final int LEVEL_69 = 668_051;
	private static final int LEVEL_70 = 737_627;
	private static final int LEVEL_71 = 814_445;

	private ReplicaTracker tracker = new ReplicaTracker();

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	private void start(int xp) throws Exception
	{
		tracker.xp.put(ATTACK, xp);
		tracker.launch().login().pass(1000);
	}

	/** Comes back with other XP, to a running client or after closing it. */
	private void away(int xp, String how) throws Exception
	{
		if (how.equals("hop"))
		{
			tracker.state(GameState.HOPPING);
			tracker.xp.put(ATTACK, xp);
			tracker.hop();
			return;
		}
		tracker.logout();
		if (how.equals("restart"))
		{
			tracker.send(new ClientShutdown());
			tracker.xp.put(ATTACK, xp);
			tracker.launch();
		}
		tracker.xp.put(ATTACK, xp);
		tracker.login();
	}

	private static void labels(Component c, List<String> out)
	{
		if (c instanceof JLabel && ((JLabel) c).getText() != null)
		{
			out.add(((JLabel) c).getText());
		}
		if (c instanceof Container)
		{
			for (Component child : ((Container) c).getComponents())
			{
				labels(child, out);
			}
		}
	}

	/** The side panel, skills tab hover and all three canvas boxes, with no XP gained since coming back. */
	private void shows(String what, int xp, int start, int end, boolean target) throws Exception
	{
		final int startLevel = net.runelite.api.Experience.getLevelForXp(start);
		final int endLevel = net.runelite.api.Experience.getLevelForXp(end);
		final List<String> panel = new ArrayList<>();
		labels(tracker.row(ATTACK), panel);
		assertTrue(what + " " + panel, panel.contains("Lvl. " + startLevel));
		assertTrue(what + " " + panel, panel.contains(CanvasRow.isLevel(end) ? "Lvl. " + endLevel : CanvasRow.goalLabel(end)));
		final String percent = XpProgressBarLabel.PERCENTAGE.getValueFunc().apply(XpSnapshotSingle.builder()
			.skillProgressToGoal(100.0 * (xp - start) / (end - start)).build());
		assertTrue(what + " " + percent + " " + panel, panel.contains(percent));
		final String left = XpInfoBox.htmlLabel(XpPanelLabel.XP_LEFT.getKey() + ": ", end - xp);
		assertTrue(what + " " + panel, panel.contains(left));

		final Widget text = Mockito.mock(Widget.class);
		Mockito.when(text.getText()).thenReturn("Attack XP:");
		final Widget box = Mockito.mock(Widget.class);
		Mockito.when(box.getBounds()).thenReturn(new Rectangle(560, 250, 130, 43));
		Mockito.when(box.getChildren()).thenReturn(new Widget[]{text});
		tracker.hoverBox = box;
		final List<String> hover = ReplicaTracker.words(tracker.hoverOverlay);
		if (target)
		{
			assertTrue(what + " " + hover, hover.contains(net.runelite.client.util.QuantityFormatter.formatNumber(end - xp)));
		}
		else
		{
			assertTrue(what + " " + hover, hover.isEmpty());
		}

		if (!tracker.onCanvas(ATTACK))
		{
			tracker.panelMenu(ATTACK, "Add to canvas");
		}
		final List<String> classic = tracker.canvasWords();
		assertTrue(what + " classic " + classic, classic.contains(String.valueOf(startLevel)) && classic.contains(CanvasRow.goalLabel(end)));
		for (CanvasBox style : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			tracker.pickCanvasBox(style);
			final CanvasRow row = tracker.canvasRows().stream().filter(r -> r.getSkill() == ATTACK).findFirst().get();
			assertEquals(what + " " + style, start, row.getStartXp());
			assertEquals(what + " " + style, end, row.getGoalXp());
			assertEquals(what + " " + style, xp, row.getXp());
			assertTrue(what, ReplicaTracker.words(tracker.canvasBoxOverlay).contains(row.getPercent()) || style == CanvasBox.SLIM_BARS);
		}
		tracker.pickCanvasBox(CanvasBox.CLASSIC);
	}

	@Test
	public void passedTargetAfterHop() throws Exception
	{
		passedTarget("hop");
	}

	@Test
	public void passedTargetAfterReconnect() throws Exception
	{
		passedTarget("reconnect");
	}

	@Test
	public void passedTargetAfterRestart() throws Exception
	{
		passedTarget("restart");
	}

	private void passedTarget(String how) throws Exception
	{
		for (boolean goal : new boolean[]{false, true})
		{
			for (int back : new int[]{650_000, 700_000, 705_000})
			{
				tracker = new ReplicaTracker();
				if (goal)
				{
					tracker.inGameGoal(ATTACK, LEVEL_60, LEVEL_71);
				}
				start(LEVEL_66);
				tracker.typeTarget(ATTACK, "700k");
				tracker.setXp(ATTACK, 600_000);
				tracker.pass(1000);
				tracker.autosave();
				away(back, how);
				tracker.pass(1000);
				final String what = how + " at " + back + (goal ? " with a goal" : "");
				if (back < 700_000)
				{
					shows(what, back, LEVEL_66, 700_000, true);
				}
				else if (goal)
				{
					shows(what, back, LEVEL_60, LEVEL_71, false);
				}
				else
				{
					shows(what, back, LEVEL_69, LEVEL_70, false);
				}
			}
		}
	}

	@Test
	public void thousandLeftAfterRestart() throws Exception
	{
		start(LEVEL_66);
		tracker.typeTarget(ATTACK, "505000");
		tracker.setXp(ATTACK, 500_000);
		tracker.pass(1000);
		away(504_000, "restart");
		shows("restart at 504,000", 504_000, LEVEL_66, 505_000, true);
	}

	private String sessionKey()
	{
		return tracker.saved.keySet().stream().filter(k -> !k.contains("target_")).findFirst().get();
	}

	/** Comes back to this session after 10 Attack XP. Returns the key it's saved under. */
	private String comeBackTo(String session) throws Exception
	{
		tracker = new ReplicaTracker();
		start(LEVEL_66);
		tracker.typeTarget(ATTACK, "70");
		tracker.gain(ATTACK, 10);
		tracker.autosave();
		final String key = sessionKey();
		tracker.logout();
		tracker.saved.put(key, session);
		tracker.launch().login().pass(1000);
		return key;
	}

	@Test
	public void damagedSessionStartsAfresh() throws Exception
	{
		final String one = "{\"s\":496254,\"br\":0,\"ar\":10,\"t\":1000}";
		// The same session undamaged does come back, so it's the damage that starts the others afresh
		comeBackTo("{\"skills\":{\"ATTACK\":" + one + "},\"overall\":" + one + "}");
		assertTrue(tracker.read(ATTACK), tracker.read(ATTACK).contains("xpGainedInSession=10,"));
		for (String damaged : new String[]{
			"{}",
			"{\"skills\":null,\"overall\":" + one + "}",
			"{\"skills\":{},\"compactViewSkills\":null,\"overall\":" + one + "}",
			"{\"skills\":{\"ATTACK\":null},\"overall\":" + one + "}",
			"{\"skills\":{\"NOT_A_SKILL\":" + one + "},\"overall\":" + one + "}",
			"{\"skills\":{\"ATTACK\":" + one + "}}",
			"{\"skills\":{},\"overall\":{}}",
			"{\"skills\":{\"ATTACK\":{\"s\":-500,\"br\":0,\"ar\":10,\"t\":1000}},\"overall\":" + one + "}",
			"{\"skills\":{\"ATTACK\":{\"s\":496254,\"br\":-5,\"ar\":10,\"t\":1000}},\"overall\":" + one + "}",
			"{\"skills\":{\"ATTACK\":{\"s\":496254,\"br\":0,\"ar\":-10,\"t\":1000}},\"overall\":" + one + "}",
			"{\"skills\":{\"ATTACK\":{\"s\":496254,\"br\":0,\"ar\":10,\"t\":-1000}},\"overall\":" + one + "}",
			"{\"skills\":{\"ATTACK\":{\"s\":496254,\"br\":0,\"ar\":10,\"t\":1000,\"sx\":-5}},\"overall\":" + one + "}",
			"{\"skills\":{\"ATTACK\":{\"s\":496254,\"br\":0,\"ar\":10,\"t\":1000,\"st\":-5}},\"overall\":" + one + "}",
			"{\"skills\":{\"ATTACK\":{\"s\":200000001,\"br\":0,\"ar\":10,\"t\":1000}},\"overall\":" + one + "}",
			"{\"skills\":{},\"overall\":{\"s\":496254,\"br\":0,\"ar\":-10,\"t\":1000}}",
			"{\"skills\":{},\"overall\":{\"s\":496254,\"br\":0,\"ar\":10,\"t\":-1000}}"})
		{
			final String key = comeBackTo(damaged);
			tracker.gain(ATTACK, 10);
			tracker.gain(ATTACK, 10);
			tracker.autosave();
			final String saved = tracker.saved.get(key);
			assertTrue(damaged + " -> " + saved, saved.matches(".*\"overall\":\\{\"s\":\\d+,\"br\":0,\"ar\":20,.*"));
			away(LEVEL_66 + 30, "restart");
			assertTrue(damaged + " " + tracker.read(ATTACK), tracker.read(ATTACK).contains("xpGainedInSession=20,"));
			assertTrue(damaged, tracker.saved.keySet().stream().anyMatch(k -> k.endsWith("target_ATTACK")));
		}
	}

	/** A skill that was reset isn't in the saved session, but the total still has its XP. */
	@Test
	public void lostXpOfAResetSkillStartsAfresh() throws Exception
	{
		start(LEVEL_66);
		tracker.typeTarget(ATTACK, "70");
		tracker.gain(ATTACK, 30);
		tracker.gain(MINING, 80);
		tracker.panelMenu(MINING, "Reset");
		tracker.logout();
		tracker.send(new ClientShutdown());
		tracker.xp.merge(MINING, -80, Integer::sum);
		tracker.launch().login().pass(1000);
		assertEquals(List.of(), tracker.skillsInPanel());
		tracker.gain(ATTACK, 1);
		// The whole label, as the Attack row has one that ends the same
		assertTrue(tracker.panelText(), tracker.panelText().contains(XpInfoBox.htmlLabel("Gained: ", 1) + "\n"));
		assertTrue(tracker.read(ATTACK), tracker.read(ATTACK).contains("endGoalXp=" + LEVEL_70 + ","));
	}

	@Test
	public void lostXpNeverShowsNegativeProgress() throws Exception
	{
		tracker.xp.put(MINING, 0);
		start(1000);
		tracker.typeTarget(ATTACK, "2000");
		tracker.setXp(ATTACK, 900);
		notNegative("after the loss");
		tracker.gain(ATTACK, 10);
		shows("after the next gain", 910, 900, 2000, true);
		away(910, "restart");
		tracker.gain(ATTACK, 1);
		shows("after a restart", 911, 900, 2000, true);
		tracker.typeTarget(ATTACK, "3000");
		tracker.pass(1000);
		shows("after retargeting", 911, 900, 3000, true);
		away(800, "restart");
		tracker.gain(ATTACK, 10);
		shows("after losing XP while away", 810, 800, 3000, true);
	}

	private void notNegative(String what)
	{
		assertTrue(what + tracker.panelText(), !tracker.panelText().matches("(?s).*-\\d.*%.*"));
		assertTrue(what, !tracker.read(ATTACK).contains("skillProgressToGoal=-"));
	}
}
