# XP Tracker Improved

An improved XP tracker, based on [RuneLite's](https://github.com/runelite/runelite/wiki/XP-Tracker), that lets you set your own targets much quicker and more easily.

Right-click any skill and enter a level or XP amount. In the new panel's settings, you can choose alternative canvas styles and customise what the side panel shows. Based on your choices, you'll see your XP and time left on the canvas and in the side panel. The canvas works the way you're used to in the original RuneLite XP Tracker, but with more!

I made this because I find setting goals in game convoluted. I just wanted to right-click a skill, pick a target and start training.

It also adds:

- Two new canvas styles, One box and Slim bars, so you can see all the skills you're training together
- Your current level on the canvas, with markers for the levels on the way to your target
- Your own bar colour for each skill, or a preset that changes as the bar fills
- A notification when you reach your target, if you want one
- A live preview in the settings, so you can see your changes as you make them

<p align="center"><img src="images/gallery/hover.png" alt="Training Strength to 80"></p>

<table>
<tr valign="top">
<th width="33%">Canvas</th>
<th width="33%">Targets and colours</th>
<th width="33%">Settings</th>
</tr>
<tr valign="top">
<td align="center"><sub>What you see on the game screen. Hover over a skill for more</sub></td>
<td align="center"><sub>Choose colours that change as the bar fills</sub></td>
<td align="center"><sub>Choose your canvas style and what the side panel shows</sub></td>
</tr>
<tr valign="top">
<td align="center"><img src="images/gallery/boxes.webp" alt="Hover a skill for more"></td>
<td align="center"><img src="images/gallery/targets.webp" alt="Set a target and pick a colour"></td>
<td align="center"><img src="images/gallery/settings.webp" alt="Click a stat to change it"></td>
</tr>
<tr valign="top">
<td align="center"><img src="images/gallery/one-box.png" alt="One box"><br>One box</td>
<td align="center"><img src="images/gallery/metals.png" alt="Metals"><br>Metals</td>
<td align="center"><img src="images/gallery/time-left.png" alt="Time left preset"><br>Time left</td>
</tr>
<tr valign="top">
<td align="center"><img src="images/gallery/slim-bars.png" alt="Slim bars"><br>Slim bars</td>
<td align="center"><img src="images/gallery/heat-up.png" alt="Heat up"><br>Heat up</td>
<td align="center"><img src="images/gallery/xp-rates.png" alt="XP rates preset"><br>XP rates</td>
</tr>
<tr valign="top">
<td align="center"><img src="images/gallery/classic.png" alt="Classic (RuneLite)"><br>Classic</td>
<td align="center"><img src="images/gallery/traffic-light.png" alt="Traffic light"><br>Traffic light</td>
<td align="center"><img src="images/gallery/actions.png" alt="Actions preset"><br>Actions</td>
</tr>
</table>

[More screenshots](GALLERY.md)

## Setting a target

Right-click any skill in the skills tab, choose **Set target** and enter a level (`80`) or total XP (`500k` or `2.5m`). To change or clear it, right-click the skill again. Your targets are saved separately for each account. If you don't set one, it uses your in-game goal or next level, just like the original.

## Choosing your canvas style

In the Settings tab, choose One box, Slim bars or Classic, which is the original RuneLite canvas you already know. Hover over any skill to see more of its stats.

With One box and Slim bars, skills show up by themselves when you train them. If you don't want to see one, hold Shift, right-click it and choose **Remove from canvas**.

## Colours and notifications

There are two ways to change your bar colours:

- **For all skills:** choose a colour scheme in the Settings tab. You can keep RuneLite's colours, or pick Metals, Heat up or Traffic light, which change as the bar fills.
- **For one skill:** start training it so it shows in the side panel, then hover over its row, click the cog and choose a colour. That skill keeps its own colour, and the rest use your colour scheme.

If you'd like a notification when you reach your target, turn it on in the Settings tab.

## Using it with RuneLite's XP Tracker

Keep the original XP Tracker on, because XP Globes and some skilling plugins need it to work. If you see the canvas option twice when you right-click a skill, turn off "Add skill tab canvas menu option" in the original's settings.

This plugin doesn't send your data anywhere.

## Bugs and suggestions

Found a bug or want something added? [Let me know here](https://github.com/melon-hub/xp-tracker-improved/issues/new/choose).
