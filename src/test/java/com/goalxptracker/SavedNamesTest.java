package com.goalxptracker;

import com.google.gson.Gson;
import java.awt.Color;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import net.runelite.api.Skill;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.plugins.PluginDescriptor;
import org.junit.After;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * What players have saved already. If one of these fails, something they have was renamed and would be lost.
 * Put the old name back, or move what's saved over to the new one.
 */
public class SavedNamesTest
{
	private static final String PROFILE = "goal-xp-tracker.profile1[MEMBERS].";

	@After
	public void forget()
	{
		Mockito.framework().clearInlineMocks();
	}

	@Test
	public void settings()
	{
		assertEquals("goal-xp-tracker", XpTrackerConfig.class.getAnnotation(ConfigGroup.class).value());
		assertEquals(List.of(
			"canvasBox",
			"canvasStat1",
			"canvasStat2",
			"currentLevelOnIcon",
			"defaultBarColor",
			"emptyBarColor",
			"hideAfter",
			"hideCombatSkills",
			"hideMaxed",
			"idleAfter",
			"intermediateLevelMarkers",
			"logoutPausing",
			"matchResourcePack",
			"notifyTarget",
			"openVisualSettings",
			"pauseSkillAfter",
			"prioritizeRecentXpSkills",
			"progressBarLabel",
			"resetSkillRateAfter",
			"saveState",
			"showTrainedSkills",
			"skillTabOverlayMenuOptions",
			"skillsToShow",
			"xpPanelLabel1",
			"xpPanelLabel2",
			"xpPanelLabel3",
			"xpPanelLabel4"),
			Arrays.stream(XpTrackerConfig.class.getMethods())
				.filter(m -> m.isAnnotationPresent(ConfigItem.class))
				.map(m -> m.getAnnotation(ConfigItem.class).keyName())
				.sorted()
				.collect(Collectors.toList()));
	}

	/** Adding one is fine, just add it here too. */
	@Test
	public void choices()
	{
		assertEquals(List.of("ONE_BOX", "SLIM_BARS", "CLASSIC"), names(CanvasBox.values()));
		assertEquals(List.of("TIME_TO_LEVEL", "XP_GAINED", "XP_HOUR", "SESSION_HOUR", "XP_LEFT", "ACTIONS_LEFT", "ACTIONS_HOUR", "ACTIONS_DONE", "NOTHING"),
			names(XpPanelLabel.values()));
		assertEquals(List.of("PERCENTAGE", "TIME_TO_LEVEL", "HOURS_TO_LEVEL"), names(XpProgressBarLabel.values()));
		assertEquals(List.of("RUNELITE", "METALS", "HEAT_UP", "TRAFFIC_LIGHT"), names(DefaultBarColor.values()));
	}

	private static List<String> names(Enum<?>[] choices)
	{
		return Arrays.stream(choices).map(Enum::name).collect(Collectors.toList());
	}

	@Test
	public void target() throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.xp.put(Skill.ATTACK, 9_556_052);
		tracker.launch().login();
		tracker.typeTarget(Skill.ATTACK, "99");
		assertEquals("9556052,13034431", tracker.saved.get(PROFILE + "target_ATTACK"));

		tracker.saved.put(PROFILE + "target_ATTACK", "9000000,10000000");
		assertEquals(new Target(9_000_000, 10_000_000), tracker.plugin.getTarget(Skill.ATTACK));
	}

	@Test
	public void canvasChoice() throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.launch().login();
		tracker.choose(Skill.ATTACK, "Add to canvas");
		tracker.choose(Skill.ATTACK, "Remove from canvas");
		assertEquals("removed", tracker.saved.get(PROFILE + "canvas_ATTACK"));
		tracker.choose(Skill.ATTACK, "Add to canvas");
		assertEquals("added", tracker.saved.get(PROFILE + "canvas_ATTACK"));
	}

	@Test
	public void whatsNew() throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.launch();
		assertEquals(WhatsNew.VERSION, tracker.configured.get("whatsNewSeen"));
	}

	@Test
	public void barColor() throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.launch();
		tracker.plugin.saveBarColor(Skill.ATTACK, BarColor.save(new Color(0xEC, 0xCC, 0x48)));
		assertEquals("#ECCC48", tracker.configured.get("barColor_ATTACK"));

		tracker.configured.put("barColor_ATTACK", "#4080FF");
		assertEquals(new Color(0x40, 0x80, 0xFF), tracker.plugin.getBarColor(Skill.ATTACK, 0));
	}

	@Test
	public void session() throws Exception
	{
		final String saved = "{\"skills\":{\"ATTACK\":{\"s\":496254,\"br\":20,\"ar\":10,\"t\":1000,\"r\":[60,90,10,3,0,0],\"l\":1700000000000,\"sx\":30,\"st\":2000}},\"compactViewSkills\":[\"ATTACK\"],"
			+ "\"overall\":{\"s\":497408,\"br\":20,\"ar\":10,\"t\":1000,\"l\":0,\"sx\":30,\"st\":2000}}";
		final XpSave save = new Gson().fromJson(saved, XpSave.class);
		assertEquals(saved, new Gson().toJson(save));
		assertTrue(SavedSession.isWhole(save));
		assertEquals(496_254, save.skills.get(Skill.ATTACK).startXp);
		assertEquals(20, save.skills.get(Skill.ATTACK).xpGainedBeforeReset);
		assertEquals(10, save.skills.get(Skill.ATTACK).xpGainedSinceReset);
		assertEquals(1000, save.skills.get(Skill.ATTACK).time);
		assertArrayEquals(new int[]{60, 90, 10, 3, 0, 0}, save.skills.get(Skill.ATTACK).recent);
		assertEquals(1_700_000_000_000L, save.skills.get(Skill.ATTACK).lastXpAt);
		assertEquals(30, save.skills.get(Skill.ATTACK).sessionXp);
		assertEquals(2000, save.skills.get(Skill.ATTACK).sessionTime);

		// Under the key it has now
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.xp.put(Skill.ATTACK, 496_284);
		tracker.saved.put(PROFILE + "state", saved);
		tracker.launch().login();
		assertEquals(30, tracker.plugin.getSkillSnapshot(Skill.ATTACK).getXpGainedInSession());
	}

	/** RuneLite saves where a box was dragged to under its name. */
	@Test
	public void canvasBoxes() throws Exception
	{
		final ReplicaTracker tracker = new ReplicaTracker();
		tracker.launch().login();
		tracker.choose(Skill.ATTACK, "Add to canvas");
		assertEquals("GoalXpCanvasBox", tracker.canvasBoxOverlay.getName());
		assertEquals("GoalXpInfoBoxOverlayAttack", tracker.overlays.get(0).getName());
	}

	/** RuneLite saves whether the plugin is on under its class name, unless it's given another. */
	@Test
	public void plugin()
	{
		assertEquals("GoalXpTrackerPlugin", GoalXpTrackerPlugin.class.getSimpleName());
		assertEquals("", GoalXpTrackerPlugin.class.getAnnotation(PluginDescriptor.class).configName());
	}
}
