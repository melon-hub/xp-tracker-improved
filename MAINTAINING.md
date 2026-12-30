# Looking after this plugin

## When RuneLite changes its XP Tracker

`UpstreamTest` fails when that happens. It also fails when RuneLite's skills tab hover script changes, and then `TargetHoverOverlay` may need the new wording (`HoverTextTest` checks it). For the tracker:

1. Run `./update_from_runelite.py`. It needs Git, Python 3 and access to GitHub.
   - The first commit of this repo is RuneLite's tracker as it was, apart from the package, the plugin class's name and `XpTrackerService`, which is left out. The script starts a branch called `runelite` there on its first run, which only ever holds RuneLite's files. Never put our own changes on it.
   - The script adds their new version to that branch and merges it into yours, without committing on yours.
2. Fix the files it lists. Two kinds come up most:
   - **Something we took out**, such as Wise Old Man or sending XP to RuneLite's website: keep ours.
   - **Wording or settings we changed on purpose**: keep ours, and look at what theirs was for.
3. Run `./gradlew test`. The comparison tests play the same sessions into both trackers, so a change you missed shows up as a difference.
4. Put the new hash and RuneLite version in `UpstreamTest`, and commit.
5. Push the `runelite` branch too, or the next person starts from the wrong place.

To keep this easy, put new code in a file of its own. Change RuneLite's files as little as you can, and don't tidy them.

**Agility laps** come from RuneLite's Agility plugin. `Courses` is its file, and `AgilityLaps` counts like its `AgilitySession`. `UpstreamTest` fails when either changes, such as for a new course: copy `Courses` again and put the new hash in the test.

**XP/hr and time left** aren't RuneLite's. `RecentRate` works them out, and `XpState.create` picks which skills use it. The comparison tests turn it off to compare the rest, so look at `RecentRateTest` when you change it.

**A new skill** works without an update, except for the goal set in game. Add it to the two lists at `startGoalVarpForSkill` and `endGoalVarpForSkill`, as RuneLite does.

## Before a release

1. Run `./gradlew test`. `DocsTest` fails when a page names something the plugin doesn't have, or leaves out a style.
2. Run `./pictures.py --check`. It draws every picture again and fails when one is out of date, or was made by hand. It needs Python 3 and Pillow. The new pictures are left in place, so look at them and commit them.
3. Read the README, `GALLERY.md` and the settings' hovers yourself. The checks know names, not whether a sentence is still true.

## Names that can never change

Players have these saved. Rename one and they lose a setting, a target or their session, without an error. `SavedNamesTest` fails if you do.

- The plugin class, `GoalXpTrackerPlugin`. RuneLite saves whether the plugin is on under it.
- The settings group, `goal-xp-tracker`, and every `keyName` in `XpTrackerConfig`.
- The choices in `CanvasBox`, `XpPanelLabel`, `XpProgressBarLabel` and `DefaultBarColor`, as they're written in the code. What players read can change.
- `target_`, `barColor_` and `canvas_` with the skill's name after it, `state`, and how each is written. In `state`, `r` is what `RecentRate` goes by: seven numbers for each minute of training.
- The canvas boxes' names, `GoalXpCanvasBox` and `GoalXpInfoBoxOverlay` with the skill's name after it. RuneLite saves where they were dragged to under them.

The name players see, "XP Tracker Improved", isn't one of these.
