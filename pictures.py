#!/usr/bin/env python3
"""Draws every picture in the README and GALLERY.md, and saves the moving ones as WebP.

  ./pictures.py           draws them
  ./pictures.py --check   also fails if any is different from the last commit, or isn't drawn by this

RuneLite's plugin page turns every .gif into a text link, but shows .webp. Needs Pillow.
"""
import io
import os
import subprocess
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont, ImageSequence

here = Path(__file__).resolve().parent
gallery = here / 'images' / 'gallery'
MARGIN = 32
LABEL = 40


def frames(gif):
    """Every frame and how long it shows. A picture that doesn't move has one."""
    with Image.open(gif) as image:
        return [(frame.convert('RGB'), frame.info.get('duration')) for frame in ImageSequence.Iterator(image)]


def runescape_font():
    # Gradle has already downloaded RuneLite's client, which has the font. The size is its own, twice over, like the pictures
    jar = next(Path.home().glob('.gradle/caches/modules-2/files-2.1/net.runelite/client/*/*/client-*[0-9].jar'))
    with zipfile.ZipFile(jar) as z, z.open('net/runelite/client/ui/runescape.ttf') as font:
        return ImageFont.truetype(font, 32)


def top_picture(frame):
    """The box and what you get when you hover it, side by side instead of on top of each other."""
    background = frame.getpixel((0, 0))
    left, top, right, bottom = ImageChops.difference(frame, Image.new('RGB', frame.size, background)).getbbox()
    blank = [y for y in range(top, bottom) if frame.crop((left, y, right, y + 1)).getcolors() == [(right - left, background)]]
    parts = [frame.crop((left, top, right, blank[0])), frame.crop((left, blank[-1] + 1, right, bottom))]
    picture = Image.new('RGB', (2 * (right - left) + 3 * MARGIN, max(p.height for p in parts) + LABEL + 2 * MARGIN), background)
    draw = ImageDraw.Draw(picture)
    draw.fontmode = '1'
    font = runescape_font()
    for i, (part, label) in enumerate(zip(parts, ('One box', 'Hover information'))):
        x = MARGIN + i * (right - left + MARGIN)
        picture.paste(part, (x, MARGIN + LABEL))
        draw.text((x + part.width // 2, MARGIN), label, (200, 200, 200), font, anchor='mt')
    picture.save(gallery / 'hover.png')


def out_of_date():
    """What's wrong with the pictures in the last commit, after drawing them all again."""
    git = lambda *args: subprocess.run(['git', *args], cwd=here, capture_output=True, check=True).stdout
    committed = git('ls-tree', '-r', '--name-only', 'HEAD', 'images').decode().split()
    for name in committed:
        now = here / name
        if not now.exists() or now.stat().st_mtime == 0:
            yield f"{name}: nothing draws this one, so nobody would notice when it's wrong"
            continue
        before, after = frames(io.BytesIO(git('show', f'HEAD:{name}'))), frames(now)
        if [(f.size, f.tobytes(), t) for f, t in before] != [(f.size, f.tobytes(), t) for f, t in after]:
            yield f'{name}: the plugin looks different now. Look at the new one and commit it'
    for new in sorted(p.relative_to(here).as_posix() for p in (here / 'images').rglob('*') if p.is_file()):
        if new not in committed:
            yield f"{new}: isn't committed"


def main():
    for picture in (here / 'images').rglob('*.*'):
        # Drawing it gives it a new time, so one that keeps this wasn't drawn
        os.utime(picture, (0, 0))
    subprocess.run([here / ('gradlew.bat' if os.name == 'nt' else 'gradlew'), '-q', 'pictures', 'gallery'], cwd=here, check=True)
    for gif in sorted(gallery.glob('*.gif')):
        pictures, millis = zip(*frames(gif))
        webp = gif.with_suffix('.webp')
        pictures[0].save(webp, save_all=True, append_images=pictures[1:], duration=list(millis), loop=0, lossless=True)
        assert [f.tobytes() for f, _ in frames(webp)] == [f.tobytes() for f in pictures], f'{webp.name} looks different'
        if gif.stem == 'boxes':
            top_picture(pictures[0])
        gif.unlink()
        print(webp.name, len(pictures), 'frames', webp.stat().st_size // 1000, 'KB')
    if '--check' in sys.argv:
        problems = list(out_of_date())
        print('\n'.join(problems) or 'Every picture is up to date')
        sys.exit(1 if problems else 0)


if __name__ == '__main__':
    main()
