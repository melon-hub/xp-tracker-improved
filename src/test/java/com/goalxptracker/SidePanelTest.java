package com.goalxptracker;

import java.awt.Component;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.border.EmptyBorder;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.PluginPanel;
import org.junit.Test;
import static org.junit.Assert.assertTrue;

/**
 * The numbers in a skill's row in the side panel.
 */
public class SidePanelTest
{
	/** It said "XP Gained: 999.9KXP Left: 999.9K". */
	@Test
	public void longNumbersDontTouch()
	{
		final int width = PluginPanel.PANEL_WIDTH - 2 * PluginPanel.BORDER_OFFSET - 35;
		for (String gained : new String[]{"9", "9999", "208.5K", "999.9K", "12.34M", "150.5M"})
		{
			for (String left : new String[]{"9", "9999", "208.5K", "999.9K", "12.34M", "150.5M"})
			{
				final JPanel stats = new JPanel(new XpInfoBox.StatsLayout());
				stats.setBorder(new EmptyBorder(9, 2, 9, 2));
				for (String[] stat : new String[][]{{"XP Gained: ", gained}, {"XP Left: ", left}, {"XP/hr: ", "999.9K"}, {"TTL: ", "4d 3h 12m"}})
				{
					final JLabel label = new JLabel(XpInfoBox.htmlLabel(stat[0], stat[1]));
					label.setFont(FontManager.getRunescapeSmallFont());
					stats.add(label);
				}
				stats.setSize(width, stats.getPreferredSize().height);
				stats.doLayout();
				for (int row = 0; row < 4; row += 2)
				{
					final int end = end(stats.getComponent(row));
					final int gap = stats.getComponent(row + 1).getX() - end;
					assertTrue(gained + ", " + left + ": " + gap + " px apart", gap >= 4);
					assertTrue(gained + ", " + left + ": starts at " + stats.getComponent(row).getX(), stats.getComponent(row).getX() >= 0);
					assertTrue(gained + ", " + left + ": ends at " + end(stats.getComponent(row + 1)), end(stats.getComponent(row + 1)) <= width);
				}
			}
		}
	}

	private static int end(Component stat)
	{
		return stat.getX() + stat.getPreferredSize().width;
	}
}
