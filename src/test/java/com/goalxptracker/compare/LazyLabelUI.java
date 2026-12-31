package com.goalxptracker.compare;

import com.formdev.flatlaf.ui.FlatLabelUI;
import java.awt.Dimension;
import java.awt.Graphics;
import java.beans.PropertyChangeEvent;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.plaf.ComponentUI;

/**
 * RuneLite's own look for a label, but its html is only worked out when somebody measures or draws the label. Swing does
 * that on every new text, and the tests change thousands of texts for each one they draw: it was half of their time.
 */
public class LazyLabelUI extends FlatLabelUI
{
	private boolean stale;

	private LazyLabelUI()
	{
		super(false);
	}

	/** Called by Swing. */
	public static ComponentUI createUI(JComponent label)
	{
		return new LazyLabelUI();
	}

	@Override
	protected void installComponents(JLabel label)
	{
		label.setInheritsPopupMenu(true);
		stale = true;
	}

	@Override
	public void propertyChange(PropertyChangeEvent e)
	{
		if ("text".equals(e.getPropertyName()) || "font".equals(e.getPropertyName()) || "foreground".equals(e.getPropertyName()))
		{
			stale = true;
			return;
		}
		super.propertyChange(e);
	}

	private void refresh(JComponent label)
	{
		if (stale)
		{
			stale = false;
			super.propertyChange(new PropertyChangeEvent(label, "text", null, null));
		}
	}

	@Override
	public void paint(Graphics g, JComponent label)
	{
		refresh(label);
		super.paint(g, label);
	}

	@Override
	public Dimension getPreferredSize(JComponent label)
	{
		refresh(label);
		return super.getPreferredSize(label);
	}

	@Override
	public Dimension getMinimumSize(JComponent label)
	{
		refresh(label);
		return super.getMinimumSize(label);
	}

	@Override
	public Dimension getMaximumSize(JComponent label)
	{
		refresh(label);
		return super.getMaximumSize(label);
	}

	@Override
	public int getBaseline(JComponent label, int width, int height)
	{
		refresh(label);
		return super.getBaseline(label, width, height);
	}
}
