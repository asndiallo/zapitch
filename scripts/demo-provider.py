#!/usr/bin/env python3
"""A made-up Xtream provider, for the README's screenshots and for trying Zapitch without an account.

Channels in five countries, a guide, sports events, films and shows. They are invented, except the Blender open
movies (https://studio.blender.org/films), which are free to show with credit. Every stream plays the video you give
it, such as Big Buck Bunny (https://peach.blender.org). Only Python's standard library is needed, and ffmpeg for
`--live-ts`. Times are worked out from now, so the guide and the events are always current.

    scripts/demo-provider.py path/to/video.mp4

Then sign in on the emulator with the server address http://10.0.2.2:8765 and any username and password.
The invented logos and posters are drawn by scripts/demo/draw-art.swift from the list `--art` prints. The open movies'
posters are in scripts/demo/open-movies, and THIRD_PARTY.md says where each comes from.
"""
import argparse
import json
import os
import re
import select
import shutil
import socket
import subprocess
import threading
import time
import zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse
from xml.sax.saxutils import escape

ART = os.path.join(os.path.dirname(os.path.abspath(__file__)), "demo", "art")
# Kept apart from ART, which is deleted and drawn again when the invented titles change.
OPEN_ART = os.path.join(os.path.dirname(os.path.abspath(__file__)), "demo", "open-movies")
# The emulator's name for the computer it runs on.
EMULATOR_HOST = "http://10.0.2.2"
CHUNK = 64 * 1024
MINUTE = 60
HOUR = 60 * MINUTE
DAY = 24 * HOUR
QUALITIES = ("4K", "FHD", "HD")

# Country, category, channels. News channels come in three qualities, as many providers list them.
CHANNELS = [
    ("US", "NEWS", ["Harbor News", "Daybreak 24", "Capital Desk", "World Brief", "Metro Live"]),
    ("US", "ENTERTAINMENT", ["Northlight", "Velvet TV", "Open Air"]),
    ("US", "MOVIES", ["Reel One", "Late Show Cinema"]),
    ("US", "KIDS", ["Little Bay", "Paper Boat"]),
    ("US", "DOCUMENTARY", ["Earthbound", "Deep Field"]),
    ("US", "MUSIC", ["Encore", "Night Radio"]),
    ("UK", "NEWS", ["Albion Today", "Thames Live"]),
    ("UK", "ENTERTAINMENT", ["Kingsway One"]),
    ("CA", "NEWS", ["Maple Report", "North Shore News"]),
    ("FR", "INFO", ["Matin Direct", "Rive Gauche"]),
    ("ES", "NOTICIAS", ["Mañana 24", "Plaza Mayor"]),
]
IN_QUALITIES = "NEWS"

# News channels show the first five, the others the rest.
PROGRAMMES = [
    ("Tonight in Review", "The day's stories, with the people who lived them."),
    ("Morning Brief", "A closer look at the stories, places and people behind it, with guests in the studio and "
                      "reports from around the world."),
    ("The Headlines", "What happened in the last hour, in ten minutes."),
    ("Market Watch", "Prices, companies and what they mean for the week ahead."),
    ("Evening Report", "The day in depth, from the newsroom and the field."),
    ("Quiz Night", "Four friends, one host, and questions nobody saw coming."),
    ("The Bake Table", "Home bakers take on a new challenge every week."),
    ("Open House", "Three homes, three budgets, one decision."),
    ("Family Tree", "Families trace their roots across three generations."),
    ("Wild Coast", "A year on the cliffs, beaches and islands of the north."),
    ("Studio Sessions", "Live music, recorded in one take."),
]
NEWS_PROGRAMMES = 5
NEWS = ("NEWS", "INFO", "NOTICIAS")
LENGTHS = (30, 30, 60, 30, 90, 60)  # Minutes, so the guide's blocks differ in width.

# Teams in the events, and how long before or after now each starts.
EVENTS = [
    ("Northgate", "Vale United", "", -12 * MINUTE, 2),
    ("Harbor City", "Ridgeback FC", "", -40 * MINUTE, 1),
    ("Lakeside Comets", "Iron Valley", "Basketball League", -25 * MINUTE, 1),
    ("Westbrook Rovers", "Kingsport FC", "", 90 * MINUTE, 1),
    ("Bayside Hawks", "Granite Peaks", "Basketball League", 2 * HOUR, 1),
    ("Northgate", "Harbor City", "", 3 * DAY, 1),
]

# Real films that anyone may show with credit: name, quality, genre, minutes, director, plot in our own words.
OPEN_MOVIES = {
    "Sintel (2010)": ("4K", "Fantasy", 15, "Colin Levy",
                      "A young woman crosses a hostile land to find the baby dragon she raised and lost."),
    "Tears of Steel (2012)": ("4K", "Science fiction", 12, "Ian Hubert",
                              "In a future Amsterdam, a group of scientists tries to save the world by reliving one "
                              "bad breakup."),
    "Spring (2019)": ("4K", "Fantasy", 8, "Andy Goralczyk",
                      "A shepherd girl and her dog face the ancient spirits that keep the seasons turning."),
    "Sprite Fright (2021)": ("4K", "Comedy", 10, "Matthew Luhn",
                             "A weekend in the woods goes wrong when a group of teenagers meets the small folk who "
                             "live there."),
    "Cosmos Laundromat (2015)": ("", "Drama", 12, "Mathieu Auvray",
                                 "A sheep tired of his barren island meets a salesman who offers him a lifetime of "
                                 "other lives."),
    "Big Buck Bunny (2008)": ("", "Comedy", 10, "Sacha Goedegebure",
                              "A gentle giant rabbit gets even with the three rodents who bully the forest's smallest "
                              "creatures."),
    "Elephants Dream (2006)": ("", "Science fiction", 11, "Bassam Kurdali",
                               "Two men wander through an endless machine, and one of them insists all of it is his."),
}

# Language, category, titles. A title is its name, year and quality, as providers write them.
MOVIES = [
    ("EN", "BLENDER OPEN MOVIES", [f"{name} {quality}".strip() for name, (quality, *_) in OPEN_MOVIES.items()]),
    ("EN", "NEW RELEASES", [
        "Glass Meadow (2021) 4K", "Borrowed Summer (2013) 4K", "Two Doors Down (2015)", "The Clockmaker (2017)",
        "Low Tide Road (2016)", "Salt and Cedar (2014)", "The Long Corridor (2024) 4K", "Ember Coast (2014)",
        "Small Thunder (2023)", "The Last Ferry (2020)",
    ]),
    ("EN", "DRAMA", ["Paper Kites (2019)", "North of Quiet (2012)", "The Orchard Year (2022) 4K"]),
    ("EN", "COMEDY", ["Second Helpings (2018)", "Mostly Harmless Neighbours (2021)"]),
    ("EN", "THRILLER", ["Static Line (2020) 4K", "The Ninth Floor (2016)"]),
    ("EN", "FAMILY", ["Kite Season (2019)"]),
    ("EN", "SCI-FI", ["Quiet Orbit (2023) 4K"]),
    ("EN", "ROMANCE", ["Letters to Lisbon (2017)"]),
    ("FR", "NOUVEAUTÉS", ["Le Phare (2019)", "Les Beaux Jours (2021)"]),
    ("ES", "ESTRENOS", ["La Última Ola (2022)", "Casa de Sal (2018)"]),
]
SHOWS = [
    ("EN", "ANIMATION", [("Caminandes", 2013, None)]),
    ("EN", "DRAMA", [("Winter Signal", 2018, 6.8), ("Northern Lines", 2020, 7.4), ("The Quiet Shift", 2022, 7.1)]),
    ("EN", "COMEDY", [("Ferry Tales", 2019, 6.5), ("Kitchen Hours", 2021, 7.0)]),
    ("FR", "SÉRIES", [("Les Voisins", 2020, 6.9)]),
    ("ES", "SERIES", [("Calle Norte", 2021, 7.2)]),
]
WINTER_SIGNAL = [
    ["Pilot", "The Letter", "High Water", "A Borrowed Coat", "Signal Lost", "The Night Ferry", "Return to Sender",
     "First Snow"],
    ["Low Season", "The Lighthouse Keeper", "Dead Letters", "Fog Bank", "Postmarked", "The Long Way Round"],
    ["Thaw", "Undelivered", "The Harbour Master", "Last Post"],
]
# Episode names and minutes of the shows that have their own.
CAMINANDES = [["Llama Drama", "Gran Dillama", "Llamigos"]]
SHORT_EPISODES = {"Caminandes": (2, 3, 3)}
EPISODES = ["Pilot", "Opening Night", "The Visit", "Small Hours", "Crossing", "Homecoming"]
PLOTS = {
    "Winter Signal": "In a harbor town where every letter arrives a year late, a new postmaster starts answering them.",
    "Caminandes": "Koro the llama will do anything to reach the grass on the other side, in three short episodes.",
}
OPEN_SHOWS = {"Caminandes"}
# As providers write them in their show lists: "/" and "&" between genres, in the show's language. One has none,
# as about a tenth don't, so its page falls back to its category.
GENRES = {
    "Caminandes": "Animation & Comedy",
    "Winter Signal": "Drama / Mystery",
    "Northern Lines": "Drama",
    "Ferry Tales": "Comedy",
    "Kitchen Hours": "Comedy / Drama",
    "Les Voisins": "Comédie / Drame",
    "Calle Norte": "Drama / Crime",
}
MOTIFS = ("mountains", "circles", "bars", "sun")


def slug(text):
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")


def spread(count):
    """Hues that differ as much as they can from their neighbours, by the golden ratio."""
    return [(index * 0.618034) % 1 for index in range(count)]


def title_name(title):
    return re.sub(r"\s*\(\d{4}\).*$", "", title)


def open_name(title):
    return re.sub(r"\s+(4K|FHD|HD)$", "", title)


def open_movie(title):
    """The open movie a provider's title names, or None."""
    return OPEN_MOVIES.get(open_name(title))


def open_picture(art, name):
    """The address of an open movie's picture, if there is one. Some have none, to show how the app copes."""
    return art + name if os.path.isfile(os.path.join(OPEN_ART, name)) else None


def channel_list():
    """Every channel as (id, country, category id, name, logo, guide id, whether it shows news)."""
    channels = []
    for category, (country, _, names) in enumerate(CHANNELS, start=1):
        for name in names:
            guide = slug(f"{name} {country}")
            logo = "daybreak.png" if name == "Daybreak 24" else f"logo-{slug(name)}.png"
            qualities = QUALITIES if CHANNELS[category - 1][1] == IN_QUALITIES else ("",)
            for quality in qualities:
                full = f"{country}| {name} {quality}".strip()
                news = CHANNELS[category - 1][1] in NEWS
                channels.append((len(channels) + 1, country, str(category), full, logo, guide, news))
    return channels


def event_channels(now):
    """Events are read from channel names, so these names carry the teams and the time."""
    category = str(len(CHANNELS) + 1)
    channels = []
    for home, away, league, offset, copies in EVENTS:
        start = time.gmtime(now - now % MINUTE + offset)
        when = time.strftime("%a %d %b %H:%M", start) + " +00 (US)"
        status = "Live" if offset <= 0 else "Next"
        middle = f"{home} vs {away}" + (f" | {league}" if league else "")
        for copy in range(1, copies + 1):
            number = 900 + len(channels) + 1
            name = f"{status} | {middle} | {when} | US: SPORTS PPV {number - 900}"
            channels.append((number, "US", category, name, "logo-events.png", "", False))
    return channels


def added(name, now):
    """When a provider added a title, in epoch seconds as text: within the last 200 days, the same on every run."""
    return str(int(now) - zlib.crc32(name.encode()) % 200 * DAY)


def catalogue(host, now):
    art = host + "/art/"
    live = channel_list() + event_channels(now)
    categories = [(str(i), f"{country}| {name}") for i, (country, name, _) in enumerate(CHANNELS, start=1)]
    categories.append((str(len(CHANNELS) + 1), "US| SPORTS PPV"))

    movies, movie_categories = [], []
    for index, (language, category, titles) in enumerate(MOVIES, start=1):
        movie_categories.append({"category_id": str(100 + index), "category_name": f"{language}| {category}"})
        for title in titles:
            movies.append({"stream_id": 1000 + len(movies), "name": title,
                           "category_id": str(100 + index), "container_extension": "mp4", "added": added(title, now),
                           "stream_icon": art + f"poster-{slug(title_name(title))}.jpg",
                           # Providers leave out what they don't know, and the open movies' ratings aren't invented.
                           "rating": "" if open_movie(title) else f"{5.5 + zlib.crc32(title.encode()) % 30 / 10:.1f}"})

    shows, show_categories = [], []
    for index, (language, category, titles) in enumerate(SHOWS, start=1):
        show_categories.append({"category_id": str(200 + index), "category_name": f"{language}| {category}"})
        for name, year, rating in titles:
            shows.append({"series_id": 2000 + len(shows), "name": name, "category_id": str(200 + index),
                          "cover": art + f"poster-{slug(name)}.jpg", "rating": "" if rating is None else str(rating),
                          "last_modified": added(name, now),
                          "releaseDate": f"{year}-09-01", **({"genre": GENRES[name]} if name in GENRES else {})})

    return {
        None: {"user_info": {"auth": 1, "status": "Active"}, "server_info": {"timezone": "UTC"}},
        "get_live_categories": [{"category_id": i, "category_name": n} for i, n in categories],
        "get_live_streams": [
            {"stream_id": number, "name": name, "category_id": category, "stream_icon": art + logo,
             "epg_channel_id": guide, "tv_archive": 1 if guide else 0, "tv_archive_duration": 3 if guide else 0}
            for number, _, category, name, logo, guide, _ in live
        ],
        "get_vod_categories": movie_categories,
        "get_vod_streams": movies,
        "get_series_categories": show_categories,
        "get_series": shows,
    }


def movie_info(art, vod_id, movies):
    movie = next((m for m in movies if str(m["stream_id"]) == vod_id), None)
    known = open_movie(movie["name"]) if movie else None
    if known is None:
        return {"info": {"plot": "A made-up film, about people who never existed.", "genre": "Drama",
                         "duration_secs": "5940"}}
    _, genre, minutes, director, plot = known
    # A list, as most providers send it.
    backdrop = open_picture(art, f"backdrop-{slug(title_name(movie['name']))}.jpg")
    return {"info": {"plot": plot, "genre": genre, "director": director, "duration_secs": str(minutes * MINUTE),
                     "backdrop_path": [backdrop] if backdrop else []}}


def show_info(art, series_id, shows):
    show = next((s for s in shows if str(s["series_id"]) == series_id), None)
    if show is None:
        return {"info": {}, "episodes": {}}
    seasons = {"Winter Signal": WINTER_SIGNAL, "Caminandes": CAMINANDES}.get(show["name"], [EPISODES])
    minutes = SHORT_EPISODES.get(show["name"])
    episodes = {}
    for season, names in enumerate(seasons, start=1):
        episodes[str(season)] = [
            {"id": str(int(series_id) * 100 + season * 20 + number), "episode_num": number, "season": season,
             "title": f"{show['name']} - S{season:02}E{number:02} - {name}", "container_extension": "mp4",
             "info": {"duration_secs": str((minutes[number - 1] if minutes else 41 + number) * MINUTE),
                      "movie_image": open_picture(art, f"still-{slug(show['name'])}-{number}.jpg") or ""}}
            for number, name in enumerate(names, start=1)
        ]
    plot = PLOTS.get(show["name"], "A made-up show, about a town that doesn't exist.")
    backdrop = open_picture(art, f"backdrop-{slug(show['name'])}.jpg")
    return {"info": {"plot": plot, "genre": GENRES.get(show["name"], "Drama"),
                     "backdrop_path": [backdrop] if backdrop else []}, "episodes": episodes}


def guide(now):
    """A day and a half of programmes for every channel, from half a day ago, whatever the TV's time zone."""
    def stamp(seconds):
        return time.strftime("%Y%m%d%H%M%S +0000", time.gmtime(seconds))

    seen, channels, programmes = set(), [], []
    for _, _, _, name, _, guide_id, news in channel_list():
        if guide_id in seen:
            continue
        seen.add(guide_id)
        channels.append(f'<channel id="{guide_id}"><display-name>{escape(name)}</display-name></channel>')
        start = now - now % HOUR - DAY // 2
        step = zlib.crc32(guide_id.encode())
        shows = PROGRAMMES[:NEWS_PROGRAMMES] if news else PROGRAMMES[NEWS_PROGRAMMES:]
        while start < now + DAY:
            title, about = shows[step % len(shows)]
            end = start + LENGTHS[step % len(LENGTHS)] * MINUTE
            programmes.append(f'<programme start="{stamp(start)}" stop="{stamp(end)}" channel="{guide_id}">'
                              f"<title>{escape(title)}</title><desc>{escape(about)}</desc></programme>")
            start, step = end, step + 7
    return '<?xml version="1.0" encoding="UTF-8"?><tv>' + "".join(channels + programmes) + "</tv>"


def art():
    """What draw-art.swift draws: a logo for every channel and a poster for every title."""
    pieces = [{"file": "daybreak.png", "kind": "sunrise"},
              {"file": "logo-events.png", "kind": "logo", "text": "E", "hue": 0.63}]
    channels = [n for _, _, names in CHANNELS for n in names if n != "Daybreak 24"]
    pieces += [{"file": f"logo-{slug(n)}.png", "kind": "logo", "text": n[0], "hue": h}
               for n, h in zip(channels, spread(len(channels)))]
    titles = [title_name(t) for _, _, names in MOVIES for t in names if not open_movie(t)]
    titles += [name for _, _, shows in SHOWS for name, _, _ in shows if name not in OPEN_SHOWS]
    pieces += [{"file": f"poster-{slug(n)}.jpg", "kind": "poster", "text": n.upper(), "hue": h,
                "motif": MOTIFS[index % len(MOTIFS)]}
               for index, (n, h) in enumerate(zip(titles, spread(len(titles))))]
    return pieces


class Demo(BaseHTTPRequestHandler):
    video = ""
    host = ""
    live_ts = False
    one_connection = False
    streams_open = 0
    streams_lock = threading.Lock()

    def do_HEAD(self):
        self.do_GET()

    def do_GET(self):
        url = urlparse(self.path)
        query = {key: values[0] for key, values in parse_qs(url.query).items()}
        now = int(time.time())
        # The address it was asked at reaches it for pictures too: the emulator and this computer name it differently.
        if self.headers["Host"]:
            self.host = f"http://{self.headers['Host']}"
        if url.path == "/player_api.php":
            api = catalogue(self.host, now)
            action = query.get("action")
            if action == "get_vod_info":
                answer = movie_info(self.host + "/art/", query.get("vod_id", ""), api["get_vod_streams"])
            elif action == "get_series_info":
                answer = show_info(self.host + "/art/", query.get("series_id", ""), api["get_series"])
            else:
                answer = api.get(action, [])
                # Titles are asked for one category at a time.
                if "category_id" in query and isinstance(answer, list):
                    answer = [item for item in answer if item.get("category_id") == query["category_id"]]
            return self.reply(json.dumps(answer).encode(), "application/json")
        if url.path == "/xmltv.php":
            return self.reply(guide(now).encode(), "application/xml")
        picture = re.match(r"^/art/([a-z0-9-]+\.(png|jpg))$", url.path)
        found = picture and next((os.path.join(folder, picture.group(1)) for folder in (ART, OPEN_ART)
                                  if os.path.isfile(os.path.join(folder, picture.group(1)))), None)
        if found:
            with open(found, "rb") as file:
                kind = "image/png" if picture.group(2) == "png" else "image/jpeg"
                return self.reply(file.read(), kind)
        if re.match(r"^/(live|movie|series|timeshift)/", url.path):
            return self.one_stream(url.path)
        self.reply(b"", "text/plain", 404)

    def one_stream(self, path):
        """With --one-connection, refuses a stream while another is still open, as most providers do."""
        with Demo.streams_lock:
            refused = self.one_connection and Demo.streams_open > 0
            if not refused:
                Demo.streams_open += 1
        if refused:
            print("REFUSED: a stream was asked for while another was still open", flush=True)
            return self.reply(b"Max connections reached", "text/plain", 403)
        try:
            if self.live_ts and path.startswith("/live/"):
                self.live()
            else:
                self.stream()
        finally:
            with Demo.streams_lock:
                Demo.streams_open -= 1

    def reply(self, body, kind, status=200):
        self.send_response(status)
        self.send_header("Content-Type", kind)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(body)

    def stream(self):
        """Answers ranges, because the player asks for them to seek."""
        size = os.path.getsize(self.video)
        asked = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range", ""))
        first = int(asked.group(1)) if asked else 0
        last = int(asked.group(2)) if asked and asked.group(2) else size - 1
        self.send_response(206 if asked else 200)
        self.send_header("Content-Type", "video/mp4")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(last - first + 1))
        if asked:
            self.send_header("Content-Range", f"bytes {first}-{last}/{size}")
        self.end_headers()
        if self.command == "HEAD":
            return
        with open(self.video, "rb") as video:
            video.seek(first)
            left = last - first + 1
            try:
                while left > 0 and not self.gone():
                    chunk = video.read(min(CHUNK, left))
                    if not chunk:
                        break
                    self.wfile.write(chunk)
                    left -= len(chunk)
            except (BrokenPipeError, ConnectionResetError):
                pass  # The player closed the connection to seek or change channel.

    def live(self):
        """An endless MPEG-TS at the video's own pace, as most providers send live channels."""
        self.send_response(200)
        self.send_header("Content-Type", "video/mp2t")
        self.end_headers()
        if self.command == "HEAD":
            return
        command = ["ffmpeg", "-loglevel", "error", "-re", "-stream_loop", "-1", "-i", self.video,
                   # Every track, as providers send them, not only the one ffmpeg would pick.
                   "-map", "0", "-c", "copy", "-f", "mpegts", "pipe:1"]
        with subprocess.Popen(command, stdout=subprocess.PIPE) as ffmpeg:
            try:
                # read1 hands over what ffmpeg has, so a closed connection is noticed between small writes.
                while not self.gone() and (chunk := ffmpeg.stdout.read1(CHUNK)):
                    self.wfile.write(chunk)
            except (BrokenPipeError, ConnectionResetError):
                pass  # The player changed channel or left.
            finally:
                ffmpeg.kill()

    def gone(self):
        """The player closed the connection: it sends nothing after its request, so anything to read is the end."""
        readable, _, _ = select.select([self.connection], [], [], 0)
        try:
            return bool(readable) and not self.connection.recv(1, socket.MSG_PEEK)
        except OSError:
            return True

    def log_message(self, format, *args):
        # The first part of the path alone: the player's requests carry the username and password.
        status = args[1] if len(args) > 1 else ""
        print(self.command, self.path.split("?")[0].split("/")[1], status, flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("video", nargs="?", help="an MP4 file that every stream plays")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--live-ts", action="store_true",
                        help="send live channels as an endless MPEG-TS, as most providers do. Needs ffmpeg")
    parser.add_argument("--one-connection", action="store_true",
                        help="refuse a stream while another is open, as most providers do with one account")
    parser.add_argument("--art", action="store_true", help="print the logos and posters to draw, as JSON")
    arguments = parser.parse_args()
    if arguments.art:
        print(json.dumps(art(), indent=1))
        return
    if not arguments.video or not os.path.isfile(arguments.video):
        parser.error("give the path of an MP4 file")
    if arguments.live_ts and not shutil.which("ffmpeg"):
        parser.error("--live-ts needs ffmpeg")
    Demo.video = arguments.video
    Demo.live_ts = arguments.live_ts
    Demo.one_connection = arguments.one_connection
    Demo.host = f"{EMULATOR_HOST}:{arguments.port}"
    # Only this computer, which includes the emulator.
    server = ThreadingHTTPServer(("127.0.0.1", arguments.port), Demo)
    print(f"Sign in with {Demo.host} on the emulator, or http://localhost:{arguments.port} on this computer,",
          "and any username and password. Ctrl-C stops.", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
