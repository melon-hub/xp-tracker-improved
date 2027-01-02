# The tests

```
./gradlew test
```

About 2 minutes on four cores. While you work, `./gradlew test -Pquick` takes about 1: it leaves out the long comparisons with RuneLite's tracker, `SameAsPart1Test` to `SameAsPart4Test`. Run everything before a release.

It needs Java 11 or newer and RuneLite's own download server, repo.runelite.net. The tests aren't in the version on the Plugin Hub, because the comparison needs reflection and RuneLite's own package, which plugins there can't use.

| Tests | What they check |
|---|---|
| `SameAs*Test` | The same sessions played into RuneLite's XP Tracker and this one: numbers, words, menus, what's saved, and for a sample of steps every pixel of the side panel and the Classic box, with the text on the side panel's bars compared as words. What may differ is listed in the test |
| `ComparisonCanFailTest` | That the comparison notices planted faults |
| `UpstreamTest`, `OriginalTrackerNamesTest` | That RuneLite hasn't changed its tracker, or the names we look for in it |
| `DocsTest`, `GuideTest` | That the README, guide, gallery, changelog and issue forms match the plugin, the guide's settings tables too, and that this page and MAINTAINING.md are complete |
| `SavedNamesTest` | That nothing players have saved was renamed |
| `Target*Test`, `HiddenMaxedTest` | Targets: setting, passing, clearing, the popup, and level 99s |
| `PercentagesTest` | That a target's percentage never says you're there early, and that the Classic box rounds as RuneLite's does |
| `Session*Test`, `ComingBackTest`, `ActionOrderTest` | Restarts, world hops, other accounts, damaged saves, and things that arrive in another order |
| `Canvas*Test`, `LevelMarkerPanelBarTest`, `HoverTextTest` | The boxes on the game screen, the bars and the hovers |
| `TrainedSkillsTest` | "Show any skill you train": when a removed skill comes back, and "Hide combat skills" |
| `ResetTest` | Reset, hopping after it and a target you passed, in every canvas style |
| `GameFrameTest` | "Match resource pack": every box style with a pack, without one, and when you switch packs |
| `SkillIconsTest` | "Match resource pack" for the skill icons: everywhere they show, when you switch packs, and RuneLite's own where a pack has none |
| `EmptyBarColorTest` | "Empty bar colour": every bar as it was until you pick one, then your colour and opacity everywhere |
| `RecentRateTest`, `ShownRateTest` | XP/hr and time left: how far out they are for about 45 made up ways of training, where they're shown, and what clears them |
| `AfterABreakTest` | XP/hr starting again after a break, with "Pause if idle for" on too or when you train in trips, when it doesn't, starting to train after a lamp, pausing by hand, the session's average, and moving over the old default |
| `AgilityLapsTest` | Laps instead of actions on RuneLite's Agility courses, and actions anywhere else |
| `Settings*Test`, `RuneLitePageTest`, `OpenSettingsTest` | Both settings pages |
| `SidePanelTest` | That long numbers in the side panel don't touch |
| `RandomPlayTest` | Random sessions, with every canvas rule checked after each step |
| `SillySetupsTest` | A target on every skill, every skill added, and limits far too high, all drawn without a row missing |
| `FlowsTest` | Everything you can do with it, in every canvas style, as pictures for the release check to put beside the last version's |
| `WhatsNewTest` | Who gets the line in the chat after an update, and who doesn't |
| `BothTrackersTest` | Running beside RuneLite's own tracker |

`PanelWindowTest` clicks through the side panel with a real mouse and keyboard, so it needs a screen and only runs with `-Pdisplay`: `./gradlew test -Pdisplay --tests '*PanelWindowTest'`.

**Not covered:** the game itself. The tests use a pretend one, so menu order in the skills tab, typing into the game's own prompt, desktop notifications and frame rate have to be tried in RuneLite.

## Running the plugin

```
./gradlew run
```

For a Jagex account, follow [RuneLite's login steps](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts).

When RuneLite changes its XP Tracker, see [MAINTAINING.md](MAINTAINING.md).
