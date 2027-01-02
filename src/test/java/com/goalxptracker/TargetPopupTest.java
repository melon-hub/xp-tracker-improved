package com.goalxptracker;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.api.GameState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.client.events.ProfileChanged;
import net.runelite.client.ui.SkillColor;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import org.junit.Before;
import org.mockito.Mockito;
import org.junit.Test;
import static com.goalxptracker.ReplicaTracker.find;
import static com.goalxptracker.ReplicaTracker.mouse;
import static com.goalxptracker.ReplicaTracker.press;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.FISHING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The cog, the target popup, bar colours and the shrink all button, none of which RuneLite's has.
 */
public class TargetPopupTest
{
	private static final int LEVEL_66 = 496_254;
	private static final int LEVEL_70 = 737_627;
	/** How the bar shows the yellow swatch, #ECCC48: a little darker, to read the white text on it. */
	private static final int YELLOW = 0xFFC9AD3D;

	private final ReplicaTracker tracker = new ReplicaTracker();

	@Before
	public void train() throws Exception
	{
		tracker.xp.put(ATTACK, LEVEL_66);
		tracker.launch().login().pass(1000);
		tracker.gain(ATTACK, 100);
	}

	/** The settings that were changed, without the plugin's own notes. */
	private Map<String, String> picked()
	{
		final Map<String, String> picked = new HashMap<>(tracker.configured);
		picked.remove("newResetTime");
		picked.remove(WhatsNew.SEEN);
		return picked;
	}

	private void showsGoal(int start, int end)
	{
		String shown = tracker.read(ATTACK);
		assertTrue(shown, shown.contains("startGoalXp=" + start + ", endGoalXp=" + end + ","));
	}

	private static String type(TargetPopup popup, String typed)
	{
		JTextField input = (JTextField) find(popup, "target");
		input.setText(typed);
		return text(popup);
	}

	private static void enter(TargetPopup popup)
	{
		((JTextField) find(popup, "target")).postActionEvent();
	}

	private static String text(Component c)
	{
		StringBuilder out = new StringBuilder();
		if (c instanceof JLabel && ((JLabel) c).getText() != null)
		{
			out.append(((JLabel) c).getText()).append('\n');
		}
		if (c instanceof JButton)
		{
			out.append('[').append(((JButton) c).getText()).append("]\n");
		}
		for (Component child : c instanceof Container ? ((Container) c).getComponents() : new Component[0])
		{
			out.append(text(child));
		}
		return out.toString();
	}

	private static void says(String expected, String text)
	{
		assertTrue(text, text.contains(expected + "\n"));
	}

	@Test
	public void typingALevelSetsATarget()
	{
		TargetPopup popup = tracker.popup(ATTACK);
		says("Attack target", text(popup));
		says("[Set]", text(popup));
		says("A level, or total XP like 2.5m", text(popup));
		says("Level 70, 241,273 XP to go", type(popup, "70"));
		enter(popup);
		showsGoal(LEVEL_66 + 100, LEVEL_70);
		assertTrue("same as from the skills tab", tracker.onCanvas(ATTACK));
	}

	@Test
	public void changingKeepsTheStart()
	{
		enterTarget("70");
		tracker.gain(ATTACK, 900);
		TargetPopup popup = tracker.popup(ATTACK);
		assertEquals("70", ((JTextField) find(popup, "target")).getText());
		type(popup, "2.5m");
		press(find(popup, "Change"));
		showsGoal(LEVEL_66 + 100, 2_500_000);
		assertEquals("2,500,000", ((JTextField) find(tracker.popup(ATTACK), "target")).getText());
	}

	private void enterTarget(String typed)
	{
		TargetPopup popup = tracker.popup(ATTACK);
		type(popup, typed);
		enter(popup);
	}

	@Test
	public void whatCannotBeATargetIsRefused()
	{
		for (String[] c : new String[][]{
			{"60", "You're past that, you're level 66"},
			{"66", "You're past that, you're level 66"},
			{"400k", "You already have 496.3K XP"},
			{"201m", "The most you can enter is 200M XP"},
			{"99999999999999999999", "The most you can enter is 200M XP"},
			{"000000000000000000070", "Can't read that. Try a level or 2.5m XP"},
			{"99.5", "Can't read that. Try a level or 2.5m XP"},
			{"1,00", "Can't read that. Try a level or 2.5m XP"},
			{"", "Type a level or an XP amount first"},
			{"lots", "Can't read that. Try a level or 2.5m XP"},
			{"-5", "Can't read that. Try a level or 2.5m XP"}})
		{
			TargetPopup popup = tracker.popup(ATTACK);
			type(popup, c[0]);
			enter(popup);
			says(c[1], text(popup));
			showsGoal(LEVEL_66, Experience.getXpForLevel(67));
			assertFalse(tracker.onCanvas(ATTACK));
			says("Level 70, 241,273 XP to go", type(popup, "00000000000000000070"));
		}
	}

	@Test
	public void shortcutsSetATargetInOneClick() throws Exception
	{
		Object[][] cases = {
			{LEVEL_66, List.of("Next (67)", "99", "200M")},
			{Experience.getXpForLevel(98), List.of("Next (99)", "126", "200M")},
			{Experience.getXpForLevel(125), List.of("Next (126)", "200M")},
			{Experience.getXpForLevel(126), List.of("200M")},
		};
		int[] ends = {Experience.getXpForLevel(67), Experience.getXpForLevel(99), Experience.getXpForLevel(126), Experience.MAX_SKILL_XP};
		for (int i = 0; i < cases.length; i++)
		{
			for (String shortcut : (List<String>) cases[i][1])
			{
				ReplicaTracker t = new ReplicaTracker();
				t.xp.put(ATTACK, (int) cases[i][0]);
				t.launch().login().pass(1000);
				t.gain(ATTACK, 1);
				String shown = text(t.popup(ATTACK));
				assertEquals(shown, ((List<?>) cases[i][1]).size() + 2, shown.split("\\[", -1).length - 1);
				press(find(t.popup(ATTACK), shortcut));
				int end = shortcut.startsWith("Next") ? Experience.getXpForLevel(Integer.parseInt(shortcut.replaceAll("\\D", "")))
					: shortcut.equals("200M") ? ends[3] : Experience.getXpForLevel(Integer.parseInt(shortcut));
				assertTrue(shortcut, t.read(ATTACK).contains("endGoalXp=" + end + ","));
			}
		}
	}

	@Test
	public void clearingGoesBackToTheNextLevel()
	{
		assertNull(find(tracker.popup(ATTACK), "Clear target"));
		enterTarget("99");
		press(find(tracker.popup(ATTACK), "Clear target"));
		showsGoal(LEVEL_66, Experience.getXpForLevel(67));
	}

	@Test
	public void targetsNeedTheGameButColoursDoNot()
	{
		for (GameState state : new GameState[]{GameState.HOPPING, GameState.LOGIN_SCREEN})
		{
			tracker.state(state);
			TargetPopup popup = tracker.popup(ATTACK);
			type(popup, "70");
			enter(popup);
			says("Log in first", text(popup));
			assertTrue(tracker.saved.keySet().stream().noneMatch(key -> key.contains("target_")));
			press(find(popup, "#ECCC48"));
			assertEquals(YELLOW, bar(tracker).getForeground().getRGB());
			press(find(popup, "default"));
		}
	}

	/** Logged in, but this account's XP and targets aren't in yet. */
	@Test
	public void setAndClearWaitForTheLoginToFinish()
	{
		enterTarget("70");
		String before = tracker.saved.toString();
		TargetPopup popup = tracker.popup(ATTACK);
		tracker.state(GameState.HOPPING);
		tracker.state(GameState.LOADING);
		tracker.state(GameState.LOGGED_IN);
		type(popup, "80");
		enter(popup);
		says("Still logging in, try again", text(popup));
		type(popup, "81");
		press(find(popup, "Clear target"));
		says("Still logging in, try again", text(popup));
		assertEquals(before, tracker.saved.toString());

		tracker.pass(1000);
		tracker.hop();
		press(find(popup, "Clear target"));
		showsGoal(LEVEL_66, Experience.getXpForLevel(67));
	}

	@Test
	public void nothingLeftToTrainLeavesJustTheColours() throws Exception
	{
		tracker.setXp(ATTACK, Experience.MAX_SKILL_XP);
		TargetPopup popup = tracker.popup(ATTACK);
		assertNull(find(popup, "target"));
		says("Attack bar colour", text(popup));
	}

	@Test
	public void targetEnteredAfterTurningOffIsIgnored() throws Exception
	{
		TargetPopup popup = tracker.popup(ATTACK);
		tracker.shutDown();
		type(popup, "70");
		enter(popup);
		assertTrue(tracker.saved.keySet().stream().noneMatch(key -> key.contains("target_")));
	}

	@Test
	public void menusSayWhatTheyDo()
	{
		assertTrue(tracker.rightClick(ATTACK).stream().anyMatch(o -> o.startsWith("Set target")));
		enterTarget("70");
		List<String> options = tracker.rightClick(ATTACK);
		assertTrue(options.toString(), options.stream().anyMatch(o -> o.startsWith("Change target")));
		assertTrue(options.stream().noneMatch(o -> o.startsWith("Set target")));
		assertTrue(tracker.panelMenuItems(ATTACK).contains("Change target"));
		assertFalse(tracker.panelMenuItems(ATTACK).contains("Set target"));
	}

	// Bar colours

	private static Component bar(ReplicaTracker tracker)
	{
		return tracker.row(ATTACK).getProgressBar();
	}

	/** Every picture with a bar in it. The hover box's is checked in TargetHoverTest. */
	private Map<String, Supplier<BufferedImage>> pictures()
	{
		return Map.of("classic", tracker::drawCanvas, "side panel", () -> tracker.drawPanel(true),
			"one box", () -> box(CanvasBox.ONE_BOX), "slim bars", () -> box(CanvasBox.SLIM_BARS));
	}

	private BufferedImage box(CanvasBox box)
	{
		tracker.settings.put("canvasBox", box.name());
		BufferedImage image = new BufferedImage(180, 40, BufferedImage.TYPE_INT_RGB);
		tracker.canvasBoxOverlay.render(image.createGraphics());
		tracker.settings.put("canvasBox", CanvasBox.CLASSIC.name());
		return image;
	}

	private static int count(BufferedImage image, int color)
	{
		return (int) Arrays.stream(image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()))
			.filter(pixel -> pixel == color).count();
	}

	@Test
	public void aPickedColourShowsEverywhereStraightAwayAndCanBeUndone()
	{
		enterTarget("70");
		tracker.gain(ATTACK, 150_000);
		int own = SkillColor.ATTACK.getColor().getRGB();
		pictures().forEach((where, picture) ->
		{
			BufferedImage before = picture.get();
			assertTrue(where, count(before, own) > 200);
			press(find(tracker.popup(ATTACK), "#ECCC48"));
			BufferedImage picked = picture.get();
			assertTrue(where, count(picked, YELLOW) > 200);
			assertEquals(where, 0, count(picked, own));
			press(find(tracker.popup(ATTACK), "default"));
			BufferedImage after = picture.get();
			assertEquals(where, 0, count(after, YELLOW));
			assertEquals(where, count(before, own), count(after, own));
		});
		assertTrue("nothing left behind", picked().isEmpty());
	}

	/** A light colour changes nothing about the text: it's white, with nothing missing, in the same places. */
	@Test
	public void textIsWhiteOnEveryColour()
	{
		enterTarget("70");
		for (int xp : new int[]{LEVEL_66 + 1000, LEVEL_66 + 100_000, LEVEL_70 - 1})
		{
			tracker.setXp(ATTACK, xp);
			pictures().forEach((where, picture) ->
			{
				press(find(tracker.popup(ATTACK), "#3E8CC8"));
				BufferedImage dark = picture.get();
				press(find(tracker.popup(ATTACK), "#ECCC48"));
				BufferedImage light = picture.get();
				int white = 0;
				for (int y = 0; y < dark.getHeight(); y++)
				{
					for (int x = 0; x < dark.getWidth(); x++)
					{
						boolean text = dark.getRGB(x, y) == 0xFFFFFFFF;
						assertEquals(where + " " + x + "," + y, text, light.getRGB(x, y) == 0xFFFFFFFF);
						white += text ? 1 : 0;
					}
				}
				assertTrue(where + " " + white, white > 40);
			});
		}
	}

	/** Each level line is as easy to see as the next, whatever the colour. */
	@Test
	public void levelLinesStandOutTheSameOnEveryColour()
	{
		List<Color> colors = new ArrayList<>();
		Arrays.stream(Skill.values()).forEach(skill -> colors.add(BarColor.of(skill, null, 0)));
		TargetPopup.COLORS.forEach(color -> colors.add(BarColor.of(ATTACK, BarColor.save(color), 0)));
		for (DefaultBarColor preset : DefaultBarColor.values())
		{
			for (int i = 0; i <= 100; i++)
			{
				colors.add(BarColor.of(ATTACK, preset.name(), i / 100d));
			}
		}
		for (Color empty : new Color[]{BarColor.EMPTY, CanvasBoxOverlay.EMPTY_BAR})
		{
			for (Color color : colors)
			{
				assertEquals("ahead on " + color, 2.55, BarColor.contrast(BarColor.line(color, empty), empty), 0.06);
				double passed = BarColor.contrast(BarColor.line(empty, color), color);
				// On a dark bar even the darkest line stands out less
				assertTrue("passed on " + color + " " + passed, passed <= 2.61 && passed >= Math.min(2.5, BarColor.contrast(empty, color)));
			}
		}
	}

	/** What you click is what you get. */
	@Test
	public void coloursInThePopupMatchTheBar()
	{
		enterTarget("70");
		for (Color color : TargetPopup.COLORS)
		{
			String name = BarColor.save(color);
			press(find(tracker.popup(ATTACK), name));
			Component swatch = find(tracker.popup(ATTACK), name);
			BufferedImage image = new BufferedImage(18, 18, BufferedImage.TYPE_INT_RGB);
			swatch.setSize(18, 18);
			swatch.paint(image.createGraphics());
			assertEquals(name, bar(tracker).getForeground().getRGB(), image.getRGB(9, 9));
		}
	}

	@Test
	public void presetsChangeColourOnTheWay()
	{
		Object[][] cases = {
			{DefaultBarColor.METALS, new double[]{0, 0.199, 0.2, 0.4, 0.6, 0.799, 0.8, 1}, new int[]{0xCE885C, 0xCE885C, 0x6260B0, 0x349654, 0x62C0DC, 0x62C0DC, 0xD0382A, 0xD0382A}},
			{DefaultBarColor.TRAFFIC_LIGHT, new double[]{0, 0.33, 0.34, 0.66, 0.67, 1}, new int[]{0xD23C3C, 0xD23C3C, 0xF6983C, 0xF6983C, 0x96F0A0, 0x96F0A0}},
			{DefaultBarColor.HEAT_UP, new double[]{0, 1 / 3d, 0.5, 2 / 3d, 1}, new int[]{0x2854C8, 0xA660E8, 0xCE67BA, 0xF66E8C, 0xFFAA5A}},
		};
		assertNull("RuneLite's depends on the skill", DefaultBarColor.RUNELITE.at(0.5));
		for (Object[] c : cases)
		{
			for (int i = 0; i < ((double[]) c[1]).length; i++)
			{
				assertEquals(c[0] + " " + i, BarColor.save(new Color(((int[]) c[2])[i])), BarColor.save(((DefaultBarColor) c[0]).at(((double[]) c[1])[i])));
			}
			for (int i = -10; i <= 1010; i++)
			{
				Color shown = BarColor.of(ATTACK, ((DefaultBarColor) c[0]).name(), i / 1000d);
				double contrast = BarColor.contrast(shown, Color.WHITE);
				assertTrue(c[0] + " " + i + " " + contrast, contrast >= 2.2);
				assertTrue(c[0] + " " + i, BarColor.contrast(shown, BarColor.EMPTY) >= 1.7);
			}
		}
	}

	/** The same colour in every picture, and it moves on as XP comes in without touching anything. */
	@Test
	public void presetsShowEverywhereAndFollowTheXp()
	{
		enterTarget("70");
		press(find(tracker.popup(ATTACK), "Metals"));
		assertEquals(Map.of("barColor_ATTACK", "METALS"), picked());
		int start = LEVEL_66 + 100;
		int[] metals = {0xCE885C, 0x6260B0, 0x349654, 0x62C0DC, 0xD0382A};
		for (int i = 0; i < metals.length; i++)
		{
			tracker.setXp(ATTACK, start + (LEVEL_70 - start) / 10 * (2 * i + 1));
			int step = i;
			pictures().forEach((where, picture) ->
			{
				int shown = count(picture.get(), BarColor.of(ATTACK, BarColor.save(new Color(metals[step])), 0).getRGB());
				assertTrue(where + " " + step + " " + shown, shown > 50);
			});
		}
	}

	/** Set on RuneLite's settings page. */
	@Test
	public void defaultColourLeavesPickedOnesAlone()
	{
		enterTarget("70");
		tracker.gain(ATTACK, 150_000);
		tracker.gain(FISHING, 100);
		Color own = SkillColor.FISHING.getColor();
		press(find(tracker.popup(ATTACK), "#ECCC48"));
		tracker.configChanged("defaultBarColor", "TRAFFIC_LIGHT");
		assertEquals(YELLOW, tracker.row(ATTACK).getProgressBar().getForeground().getRGB());
		assertNotEquals(own, tracker.row(FISHING).getProgressBar().getForeground());
		press(find(tracker.popup(FISHING), "default"));
		assertEquals("RuneLite's own for just this one", own, tracker.row(FISHING).getProgressBar().getForeground());
		press(find(tracker.popup(FISHING), "Traffic light"));
		assertFalse("same as the default, so it follows it", tracker.configured.containsKey("barColor_FISHING"));
		tracker.configChanged("defaultBarColor", "RUNELITE");
		assertEquals(own, tracker.row(FISHING).getProgressBar().getForeground());
		assertEquals(YELLOW, tracker.row(ATTACK).getProgressBar().getForeground().getRGB());
	}

	@Test
	public void useOnAllSkillsCopiesWhateverThisOneHas()
	{
		tracker.gain(FISHING, 100);
		press(find(tracker.popup(ATTACK), "Heat up"));
		press(find(tracker.popup(ATTACK), "Replace all skill colours"));
		assertEquals("shows as the default on the settings page", Map.of("defaultBarColor", "HEAT_UP"), picked());
		assertNotEquals(SkillColor.FISHING.getColor(), tracker.row(FISHING).getProgressBar().getForeground());
		press(find(tracker.popup(ATTACK), "#ECCC48"));
		press(find(tracker.popup(ATTACK), "Replace all skill colours"));
		assertEquals(Skill.values().length, tracker.configured.values().stream().filter("#ECCC48"::equals).count());
		assertEquals(YELLOW, tracker.row(FISHING).getProgressBar().getForeground().getRGB());
		press(find(tracker.popup(ATTACK), "default"));
		press(find(tracker.popup(ATTACK), "Replace all skill colours"));
		assertEquals(Map.of("defaultBarColor", "RUNELITE"), picked());
		assertEquals(SkillColor.FISHING.getColor(), tracker.row(FISHING).getProgressBar().getForeground());
	}

	@Test
	public void idleStaysGreyAndReachedStaysGold()
	{
		enterTarget("70");
		press(find(tracker.popup(ATTACK), "Traffic light"));
		tracker.gain(ATTACK, 100_000);
		int[] colors = {new Color(95, 90, 84).getRGB(), new Color(150, 115, 0).getRGB()};
		for (CanvasBox box : new CanvasBox[]{CanvasBox.ONE_BOX, CanvasBox.SLIM_BARS})
		{
			assertEquals(0, count(box(box), colors[0]));
		}
		tracker.pass(5 * 60_000);
		assertTrue(count(box(CanvasBox.SLIM_BARS), colors[0]) > 5);
		assertTrue(count(box(CanvasBox.ONE_BOX), colors[0]) > 5);
		tracker.setXp(ATTACK, LEVEL_70 + 10);
		assertTrue(count(box(CanvasBox.SLIM_BARS), colors[1]) > 200);
		assertTrue(count(box(CanvasBox.ONE_BOX), colors[1]) > 200);
	}

	@Test
	public void coloursAreSavedPerSkillAndSurviveARestart() throws Exception
	{
		tracker.gain(FISHING, 100);
		press(find(tracker.popup(ATTACK), "#ECCC48"));
		assertEquals(Map.of("barColor_ATTACK", "#ECCC48"), picked());
		tracker.restart();
		assertEquals(YELLOW, bar(tracker).getForeground().getRGB());
		assertEquals(SkillColor.FISHING.getColor(), tracker.row(FISHING).getProgressBar().getForeground());
	}

	@Test
	public void damagedColoursAreIgnored()
	{
		for (String saved : new String[]{null, "", "red", "#12345", "#1234567", "#GGGGGG", "-1", "#ECCC48 "})
		{
			assertEquals(saved, SkillColor.ATTACK.getColor(), BarColor.of(ATTACK, saved, 0.5));
		}
	}

	@Test
	public void everyColourCanBeSeen()
	{
		for (Skill skill : Skill.values())
		{
			assertEquals(SkillColor.find(skill).getColor(), BarColor.of(skill, null, 0.5));
		}
		for (Color swatch : TargetPopup.COLORS)
		{
			boolean light = BarColor.contrast(swatch, Color.WHITE) < 2.2;
			assertEquals("shows as picked, unless white text can't be read on it", !light, swatch.equals(BarColor.of(ATTACK, BarColor.save(swatch), 0.5)));
		}
		for (int rgb = 0; rgb <= 0xFFFFFF; rgb += 0x0F0F0D)
		{
			Color shown = BarColor.of(ATTACK, BarColor.save(new Color(rgb)), 0.5);
			assertTrue(shown.toString(), BarColor.contrast(shown, BarColor.EMPTY) >= 1.7);
			assertTrue(shown.toString(), BarColor.contrast(shown, Color.WHITE) >= 2.2);
		}
	}

	// The cog and arrow

	@Test
	public void cogAndArrowShowOnlyUnderTheMouse()
	{
		BufferedImage before = tracker.drawPanel();
		XpInfoBox row = tracker.row(ATTACK);
		Component all = row.getComponent(0);
		Component cog = find(row, "cog");
		Component buttons = cog.getParent();
		assertFalse(buttons.isVisible());

		mouse(all, MouseEvent.MOUSE_ENTERED, 5, 5);
		assertTrue(buttons.isVisible());
		BufferedImage hovered = tracker.drawPanel();
		assertEquals("nothing else moves", before.getHeight(), hovered.getHeight());
		assertNotEquals(count(before, SkillColor.ATTACK.getColor().getRGB()), count(hovered, 0xFFFFFFFF));

		mouse(all, MouseEvent.MOUSE_EXITED, 50, 45);
		assertTrue("onto the bar", buttons.isVisible());
		mouse(cog, MouseEvent.MOUSE_EXITED, -20, 2);
		assertTrue("off the cog, still on the skill", buttons.isVisible());
		mouse(cog, MouseEvent.MOUSE_EXITED, 100, 2);
		assertFalse("out of the side", buttons.isVisible());
		mouse(all, MouseEvent.MOUSE_ENTERED, 5, 5);
		mouse(all, MouseEvent.MOUSE_EXITED, 5, -1);
		assertFalse("out of the top", buttons.isVisible());
		same(before, tracker.drawPanel());
	}

	private static void same(BufferedImage a, BufferedImage b)
	{
		for (int y = 0; y < a.getHeight(); y++)
		{
			for (int x = 0; x < a.getWidth(); x++)
			{
				assertEquals(x + "," + y, a.getRGB(x, y), b.getRGB(x, y));
			}
		}
	}

	@Test
	public void arrowShrinksAndOpensAndIsRemembered() throws Exception
	{
		JLabel arrow = (JLabel) find(tracker.row(ATTACK), "arrow");
		assertEquals("Shrink (or click the row)", arrow.getToolTipText());
		press(arrow);
		assertTrue(tracker.row(ATTACK).isCompact());
		assertEquals("Open (or click the row)", arrow.getToolTipText());
		tracker.restart();
		assertTrue(tracker.row(ATTACK).isCompact());
		press(find(tracker.row(ATTACK), "arrow"));
		assertFalse(tracker.row(ATTACK).isCompact());
	}

	// Shrink all

	@Test
	public void shrinkAllShrinksThenOpensEverySkill() throws Exception
	{
		tracker.gain(FISHING, 100);
		assertEquals("Shrink all skills", tracker.shrinkAll().getToolTipText());
		tracker.clickBox(ATTACK);
		assertEquals("one's still open", "Shrink all skills", tracker.shrinkAll().getToolTipText());
		press(tracker.shrinkAll());
		assertTrue(tracker.row(ATTACK).isCompact() && tracker.row(FISHING).isCompact());
		assertEquals("Open all skills", tracker.shrinkAll().getToolTipText());

		tracker.restart();
		assertTrue(tracker.row(ATTACK).isCompact() && tracker.row(FISHING).isCompact());
		assertEquals("Open all skills", tracker.shrinkAll().getToolTipText());
		press(tracker.shrinkAll());
		assertFalse(tracker.row(ATTACK).isCompact() || tracker.row(FISHING).isCompact());
	}

	@Test
	public void shrinkAllKeepsUpWithSkillsComingAndGoing()
	{
		press(tracker.shrinkAll());
		tracker.gain(FISHING, 100);
		assertEquals("a new one is open", "Shrink all skills", tracker.shrinkAll().getToolTipText());
		tracker.panelMenu(FISHING, "Reset");
		assertEquals(List.of(ATTACK), tracker.skillsInPanel());
		assertEquals("Open all skills", tracker.shrinkAll().getToolTipText());
		assertNotNull(tracker.shrinkAll().getIcon());
		tracker.panelMenu(ATTACK, "Reset");
		assertEquals(List.of(), tracker.skillsInPanel());
		assertEquals("Shrink all skills", tracker.shrinkAll().getToolTipText());
		press(tracker.shrinkAll());
	}

	@Test
	public void levelUpWhileThePopupIsOpen()
	{
		TargetPopup popup = tracker.popup(ATTACK);
		assertNotNull(find(popup, "Next (67)"));
		// a level up while it's open
		tracker.setXp(ATTACK, Experience.getXpForLevel(67) + 10);
		press(find(popup, "Next (67)"));
		String shown = text(popup);
		assertTrue(shown, shown.contains("You already have"));
	}

	@Test
	public void cogAndArrowHaveTheSkillMenu()
	{
		JComponent bar = tracker.row(ATTACK).getProgressBar();
		assertNotNull(bar.getComponentPopupMenu());
		assertNotNull("arrow", ((JComponent) find(tracker.row(ATTACK), "arrow")).getComponentPopupMenu());
		assertNotNull("cog", ((JComponent) find(tracker.row(ATTACK), "cog")).getComponentPopupMenu());
	}

	@Test
	public void changeWithoutTypingKeepsTheTarget()
	{
		tracker.gain(FISHING, 10);
		TargetPopup popup = tracker.popup(FISHING);
		((JTextField) find(popup, "target")).setText("0.1k");
		((JTextField) find(popup, "target")).postActionEvent();
		assertTrue(tracker.read(FISHING), tracker.read(FISHING).contains("endGoalXp=100,"));
		popup = tracker.popup(FISHING);
		press(find(popup, "Change"));
		assertTrue(tracker.read(FISHING), tracker.read(FISHING).contains("endGoalXp=100,"));
	}

	/** A third of the way comes out just under a third in some places and not in others. */
	@Test
	public void presetsChangeAtTheSameXpEverywhere()
	{
		enterTarget("796,354");
		press(find(tracker.popup(ATTACK), "Traffic light"));
		tracker.setXp(ATTACK, LEVEL_66 + 100 + 100_000);
		pictures().forEach((where, picture) -> assertTrue(where, count(picture.get(), BarColor.of(ATTACK, "TRAFFIC_LIGHT", 0.5).getRGB()) > 50));
	}

	/** With many levels on the way, the text still has room between their lines. */
	@Test
	public void textIsNotBuriedInLevelLines()
	{
		tracker.settings.put("showIntermediateLevels", true);
		tracker.gain(FISHING, 13_363);
		TargetPopup popup = tracker.popup(FISHING);
		type(popup, "99");
		enter(popup);
		press(find(tracker.popup(FISHING), "#ECCC48"));
		tracker.gain(FISHING, 6_000_000);
		pictures().forEach((where, picture) ->
		{
			BufferedImage image = picture.get();
			// Slim bars has no text on its bar, so its lines aren't fainter
			int empty = (where.equals("one box") || where.equals("slim bars") ? CanvasBoxOverlay.EMPTY_BAR : BarColor.EMPTY).getRGB();
			int line = where.equals("slim bars") ? empty : BarColor.line(new Color(empty), new Color(YELLOW)).getRGB();
			int lines = 0;
			for (int y = 0; y < image.getHeight(); y++)
			{
				int last = -100;
				for (int x = 1; x < image.getWidth() - 1; x++)
				{
					if (image.getRGB(x, y) == line && image.getRGB(x - 1, y) == YELLOW && image.getRGB(x + 1, y) == YELLOW)
					{
						assertTrue(where + " " + last + " " + x, x - last >= 5);
						last = x;
						lines++;
					}
				}
			}
			assertTrue(where, lines > 0);
		});
	}

	@Test
	public void coloursFollowTheRuneLiteProfile()
	{
		tracker.configured.put("barColor_ATTACK", "#ECCC48");
		assertEquals(SkillColor.ATTACK.getColor(), bar(tracker).getForeground());
		SettingsPanel settings = Mockito.mock(SettingsPanel.class);
		tracker.plugin.setSettingsPanel(settings);
		tracker.plugin.onProfileChanged(new ProfileChanged());
		tracker.panelText();
		assertEquals(YELLOW, bar(tracker).getForeground().getRGB());
		Mockito.verify(settings).profileChanged();
	}

	/** The settings an open colour picker was for are gone, and dragging in it mustn't change the new ones. */
	@Test
	public void anOpenColourPickerLeavesNewSettingsAlone() throws Exception
	{
		Map<String, Callable<Void>> switches = Map.of(
			"another profile", () ->
			{
				tracker.plugin.onProfileChanged(new ProfileChanged());
				return null;
			},
			"reset on RuneLite's page", () ->
			{
				tracker.plugin.resetConfiguration();
				return null;
			},
			"all colours replaced", () ->
			{
				press(find(tracker.popup(ATTACK), "Replace all skill colours"));
				return null;
			},
			"turned off", () ->
			{
				tracker.plugin.shutDown();
				return null;
			});
		for (Map.Entry<String, Callable<Void>> change : switches.entrySet())
		{
			AtomicReference<Consumer<Color>> drag = new AtomicReference<>();
			RuneliteColorPicker picker = Mockito.mock(RuneliteColorPicker.class);
			Mockito.doAnswer(i ->
			{
				drag.set(i.getArgument(0));
				return null;
			}).when(picker).setOnColorChange(Mockito.any());
			ColorPickerManager pickers = Mockito.mock(ColorPickerManager.class);
			Mockito.when(pickers.create(Mockito.nullable(Component.class), Mockito.any(), Mockito.any(), Mockito.anyBoolean())).thenReturn(picker);
			Field field = GoalXpTrackerPlugin.class.getDeclaredField("colorPickerManager");
			field.setAccessible(true);
			field.set(tracker.plugin, pickers);

			press(find(tracker.popup(ATTACK), "other"));
			drag.get().accept(Color.RED);
			assertEquals(change.getKey(), "#FF0000", tracker.configured.get("barColor_ATTACK"));

			tracker.configured.clear();
			change.getValue().call();
			SwingUtilities.invokeAndWait(() -> { });
			Map<String, String> before = Map.copyOf(tracker.configured);
			if (drag.get() != null)
			{
				drag.get().accept(Color.BLUE);
			}
			assertEquals(change.getKey(), before, tracker.configured);
			Mockito.verify(picker).dispose();
			tracker.launch().login().pass(1000);
			tracker.gain(ATTACK, 100);
		}
	}

	/** The click was in time, but the game got to it a drop later. */
	@Test
	public void xpGoingPastATargetAsItIsEnteredIsExplained()
	{
		TargetPopup popup = tracker.popup(ATTACK);
		type(popup, "496,400");
		tracker.delayClientThread = true;
		enter(popup);
		tracker.gain(ATTACK, 100);
		tracker.runClientThread();
		tracker.panelText();
		says("You already have 496.4K XP", text(popup));
		assertFalse(hasSavedTarget());

		press(find(popup, "Next (67)"));
		tracker.setXp(ATTACK, Experience.getXpForLevel(67));
		tracker.runClientThread();
		tracker.panelText();
		says("You already have 547.9K XP", text(popup));
		assertFalse(hasSavedTarget());

		type(popup, "70");
		enter(popup);
		tracker.runClientThread();
		showsGoal(Experience.getXpForLevel(67), LEVEL_70);
	}

	private boolean hasSavedTarget()
	{
		return tracker.saved.keySet().stream().anyMatch(key -> key.contains("target_"));
	}

	@Test
	public void loggingOutAsATargetIsEnteredIsExplained()
	{
		TargetPopup popup = tracker.popup(ATTACK);
		tracker.delayClientThread = true;
		press(find(popup, "99"));
		tracker.logout();
		tracker.runClientThread();
		tracker.panelText();
		says("Log in first", text(popup));
		assertFalse(hasSavedTarget());
	}

	@Test
	public void clearWaitingAtALogoutKeepsTheTarget()
	{
		enterTarget("70");
		String before = tracker.saved.toString();
		tracker.delayClientThread = true;
		press(find(tracker.popup(ATTACK), "Clear target"));
		tracker.logout();
		tracker.runClientThread();
		assertEquals(before, tracker.saved.toString());
	}

	@Test
	public void shortcutsForAnotherAccountDoNothing()
	{
		TargetPopup popup = tracker.popup(ATTACK);
		tracker.switchTo(2, WorldType.MEMBERS);
		tracker.delayClientThread = true;
		press(find(popup, "Next (67)"));
		tracker.runClientThread();
		tracker.panelText();
		assertFalse("it would keep trying again", tracker.isClientThreadWaiting());
		assertFalse(hasSavedTarget());
	}

	@Test
	public void replacingAllColoursFitsAndSaysHowToGoBack()
	{
		TargetPopup popup = tracker.laidOutPopup(ATTACK);
		JButton all = (JButton) find(popup, "Replace all skill colours");
		assertEquals("To go back to RuneLite's colours, pick the first colour and use this again", all.getToolTipText());
		int room = all.getParent().getWidth();
		assertTrue(all.getPreferredSize().width + " in " + room, all.getPreferredSize().width <= room);
	}
}
