package com.goalxptracker;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.JLabel;
import net.runelite.api.Skill;
import net.runelite.client.ui.components.ProgressBar;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class LevelMarkerPanelBarTest
{
	/** Ours writes over RuneLite's own labels, so it mustn't guess when they aren't the three it knows. */
	@Test
	public void leavesTheBarToRuneLiteWhenItsLabelsChange()
	{
		assertFalse("ours marks passed levels and has dark text", same(0));
		assertTrue("RuneLite adds a label", same(1));
		assertTrue("RuneLite takes one away", same(-1));
	}

	private static boolean same(int labels)
	{
		final LevelMarkerPanelBar ours = new LevelMarkerPanelBar();
		final ProgressBar theirs = new ProgressBar();
		ours.setColor(BarColor.of(Skill.ATTACK, BarColor.save(Color.YELLOW), 0));
		theirs.setForeground(ours.getForeground());
		return draw(ours, labels).equals(draw(theirs, labels));
	}

	private static List<Integer> draw(ProgressBar bar, int labels)
	{
		if (labels > 0)
		{
			bar.add(new JLabel("new"));
		}
		else if (labels < 0)
		{
			bar.remove(1);
		}
		bar.setBackground(Color.DARK_GRAY);
		bar.setMaximumValue(100);
		bar.setValue(60);
		bar.setPositions(List.of(20, 40, 80));
		bar.setLeftLabel("Lvl. 60");
		bar.setCenterLabel("a time that is far too long");
		bar.setRightLabel("Lvl. 70");
		bar.setSize(180, 16);
		bar.doLayout();
		final BufferedImage image = new BufferedImage(180, 16, BufferedImage.TYPE_INT_ARGB);
		final Graphics2D graphics = image.createGraphics();
		bar.paint(graphics);
		graphics.dispose();
		return Arrays.stream(image.getRGB(0, 0, 180, 16, null, 0, 180)).boxed().collect(Collectors.toList());
	}
}
