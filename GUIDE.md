# XP Tracker Improved guide

Everything the plugin does, in one place. If you only read one part, make it [Your first target](#your-first-target).

## Your first target

Right-click any skill in the skills tab and choose **Set target**. Type `80` and press Enter. The skill now shows on your canvas, which is RuneLite's word for the game screen. Start training to see your XP/hr and how long you have left.

<picture>
<source media="(max-width: 600px)" srcset="images/gallery/set-target-phone.png">
<img alt="1. Right-click a skill and pick Set target. 2. Type a level, like 80, and press Enter. 3. The skill shows on your game screen." src="images/gallery/set-target.png">
</picture>

### What a skill counts to

Your XP left, time left and progress bar count to the first one of these that the skill has:

1. Your target, which you set with this plugin.
2. Your in-game goal, which you set in the game itself.
3. Your next level.

Your target and your in-game goal are separate. Changing one never changes the other.

## The side panel

Click the plugin's icon in RuneLite's sidebar, the coloured bars with a gold star.

### The Tracker tab

Each skill you've gained XP in has its own row. The tab is empty until you train something.

![The parts of the Tracker tab](images/gallery/side-panel.png)

Some more about the numbered parts:

- **2, the total:** Right-click it to reset or pause everything. The arrows shrink every row.
- **3, the stats:** You choose which four stats show. Every skill shows the same ones.
- **4, the cog:** It only shows while you hover over the skill.
- **5, the bar:** It starts from the XP you had when you set the target. The small lines are the levels on the way. Without a target, the bar shows your in-game goal or your next level.
- **6, the row:** You can also drag a skill to move it up or down.

Some skills have a grey bar because grey is their usual colour in RuneLite, like Hitpoints and Slayer. You can [change it](#bar-colours).

Right-click a skill's row to:

- set, change or clear its target
- **Pause** it, which stops its time until your next XP in that skill
- **Reset** it, which takes it off the panel and the canvas until you train it again
- **Reset XP/hr**, which starts the rate again but keeps your XP gained
- **Reset other skills**, which keeps only this one
- add it to the canvas or remove it

Pausing and resetting never touch your targets. Your XP gained and XP/hr are still there after you restart RuneLite, until you reset them.

### The Settings tab

This is where you make it yours. Click the plugin's icon in the sidebar, then the Settings tab at the top. From the game screen, hold Shift, right-click one of the plugin's boxes and choose Configure.

You see each change in the previews as you make it. Click an orange heading to open or close that part.

**Canvas** is the part you see on the game screen.

![The Canvas part of the Settings tab](images/gallery/settings-canvas.png)

- **1, the style:** Here's [what each one looks like](#choose-a-style).
- **2, the stats:** Pick another one from the list. It changes for every skill.
- **3, Max skills shown:** Set it to 1 to only see the skill you're training.
- **4, Show any skill you train:** A skill without a target shows up when you train it.
- **5, Notify at target:** RuneLite doesn't send these while you're playing, unless you [change one thing](#get-a-notification).

Max skills shown and Show any skill you train only work with One box and Slim bars.

**Side panel** is what each skill shows in the Tracker tab.

![The Side panel part of the Settings tab](images/gallery/settings-side.png)

- **1, Undo:** It brings back your own stats and bar text, even after you try a few presets. It goes away once you change a stat yourself.
- **2, the presets:** Time left is about how long you have to go. XP rates is about how fast you are. Actions counts how many times you have to do something. A preset changes the bar's text too.
- **4, the bar's text:** Choose a percentage, or your time left in days or in hours. This is for the side panel. On the canvas, One box's big bar and Classic always show a percentage.

**Progress bars** and **Idle and logout** are below that.

![The Progress bars and Idle and logout parts of the Settings tab](images/gallery/settings-bars.png)

- **1, the default colour:** You can give a skill its own colour in the Tracker tab, and it keeps that one. Here's [more about bar colours](#bar-colours).
- **2, Hide if idle for:** A skill leaves the canvas when you haven't trained it for this long. It comes back when you train it.
- **3, Pause if idle for:** Choose how many minutes. The skill starts again with your next XP in it.
- **4, Save between sessions:** This keeps your XP/hr too. Your targets are always kept.
- **5, Reset all settings:** This also resets your bar colours. You have to click it twice, so you can't do it by accident.
- **6, the two buttons:** They open GitHub in your browser.

The settings without a number are explained in [Every setting](#every-setting).

The same settings are on RuneLite's own page for the plugin, without the previews. To get there, click the wrench in the sidebar, find XP Tracker Improved and click its cog. Click the box at **Open visual settings** to come back to the Settings tab.

## Targets

### Set a target

Right-click a skill in the skills tab and choose **Set target**. Type a level, or the total XP you want to reach:

| You type | You get |
|---|---|
| `80` | Level 80. Any number up to 126 is a level, even `100` |
| `500k` | 500,000 XP |
| `2.5m` | 2,500,000 XP |
| `13,034,431` | Exactly that much XP |

The highest target is 200M, and it has to be more than the XP you already have.

There are two other ways to set one:

- In the side panel, hover over a skill you've trained and click the cog. You can type a target there, or click your next level, 99 (or 126) or 200M.
- On the canvas, hold Shift and right-click the skill. This works with One box and Slim bars.

![The cog, and what opens when you click it](images/gallery/targets.webp)

Hover over the skill in the skills tab and you'll see how far you are from your target under the game's own numbers.

### Change or clear a target

Right-click the skill again and choose **Change target** or **Clear target**.

If you change a target before you reach it, the bar keeps counting from where you first started. If you clear it, the skill counts to your in-game goal or your next level.

Clearing also takes the skill off the canvas, unless you added it yourself or you're showing any skill you train.

### When you reach a target

One box and Slim bars show it in gold for 10 minutes. After that, the skill counts to your in-game goal or your next level. It leaves the canvas once it goes idle.

Classic doesn't turn gold. It goes straight to your in-game goal or your next level. Its box leaves when you've stopped training the skill, like any other.

### Get a notification

Turn on **Notify at target** in the Settings tab. RuneLite normally only sends notifications while you're in another window. To get them while you're playing too:

1. Click the wrench in RuneLite's sidebar, find XP Tracker Improved and click its cog.
2. Click the cog next to Notify at target.
3. Tick Customize notification, then tick Send notifications when focused.

You can choose the sound there too.

### XP you gain on mobile

It counts towards your target the next time you log in to RuneLite. It doesn't change your XP gained or XP/hr.

If you go past a target on mobile, the plugin clears it the next time you log in. You won't get a message.

### More than one account

Each account has its own targets, and its own skills added to or removed from the canvas. So do Leagues and other special worlds. Your settings and bar colours are the same on every account that uses the same RuneLite profile.

## The canvas

The canvas is the game screen. These are the boxes the plugin shows on it.

### Choose a style

Pick one in the Settings tab of the side panel. One box puts all your skills together, with a bigger bar for the target you're training. Slim bars gives every skill its own thin bar. Classic is RuneLite's original look, with a separate box for each skill. All three match your resource pack. To keep the original designs, turn off **Match resource pack**.

| One box | Slim bars | Classic |
|---|---|---|
| ![One box](images/gallery/one-box.png) | ![Slim bars](images/gallery/slim-bars.png) | ![Classic](images/gallery/classic.png) |

You choose the two stats each skill shows by clicking them in the preview at the top of the Settings tab.

### Which skills show

You'll see the skills you set a target for, as soon as you log in. To see another one, right-click it in the skills tab and choose **Add to canvas**. Training a skill or setting a goal in the game doesn't add it.

If you'd rather see everything you train, turn on **Show any skill you train**. This works with One box and Slim bars. 
### When you stop training a skill

A skill leaves the canvas after 10 minutes without XP. It comes back by itself when you train it again, and you keep your target. It's still in the side panel the whole time. This works in every style, for targets and for skills you added.

Say you're alching for a target, then you go fishing. Magic leaves the canvas after 10 minutes. When you alch again, it's back.

You can change the 10 minutes with **Hide if idle for**, or set it to 0 to always keep your skills on the canvas. Logging in shows your targets and the skills you added again, until you've gone 10 minutes without training them.

### Hide a skill

Right-click it in the skills tab and choose **Remove from canvas**. You keep your target. The skill stays off until you add it again or set a new target, even if you train it or restart.

### Show fewer skills

Set **Max skills shown** to 1 to only see the skill you're training, or to a higher number to see a few. The ones you trained last show first. After you log in, you'll see the ones with the highest XP/hr until you train.

Skills you added yourself are part of that number too. If there's no room when you add one, it takes the place of the one you trained longest ago. This works with One box and Slim bars.

### Idle and paused skills

These look alike, but they do different things. An idle skill's XP/hr changes when you start again. A paused skill's XP/hr stays the same.

![A skill you are training, an idle one and a paused one](images/gallery/idle.png)

**Idle:** you haven't gained XP in the skill for 3 minutes. It turns grey and moves below the skills you're training. If you're back within 10 minutes, your XP/hr drops a bit. After that, it [starts again](#coming-back-after-a-break). You can change the 3 minutes with **Show as idle after**. Skills are also grey when you log in, until you train them.

**Paused:** the clock is stopped, so your XP/hr and time left stay the same. It starts again with your next XP in that skill. You can pause a skill yourself, or have it happen for you with **Pause if idle for**. A paused skill still leaves the canvas after 10 minutes.

Classic doesn't show either one.

### The order they're in

One box and Slim bars show your skills in this order:

1. What you're training now.
2. Skills you trained just before that.
3. Idle skills.

When you switch to another skill, it moves to the top after about 30 seconds.

If you're training a few skills together, the ones with a target or an in-game goal come first. After that, the highest XP/hr is on top. Two skills only swap when one is clearly faster, so they don't jump around.

### Hover, right-click and move

Hover over a skill for the rest of its numbers, in any style.

Hold Shift and right-click a skill in One box or Slim bars to change its target, pause it or remove it. A paused skill starts again when you next gain XP in it.

With Classic, use the skills tab to set a target or remove a skill, and the side panel to pause one.

To open the settings, hold Shift, right-click any of the plugin's boxes and choose Configure. This works in every style.

Hold Alt and drag to move a box, or hold Alt and right-click to put it back. Alt is RuneLite's own key for this, so if you've changed it there, use yours.

## Bar colours

These are the colours of the progress bars, in the side panel and on the canvas.

To change every skill that doesn't have its own colour, click a colour under Progress bars in [the Settings tab](#the-settings-tab).

To change one skill, hover over its row in the Tracker tab, click the cog and pick a colour. That skill then keeps its own. To put it back, pick the colour you use for the others. That's the first one, RuneLite's, unless you've changed it.

Replace all skill colours, under Progress bars, gives every skill the colour you just picked.

RuneLite's gives every skill its usual colour. Metals, Heat up and Traffic light change as the bar fills, so the colour tells you how far along you are:

| Metals | Heat up | Traffic light |
|---|---|---|
| ![Metals](images/gallery/metals.png) | ![Heat up](images/gallery/heat-up.png) | ![Traffic light](images/gallery/traffic-light.png) |

## Every setting

You can change all of these in [the Settings tab](#the-settings-tab).

### Canvas settings

<!-- settings: Canvas -->
| Setting | Starts as | What it does |
|---|---|---|
| Box style | One box | How your skills look on the canvas. One box: all together, with a full bar for the target you're training. Slim bars: a thin bar for each skill. Classic: RuneLite's original, a box for each skill. |
| Max skills shown | 0 (all) | The most skills One box and Slim bars show at once. The ones you're training come first. 0 = all. |
| Show any skill you train | Off | One box and Slim bars also show skills you're training that don't have a target. With this off, they only show skills you set a target for or add to the canvas. |
| Show current level | On | Shows your current level in yellow. One box and Classic only show it if the bar covers more than one level. |
| Match resource pack | On | Draws your canvas boxes with your resource pack's artwork. Without a pack, nothing changes. |
| First stat | XP per hour | Any of [the stats below](#the-stats-you-can-choose) |
| Second stat | Time left (TTL) | Any of [the stats below](#the-stats-you-can-choose) |
| Skills tab: Add to canvas | On | Adds an option to show or hide a skill on the canvas when you right-click it in the skills tab. With this off, setting a target doesn't add a Classic box. |
| Notify at target | Off | Sends a RuneLite notification when you reach a target. By default you only get it while you're in another window. To change that or the sound, click the cog next to it on RuneLite's settings page. |
<!-- end -->

### Side panel settings

<!-- settings: Side panel -->
| Setting | Starts as | What it does |
|---|---|---|
| Top left | XP gained | Any of [the stats below](#the-stats-you-can-choose) |
| Top right | XP left | Any of [the stats below](#the-stats-you-can-choose) |
| Bottom left | XP per hour | Any of [the stats below](#the-stats-you-can-choose) |
| Bottom right | Time left (TTL) | Any of [the stats below](#the-stats-you-can-choose) |
| Bar text | Percentage | Choose Percentage, Time left (days) or Time left (hours). |
| Recently trained on top | Off | Moves a skill to the top of the side panel when you start training it, or start again after it's been idle. After that you can still drag it where you want. |
<!-- end -->

### Progress bar settings

<!-- settings: Progress bars -->
| Setting | Starts as | What it does |
|---|---|---|
| Default colour | RuneLite's | Choose RuneLite's, Metals, Heat up or Traffic light. For every skill you haven't picked a colour for. RuneLite's has one colour for each skill. The others change as the bar fills. The Settings tab in the side panel shows what they look like. |
| Level markers | On | Marks the levels along the bar, or as many as fit. |
<!-- end -->

### Idle and logout settings

<!-- settings: Idle and logout -->
| Setting | Starts as | What it does |
|---|---|---|
| Show as idle after | 3 minutes | Turns a skill grey and moves it down when you haven't gained XP for this many minutes. Only in One box and Slim bars. 0 = off. |
| Hide if idle for | 10 minutes | Takes a skill off the canvas when you haven't gained XP for this many minutes. It comes back when you train it, and you keep its target. 0 = off. |
| Pause if idle for | 0 (off) | Pauses a skill after this many minutes without XP. 0 = off. |
| Reset XP/hr if idle | 10 minutes | Starts a skill's XP/hr again when you come back after this many minutes without XP, including time logged out. It doesn't do this for Farming or bird houses, because the wait is part of those. 0 = off. |
| Pause on logout | On | Stops the clock while you're logged out, so your XP/hr doesn't drop. |
| Save between sessions | On | Keeps your XP gained and XP/hr when you close RuneLite. Playing with this off clears what was saved before. |
| Don't track level 99 skills | Off | Leaves out skills that are level 99 or higher, unless you've set a target for them. |
<!-- end -->

### The stats you can choose

| Stat | What it tells you |
|---|---|
| Time left (TTL) | How long until your target at your current XP/hr |
| XP gained | Your XP since you started, or since you last reset the skill |
| XP per hour | How fast you're going |
| Session XP per hour | Your average since you started, or since you last reset the skill, breaks included |
| XP left | How much XP until your target |
| Actions left | About how many more times you have to do what you're doing |
| Actions per hour | How many you do in an hour |
| Actions done | How many you've done |
| Nothing | Leaves that spot empty |

Without a target, these count to your in-game goal or your next level.

## How the numbers work

### XP per hour and time left

Your XP/hr is based on what you're training right now, not your whole session. When you switch to a much faster or slower method, the plugin notices by itself. It starts again from there, so your time left catches up within minutes.

It's an estimate, so the first few minutes after you start or change are the roughest.

### Coming back after a break

If you haven't trained a skill for 10 minutes, its XP/hr starts again when you come back. So it shows how fast you're going now, not an average with your break in it. It takes about a minute to catch up, or a few minutes if your XP drops are slower. If they're more than a minute apart, it doesn't start again, and the break lowers it a bit. Until you're back, you still see how fast you were going before. You can change the 10 minutes with **Reset XP/hr if idle**, or set it to 0 to turn this off.

It doesn't start again for:

- Farming, because runs are hours apart
- quick runs like bird houses, or a single teleport or lamp, because you're not really back to training it
- a skill you paused

To see your average over the whole session, breaks included, choose **Session XP per hour** as one of your stats. It's also there when you hover over a skill on the canvas. It leaves out the time a skill is paused, and the time you're logged out unless you turn off **Pause on logout**.

<details>
<summary>More about going AFK, lamps and switching methods</summary>

- If your XP/hr doesn't start again after a break, an hour away lowers it no more than 10 minutes would. The clock keeps going if you only gain XP now and then, like with bird houses. It's stopped while you're logged out, unless you turn off **Pause on logout**.
- In a skill you've been training, a lamp or quest reward gets you closer to your target, but doesn't change your XP/hr. If big rewards keep coming, like Giants' Foundry swords, they're part of your XP/hr. Two similar lamps a few minutes apart look the same, so your XP/hr is too high for a while. **Reset XP/hr** fixes that.
- If you use a lamp in the first minutes of training a skill, the XP/hr will be far too high. Right-click the skill in the Tracker tab and choose **Reset XP/hr** to start again.
- A new method has to be about 30% faster or slower before the average starts again. Smaller changes can take most of an hour to show.
- It never looks back more than 2 hours of training. If you keep swapping between methods, it uses your last 3 hours instead, so it doesn't jump every time you swap.
- Farming uses all the time since you last reset it, because runs are hours apart. So does the total at the top of the side panel. Going AFK lowers those two and your session's, and a big reward raises all three.

</details>

### Actions left

It's your XP left divided by the average of your last 10 XP drops, so one action is one XP drop. That's why burnt food doesn't count: it gives no XP. If you burn some, you'll need more raw food than the number says.

When a method gives small drops and then one huge one, like the end of a Wintertodt round, the number jumps around. Time left is the better one to watch there.

Attack, Strength, Defence, Ranged and Hitpoints leave actions blank, because every hit gives a different amount of XP. Only Classic still shows them.

### Agility laps

After your first full lap, you'll see laps instead of actions. Laps left is your XP left divided by the XP for one lap, rounded up. Laps per hour is the average of your last 30 laps, and it shows from your second lap. Gaps of 5 minutes or more between laps are left out. After a restart you'll see actions again until you finish a lap.

On a course it doesn't know, you'll see actions.

<details>
<summary>Every course it knows</summary>

It works on the same courses as RuneLite's Agility plugin:

- Agility Pyramid
- Al Kharid
- Ape Atoll
- Ardougne
- Barbarian Outpost
- Canifis
- Colossal Wyrm (both)
- Draynor
- Falador
- Gnome Stronghold
- Penguin course
- Pollnivneach
- Prifddinas
- Rellekka
- Seers' Village
- Shayzien (both)
- Varrock
- Werewolf
- Wilderness

</details>

### Percentages

The bar shows how far you are between where you set the target and the target itself, not between two levels. With a target, it won't say 100% before you're there.

## What it can't do

XP Globes, RuneLite's Agility lap counter and the Skill Calculator don't follow these targets. They go by the goal you set in the game. If you want them to match, set the same goal in the game too.

It doesn't keep a history of past sessions, and it can't see how fast you were training on mobile.

It doesn't send your data anywhere, so it also doesn't have the Wise Old Man option from RuneLite's tracker.

## Common questions

### Should I turn off RuneLite's XP Tracker?

No, keep it on. XP Globes and some skilling plugins get their numbers from it.

### Why do I see the same skill twice on the canvas?

One of the boxes is from RuneLite's XP Tracker. Right-click the skill in the skills tab. While both have a box you'll see **Remove from canvas** twice, and ours ends in (Improved), so pick the other one.

### Why is my skill grey?

It's [idle or paused](#idle-and-paused-skills), or you just logged in. Train it and the colour comes back. If only the bar in the side panel is grey, that's the skill's usual colour.

### I'm going AFK. How do I keep my XP/hr?

Right-click the skill in the Tracker tab and choose **Pause**. With One box and Slim bars, you can also hold Shift and right-click it on the canvas. If you forget and you're away for 10 minutes or more, your XP/hr [starts again](#coming-back-after-a-break) when you're back.

To have it happen by itself, set **Pause if idle for** to less than 10 minutes. Your XP/hr still drops a little for those few minutes.

### Does a lamp change my time left?

Yes, it goes down, because you have less XP to go. Your XP/hr stays the same if you've been training that skill, unless you use another one a few minutes later.

If you haven't trained that skill yet, its XP/hr is far too high until you've trained it for a minute. A tiny lamp, worth less than about 3 minutes of training, is treated like normal XP.

### Why isn't my skill on the canvas?

It needs a target, or you have to add it. If you haven't trained it for 10 minutes it leaves, and it's back when you [train it again](#when-you-stop-training-a-skill). If it has a target and still isn't there, you may have removed it before, so choose **Add to canvas**. Also check **Max skills shown**.

### Why did my target disappear?

You passed it, maybe on mobile. The plugin clears a target once you go past it.

### Why does it say ∞ or N/A?

There's nothing to go by yet. You'll see ∞ for time left until you gain XP, also after you reset the skill or its XP/hr. N/A is the same for actions and laps, and One box and Slim bars leave those blank instead. They all fill in as you train.

### Why doesn't my XP/hr match RuneLite's?

RuneLite's is the average since you last reset it. Ours starts again when you change what you're doing or come back from a break, and one-off rewards don't push it up. That way your time left fits what you're doing now. **Session XP per hour** is closer to RuneLite's.

### Something's wrong, or I have an idea

[Let me know here](https://github.com/melon-hub/xp-tracker-improved/issues/new/choose), or use the buttons at the bottom of the Settings tab.
