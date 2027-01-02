# XP Tracker Improved

An improved XP tracker, based on [RuneLite's](https://github.com/runelite/runelite/wiki/XP-Tracker), that lets you set your own targets much quicker and more easily.

Right-click any skill and enter a level or XP amount. In the new panel's settings, you can choose alternative canvas styles and customise what the side panel shows. Based on your choices, you'll see your XP and time left on the canvas and in the side panel. The canvas works the way you're used to in the original RuneLite XP Tracker, but with more!

I made this because I find setting goals in game convoluted. I just wanted to right-click a skill, pick a target and start training.

It also adds:

- Two new canvas styles, One box and Slim bars, so you can see several skills together
- Your current level on the canvas, with markers for the levels on the way to your target
- Your own bar colour for each skill, or a preset that changes as the bar fills
- A notification when you reach your target, if you want one
- A live preview in the settings, so you can see your changes as you make them

<p align="center"><img src="images/gallery/hover.png" alt="Training Strength to 80"></p>
<p align="center"><sub>Strength has a target here. Hitpoints and Slayer were added with <b>Add to canvas</b></sub></p>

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

[More screenshots](GALLERY.md), and a [guide](GUIDE.md) to everything it does

## Setting a target

Right-click any skill in the skills tab, choose **Set target** and enter a level (`80`) or total XP (`500k` or `2.5m`). To change or clear it, right-click the skill again. Your targets are saved separately for each account. If you don't set one, it uses your in-game goal or next level, just like the original.

## Choosing your canvas style

In the Settings tab, choose One box, Slim bars or Classic, which is the original RuneLite canvas you already know. Hover over any skill to see more of its stats.

The canvas shows the skills you set a target for. They're there as soon as you log in. To see any other skill, right-click it in the skills tab and choose **Add to canvas**. If you don't want to see one, choose **Remove from canvas**. With One box and Slim bars, you can also turn on "Show any skill you train" in the Settings tab, or set "Max skills shown" to 1 to only see the skill you're training. In those two styles, hold Shift and right-click a skill on the canvas to change its target, pause it or remove it. A paused skill starts again when you next gain XP.

When you haven't trained a skill for 10 minutes, it leaves the canvas. It comes back by itself when you train it again, and you keep your target. You can change the 10 minutes in the Settings tab, or turn it off.

## XP per hour and time left

These are based on what you're training right now, not your whole session. If you switch to a much faster or slower method, they start again from there and adjust in minutes instead of hours. When you come back after 10 minutes or more without XP, your XP/hr starts again. A single lamp or quest reward won't push it up either.

To see your average with your breaks included, choose "Session XP per hour" as one of your stats.

Farming and the total at the top of the side panel still average everything since you started, just like the original. On an Agility course, you'll see laps instead of actions once you've finished your first one.

## Colours and notifications

There are two ways to change your bar colours:

- **For all skills:** choose a colour scheme in the Settings tab. You can keep RuneLite's colours, or pick Metals, Heat up or Traffic light, which change as the bar fills.
- **For one skill:** start training it so it shows in the side panel, then hover over its row, click the cog and choose a colour. That skill keeps its own colour, and the rest use your colour scheme.

You can also pick your own colour for the empty part of the bar, or adjust its opacity. It's "Empty bar colour" in the Settings tab.

If you'd like a notification when you reach your target, turn it on in the Settings tab.

## Using it with RuneLite's XP Tracker

Keep the original XP Tracker on, because XP Globes and some skilling plugins need it to work.

This plugin doesn't send your data anywhere.

## Bugs and suggestions

Found a bug or want something added? [Let me know here](https://github.com/melon-hub/xp-tracker-improved/issues/new/choose).

Designed and developed by melon-hub with Claude.
