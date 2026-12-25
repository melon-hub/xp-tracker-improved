package com.goalxptracker;

import java.lang.reflect.Field;
import java.util.*;
import java.util.stream.Collectors;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.client.config.Notification;
import org.junit.Test;
import static net.runelite.api.Skill.*;
import static org.junit.Assert.*;

public class TargetStateTest
{
	private static final int L70 = 737_627, L75 = 1_210_421, L99 = 13_034_431;
	private ReplicaTracker t = new ReplicaTracker();

	private void start(int xp, String box) throws Exception
	{
		t.settings.put("canvasBox", box);
		t.settings.put("notifyTarget", Notification.ON);
		for (Skill s : new Skill[]{ATTACK, STRENGTH, FISHING})
		{
			t.xp.put(s, xp);
		}
		t.launch().login().pass(1000);
	}

	private CanvasRow row(Skill s)
	{
		return t.canvasRows().stream().filter(r -> r.getSkill() == s).findFirst().orElseThrow(() -> new AssertionError(s + " not shown"));
	}

	private List<Skill> spots(int n)
	{
		t.settings.put("skillsToShow", n);
		return t.plugin.fitCanvasRows(t.canvasRows()).stream().map(CanvasRow::getSkill).collect(Collectors.toList());
	}

	/** RuneLite can add a skill, as it did Sailing, before this plugin knows its in-game goal. */
	@Test
	public void aNewSkillHasNoInGameGoal() throws Exception
	{
		// The compiler's list of which case each skill is. 0 is none of them, as for a skill added later
		Field f = Class.forName(GoalXpTrackerPlugin.class.getName() + "$1").getDeclaredField("$SwitchMap$net$runelite$api$Skill");
		f.setAccessible(true);
		int[] cases = (int[]) f.get(null);
		int fishing = cases[FISHING.ordinal()];
		cases[FISHING.ordinal()] = 0;
		try
		{
			start(L70, "ONE_BOX");
			t.inGameGoal(FISHING, L70, L99);
			t.gain(FISHING, 100);
			assertEquals("the next level", Experience.getXpForLevel(71), row(FISHING).getGoalXp());
			t.typeTarget(FISHING, "75");
			assertEquals("our own target still works", L75, row(FISHING).getGoalXp());
		}
		finally
		{
			cases[FISHING.ordinal()] = fishing;
		}
	}

	@Test
	public void classicHoverAfterPassingATargetMatchesItsBox() throws Exception
	{
		start(L70, "CLASSIC");
		t.typeTarget(ATTACK, "75");
		t.setXp(ATTACK, L75 + 100);
		t.pass(1000);
		String box = t.canvasWords().toString();
		assertTrue(box, box.contains("76") && !box.contains("reached"));
		assertTrue(t.classicHover(ATTACK), t.classicHover(ATTACK).contains("XP left"));
	}

	@Test
	public void a200mTargetDoesNotKeepTheOnlySpotForever() throws Exception
	{
		start(199_999_000, "ONE_BOX");
		t.typeTarget(ATTACK, "200m");
		t.setXp(ATTACK, 200_000_000);
		t.pass(1000);
		for (int i = 0; i < 60; i++)
		{
			t.gain(FISHING, 10);
			t.pass(60_000);
		}
		assertEquals(List.of(FISHING), spots(1));
	}

	@Test
	public void anExactTargetDoesNotKeepTheOnlySpotForever() throws Exception
	{
		start(L70, "SLIM_BARS");
		t.typeTarget(ATTACK, "75");
		t.setXp(ATTACK, L75);
		for (int i = 0; i < 60; i++)
		{
			t.gain(FISHING, 10);
			t.pass(60_000);
		}
		assertEquals(List.of(FISHING), spots(1));
	}

	@Test
	public void clearingWithDontTrack99OnShowsStraightAway() throws Exception
	{
		start(L99 + 1000, "ONE_BOX");
		t.gain(ATTACK, 10);
		t.typeTarget(ATTACK, "120");
		t.settings.put("hideMaxed", true);
		t.panelMenu(ATTACK, "Clear target");
		t.pass(1000);
		assertTrue(t.canvasRows().isEmpty());
		assertTrue(t.skillsInPanel().isEmpty());
	}

	@Test
	public void clearedWhileHiddenStaysClearedOnceShownAgain() throws Exception
	{
		start(L99 + 1000, "ONE_BOX");
		t.gain(ATTACK, 10);
		t.typeTarget(ATTACK, "120");
		t.settings.put("hideMaxed", true);
		t.choose(ATTACK, "Clear target");
		t.settings.put("hideMaxed", false);
		t.pass(1000);
		assertFalse(t.panelText(), t.panelText().contains("Lvl. 120"));
	}

	@Test
	public void targetSetAfterTracking99sAgainUsesTodaysXp() throws Exception
	{
		start(L99 - 1000, "ONE_BOX");
		t.gain(ATTACK, 10);
		t.settings.put("hideMaxed", true);
		t.setXp(ATTACK, 14_000_000);
		t.settings.put("hideMaxed", false);
		t.configChanged("hideMaxed", "false");
		t.typeTarget(ATTACK, "15m");
		assertEquals(14_000_000, row(ATTACK).getXp());
	}

	private void setHideMaxed(boolean hide)
	{
		t.settings.put("hideMaxed", hide);
		t.configChanged("hideMaxed", "" + hide);
	}

	private void tracksOnly(Skill... skills)
	{
		assertEquals(java.util.Arrays.asList(skills), t.skillsInPanel());
		assertEquals(java.util.Arrays.asList(skills), t.canvasRows().stream().map(CanvasRow::getSkill).collect(Collectors.toList()));
	}

	/** A target like 200M is always past 99, so having one means wanting it tracked. */
	@Test
	public void a99WithATargetIsStillTracked() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.gain(ATTACK, 10);
		t.gain(STRENGTH, 10);
		t.typeTarget(ATTACK, "200m");
		setHideMaxed(true);
		tracksOnly(ATTACK);
		t.gain(ATTACK, 10);
		t.gain(STRENGTH, 10);
		t.pass(1000);
		tracksOnly(ATTACK);
		assertEquals("200M", row(ATTACK).getGoalLabel());
		assertEquals(20, row(ATTACK).getXpGained());
		t.restart();
		t.pass(1000);
		t.gain(ATTACK, 10);
		t.gain(STRENGTH, 10);
		assertEquals(java.util.Arrays.asList(ATTACK), t.skillsInPanel());
		assertEquals(30, row(ATTACK).getXpGained());
		t.choose(ATTACK, "Clear target");
		tracksOnly();
		t.gain(ATTACK, 10);
		tracksOnly();
	}

	@Test
	public void aHidden99StaysHiddenAfterARestart() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.gain(ATTACK, 10);
		t.gain(MINING, 10);
		setHideMaxed(true);
		assertEquals(List.of(MINING), t.skillsInPanel());
		t.restart();
		t.pass(1000);
		assertEquals(List.of(MINING), t.skillsInPanel());
		// It isn't in the saved session either
		setHideMaxed(false);
		t.restart();
		assertEquals(List.of(MINING), t.skillsInPanel());
	}

	/** The session saved before the setting was on still has it. */
	@Test
	public void aSaved99IsHiddenOnceTheSettingIsOn() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.gain(ATTACK, 10);
		t.logout();
		t.send(new net.runelite.client.events.ClientShutdown());
		t.settings.put("hideMaxed", true);
		t.launch().login().pass(1000);
		assertEquals(List.of(), t.skillsInPanel());
	}

	@Test
	public void aNewTargetOnAHidden99StartsAtNothingGained() throws Exception
	{
		// Hidden by the setting, and by the next XP with the setting changed on RuneLite's page
		for (boolean atOnce : new boolean[]{true, false})
		{
			t = new ReplicaTracker();
			start(14_000_000, "ONE_BOX");
			t.gain(ATTACK, 5000);
			if (atOnce)
			{
				setHideMaxed(true);
			}
			else
			{
				t.settings.put("hideMaxed", true);
				t.gain(ATTACK, 10);
			}
			t.typeTarget(ATTACK, "200m");
			assertEquals("at once: " + atOnce, 0, row(ATTACK).getXpGained());
			t.gain(ATTACK, 10);
			assertEquals("at once: " + atOnce, 10, row(ATTACK).getXpGained());
		}
	}

	/** Only a target of yours brings it back, not adding it or a goal set in game. */
	@Test
	public void aHidden99CantBeAddedToTheCanvas() throws Exception
	{
		for (CanvasBox box : CanvasBox.values())
		{
			t = new ReplicaTracker();
			start(14_000_000, box.name());
			t.gain(ATTACK, 10);
			// Added before it's hidden, and its menu in the side panel still open
			t.choose(ATTACK, t.plugin.hasOverlay(ATTACK) ? "Remove from canvas" : "Add to canvas");
			if (!t.plugin.hasOverlay(ATTACK))
			{
				t.choose(ATTACK, "Add to canvas");
			}
			setHideMaxed(true);
			t.plugin.addOverlay(ATTACK);
			assertFalse(box.name(), t.plugin.hasOverlay(ATTACK));
			t.inGameGoal(ATTACK, 14_000_000, 200_000_000);
			t.gain(ATTACK, 10);
			t.hop();
			assertFalse(box.name(), t.plugin.hasOverlay(ATTACK));
			tracksOnly();
			assertEquals(box.name(), List.of("Set target <col=ff981f>Attack</col>"), t.rightClick(ATTACK));
			t.typeTarget(ATTACK, "15m");
			assertTrue(box.name(), t.plugin.hasOverlay(ATTACK));
			assertEquals(box.name(), 2, t.rightClick(ATTACK).stream().filter(o -> o.matches("(Change|Clear) target .*")).count());
			assertTrue(box.name(), t.rightClick(ATTACK).contains("Remove from canvas <col=ff981f>Attack</col>"));
		}
	}

	/** Hidden rows don't count as places, now or after a restart. */
	@Test
	public void draggingPastAHidden99StaysAfterARestart() throws Exception
	{
		start(1000, "ONE_BOX");
		t.xp.put(FISHING, 14_000_000);
		t.hop();
		for (Skill s : new Skill[]{ATTACK, FISHING, MINING})
		{
			t.gain(s, 10);
		}
		setHideMaxed(true);
		t.drag(ATTACK, 1);
		assertEquals(List.of(MINING, ATTACK), t.skillsInPanel());
		t.restart();
		assertEquals(List.of(MINING, ATTACK), t.skillsInPanel());
	}

	@Test
	public void timeSpentHiddenDoesntCount() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		t.gain(ATTACK, 5000);
		setHideMaxed(true);
		t.gain(ATTACK, 10);
		t.pass(60 * 60_000);
		t.typeTarget(ATTACK, "15m");
		t.gain(ATTACK, 1000);
		assertEquals(60_000, row(ATTACK).getXpPerHour());
	}

	/** It can be set with the setting already on, and only counts from then. */
	@Test
	public void settingATargetTracksA99Again() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		setHideMaxed(true);
		t.gain(ATTACK, 5000);
		tracksOnly();
		assertTrue(t.typeTarget(ATTACK, "200m"));
		assertEquals(0, row(ATTACK).getXpGained());
		t.gain(ATTACK, 10);
		tracksOnly(ATTACK);
		assertEquals(10, row(ATTACK).getXpGained());
		assertEquals(14_005_010, row(ATTACK).getXp());
	}

	@Test
	public void aReached99GoesOnceItStopsSayingSo() throws Exception
	{
		for (int past : new int[]{0, 100})
		{
			t = new ReplicaTracker();
			start(14_000_000, "ONE_BOX");
			setHideMaxed(true);
			t.typeTarget(ATTACK, "15m");
			t.gain(ATTACK, 10);
			t.setXp(ATTACK, 15_000_000 + past);
			tracksOnly(ATTACK);
			assertTrue(row(ATTACK).isReached());
			t.pass(5 * 60_000);
			t.hop();
			t.gain(ATTACK, 1);
			tracksOnly(ATTACK);
			t.pass(6 * 60_000);
			t.hop();
			tracksOnly();
			t.gain(ATTACK, 10);
			tracksOnly();
		}
	}

	/** For 10 minutes it's in the side panel, whatever is done with its canvas box. */
	@Test
	public void aReached99GoesWithItsBoxRemovedToo() throws Exception
	{
		for (int end : new int[]{15_000_000, 200_000_000})
		{
			for (String when : new String[]{"never", "before", "after", "and added again"})
			{
				for (CanvasBox box : CanvasBox.values())
				{
					goes(end, when, box);
				}
			}
		}
	}

	private void goes(int end, String when, CanvasBox box) throws Exception
	{
		String how = end + " " + when + " " + box;
		t = new ReplicaTracker();
		start(end - 50, box.name());
		setHideMaxed(true);
		t.typeTarget(ATTACK, "" + end);
		t.gain(ATTACK, 10);
		if (when.equals("before"))
		{
			t.choose(ATTACK, "Remove from canvas");
		}
		t.gain(ATTACK, 40);
		if (when.startsWith("a"))
		{
			t.choose(ATTACK, "Remove from canvas");
		}
		if (when.startsWith("and"))
		{
			t.choose(ATTACK, "Add to canvas");
		}
		t.pass(9 * 60_000);
		t.send(new net.runelite.api.events.GameTick());
		assertEquals(how, List.of(ATTACK), t.skillsInPanel());
		assertEquals(how, when.equals("never") || when.startsWith("and"), t.plugin.hasOverlay(ATTACK));
		t.pass(2 * 60_000);
		t.send(new net.runelite.api.events.GameTick());
		assertEquals(how, List.of(), t.skillsInPanel());
		assertFalse(how, t.plugin.hasOverlay(ATTACK));
		assertEquals(how, 1, t.notified.size());
	}

	@Test
	public void targetPassedWhileAwayLeavesThe99Out() throws Exception
	{
		start(14_000_000, "ONE_BOX");
		setHideMaxed(true);
		t.typeTarget(ATTACK, "15m");
		t.gain(ATTACK, 10);
		t.logout();
		t.xp.put(ATTACK, 15_500_000);
		t.login();
		t.pass(1000);
		tracksOnly();
	}

	@Test
	public void clearingAReachedTargetStopsSayingSo() throws Exception
	{
		start(L70, "ONE_BOX");
		t.typeTarget(ATTACK, "75");
		t.setXp(ATTACK, L75);
		assertTrue(row(ATTACK).isReached());
		t.panelMenu(ATTACK, "Clear target");
		assertFalse(row(ATTACK).isReached());
		assertEquals("76", row(ATTACK).getGoalLabel());
	}

	@Test
	public void clearingOnAnExactGameGoalAgrees() throws Exception
	{
		start(L70, "ONE_BOX");
		t.inGameGoal(ATTACK, L70, L75);
		t.typeTarget(ATTACK, "75");
		t.setXp(ATTACK, L75);
		t.choose(ATTACK, "Clear target");
		t.pass(1000);
		assertTrue(t.panelText(), t.panelText().contains("Lvl. " + row(ATTACK).getGoalLabel()));
	}

	/** Everything that says something about the target has to say the same, whatever was done before. */
	@Test
	public void everythingAgreesWhateverYouDo() throws Exception
	{
		Map<String, String> problems = new TreeMap<>();
		Set<String> seen = new TreeSet<>();
		for (int seed = 0; seed < 60; seed++)
		{
			ReplicaTracker r = new ReplicaTracker();
			Random random = new Random(seed);
			int xp = new int[]{0, 500, L70, L99 - 3000, L99 + 5, 199_990_000}[seed % 6];
			r.xp.put(ATTACK, xp);
			r.settings.put("canvasBox", "ONE_BOX");
			r.settings.put("notifyTarget", Notification.ON);
			r.launch().login().pass(1000);
			r.gain(ATTACK, 5);
			List<String> did = new ArrayList<>();
			for (int step = 0; step < 40; step++)
			{
				int now = r.xp.get(ATTACK);
				Target target = r.plugin.getTarget(ATTACK);
				int notified = r.notified.size();
				boolean reaches = false;
				String act;
				switch (random.nextInt(9))
				{
					case 0:
					case 1:
						act = "set";
						int next = Math.min(200_000_000, now + 200 + random.nextInt(3000));
						if (now < 200_000_000)
						{
							r.typeTarget(ATTACK, next / 1000 + "." + String.format("%03d", next % 1000) + "k");
						}
						break;
					case 2:
						act = "popup";
						ReplicaTracker.press(Optional.ofNullable(ReplicaTracker.find(r.popup(ATTACK), "200M")).orElse(new javax.swing.JButton()));
						break;
					case 3:
						act = "clear";
						if (target != null)
						{
							r.panelMenu(ATTACK, "Clear target");
						}
						break;
					case 4:
						act = "exact";
						if (target != null && target.getEndXp() > now)
						{
							reaches = true;
							r.setXp(ATTACK, target.getEndXp());
						}
						break;
					case 5:
						act = "pass";
						if (target != null && target.getEndXp() < 199_000_000)
						{
							reaches = target.getEndXp() > now;
							r.setXp(ATTACK, target.getEndXp() + 1 + random.nextInt(400));
						}
						break;
					case 6:
						act = "gain";
						if (now < 199_990_100)
						{
							r.gain(ATTACK, 1);
							reaches = target != null && now < target.getEndXp() && now + 1 >= target.getEndXp();
						}
						break;
					case 7:
						act = "box";
						r.pickCanvasBox(CanvasBox.values()[random.nextInt(3)]);
						break;
					default:
						act = "hop";
						r.hop();
				}
				did.add(act);
				r.pass(1000);
				int cur = r.xp.get(ATTACK);
				Target after = r.plugin.getTarget(ATTACK);
				XpSnapshotSingle s = r.plugin.getSkillSnapshot(ATTACK);
				String where = "seed " + seed + " " + did + " xp " + cur + " " + after + " " + s;
				if (r.notified.size() - notified != (reaches ? 1 : 0))
				{
					problems.putIfAbsent("notified", where);
				}
				if (after != null && (s.getEndGoalXp() != after.getEndXp() || s.getStartGoalXp() != after.getStartXp()))
				{
					problems.putIfAbsent("snapshot", where);
				}
				if (s.getXpRemainingToGoal() != s.getEndGoalXp() - cur)
				{
					problems.putIfAbsent("xp left", where);
				}
				List<String> tab = r.rightClick(ATTACK).stream().map(o -> o.replaceAll(" <.*", "")).collect(Collectors.toList());
				List<String> panel = r.panelMenuItems(ATTACK);
				for (String word : new String[]{"Set target", "Change target", "Clear target", "Add to canvas", "Remove from canvas"})
				{
					if (tab.contains(word) != panel.contains(word))
					{
						problems.putIfAbsent("menu " + word, where);
					}
				}
				Optional<CanvasRow> row = r.canvasRows().stream().filter(c -> c.getSkill() == ATTACK).findFirst();
				seen.add(row.isPresent() ? row.get().isReached() ? "reached" : after != null ? "target" : "none" : "no row");
				seen.add(r.onCanvas(ATTACK) ? "classic" : "not classic");
				seen.add(reaches ? "notified" : "not notified");
				if (row.isPresent() && !row.get().isReached())
				{
					String label = row.get().getGoalLabel();
					String bar = "\n" + (CanvasRow.isLevel(row.get().getGoalXp()) ? "Lvl. " : "") + label + "\n";
					if (!r.panelText().contains(bar))
					{
						problems.putIfAbsent("panel label", where + r.panelText());
					}
				}
				if (r.onCanvas(ATTACK) && !r.canvasWords().contains(CanvasRow.goalLabel(s.getEndGoalXp())))
				{
					problems.putIfAbsent("classic", where + r.canvasWords());
				}
			}
		}
		assertEquals(Set.of("reached", "target", "none", "classic", "not classic", "notified", "not notified"), seen);
		assertEquals("", String.join("\n", problems.entrySet().stream().map(Object::toString).collect(Collectors.toList())));
	}
}
