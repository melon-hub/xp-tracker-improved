package com.goalxptracker;

import java.awt.Color;
import java.awt.Component;
import java.awt.GraphicsEnvironment;
import java.awt.MouseInfo;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Window;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.MenuElement;
import javax.swing.MenuSelectionManager;
import javax.swing.SwingUtilities;
import net.runelite.api.Experience;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.ui.laf.RuneLiteLAF;
import org.junit.After;
import org.junit.Assume;
import org.junit.Before;
import org.junit.Test;
import static com.goalxptracker.ReplicaTracker.find;
import static net.runelite.api.Skill.ATTACK;
import static net.runelite.api.Skill.FISHING;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The side panel in a real window, with a real mouse and keyboard. Needs a screen: gradlew test -Pdisplay
 */
public class PanelWindowTest
{
	private static final File OUT = new File("build/window");
	private static final int LEVEL_66 = 496_254;

	private final ReplicaTracker tracker = new ReplicaTracker();
	private JFrame frame;
	private Robot robot;

	@Before
	public void open() throws Exception
	{
		Assume.assumeFalse(GraphicsEnvironment.isHeadless());
		OUT.mkdirs();
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
		tracker.xp.put(ATTACK, LEVEL_66);
		tracker.launch().login().pass(1000);
		tracker.gain(ATTACK, 100);
		tracker.gain(FISHING, 100);
		SwingUtilities.invokeAndWait(() ->
		{
			frame = new JFrame();
			frame.add(tracker.sidebarPanel());
			tracker.sidebarPanel().onActivate();
			frame.setSize(260, 620);
			frame.setLocation(40, 20);
			frame.setVisible(true);
		});
		robot = new Robot();
		away();
	}

	@After
	public void close() throws Exception
	{
		if (frame != null)
		{
			SwingUtilities.invokeAndWait(frame::dispose);
		}
	}

	/** Time for the click to arrive, and then until the panel has caught up, which takes longer on a busy computer. */
	private void settle(int millis)
	{
		robot.delay(millis);
		try
		{
			SwingUtilities.invokeAndWait(() -> { });
		}
		catch (Exception e)
		{
			throw new AssertionError(e);
		}
	}

	private void away()
	{
		robot.mouseMove(600, 500);
		settle(150);
	}

	private void over(Component c)
	{
		Point at = c.getLocationOnScreen();
		robot.mouseMove(at.x + c.getWidth() / 2, at.y + c.getHeight() / 2);
		settle(150);
	}

	private void click(Component c)
	{
		over(c);
		robot.mousePress(InputEvent.BUTTON1_DOWN_MASK);
		robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
		settle(200);
	}

	private void type(String text)
	{
		for (char c : text.toCharArray())
		{
			robot.keyPress(KeyEvent.getExtendedKeyCodeForChar(c));
			robot.keyRelease(KeyEvent.getExtendedKeyCodeForChar(c));
		}
		settle(150);
	}

	private Component inRow(String name)
	{
		return find(tracker.row(ATTACK), name);
	}

	private static TargetPopup popup()
	{
		for (MenuElement open : MenuSelectionManager.defaultManager().getSelectedPath())
		{
			if (open instanceof TargetPopup)
			{
				return (TargetPopup) open;
			}
		}
		return null;
	}

	private void openPopup()
	{
		over(tracker.row(ATTACK).getProgressBar());
		click(inRow("cog"));
		assertTrue(popup().isShowing());
	}

	private void picture(String name) throws Exception
	{
		Rectangle at = frame.getBounds();
		at.height += 120;
		BufferedImage shot = robot.createScreenCapture(at);
		ImageIO.write(shot, "png", new File(OUT, name + ".png"));
	}

	private void showsGoal(int start, int end)
	{
		String shown = tracker.read(ATTACK);
		assertTrue(shown, shown.contains("startGoalXp=" + start + ", endGoalXp=" + end + ","));
	}

	@Test
	public void cogAndArrowFollowTheMouse() throws Exception
	{
		picture("1-panel");
		assertFalse(inRow("cog").isShowing());
		over(tracker.row(ATTACK).getProgressBar());
		assertTrue(inRow("cog").isShowing());
		assertFalse("just this one", find(tracker.row(FISHING), "cog").isShowing());
		picture("2-hover");
		int height = tracker.row(ATTACK).getHeight();
		click(inRow("arrow"));
		assertTrue(tracker.row(ATTACK).isCompact());
		away();
		assertFalse(inRow("cog").isShowing());
		over(tracker.row(ATTACK).getProgressBar());
		picture("3-shrunk-hover");
		click(inRow("arrow"));
		assertFalse(tracker.row(ATTACK).isCompact());
		assertEquals(height, tracker.row(ATTACK).getHeight());
	}

	@Test
	public void typeATargetStraightAway() throws Exception
	{
		openPopup();
		picture("4-popup");
		assertTrue(((JTextField) find(popup(), "target")).isFocusOwner());
		type("60\n");
		assertTrue("stays open", popup().isShowing());
		picture("5-refused");
		type("70\n");
		assertNull(popup());
		showsGoal(LEVEL_66 + 100, Experience.getXpForLevel(70));

		openPopup();
		picture("6-change");
		type("\033");
		assertNull("Esc closes", popup());
		openPopup();
		click(find(popup(), "99"));
		assertNull(popup());
		showsGoal(LEVEL_66 + 100, Experience.getXpForLevel(99));

		openPopup();
		click(find(popup(), "Clear target"));
		assertNull(popup());
		showsGoal(LEVEL_66, Experience.getXpForLevel(67));
	}

	@Test
	public void popupStaysOpenWhenXpGoesPastTheTarget() throws Exception
	{
		openPopup();
		tracker.delayClientThread = true;
		click(find(popup(), "Next (67)"));
		tracker.setXp(ATTACK, Experience.getXpForLevel(67));
		tracker.runClientThread();
		settle(150);
		assertTrue(popup().isShowing());
		picture("12-passed");
		click(find(popup(), "99"));
		tracker.runClientThread();
		settle(150);
		assertNull(popup());
		showsGoal(Experience.getXpForLevel(67), Experience.getXpForLevel(99));
	}

	@Test
	public void coloursLeaveThePopupOpen() throws Exception
	{
		tracker.typeTarget(ATTACK, "70");
		tracker.gain(ATTACK, 170_000);
		openPopup();
		for (String choice : new String[]{"#ECCC48", "Metals", "Heat up", "Traffic light"})
		{
			click(find(popup(), choice));
			assertTrue(popup().isShowing());
			picture("7-" + choice.replace("#", ""));
		}
		click(find(popup(), "Replace all skill colours"));
		picture("8-all");
		assertEquals("TRAFFIC_LIGHT", tracker.configured.get("defaultBarColor"));
		type("70");
		assertTrue("can still type", ((JTextField) find(popup(), "target")).getText().contains("70"));
		type("\033");
	}

	@Test
	public void popupOpensFromTheRightClickMenu() throws Exception
	{
		over(tracker.row(ATTACK).getProgressBar());
		robot.mousePress(InputEvent.BUTTON3_DOWN_MASK);
		robot.mouseRelease(InputEvent.BUTTON3_DOWN_MASK);
		settle(200);
		picture("9-menu");
		MenuElement menu = MenuSelectionManager.defaultManager().getSelectedPath()[0];
		click(((JPopupMenu) menu).getComponent(0));
		assertTrue(popup().isShowing());
		type("70\n");
		showsGoal(LEVEL_66 + 100, Experience.getXpForLevel(70));
	}

	@Test
	public void tabsSwitchBetweenTheTrackerAndItsSettings() throws Exception
	{
		click(find(tracker.sidebarPanel(), "Settings"));
		SettingsPanel settings = tracker.page(SettingsPanel.class);
		assertTrue(settings.isShowing());
		assertNull(tracker.panel());
		ImageIO.write(robot.createScreenCapture(frame.getBounds()), "png", new File(OUT, "settings.png"));
		// It's longer than the window, so it has to scroll
		JScrollPane scroll = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, settings);
		for (int i = 0; i < 20 && !scroll.getVerticalScrollBar().isShowing(); i++)
		{
			robot.delay(100);
		}
		assertTrue(scroll.getVerticalScrollBar().isShowing());
		// The tabs stay where they are
		scroll.getVerticalScrollBar().setValue(10_000);
		assertTrue(find(tracker.sidebarPanel(), "Settings").isShowing());
		click(find(tracker.sidebarPanel(), "Tracker"));
		assertTrue(tracker.panel().isShowing());
		assertNull(tracker.page(SettingsPanel.class));
		ImageIO.write(robot.createScreenCapture(frame.getBounds()), "png", new File(OUT, "back.png"));
	}

	@Test
	public void shrinkAll() throws Exception
	{
		click(tracker.shrinkAll());
		assertTrue(tracker.row(ATTACK).isCompact() && tracker.row(FISHING).isCompact());
		picture("10-all-shrunk");
		click(tracker.shrinkAll());
		assertFalse(tracker.row(ATTACK).isCompact() || tracker.row(FISHING).isCompact());
	}

	@Test
	public void cogGoesWhenTheMouseLeavesThroughTheRightClickMenu() throws Exception
	{
		Component bar = tracker.row(ATTACK).getProgressBar();
		over(bar);
		assertTrue(inRow("cog").isShowing());
		rightClick();
		JPopupMenu menu = (JPopupMenu) MenuSelectionManager.defaultManager().getSelectedPath()[0];
		Point at = menu.getLocationOnScreen();
		// a little into the menu, then down it and out of the bottom
		move(at.x + 20, at.y + 8);
		move(at.x + 20, at.y + menu.getHeight() / 2);
		type("\033");
		assertEquals(0, MenuSelectionManager.defaultManager().getSelectedPath().length);
		move(at.x + 20, at.y + menu.getHeight() / 2 + 3);
		move(at.x + 22, at.y + menu.getHeight() / 2 + 6);
		Point mouse = MouseInfo.getPointerInfo().getLocation();
		Component row = tracker.row(ATTACK).getComponent(0);
		Rectangle rowAt = new Rectangle(row.getLocationOnScreen(), row.getSize());
		assertFalse("mouse is off the row", rowAt.contains(mouse));
		away();
		assertFalse("cog still showing with the mouse at " + mouse + ", row " + rowAt, inRow("cog").isShowing());
	}

	@Test
	public void rightClickOnTheCogOpensTheSkillMenu() throws Exception
	{
		over(tracker.row(ATTACK).getProgressBar());
		over(inRow("cog"));
		rightClick();
		assertEquals("menu open", 1, MenuSelectionManager.defaultManager().getSelectedPath().length);
	}

	@Test
	public void cogClosesItsOwnPopup() throws Exception
	{
		openPopup();
		click(inRow("cog"));
		assertNull("second click on the cog closes it", popup());
	}

	@Test
	public void popupAtTheBottomOfTheScreen() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> frame.setLocation(40, 520));
		settle(200);
		openPopup();
		Rectangle at = new Rectangle(popup().getLocationOnScreen(), popup().getSize());
		Component row = tracker.row(ATTACK);
		Rectangle rowAt = new Rectangle(row.getLocationOnScreen(), row.getSize());
		assertTrue("on screen " + at, new Rectangle(0, 0, 1024, 800).contains(at));
		assertTrue("typing box has the keyboard", ((JTextField) find(popup(), "target")).isFocusOwner());
		assertFalse("covers its own skill", at.intersects(rowAt));
	}

	@Test
	public void colourPickerOpensNearbyAndClosesWithThePlugin() throws Exception
	{
		SwingUtilities.invokeAndWait(() -> frame.setLocation(400, 150));
		settle(200);
		openPopup();
		click(find(popup(), "other"));
		robot.delay(400);
		Window picker = picker();
		picture("11-picker");
		assertTrue("near the panel " + picker.getBounds(), picker.getY() > 0 && picker.getBounds().intersects(frame.getBounds()));
		SwingUtilities.invokeAndWait(() ->
		{
			try
			{
				tracker.shutDown();
			}
			catch (Exception e)
			{
				throw new AssertionError(e);
			}
		});
		settle(200);
		assertNull(picker());
	}

	/** Only a real window shows whether it's drawn again by itself. */
	@Test
	public void smallBarInTheHeaderFollowsTheSettings() throws Exception
	{
		click(find(tracker.sidebarPanel(), "Settings"));
		final JButton header = (JButton) find(tracker.sidebarPanel(), "Progress bars");
		final Component bar = header.getComponent(0);
		SwingUtilities.invokeAndWait(() -> header.scrollRectToVisible(new Rectangle(header.getSize())));
		settle(200);
		final Point at = bar.getLocationOnScreen();
		final Color before = robot.getPixelColor(at.x + bar.getWidth() - 4, at.y + bar.getHeight() / 2);
		tracker.settings.put("emptyBarColor", new Color(0, 90, 0));
		final ConfigChanged event = new ConfigChanged();
		event.setGroup(GoalXpTrackerPlugin.CONFIG_GROUP);
		event.setKey("emptyBarColor");
		tracker.plugin.onConfigChanged(event);
		settle(500);
		assertNotEquals(before, robot.getPixelColor(at.x + bar.getWidth() - 4, at.y + bar.getHeight() / 2));
		assertEquals(new Color(0, 90, 0), robot.getPixelColor(at.x + bar.getWidth() - 4, at.y + bar.getHeight() / 2));
	}

	private static Window picker()
	{
		for (Window w : Window.getWindows())
		{
			if (w instanceof RuneliteColorPicker && w.isShowing())
			{
				return w;
			}
		}
		return null;
	}

	private void move(int x, int y)
	{
		robot.mouseMove(x, y);
		robot.delay(120);
	}

	private void rightClick()
	{
		robot.mousePress(InputEvent.BUTTON3_DOWN_MASK);
		robot.mouseRelease(InputEvent.BUTTON3_DOWN_MASK);
		robot.delay(250);
	}
}
