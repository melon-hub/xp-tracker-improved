#!/usr/bin/env python3
"""Draws the README pictures: ./gradlew pictures, then saves the moving ones as WebP.

RuneLite's plugin page turns every .gif into a text link, but shows .webp. Needs Pillow.
"""
import os
import subprocess
import zipfile
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont, ImageSequence

here = Path(__file__).resolve().parent
gallery = here / 'images' / 'gallery'
MARGIN = 32
LABEL = 40


def frames(gif):
    with Image.open(gif) as image:
        return [(frame.convert('RGB'), frame.info['duration']) for frame in ImageSequence.Iterator(image)]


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


def main():
    subprocess.run([here / ('gradlew.bat' if os.name == 'nt' else 'gradlew'), '-q', 'pictures'], cwd=here, check=True)
    for gif in sorted(gallery.glob('*.gif')):
        pictures, millis = zip(*frames(gif))
        webp = gif.with_suffix('.webp')
        pictures[0].save(webp, save_all=True, append_images=pictures[1:], duration=list(millis), loop=0, lossless=True)
        assert [f.tobytes() for f, _ in frames(webp)] == [f.tobytes() for f in pictures], f'{webp.name} looks different'
        if gif.stem == 'boxes':
            top_picture(pictures[0])
        gif.unlink()
        print(webp.name, len(pictures), 'frames', webp.stat().st_size // 1000, 'KB')


if __name__ == '__main__':
    main()
