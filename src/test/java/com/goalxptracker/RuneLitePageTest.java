package com.goalxptracker;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFormattedTextField;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SwingUtilities;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigDescriptor;
import net.runelite.client.config.ConfigItemDescriptor;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.Notification;
import net.runelite.client.config.Units;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.externalplugins.ExternalPluginManager;
import net.runelite.client.plugins.PluginManager;
import net.runelite.client.ui.components.ColorJButton;
import net.runelite.client.ui.PluginPanel;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.laf.RuneLiteLAF;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mockito;

/**
 * Our settings on the page RuneLite makes for every plugin, drawn by RuneLite's own code.
 */
public class RuneLitePageTest
{
	private static final String PACKAGE = "net.runelite.client.plugins.config.";
	private static final String OPEN = "openVisualSettings";
	private int names;
	private SettingsWindow window;
	private ConfigManager configManager;
	private XpTrackerConfig config;

	@Before
	public void setUp() throws Exception
	{
		SwingUtilities.invokeAndWait(RuneLiteLAF::setup);
		window = new SettingsWindow();
		configManager = window.configManager;
		config = configManager.getConfig(XpTrackerConfig.class);
	}

	@Test
	public void nothingIsCutOff() throws Exception
	{
		JPanel page = page();
		SwingUtilities.invokeAndWait(() ->
		{
			page.setSize(PluginPanel.PANEL_WIDTH + PluginPanel.SCROLLBAR_WIDTH, 1200);
			for (int pass = 0; pass < 4; pass++)
			{
				layout(page);
			}
			check(page);
		});
		// The groups' names are buttons
		assertTrue(names + " names", names >= items().size());
	}

	/** On both screens. A new kind of unit has to be added here, with the word a player reads. */
	@Test
	public void everyNumberSaysItsUnit() throws Exception
	{
		JPanel page = page();
		int numbers = 0;
		for (ConfigItemDescriptor item : items())
		{
			Component runeLites = control(page, item.name());
			if (item.getType() == boolean.class || item.getType() == Notification.class || item.getType() == Color.class || ((Class<?>) item.getType()).isEnum())
			{
				continue;
			}
			numbers++;
			assertTrue(item.name() + " doesn't say what 0 does", item.name().contains("0 = " + (item.key().equals("skillsToShow") ? "all" : "off")));
			// Or the name already says it
			boolean named = item.name().contains("Max skills ");
			assertTrue(item.name() + " has no unit", named != (item.getUnits() != null));
			String unit = named ? "skills" : Map.of(Units.MINUTES, "minutes").get(item.getUnits().value());
			assertTrue(item.name() + " has a unit without a word", unit != null);
			for (Component number : new Component[]{runeLites, find(window.panel, item.key())})
			{
				JFormattedTextField box = ((JSpinner.DefaultEditor) ((JSpinner) number).getEditor()).getTextField();
				JLabel name = (JLabel) ((BorderLayout) number.getParent().getLayout()).getLayoutComponent(BorderLayout.CENTER);
				assertTrue(item.name() + ": " + name.getToolTipText(), name.getToolTipText().contains(unit));
				SwingUtilities.invokeAndWait(() -> ((JSpinner) number).setValue(5));
				assertEquals("5" + (named ? "" : item.getUnits().value()), box.getText());
			}
			JSpinner ours = (JSpinner) find(window.panel, item.key());
			assertTrue(((JSpinner.DefaultEditor) ours.getEditor()).getTextField().getToolTipText().contains(unit));
		}
		assertEquals(5, numbers);
	}

	/** Every setting is changed on RuneLite's page, with our own screen open the whole time. */
	@Test
	public void changesOnRuneLitesPageShowOnOurScreenStraightAway() throws Exception
	{
		SwingUtilities.invokeAndWait(() ->
		{
			for (String group : new String[]{"Progress bars", "Idle and logout"})
			{
				((AbstractButton) find(window.panel, group)).doClick(0);
			}
		});
		JPanel page = page();
		for (ConfigItemDescriptor item : items())
		{
			if (item.key().equals("showTrainedSkills"))
			{
				// It's hidden for Classic, which was picked a moment ago.
				configManager.setConfiguration(GoalXpTrackerPlugin.CONFIG_GROUP, "canvasBox", CanvasBox.ONE_BOX);
			}
			int[] before = ourScreen();
			SwingUtilities.invokeAndWait(() -> change(control(page, item.name())));
			assertFalse(item.name(), Arrays.equals(before, ourScreen()));
		}
	}

	/** RuneLite saves black when nothing was picked before. */
	@Test
	public void lookingAtTheColourPickerChangesNothing() throws Exception
	{
		window.onlyOpenAndClose = true;
		JPanel page = page();
		SwingUtilities.invokeAndWait(() -> change(control(page, "Empty bar colour")));
		SwingUtilities.invokeAndWait(() -> change(find(window.panel, "emptyBarColor")));
		assertEquals(new Color(36, 32, 27), config.emptyBarColor());
		// Both show opacity
		Mockito.verify(window.pickers, Mockito.times(2)).create(Mockito.nullable(Component.class), Mockito.eq(new Color(36, 32, 27)), Mockito.eq("Empty bar colour"), Mockito.eq(false));
	}

	@Test
	public void changesOnOurScreenShowOnRuneLitesPageWhenItsOpened() throws Exception
	{
		for (ConfigItemDescriptor item : items())
		{
			Object before = value(control(page(), item.name()));
			Component ours = find(window.panel, item.key());
			SwingUtilities.invokeAndWait(() ->
			{
				if (ours instanceof SettingsChoice)
				{
					// The last one is never the default
					Component[] choices = ((SettingsChoice) ours).menu().getComponents();
					((AbstractButton) choices[choices.length - 1]).doClick(0);
				}
				else if (item.key().equals("defaultBarColor"))
				{
					((AbstractButton) find(window.panel, "Metals")).doClick(0);
				}
				else if (item.key().equals("canvasBox"))
				{
					((AbstractButton) find(window.panel, "Slim bars")).doClick(0);
				}
				else
				{
					change(ours);
				}
			});
			assertNotEquals(item.name(), before, value(control(page(), item.name())));
		}
	}

	/** The sound and the rest are picked on RuneLite's page. Turning it off and on again on ours can't lose them. */
	@Test
	public void ourBoxKeepsWhatWasPickedForTheNotification() throws Exception
	{
		configManager.setConfiguration("goal-xp-tracker", "notifyTarget", Notification.ON.withOverride(true).withVolume(37));
		for (boolean on : new boolean[]{false, true})
		{
			SwingUtilities.invokeAndWait(() -> change(find(window.panel, "notifyTarget")));
			assertEquals(on, config.notifyTarget().isEnabled());
			assertEquals(37, config.notifyTarget().getVolume());
			assertTrue(config.notifyTarget().isOverride());
		}
	}

	/** What our screen looks like, with every group open. */
	private int[] ourScreen() throws Exception
	{
		BufferedImage image = new BufferedImage(PluginPanel.PANEL_WIDTH, 1200, BufferedImage.TYPE_INT_RGB);
		// Let the changes that were queued finish: the event, the row, then the tooltip
		for (int i = 0; i < 3; i++)
		{
			SwingUtilities.invokeAndWait(() -> { });
		}
		SwingUtilities.invokeAndWait(() ->
		{
			window.panel.setSize(image.getWidth(), image.getHeight());
			layout(window.panel);
			layout(window.panel);
			window.panel.paint(image.createGraphics());
		});
		return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
	}

	private static Object value(Component control)
	{
		return control instanceof ColorJButton ? ((ColorJButton) control).getColor()
			: control instanceof JCheckBox ? ((JCheckBox) control).isSelected()
			: control instanceof JSpinner ? ((JSpinner) control).getValue()
			: ((JComboBox<?>) control).getSelectedItem();
	}

	private static void change(Component control)
	{
		if (control instanceof JCheckBox)
		{
			((JCheckBox) control).doClick(0);
		}
		else if (control instanceof JSpinner)
		{
			((JSpinner) control).setValue(2);
		}
		else if (control instanceof ColorJButton)
		{
			MouseEvent click = new MouseEvent(control, MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false);
			Arrays.stream(control.getMouseListeners()).forEach(listener -> listener.mouseClicked(click));
		}
		else if (control instanceof JButton)
		{
			((JButton) control).doClick(0);
		}
		else
		{
			JComboBox<?> list = (JComboBox<?>) control;
			list.setSelectedIndex(list.getItemCount() - 1 - list.getSelectedIndex() / (list.getItemCount() - 1));
		}
	}

	/** The one next to this name on RuneLite's page. */
	private static Component control(Container parent, String name)
	{
		for (Component c : parent.getComponents())
		{
			if (c instanceof JLabel && name.equals(((JLabel) c).getText()))
			{
				Component control = ((BorderLayout) parent.getLayout()).getLayoutComponent(BorderLayout.EAST);
				// A notification has a cog too
				return control instanceof JPanel ? ((BorderLayout) ((JPanel) control).getLayout()).getLayoutComponent(BorderLayout.EAST) : control;
			}
			Component found = c instanceof Container ? control((Container) c, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	private static Component find(Container parent, String name)
	{
		for (Component c : parent.getComponents())
		{
			Component found = name.equals(c.getName()) ? c : c instanceof Container ? find((Container) c, name) : null;
			if (found != null)
			{
				return found;
			}
		}
		return null;
	}

	/** All but the one that opens our screen, which isn't on it. */
	private Collection<ConfigItemDescriptor> items()
	{
		return configManager.getConfigDescriptor(config).getItems().stream().filter(i -> !i.key().equals(OPEN)).collect(Collectors.toList());
	}

	/** RuneLite only shows what's saved when the page opens, so the box can't untick itself. Each click has to count. */
	@Test
	public void everyClickOnTheBoxOpensOurScreen() throws Exception
	{
		JPanel page = page();
		assertEquals("first on the page", openName(), firstName(page));
		List<String> events = new ArrayList<>();
		window.eventBus.register(ConfigChanged.class, e -> events.add(e.getKey() + " " + e.getOldValue()), 0);
		for (int i = 0; i < 3; i++)
		{
			SwingUtilities.invokeAndWait(() -> change(control(page, openName())));
		}
		assertEquals(List.of(OPEN + " false", OPEN + " true", OPEN + " false"), events);
	}

	private String openName()
	{
		return configManager.getConfigDescriptor(config).getItems().stream().filter(item -> item.key().equals(OPEN)).findFirst().get().name();
	}

	private static String firstName(JPanel page) throws Exception
	{
		Field main = page.getClass().getDeclaredField("mainPanel");
		main.setAccessible(true);
		Component first = ((Container) main.get(page)).getComponent(0);
		return ((JLabel) ((BorderLayout) ((Container) first).getLayout()).getLayoutComponent(BorderLayout.CENTER)).getText();
	}

	/** Opens it, with every group open. */
	private JPanel page() throws Exception
	{
		JPanel[] page = new JPanel[1];
		SwingUtilities.invokeAndWait(() ->
		{
			try
			{
				page[0] = page(configManager, config, configManager.getConfigDescriptor(config), window.pickers);
			}
			catch (ReflectiveOperationException e)
			{
				throw new AssertionError(e);
			}
			expand(page[0]);
		});
		return page[0];
	}

	private static JPanel page(ConfigManager configManager, Config config, ConfigDescriptor descriptor, ColorPickerManager pickers) throws ReflectiveOperationException
	{
		Constructor<?> constructor = Class.forName(PACKAGE + "ConfigPanel").getDeclaredConstructors()[0];
		constructor.setAccessible(true);
		JPanel page = (JPanel) constructor.newInstance(Mockito.mock(Class.forName(PACKAGE + "PluginListPanel")), configManager,
			Mockito.mock(PluginManager.class), Mockito.mock(ExternalPluginManager.class), pickers, null, null);
		Class<?> pluginType = Class.forName(PACKAGE + "PluginConfigurationDescriptor");
		Constructor<?> plugin = pluginType.getDeclaredConstructor(String.class, String.class, String[].class, Config.class, ConfigDescriptor.class);
		plugin.setAccessible(true);
		Method init = page.getClass().getDeclaredMethod("init", pluginType);
		init.setAccessible(true);
		init.invoke(page, plugin.newInstance("XP Tracker Improved", "", new String[0], config, descriptor));
		return page;
	}

	private static void expand(Container parent)
	{
		for (Component c : parent.getComponents())
		{
			if (c instanceof JButton && "Expand".equals(((JButton) c).getToolTipText()))
			{
				((JButton) c).doClick(0);
			}
			if (c instanceof Container)
			{
				expand((Container) c);
			}
		}
	}

	private static void layout(Container parent)
	{
		parent.doLayout();
		for (Component c : parent.getComponents())
		{
			if (c instanceof Container)
			{
				layout((Container) c);
			}
		}
	}

	private void check(Container parent)
	{
		for (Component c : parent.getComponents())
		{
			if (c instanceof JLabel && ((JLabel) c).getText() != null)
			{
				names++;
				assertTrue(((JLabel) c).getText() + " needs " + c.getPreferredSize().width + ", has " + c.getWidth(), c.getWidth() >= c.getPreferredSize().width);
			}
			if (c instanceof JComboBox)
			{
				assertEquals(c.getPreferredSize().width, c.getWidth());
			}
			else if (c instanceof Container)
			{
				check((Container) c);
			}
		}
	}
}
