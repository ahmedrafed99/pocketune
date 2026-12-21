"""Turns the clips recorded by demo_video.py into the finished vertical video.

Adds the typed requests above the phone, shortens stretches where nothing moves, puts a title
card at both ends and lays the soundtrack under it. Needs ffmpeg and Pillow.

Usage: gh run download <run-id> -n demo-raw -D build/demo/raw
       python tools/demo_edit.py build/demo/raw build/demo/pocketune-demo.mp4
"""
import json
import math
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont, ImageStat

from demo_music import soundtrack

ROOT = Path(__file__).resolve().parent.parent
WIDTH, HEIGHT, FPS = 1080, 1920, 30
PHONE_TOP, PHONE_HEIGHT = 390, 1470
CORNER, BEZEL = 56, 14
#: The recording is played this much faster.
SPEED = 1.7
#: Frames that look the same are kept this long at most.
STILL_SECONDS = 1.4
TYPE_PER_SECOND = 24


def colour(name):
    """A colour of the app's theme, so the video matches it."""
    theme = (ROOT / "app/src/main/res/values/theme.xml").read_text()
    return theme.split(f'name="{name}">')[1].split("<")[0]


BACKGROUND, CARD, LINE, TEXT, MUTE, ACCENT, CLAUDE = map(
    colour, ("background", "card", "line", "text", "mute", "accent", "claude"))


def font(name, size, weight):
    face = ImageFont.truetype(str(ROOT / f"app/src/main/res/font/{name}.ttf"), size)
    axes = face.get_variation_axes()
    face.set_variation_by_axes([
        weight if axis["name"] in (b"Weight", "Weight") else axis["default"] for axis in axes
    ])
    return face


DISPLAY = font("fraunces", 110, 600)
HEADING = font("fraunces", 68, 600)
PROMPT = font("manrope", 46, 600)
SMALL = font("manrope", 34, 700)


def frames(path):
    """The clip's frames at a steady rate, scaled to the phone's size."""
    probe = subprocess.run(
        ["ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries", "stream=width,height",
         "-of", "csv=p=0", str(path)], capture_output=True, text=True, check=True)
    width, height = map(int, probe.stdout.strip().split(",")[:2])
    size = (round(width * PHONE_HEIGHT / height / 2) * 2, PHONE_HEIGHT)
    reader = subprocess.Popen(
        ["ffmpeg", "-v", "error", "-i", str(path), "-vf", f"setpts=PTS/{SPEED},fps={FPS},scale={size[0]}:{size[1]}",
         "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], stdout=subprocess.PIPE)
    while len(data := reader.stdout.read(size[0] * size[1] * 3)) == size[0] * size[1] * 3:
        yield Image.frombytes("RGB", size, data)
    reader.wait()


def moving(clip):
    """(time in the sped-up clip, frame), leaving out most of the stretches where nothing happens."""
    last, still = None, 0
    for number, frame in enumerate(frames(clip)):
        small = frame.convert("L").resize((108, 240))
        changed = last is None or ImageStat.Stat(ImageChops.difference(small, last)).mean[0] > 0.25
        still = 0 if changed else still + 1
        if changed:
            last = small
        if still < STILL_SECONDS * FPS:
            yield number / FPS, frame


def backdrop(size):
    """The background with the phone's glow and body, drawn once."""
    image = Image.new("RGB", (WIDTH, HEIGHT), BACKGROUND)
    left = (WIDTH - size[0]) // 2
    box = (left - BEZEL, PHONE_TOP - BEZEL, left + size[0] + BEZEL, PHONE_TOP + size[1] + BEZEL)
    glow = Image.new("RGB", (WIDTH, HEIGHT), BACKGROUND)
    ImageDraw.Draw(glow).rounded_rectangle(box, CORNER + BEZEL, fill="#3A241A")
    image = ImageChops.lighter(image, glow.filter(ImageFilter.GaussianBlur(60)))
    ImageDraw.Draw(image).rounded_rectangle(box, CORNER + BEZEL, fill="#000000", outline=LINE, width=3)
    return image


def spark(draw, x, y, radius, seconds):
    """A turning, breathing burst of rays: Claude is on it."""
    for ray in range(8):
        angle = ray * math.pi / 4 + seconds * 1.4
        length = radius * (0.75 + 0.25 * math.sin(seconds * 5 + ray * 2))
        end = (x + math.cos(angle) * length, y + math.sin(angle) * length)
        draw.line((x, y, *end), fill=CLAUDE, width=7)
        draw.ellipse((end[0] - 3, end[1] - 3, end[0] + 3, end[1] + 3), fill=CLAUDE)


def wrap(text, face, width):
    lines = [""]
    for word in text.split():
        longer = f"{lines[-1]} {word}".strip()
        if face.getlength(longer) <= width or not lines[-1]:
            lines[-1] = longer
        else:
            lines.append(word)
    return lines


def caption(image, scene, seconds):
    draw = ImageDraw.Draw(image)
    if scene["prompt"]:
        draw.rounded_rectangle((60, 90, WIDTH - 60, 330), 40, fill=CARD, outline=LINE, width=3)
        spark(draw, 126, 146, 30, seconds)
        draw.text((172, 146), "You ask Claude", font=SMALL, fill=MUTE, anchor="lm")
        typed = scene["prompt"][:int(max(0, seconds - 0.3) * TYPE_PER_SECOND)]
        lines = wrap(typed, PROMPT, WIDTH - 220)
        for row, line in enumerate(lines):
            draw.text((100, 228 + row * 58), line, font=PROMPT, fill=TEXT, anchor="lm")
        if int(seconds * 3) % 2 == 0 or len(typed) < len(scene["prompt"]):
            x = 100 + PROMPT.getlength(lines[-1]) + 6
            y = 228 + (len(lines) - 1) * 58
            draw.rectangle((x, y - 26, x + 4, y + 26), fill=CLAUDE)
    else:
        draw.text((WIDTH / 2, 215), scene["title"], font=HEADING, fill=TEXT, anchor="mm")


def title_card(seconds, line):
    image = Image.new("RGB", (WIDTH, HEIGHT), BACKGROUND)
    draw = ImageDraw.Draw(image)
    spark(draw, WIDTH / 2, 700, 110, seconds)
    draw.text((WIDTH / 2, 930), "Pocketune", font=DISPLAY, fill=ACCENT, anchor="mm")
    for row, text in enumerate(line.split("\n")):
        draw.text((WIDTH / 2, 1070 + row * 68), text, font=PROMPT, fill=TEXT, anchor="mm")
    fade = min(1.0, seconds * 3)
    return Image.blend(Image.new("RGB", image.size, BACKGROUND), image, fade)


def pictures(folder, marks):
    """Every frame of the video in order. Notes in [marks] when each recorded mark is shown."""
    count = 0

    def card(seconds, line):
        nonlocal count
        for number in range(int(seconds * FPS)):
            count += 1
            yield title_card(number / FPS, line)

    yield from card(2.5, "Your music, offline.\nClaude does the chores.")
    for scene in json.loads((folder / "scenes.json").read_text()):
        behind = None
        waiting = dict(scene["marks"])
        for shown, (time, frame) in enumerate(moving(folder / scene["clip"])):
            if behind is None:
                behind = backdrop(frame.size)
                round_corners = Image.new("L", frame.size)
                ImageDraw.Draw(round_corners).rounded_rectangle((0, 0, *frame.size), CORNER, fill=255)
            for name, at in list(waiting.items()):
                if time >= at / SPEED:
                    marks[name] = count / FPS
                    del waiting[name]
            image = behind.copy()
            image.paste(frame, ((WIDTH - frame.width) // 2, PHONE_TOP), round_corners)
            caption(image, scene, shown / FPS)
            count += 1
            yield image
    yield from card(3.5, "Add songs, make playlists\nand tidy up, just by asking.")


def main(folder, out):
    out = Path(out)
    out.parent.mkdir(parents=True, exist_ok=True)
    silent, music = out.with_suffix(".silent.mp4"), out.with_suffix(".wav")
    writer = subprocess.Popen(
        ["ffmpeg", "-v", "error", "-y", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{WIDTH}x{HEIGHT}",
         "-r", str(FPS), "-i", "-", "-c:v", "libx264", "-crf", "19", "-pix_fmt", "yuv420p", str(silent)],
        stdin=subprocess.PIPE)
    marks, count = {}, 0
    for image in pictures(Path(folder), marks):
        writer.stdin.write(image.tobytes())
        count += 1
    writer.stdin.close()
    if writer.wait():
        sys.exit("ffmpeg failed")
    soundtrack(music, count / FPS, marks.get("slowed"))
    subprocess.run(
        ["ffmpeg", "-v", "error", "-y", "-i", str(silent), "-i", str(music), "-c:v", "copy",
         "-c:a", "aac", "-b:a", "160k", "-shortest", "-movflags", "+faststart", str(out)], check=True)
    print(f"{out}: {count / FPS:.1f} s")


if __name__ == "__main__":
    main(*sys.argv[1:3])
