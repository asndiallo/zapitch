# iptv-org samples

Excerpts of real data from [iptv-org](https://github.com/iptv-org), which is in the public domain (The Unlicense):

- `playlist.m3u`: entries of `https://iptv-org.github.io/iptv/index.m3u`, one of each shape found in the full list. The
  stream addresses are replaced with `streams.example`, and the last entry is added to match the guide.
- `guide.xml`: `tests/__data__/expected/epg_grab/base.guide.xml` of `iptv-org/epg`, unchanged.

Tests read these files only; nothing here is shipped or fetched.
