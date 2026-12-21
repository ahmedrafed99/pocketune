"""The made-up songs, artists and cover art shown in the demo video.

Not run by itself; used by demo_video.py. Needs Pillow and ffmpeg.
"""
import json
import random
import subprocess
from dataclasses import dataclass
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter


@dataclass(frozen=True)
class Song:
    slug: str
    title: str
    artist: str
    seconds: int
    #: Background and two shape colours of its cover; none for a song without one.
    colours: tuple = ()
    #: "demo" for songs already on the phone, "html5" as yt-dlp names the downloaded ones.
    site: str = "demo"

    @property
    def file(self):
        return f"{self.site}-{self.slug}.m4a"

    @property
    def cover_name(self):
        return f"{self.site}_{self.slug}.jpg"


#: Newest first, as the library lists them.
LIBRARY = [
    Song("paper-lanterns", "Paper Lanterns", "Mira Vale", 214, ("#2B1B3D", "#E8A87C", "#C38D9E")),
    Song("memo-1", "Voice memo 014", "", 12),
    Song("low-tide", "Low Tide", "Harbor & Pine", 187, ("#0F3D3E", "#E2DCC8", "#5F9EA0")),
    Song("amber-hour", "Amber Hour", "Sol Renner", 241, ("#4A1E0B", "#F2B94B", "#D9623B")),
    Song("memo-2", "Voice memo 015", "", 7),
    Song("glass-garden", "Glass Garden", "Ivy Okafor", 198, ("#12372A", "#ADBC9F", "#FBFADA")),
    Song("satellite", "Satellite Hearts", "The Quiet Arcade", 226, ("#101A3A", "#8FA6FF", "#F27EA9")),
    Song("north-window", "North Window", "Mira Vale", 173, ("#3B3B3B", "#E9E4D8", "#B7846B")),
]
VOICE_MEMOS = [song for song in LIBRARY if not song.artist]
LATE_NIGHT = ["Night Bus Home", "Low Tide", "Paper Lanterns", "Satellite Hearts"]

#: What Claude downloads. yt-dlp numbers the slug and title of a page's audio.
DOWNLOADS = [
    Song("night-bus-home-1", "Night Bus Home", "Juno Harbor", 203, ("#0B1D2A", "#F6C453", "#3E7CB1"), "html5"),
]
#: Downloaded before recording, so the downloader has set itself up.
WARM_UP = Song("warm-up-1", "Warm up", "", 5, site="html5")


def cover(song, path):
    """Soft overlapping shapes, the same every time for the same song."""
    background, first, second = song.colours
    dice = random.Random(song.slug)
    size = 600
    image = Image.new("RGB", (size, size), background)
    for colour, radius in ((first, 210), (second, 150), (first, 60)):
        layer = Image.new("RGBA", image.size)
        x, y = dice.randint(150, 450), dice.randint(150, 450)
        ImageDraw.Draw(layer).ellipse((x - radius, y - radius, x + radius, y + radius), fill=colour)
        layer = layer.filter(ImageFilter.GaussianBlur(dice.choice((2, 14))))
        image.paste(layer, mask=layer)
    image.save(path, quality=90)


def audio(path, seconds):
    """Quiet noise: the recording has no sound, the file only has to be real."""
    subprocess.run(
        ["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi", "-i", "anoisesrc=amplitude=0.02",
         "-t", str(seconds), "-c:a", "aac", "-b:a", "64k", str(path)],
        check=True,
    )


def library_index():
    """library.json as the app saves it."""
    return json.dumps([
        {"file": song.file, "title": song.title, "artist": song.artist, "duration": song.seconds * 1000}
        for song in LIBRARY
    ])


def song_pages(folder, base_url, songs):
    """Makes a web page with audio for each song and returns their links."""
    links = []
    for song in songs:
        page = song.slug.removesuffix("-1")
        audio(Path(folder, f"{page}.m4a"), song.seconds)
        Path(folder, f"{page}.html").write_text(
            f'<html><head><title>{song.title}</title><meta property="og:title" content="{song.title}">'
            f'</head><body><audio src="{page}.m4a"></audio></body></html>'
        )
        links.append(f"{base_url}/{page}.html")
    return links
