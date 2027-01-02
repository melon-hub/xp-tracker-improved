package net.runelite.client.plugins.xptracker;

import com.goalxptracker.ReplicaTracker;
import com.goalxptracker.compare.FakeClock;
import com.goalxptracker.compare.Tracker;
import com.google.inject.Injector;
import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.runelite.api.Experience;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.api.events.StatChanged;
import net.runelite.client.events.ClientShutdown;
import net.runelite.client.events.RuneScapeProfileChanged;
import net.runelite.client.ui.components.ProgressBar;

/**
 * RuneLite's own XP Tracker. In its package because most of it isn't public.
 */
public class OriginalTracker extends Tracker
{
	/** Without XP for this long, more counts as starting again: "Show as idle after" at its default. */
	private static final long STARTS_AFTER = 3 * 60_000;

	/** The same times in our words, on purpose. It's RuneLite's own time that's reworded, so a wrong one still fails. */
	static
	{
		try
		{
			reword(XpPanelLabel.TIME_TO_LEVEL);
			reword(XpProgressBarLabel.TIME_TO_LEVEL);
			reword(XpProgressBarLabel.HOURS_TO_LEVEL);
			setWords(XpProgressBarLabel.PERCENTAGE, snapshot -> XpInfoBox.TWO_DECIMAL_FORMAT.format(progress(snapshot)) + "%");
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	private final Map<Skill, Long> trainedAt = new EnumMap<>(Skill.class);
	private final Map<Skill, Boolean> barMarked = new EnumMap<>(Skill.class);
	private boolean loggedIn;
	private XpTrackerPlugin plugin;

	@Override
	protected Class<?> configClass()
	{
		return XpTrackerConfig.class;
	}

	@Override
	protected Class<?> xpClientClass()
	{
		return XpClient.class;
	}

	@Override
	protected void create(Injector injector)
	{
		plugin = injector.getInstance(XpTrackerPlugin.class);
	}

	@Override
	protected void startUp() throws Exception
	{
		trainedAt.clear();
		barMarked.clear();
		plugin.startUp();
	}

	@Override
	protected void shutDown() throws Exception
	{
		plugin.shutDown();
	}

	@Override
	protected void send(Object event)
	{
		if (event instanceof StatChanged)
		{
			train((StatChanged) event);
		}
		else if (event instanceof GameTick)
		{
			// Swing is held up during these, so new bars are noted after it
			final boolean loggingIn = loggingIn();
			plugin.onGameTick((GameTick) event);
			if (loggingIn && !loggingIn())
			{
				skipXpGainedAway();
				loggedIn = true;
			}
			return;
		}
		else if (event instanceof GameStateChanged)
		{
			plugin.onGameStateChanged((GameStateChanged) event);
		}
		else if (event instanceof RuneScapeProfileChanged)
		{
			final RuneScapeProfileChanged change = (RuneScapeProfileChanged) event;
			if (!change.getPreviousProfile().equals(change.getNewProfile()))
			{
				trainedAt.clear();
			}
			plugin.onRuneScapeProfileChanged(change);
		}
		else if (event instanceof ClientShutdown)
		{
			plugin.onClientShutdown((ClientShutdown) event);
		}
		else
		{
			plugin.onMenuEntryAdded((MenuEntryAdded) event);
			return;
		}
		noteNewBars();
	}

	private boolean loggingIn()
	{
		try
		{
			return (int) field("initializeTracker") > 0;
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	/** On purpose: RuneLite's total counts XP gained while away at the next XP drop, though its skills leave it out. Ours leaves it out too. */
	private void skipXpGainedAway()
	{
		try
		{
			final Field field = XpState.class.getDeclaredField("overall");
			field.setAccessible(true);
			final XpStateSingle overall = (XpStateSingle) field.get(field("xpState"));
			final long now = xp.values().stream().mapToLong(Integer::longValue).sum();
			overall.setStartXp(overall.getStartXp() + Math.max(0, now - overall.getCurrentXp()));
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	/**
	 * On purpose: with the skill trained last on top, RuneLite's moves it there on every XP drop. Ours only does when
	 * training starts, so for the other drops the player drags RuneLite's back to where it was.
	 */
	private void train(StatChanged event)
	{
		forgetHidden();
		final Skill skill = event.getSkill();
		final List<Skill> before = skillsInPanel();
		final int gained = plugin.getSkillSnapshot(skill).getXpGainedInSession();
		plugin.onStatChanged(event);
		if (plugin.getSkillSnapshot(skill).getXpGainedInSession() <= gained)
		{
			return;
		}
		if (skillsInPanel().contains(skill))
		{
			barDrawn(skill);
		}
		final Long last = trainedAt.put(skill, FakeClock.now());
		if ((boolean) settings.getOrDefault("prioritizeRecentXpSkills", false) && before.contains(skill)
			&& last != null && FakeClock.now() - last < STARTS_AFTER && skillsInPanel().contains(skill))
		{
			drag(skill, before.indexOf(skill));
		}
	}

	/**
	 * On purpose: RuneLite's keeps the place of a skill whose row was reset, though it can't be seen. That skill comes
	 * back at the bottom, but jumps to its old place after a restart, and rows dragged past it end up elsewhere.
	 */
	private void forgetHidden()
	{
		try
		{
			final Field order = XpState.class.getDeclaredField("order");
			order.setAccessible(true);
			final List<Skill> shown = skillsInPanel();
			// One hidden for being maxed still has its XP gained
			((List<?>) order.get(field("xpState"))).removeIf(skill -> !shown.contains(skill)
				&& plugin.getSkillSnapshot((Skill) skill).getXpGainedInSession() == 0);
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	/**
	 * On purpose: after its XP/hr is reset, RuneLite's side panel bar and its hover keep the old time until the next XP.
	 * Ours redraws it straight away, so RuneLite's own code is asked to do the same.
	 */
	@Override
	public void panelMenu(Skill skill, String item)
	{
		super.panelMenu(skill, item);
		if (!item.equals("Reset/hr") && !item.equals("Reset All/hr"))
		{
			return;
		}
		try
		{
			for (Skill reset : skill == null ? skillsInPanel() : List.of(skill))
			{
				if (plugin.getSkillSnapshot(reset).getEndGoalXp() > 0)
				{
					redraw(reset, true);
				}
			}
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	/** On purpose: a skill added before it's trained has no goal in RuneLite's, so its box says "1, \u221e%, 1". Ours has one from the start. */
	@Override
	public Tracker click(Skill skill, String option)
	{
		super.click(skill, option);
		if (option.equals("Add to canvas"))
		{
			giveGoal(skill);
		}
		return this;
	}

	/** As when the player adds it, which also works with the option in the skills tab turned off. */
	public void addBox(Skill skill)
	{
		if (!onCanvas(skill))
		{
			plugin.addOverlay(skill);
		}
		giveGoal(skill);
	}

	private void giveGoal(Skill skill)
	{
		try
		{
			final XpState state = (XpState) field("xpState");
			if (state.isInitialized(skill) && state.getSkillSnapshot(skill).getEndGoalXp() == 0)
			{
				state.getSkill(skill).updateGoals(xp.get(skill), varps.getOrDefault(varp(skill, "START"), 0), varps.getOrDefault(varp(skill, "END"), 0));
				if (skillsInPanel().contains(skill))
				{
					redraw(skill, true);
				}
			}
		}
		catch (ReflectiveOperationException e)
		{
			throw new AssertionError(e);
		}
	}

	/** On purpose: ours leaves a gap between two long numbers in the side panel, where RuneLite's touch. SidePanelTest checks the gap. */
	public void spreadStats()
	{
		ReplicaTracker.spreadStats(boxes());
	}

	/** On purpose: RuneLite's goes on saving sessions with saving turned off, to come back once it's on again. Ours clears them. */
	@Override
	protected boolean saves()
	{
		return (boolean) settings.getOrDefault("saveState", true);
	}

	/** On purpose: RuneLite's shows a total with XP that was lost while away, if that skill isn't in the session. Ours starts afresh. */
	@Override
	protected boolean restores(Object session)
	{
		final XpSaveSingle total = ((XpSave) session).overall;
		return total.startXp + total.xpGainedBeforeReset + total.xpGainedSinceReset <= xp.values().stream().mapToLong(Integer::longValue).sum();
	}

	/** "4 days 03:12:45" is "4d 3h 12m", "99 hours 12:45" and "99:12:45" are "99h 12m" and "39:12" is "39m 12s". */
	static String inOurWords(String time)
	{
		if (time.equals("\u221e"))
		{
			return time;
		}
		final Matcher parts = Pattern.compile("(?:(\\d+) days? )?(?:(\\d+)(?: hours? |:))?(\\d\\d):(\\d\\d)").matcher(time);
		if (!parts.matches())
		{
			throw new AssertionError(time);
		}
		final String days = parts.group(1) == null ? "" : parts.group(1) + "d ";
		return parts.group(2) == null ? Integer.parseInt(parts.group(3)) + "m " + parts.group(4) + "s"
			: days + Integer.parseInt(parts.group(2)) + "h " + parts.group(3) + "m";
	}

	private static void reword(Enum<?> label) throws ReflectiveOperationException
	{
		final Field field = label.getClass().getDeclaredField("valueFunc");
		field.setAccessible(true);
		@SuppressWarnings("unchecked") final Function<XpSnapshotSingle, String> theirs = (Function<XpSnapshotSingle, String>) field.get(label);
		setWords(label, snapshot -> inOurWords(theirs.apply(snapshot)));
	}

	private static void setWords(Enum<?> label, Function<XpSnapshotSingle, String> words) throws ReflectiveOperationException
	{
		final Field field = label.getClass().getDeclaredField("valueFunc");
		field.setAccessible(true);
		field.set(label, words);
	}

	/**
	 * On purpose: ours doesn't lose a hundredth of a percent to floating point, where RuneLite's shows 56.99% for 57 of
	 * 100. So this works it out again from the XP. A difference that isn't just that is left in.
	 */
	private static double progress(XpSnapshotSingle snapshot)
	{
		final double theirs = snapshot.getSkillProgressToGoal();
		final long xp = (long) snapshot.getEndGoalXp() - snapshot.getXpRemainingToGoal() - snapshot.getStartGoalXp();
		final double whole = xp * 100d / (snapshot.getEndGoalXp() - snapshot.getStartGoalXp());
		return Math.abs(whole - theirs) < 1e-6 ? whole : theirs;
	}

	/** Notes how a bar was drawn just now, and fills it from the XP, for the same reason as {@link #progress}. */
	private void barDrawn(Skill skill)
	{
		barMarked.put(skill, (boolean) settings.getOrDefault("showIntermediateLevels", false));
		final ProgressBar bar = bar(skill);
		final XpSnapshotSingle snapshot = plugin.getSkillSnapshot(skill);
		if (bar.getPercentage() == (int) snapshot.getSkillProgressToGoal())
		{
			bar.setValue((int) progress(snapshot));
		}
	}

	@Override
	public void tick()
	{
		super.tick();
		if (loggedIn)
		{
			loggedIn = false;
			countToNextLevel();
		}
		noteNewBars();
	}

	/** On purpose: after passing a level on mobile, RuneLite's counts to that level until the next XP, so its XP left is below 0. Ours counts to the next one. */
	private void countToNextLevel()
	{
		for (Skill skill : Skill.values())
		{
			final XpSnapshotSingle snapshot = plugin.getSkillSnapshot(skill);
			if (snapshot.getEndGoalXp() <= 0 || snapshot.getEndGoalXp() >= Experience.MAX_SKILL_XP || xp.get(skill) < snapshot.getEndGoalXp())
			{
				continue;
			}
			try
			{
				final XpStateSingle state = ((XpState) field("xpState")).getSkill(skill);
				state.updateGoals(state.getCurrentXp(), varps.getOrDefault(varp(skill, "START"), 0), varps.getOrDefault(varp(skill, "END"), 0));
				if (skillsInPanel().contains(skill))
				{
					// Only the numbers and the bar, so paused stays as the row has it
					final Component box = box(skill);
					final int position = box.getParent().getComponentZOrder(box);
					final Field paused = XpInfoBox.class.getDeclaredField("paused");
					paused.setAccessible(true);
					((XpPanel) field("xpPanel")).updateSkillExperience(true, paused.getBoolean(box), skill, plugin.getSkillSnapshot(skill));
					flush();
					box.getParent().setComponentZOrder(box, position);
					barDrawn(skill);
				}
			}
			catch (Exception e)
			{
				throw new AssertionError(e);
			}
		}
	}

	/** Rows that have come or gone. The other times a bar is drawn again, it's noted there. */
	private void noteNewBars()
	{
		final List<Skill> shown = skillsInPanel();
		barMarked.keySet().retainAll(shown);
		shown.stream().filter(skill -> !barMarked.containsKey(skill)).forEach(this::barDrawn);
	}

	/** Whether levels on the way were to be marked when this skill's bar was last drawn. It stays like that until the next time. */
	public boolean isMarked(Skill skill)
	{
		return barMarked.get(skill);
	}

	public ProgressBar bar(Skill skill)
	{
		return bar((Container) box(skill));
	}

	private static ProgressBar bar(Container in)
	{
		for (Component child : in.getComponents())
		{
			final ProgressBar bar = child instanceof ProgressBar ? (ProgressBar) child : child instanceof Container ? bar((Container) child) : null;
			if (bar != null)
			{
				return bar;
			}
		}
		return null;
	}

	@Override
	protected void tickSkillTimes()
	{
		plugin.tickSkillTimes();
	}

	@Override
	protected void tickStateSave()
	{
		plugin.tickStateSave();
	}

	@Override
	protected void moved(Skill skill, int position)
	{
		forgetHidden();
		plugin.updateSkillOrderState(skill, position);
	}

	@Override
	protected Skill skillOf(Component box)
	{
		return ((XpInfoBox) box).getSkill();
	}

	@Override
	protected String snapshot(Skill skill)
	{
		final XpSnapshotSingle snapshot = plugin.getSkillSnapshot(skill);
		final Matcher time = Pattern.compile("(timeTillGoal[A-Za-z]*=)([^,]+)").matcher(
			snapshot.toString().replace("skillProgressToGoal=" + snapshot.getSkillProgressToGoal(), "skillProgressToGoal=" + progress(snapshot)));
		return time.replaceAll(m -> m.group(1) + inOurWords(m.group(2)));
	}

	/**
	 * Has RuneLite's show a goal without waiting for the next XP drop, using its own code to work out and draw
	 * everything. For comparing with a right-click target, which shows straight away. Without bar, only the numbers
	 * are redrawn, as after XP is lost. Again also redraws it when the goal is the one it has.
	 */
	public void applyGoal(Skill skill, int start, int end, boolean bar, boolean again) throws Exception
	{
		XpState state = (XpState) field("xpState");
		if (!state.isInitialized(skill))
		{
			return;
		}
		XpSnapshotSingle before = state.getSkillSnapshot(skill);
		if (!again && before.getStartGoalXp() == start && before.getEndGoalXp() == end)
		{
			return;
		}
		state.getSkill(skill).updateGoals(state.getSkill(skill).getCurrentXp(), start, end);
		redraw(skill, bar);
	}

	/** Its row in the side panel, where it is. Without bar, only the numbers. */
	private void redraw(Skill skill, boolean bar) throws ReflectiveOperationException
	{
		if (skillsInPanel().contains(skill))
		{
			Component box = box(skill);
			Container list = box.getParent();
			int position = list.getComponentZOrder(box);
			XpState state = (XpState) field("xpState");
			XpPanel panel = (XpPanel) field("xpPanel");
			if (bar)
			{
				panel.updateSkillExperience(true, false, skill, state.getSkillSnapshot(skill));
				flush();
				barDrawn(skill);
			}
			// On its own, as together with the bar the menu would go on saying "Pause" for a paused skill
			panel.updateSkillExperience(false, ((XpPauseState) field("xpPauseState")).isPaused(skill), skill, state.getSkillSnapshot(skill));
			flush();
			list.setComponentZOrder(box, position);
		}
	}

	private Object field(String name) throws ReflectiveOperationException
	{
		Field field = XpTrackerPlugin.class.getDeclaredField(name);
		field.setAccessible(true);
		return field.get(plugin);
	}
}
