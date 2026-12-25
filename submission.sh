#!/bin/bash
# Makes the "submission" branch from the last commit: the same plugin, without the tests, picture code and maintainer notes, and with the
# build file of RuneLite's example plugin. The comparison tests need reflection and RuneLite's own package.
set -euo pipefail
cd "$(dirname "$0")"
work=$(mktemp -d)
from=$(git rev-parse --short HEAD)
git worktree add -q --force -B submission "$work" HEAD
repo=$PWD
trap 'git -C "$repo" worktree remove --force "$work"' EXIT
cd "$work"
git rm -q -r submission.sh pictures.py update_from_runelite.py MAINTAINING.md TESTS.md src/pictures
git ls-files src/test | grep -v '/GoalXpTrackerPluginTest.java$' | xargs git rm -q
curl -sSfL https://raw.githubusercontent.com/runelite/example-plugin/master/build.gradle \
	| sed 's/com\.example\.ExamplePluginTest/com.goalxptracker.GoalXpTrackerPluginTest/; s/com\.example/com.goalxptracker/' > build.gradle
grep -q 'credentials.properties\|home/.runelite' README.md && { echo "The README still says to copy your login"; exit 1; }
grep -q 'gradlew test' README.md && { echo "The README still says how to run the tests"; exit 1; }
grep 'MAINTAINING\.md\|TESTS\.md' ./*.md && { echo "Links to a page that isn't in this version"; exit 1; }
git add -A
git commit -qm "Plugin Hub version of $from"
git diff --stat "$from" HEAD -- src/main | grep . && { echo "The plugin's own code changed"; exit 1; }
echo "submission is at $(git rev-parse --short HEAD), from $from"
