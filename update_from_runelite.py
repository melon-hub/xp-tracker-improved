#!/usr/bin/env python3
"""Brings changes in RuneLite's own XP Tracker into this plugin.

    ./update_from_runelite.py [commit, tag or branch of RuneLite, master if left out] [another address to get it from]

The branch "runelite" only ever holds RuneLite's files, copied like the first commit was. This puts the new ones there and
merges that into the branch you're on, so git works out what changed. Nothing is committed on your branch: fix what
clashes, run the tests and commit. MAINTAINING.md says more.
"""
import re
import subprocess
import sys
import tempfile
from pathlib import Path

here = Path(__file__).resolve().parent
THEIRS = 'runelite-client/src/main/java/net/runelite/client/plugins/xptracker'
OURS = 'src/main/java/com/goalxptracker'
BRANCH = 'runelite'
# What other plugins ask the tracker through. They ask RuneLite's, so it isn't copied
SERVICE = [
    'import com.google.inject.Module;\n',
    'import com.google.inject.util.Providers;\n',
    '\t@Inject\n\tprivate XpTrackerServiceImpl xpTrackerService;\n\n',
    '\t@Override\n\tprotected Module getPublicModule()\n\t{\n'
    '\t\treturn b -> b.bind(XpTrackerService.class).toProvider(Providers.of(xpTrackerService));\n\t}\n\n',
]


def git(*args, cwd=here):
    done = subprocess.run(['git', *args], cwd=cwd, text=True, capture_output=True)
    if done.returncode:
        sys.exit(f'git {" ".join(args)}: {done.stderr or done.stdout}')
    return done.stdout.strip()


def copied(file):
    """The file as the first commit has it: another package, and the plugin class has the name RuneLite saves its on/off switch under."""
    text = file.read_text()
    if file.name == 'XpTrackerPlugin.java':
        for part in SERVICE:
            if text.count(part) != 1:
                sys.exit(f'RuneLite changed this part of XpTrackerPlugin, so SERVICE in this script needs changing too:\n{part}')
            text = text.replace(part, '')
    text = text.replace('net.runelite.client.plugins.xptracker', 'com.goalxptracker')
    return re.sub(r'\bXpTrackerPlugin\b', 'GoalXpTrackerPlugin', text)


def main(wanted='master', address='https://github.com/runelite/runelite'):
    if git('status', '--porcelain', '--untracked-files=no'):
        sys.exit('Commit or stash your changes first')
    if not git('branch', '--list', BRANCH):
        first = git('rev-list', '--max-parents=0', 'HEAD')
        git('branch', BRANCH, f'origin/{BRANCH}' if git('branch', '-r', '--list', f'origin/{BRANCH}') else first)

    with tempfile.TemporaryDirectory() as folder:
        runelite, pure = Path(folder, 'runelite'), Path(folder, 'pure')
        runelite.mkdir()
        git('init', '-q', cwd=runelite)
        git('fetch', '-q', '--depth', '1', '--filter=blob:none', address, wanted, cwd=runelite)
        # So that the files left out above can be got now
        git('remote', 'add', 'origin', address, cwd=runelite)
        git('config', 'remote.origin.promisor', 'true', cwd=runelite)
        git('checkout', '-q', 'FETCH_HEAD', '--', THEIRS, cwd=runelite)
        commit = git('rev-parse', '--short=7', 'FETCH_HEAD', cwd=runelite)

        git('worktree', 'add', '-q', str(pure), BRANCH)
        try:
            for old in (pure / OURS).glob('*.java'):
                old.unlink()
            for file in (runelite / THEIRS).glob('*.java'):
                if not file.name.startswith('XpTrackerService'):
                    name = file.name.replace('XpTrackerPlugin', 'GoalXpTrackerPlugin')
                    (pure / OURS / name).write_text(copied(file))
            git('add', '-A', OURS, cwd=pure)
            if not git('status', '--porcelain', cwd=pure):
                print(f'RuneLite {commit} has the tracker we already have')
            else:
                git('commit', '-q', '-m', f"RuneLite's XP Tracker at {commit}", cwd=pure)
                print(git('show', '--stat', '--format=%s', cwd=pure))
        finally:
            git('worktree', 'remove', '--force', str(pure))

    merge = subprocess.run(['git', 'merge', '--no-commit', '--no-ff', BRANCH], cwd=here, text=True, capture_output=True)
    print(merge.stdout.strip())
    clashes = git('diff', '--name-only', '--diff-filter=U')
    if merge.returncode and not clashes:
        sys.exit(f"Git didn't merge it: {merge.stderr.strip()}")
    print(f'\nTo fix by hand:\n{clashes}' if clashes else '\nNothing clashes')


if __name__ == '__main__':
    main(*sys.argv[1:])
