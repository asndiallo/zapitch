# Changelog

Notable changes to Zapitch, newest first. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.17.0] - 2026-12-31

Channels are found despite typos, accents and missing spaces, and so is what's in Library on a Mac.

### Live TV

- Channel search forgives what's typed: "télé" finds TELE, "skysports" finds Sky Sports, "canal plus" finds Canal+, and
  "bein sprots" finds beIN Sports. Names like what you typed come after exact ones, and only when there are few of those.

### Mac

- The search in Library forgives accents, marks, spaces and typos too.

## [0.16.0] - 2026-12-30

Search finds movies and shows despite typos and missing accents, and by genre.

### Movies and shows

- Search finds a title without its accents or marks: "amelie" finds Amélie, "spiderman" finds Spider-Man, and "oceans"
  finds Ocean's Eleven.
- A mistyped word still finds its title: "intersteler" finds Interstellar, and "squid gmae" finds Squid Game. Titles
  like what you typed come after exact ones, and only when there are few of those.
- Search finds movies and shows by genre and category too, in any of the languages lists commonly use: "comedy", "turkish
  drama" or "netflix comedy". Recent, well-known ones come first. On a TV, the main Search shows them in a row of posters
  above the titles found by name.
- The first start after this update takes a few seconds longer if your provider has very many titles. Some rare accents
  and marks are ignored only once your lists are downloaded again.

## [0.15.0] - 2026-12-28

Movies and shows come first on your TV, a removed profile can be brought back, and a Mac backs up by itself.

### Movies and shows

- On a TV, Movies and Shows open on rows of posters: what was added lately, then your provider's first categories. The
  top of the screen shows the title in focus over a picture from it, with what it's about.
- Rows of titles like the last ones you watched, on Home and in Movies and Shows: others of the series first, then
  well-known ones of the same sort. They come from the lists already on your device, in the same language or service,
  without what you've watched.
- On a TV, when a movie or a show's last episode ends, titles to watch next are offered. Nothing starts by itself, and
  Back returns to its page.
- On a TV, a movie or episode left paused shows its name, what it's about, how long is left and when it ends, over the
  dimmed picture. Any key brings the buttons back. The TV's screensaver can start by then, and playing goes on from the
  same place afterwards.
- More like this on a title's page is chosen the same way. It used to put unknown titles with a rating of 10 first, and
  showed few or odd titles for a movie.
- A row ends in See all, which opens its whole category. The list of every category is a button at the top right, beside
  Search, which looks in all movies or shows. Back returns to the rows.
- A movie or show you've opened before opens at once, with its episodes, even after the app was closed. Anything new,
  such as an episode, turns up by itself.
- On a TV, a movie or episode shows its picture while the video loads, rather than a black screen.
- On a TV with room to spare, more posters and pictures are kept, so fewer load again.

### Home

- On a TV, movies and shows come first: what to continue, your list, then what was added lately. What's on now for you,
  reminders and channels follow.
- Channels are brought up to date without a word, and nothing on Home moves when they arrive.
- What to continue is also on the TV's own home screen, in Android TV's Play Next row, and opens where you left it. It
  follows the profile in use, and profiles with a PIN stay out of it. It can be turned off in Settings, under Playback.
  TVs with the newer Google TV home screen don't show it: Google keeps that row for its partners.

### Profiles

- Removing a profile on a TV asks in a window of its own, which starts on Keep profile, and asks for the profile's PIN if
  it has one. Pressing the same button twice used to erase it.
- A removed profile can be brought back for 30 days, with its favorites, list, history and PIN: on a TV in Settings, under
  Profiles, and on a Mac in the File menu. Each synced device keeps it, and bringing it back on one brings it back on all.

### Backups

- A Mac can back up by itself, every hour, day or week, into a folder you choose, such as one in iCloud Drive. It's in
  the File menu. What a synced TV has is in them too.
- They're encrypted like the ones you make yourself, but all open with one recovery code, which you can see again on that
  Mac. Older ones thin out: all of the last two days, then one a day for 60 days, then one a month.

### Fixed

- On a Mac, a backup's file name has your own date. In the evening it could have the next day's.
- On a TV, the first press of left or right in a movie, show or recording goes back or forward from where you are. With
  the buttons hidden, it went from where they were last shown, which could be minutes or hours earlier.
- On a TV, coming back from a profile or a source in Settings returns to it, not to the list of topics.

## [0.14.0] - 2026-12-27

A new look on your TV and your Mac, and live TV you can go back in and keep watching while you browse.

### Look

- The TV and Mac apps have a new typeface, with larger, wider titles, and clearer headings above rows.
- Each screen fades in as it opens.

### Home

- The top of Home shows the card in focus: a movie or show over a picture from it, with what it's about, or a channel's
  programme. The row you're in moves up under it.
- On a Mac, the top follows the arrow keys, or the card the pointer rests on.
- What to continue shows as wide pictures. A title you watched before this update shows its poster until you stop on it
  or open it.

### Live TV

- Going back from a channel to Live TV keeps it playing beside the lists, on the same connection. OK on it opens it full
  screen again, OK on another switches to that one, and there's a button to stop it. It stops by itself after 5 minutes
  without a press. Settings > Playback > Keep watching while browsing makes that 15 or 30 minutes, or turns it off.
- On a Mac, the channel plays on beside the lists too, or over their corner in a narrow window, with a click or ⌘] for full
  size and ⌘. to stop it. It stops once nobody has used the Mac, in any app, for as long as Playback > Keep Playing While
  Browsing says.
- Stopping on a channel shows what's on now, what it's about and what comes next. The list shows how far along each
  programme is, and the qualities have moved beside it. On a Mac, resting the pointer on a channel does it too, in a window
  wide enough.

### Players

- Go back in live TV: 10 seconds at a time, or along the line, through the up to 30 minutes the TV keeps. The line shows
  what's kept, where you are and what's live. Left and right open it, and move once it's in focus.
- On a Mac, pause live TV and go back in it: Space, ← and →, the buttons, or along the line, and L returns to live. Up
  to 30 minutes are kept while you watch. Playback > Pause Live TV keeps them only from when you pause, or never.
  Some channels, sent as HLS, can't be paused.
- With a live channel's controls open, down reaches your favorites, or the channels watched lately, with what's on each.
  Up and down still change channel while you watch, and the channel keys always do.
- A live channel's controls say more about the programme, and show the time.
- OK on live TV starts on Pause, as in films, rather than on the star.
- Movies and shows play faster or slower: Speed, in More. On a Mac, it has its own button in the player, and is in the
  Playback menu.

### Fixed

- Coming back from a channel to Live TV or to a search, or from a movie or show to a search, returns to what you opened.
  After more than a few seconds away, it could land on the first country or in the search box instead.
- On a Mac, choosing Live TV while a movie's or show's page is open shows Live TV, rather than leaving the page there.

## [0.13.1] - 2026-12-21

### Fixed

- When a router or network filter blocks your provider and sends its own web page instead, Zapitch says so, rather than
  that the provider sent a response it doesn't understand.

## [0.13.0] - 2026-12-13

Your TV and your Mac keep each other up to date.

### Sync

- Sync your TV and your Mac: logins, profiles with their PINs, favorites, history and choices stay the same on both while
  Zapitch is open on them. It's automatic, over your own network, encrypted, and nothing goes through a server. Choose
  **Sync with your Mac** on the TV, in Settings, Other devices or on the first screen of a new one, and
  **Sync with Your TV** on the Mac. Sync Now, in the File menu, doesn't wait.
- A profile or a source removed on one goes from the other too, and the TV says so before it does.
- It replaces Set Up from Your TV, which copied everything once and replaced what the Mac had. Syncing replaces nothing:
  both keep what they had and get the rest. Both apps need this version.

### Fixed

- The TV shows where focus is as soon as a screen opens. On some, such as restoring a backup, it showed only after a
  press.

## [0.12.0] - 2026-12-13

Your profiles can be backed up to an encrypted file, and restored on any TV or Mac.

### Backups

- Save your logins, profiles with their PINs, favorites, history and choices to a file, and restore them on any
  TV or Mac. The file is encrypted, and only the recovery code shown when you make it opens it. On the TV, it's in
  Settings, Other devices, and your phone saves the file or gives it back. On the Mac, it's in the File menu.
- A new TV or Mac can start from a backup instead of signing in.
- Restore every profile or only some. The others on the device stay as they are, and replacing one asks
  first, with its PIN if it has one.

## [0.11.0] - 2026-12-13

The Mac app grows from live TV to movies, shows, a Home and a library, and is set up from your TV.

### Mac

- The Mac app looks like Zapitch on the TV: the same colors, countries across the top, and channels with their logo,
  qualities and recordings. They show as a list or as tiles, and a click plays one.
- What's on now, and how far through it is, from the guide the Mac app now downloads.
- Channels and the guide stay up to date while nothing plays, and a button, or Command-R, refreshes them at once.
- Movies and Shows, by category and with a search, each with its page: what it's about, its seasons and episodes, and
  more like it. They resume where you left off, and the next episode is offered at the end of one.
- Library, with your favorite channels, My list and what you watched.
- Home, where the app opens: what to continue with the time left, My list, your recent and favorite channels with what's
  on them now, and what was recently added.
- The arrow keys go through countries, categories and channels, Return plays, and leaving the player comes back to the
  channel you chose.
- Keyboard shortcuts, shown in the menus. Command-F, or Command-P, searches where you are: channels, movies, shows or
  your library, and over the picture while live TV plays. Command-1 to 5 change place, Command-D keeps a favorite or
  adds to My list, and F and M are full screen and mute in the player.
- A list of places at the side, with your profile. Click it to switch, when there's more than one.
- Set up from your TV: copies its logins, profiles, PINs, favorites, recent channels, countries, qualities, My list,
  what you watched and how far you got, teams and sports you follow, reminders, and whether qualities are grouped and
  the next episode plays on its own. It goes over your network, encrypted. Start it on the TV in Settings, Other
  devices. Doing it again brings the Mac up to date with the TV; it replaces the Mac's profiles.
- Profiles show their own color, ask for their PIN, and kids profiles ask for it to leave.
- The app has Zapitch's icon.
- Connecting or removing headphones or a speaker no longer closes the app.
- Updating no longer makes macOS ask for your Mac's password, from the update after this one.

### Fixed

- With several sources, one that can't be reached no longer keeps the others' channels from being refreshed.

## [0.10.0] - 2026-12-12

Zapitch comes to the Mac, and the picture can be changed while you watch.

### Mac

- A Mac app for live TV, for Macs with Apple silicon and macOS 14 or newer, published with each release. The guide, films
  and series aren't in it yet. It offers new releases itself, never while something plays.
- Its picture can be whole, fill the window, be stretched, or be shown at 16:9 or 4:3.

### Player

- Picture is in More, on live TV, recordings, films and shows: whole, filling the screen or stretched, changed while you
  watch. It's the same choice as in Settings, kept for everything you play.
- A 4:3 picture, for older channels that arrive stretched.

### Fixed

- Live TV no longer closes the app when "Group qualities of a channel" is off and a channel comes in several
  qualities.

## [0.9.1] - 2026-12-06

### Search

- A single letter, or a word in most names, is answered several times faster: channels, films and shows are read in
  the order they're shown, so Search stops once it has enough.

## [0.9.0] - 2026-12-05

No more waiting on a blank or stale screen: Search, Live TV, Home, Movies and Shows show the shape of what's coming
while it loads.

### Search

- Programmes in the guide are found several times faster in a large guide, and whatever the case or accents typed:
  "pokemon" finds "Pokémon", and "ete" finds "ÉTÉ".
- Search answers several times faster when you chose countries or themes, looks for channels, films and programmes
  all at once, and no longer waits while channels or the guide are being updated.
- While a search runs, Search and the search in Movies and Shows show the shape of what's coming instead of what the
  last words found, so those results are never mistaken for the new ones.

### Live TV

- Countries and categories show at once, and a category's channels show their shape while they load, as a list or as
  tiles. Placeholders appear only when loading takes more than a moment, so quick lists don't flash.

### Home

- Home shows the shape of its rows until it has read them, and while the channels of an empty Home download, rather
  than a blank screen or the welcome to someone new.

### Movies and shows

- Movies and Shows show the shape of their categories and posters while they load, in place of "Loading…", and so
  do film and show pages, whose buttons keep their place while Play comes.

## [0.8.0] - 2026-12-05

Steadier players: channels change without being refused, the remote's media keys and the assistant work, and the
sound is shared with other apps.

### Players

- Coming back to Zapitch after leaving it while something plays, a film or episode goes on where you left it rather
  than where it started, and a channel asks the provider for a new link, since portal links work only once.
- Players use far less memory: live TV caught up after a pause reads a few seconds ahead of what the TV keeps rather
  than up to a minute, and no player holds more than 40 MB of video, so 4K channels don't run a TV out of memory.
- A stream this TV can't play says so, and so does a channel the provider sends no video for, as many do while it's
  down. Either way a channel moves on to its next quality at once instead of retrying the same one for 15 seconds.
- Changing channels quickly no longer says another device may be using your connection: a channel connects only once
  the last one has let go, and asks again if the provider hasn't noticed yet.
- Changing channels quickly while live TV is kept for pausing no longer closes the app now and then.
- The remote's play and pause keys, the TV's own media controls and the assistant pause and play what's on, and show
  its name. Films can be moved through from there too.
- Zapitch shares the sound: it goes quiet while another app speaks, and pauses when another app plays or headphones
  are unplugged.

### Fixed

- Back in Settings after adding or editing something, Left returns to the topic you were in rather than the one
  beside it.

## [0.7.0] - 2026-12-05

More like this, Recently added on Home, My list sorted your way, Live TV as tiles, and days in the guide.

### Movies and shows

- Film and show pages end with More like this: titles sharing its genres, or from its category when the provider
  gives none. It suggests from the categories you've opened, or from everything once it's downloaded for search.
- Back from a title opened there, or from playing, returns to where you were on the page.
- My list in Library shows all, only movies or only shows, and sorts by when you added them, name, year or rating.
  Each profile keeps its order.
- Home ends with Recently added: the newest movies and shows of the last 90 days, from the categories you've opened, or
  from everything once it's downloaded for search.

### Live TV

- Channels show as a list or as tiles, with what's on and how far through it is. Each profile keeps its choice.

### Guide

- A line marks the time now, and Today, Tomorrow and the day after jump to the same time on that day.

## [0.6.0] - 2026-12-05

Full-screen movie and show pages, a slim menu, a fuller Home, and a fix for large channel lists.

### Everywhere

- A slimmer menu: only icons while you browse, with the current place in the accent colour. Left opens it over the
  screen with names.
- Home shows your list of movies and shows, how much of a film is left, how far through each channel's programme is,
  and a red dot on what's live.

### Movies and shows

- Film and show pages fill the screen with a still from the title, when the provider has one, and show who directed it
  and who's in it. Episodes are a row of pictures with their length and how far you got. When the plot or cast is too
  long for the page, More info shows all of it.

### Fixed

- Zapitch no longer stops responding, and gets closed again at every start, while it sorts a large channel list. This
  happened when the list was over six hours old, on slower TVs.

## [0.5.0] - 2026-12-03

Pause live TV, quieter players, and profile PINs and kids profiles.

### Live TV

- Pause live TV. Pause, and carry on later from where you were; Live goes back to what's on now. The TV keeps up to
  30 minutes of the channel as you watch, less when it's short of space, and deletes it when you change channel or
  leave. Settings, Playback can keep it only from when you pause, which writes much less to the TV, or turn it off.

### Players

- Quieter players. Live TV shows only the channel list, the star and More; films and shows only play, skipping, the
  next episode and More. More, beside the picture, holds the rest: the last channel, catch-up, the number pad, audio
  and subtitles, quality, start over, episodes and the sleep timer.

### Profiles

- A profile can have a PIN, asked when someone picks it, or when Zapitch opens into it. Settings, Profiles, Set a PIN.
- Kids profiles: open without a PIN, but leaving one or opening Settings asks for it, so children stay where they are.
- Five wrong PINs make it wait, longer each time, even after a restart. A forgotten PIN gives way to the password of one
  of the profile's Xtream sources.
- Hidden countries and themes now hide movies and shows too, and the groups only movies and shows have can be chosen.
  Profiles that had chosen countries keep the movies and shows they could see.

## [0.4.0] - 2026-12-03

Updates from the app, a sleep timer, numbered favorites, and programmes in Search.

### Everywhere

- Zapitch looks for a new release once a day and offers it on Home. Choose Update and confirm on the TV; the download is
  checked first, and you stay signed in. Settings, About can check now or turn this off.

### Search

- Search also finds programmes in the guide, by title, with when and where they're on. OK plays what's on now, or sets
  a reminder for what's later.

### Players

- A sleep timer: the moon button in the player stops playback after 30, 60, 90 or 120 minutes, or at the end of the
  programme or title. A card a minute before lets you keep watching.
- Favorites are numbered 1, 2, 3… Put them in order in Library, Favorites, with the arrows button. In the player, type a
  number with the remote's digits, or with the number pad button on remotes without them.

## [0.3.0] - 2026-12-03

Reminders, more guides, and a live player with a channel list, a way back to the last channel and a choice of
language.

### Sign-in and profiles

- Large lists load two to three times faster, with about 40% less memory.

### Guide

- Reminders. OK on a later programme in the guide offers to remind you, or to watch its channel now; a bell marks it.
  When it's about to start, a card shows over whatever is on screen, the player included, with a button to watch it.
  Upcoming reminders are on Home. Each profile has its own, and they work while Zapitch is open: one that came due
  while it was closed shows on opening if the programme is still on.
- A source can have more guides besides its provider's, added by address in Edit source. They fill in the channels the
  provider's guide lacks, each channel from the first guide that has it. A guide that fails to download doesn't hold
  back the others.

### Players

- Channels, films and episodes with AC-3, E-AC-3, DTS or MP2 sound play with sound on TVs and boxes that can't decode it
  themselves, where they used to be silent.
- Settings, Playback, Picture: show the whole picture with bars, fill the screen by cropping its edges, or stretch it.
  For channels and films whose shape isn't the TV's, such as 4:3 channels with bars on all sides.
- Settings, Playback, Match frame rate: the screen switches to a refresh rate that suits what's playing, such as 50 Hz
  for European channels and sport, so motion doesn't judder. Off unless turned on, because the screen goes dark for a
  moment as it switches. Shown only on boxes whose TV can change rate; TVs with Google TV built in pace video themselves.
- A button in the live player goes back to the channel watched before, and the remote's last-channel key does too.
  Pressed again, it comes back. On opening a channel, it goes to the one watched last, from whichever list.
- The live player has a channel list: the list being zapped through, beside the picture, with what's on each channel.
  It opens on the channel playing; OK plays another, and Back returns to the button.
- Live channels with more than one language or with subtitles have a button to choose them, as films do. The language
  chosen carries on to the next channel, and in films to the next episode.

### Catch-up

- Recorded programmes from M3U playlists that say where they are, with the catch-up tags Kodi and TiviMate read
  (`catchup`, `catchup-source`, `catchup-days`, `timeshift`), on each channel or once for the whole playlist. They're
  listed from the playlist's guide.

## [0.2.0] - 2026-12-01

A new player, and pictures in Sports.

### Players

- A new look: the title or channel, with its logo, on top, controls at the bottom and the picture clear between them.
- The timeline has a handle and shows the time left.
- As an episode's credits run, a card offers the next one and plays it after a 10-second countdown. Play it at once, keep
  watching the credits, or turn the countdown off in Settings.
- An Episodes button in the player shows the show's episodes in a row, season by season, starting at the one playing.
  Watched and started ones are marked, and OK plays one from where it was left.
- A turning lime ring while a stream starts or reconnects, in place of a line of text.

### Sports

- Events show the logo of a channel they're on, beside their time.
- Each sport has its icon, in the Sports filters, on an event's page and in the sports you follow.

## [0.1.0] - 2026-11-29

The first release.

### Sign-in and profiles

- Sign in with Xtream, an M3U link, or a Stalker/MAG portal, on the TV or from a phone by scanning a QR code.
- Profiles, each with its own name, color, favorites, history, countries, teams and sources. Several sources per profile.
- Rename a source or change its address. A new address is checked first, and everything saved about the source is kept.
- Choose which countries and themes to show.

### Live TV

- Browse by country, category and channel. Channel up and down, automatic reconnect, and a choice of fast, balanced or
  stable start.
- The qualities of a channel share one row. Pick one in the player, and the next is tried if one fails.
- A star in the player keeps a channel in favorites.
- Playlists: request headers, channels in several groups, HLS and DASH streams.

### Catch-up

- Watch recorded programmes of the past days, from a button in the live player. Recorded channels have a
  clock icon. For Xtream.

### Guide

- What's on now and later, opening on favorites, then by country. For Xtream, M3U links that name a guide, and portals.
- What's on now in channel lists, on Home and in the player, which also shows what's next.
- A setting for whether the guide downloads on its own.

### Sports

- What's live now, later today and upcoming, with every channel showing each event. Times are in the TV's time zone, and
  unclear ones are marked with "~".
- Follow teams and sports. Their events come first, and show up on Home.

### Movies and shows

- For Xtream: browse by language and category, with posters, plots, seasons and episodes.
- Search within a category or across everything, after a download you start.
- A player that skips, resumes, offers audio and subtitles, and goes on to the next episode, on its own or by button.
- Continue watching on Home, and My list in Library.

### Everywhere

- A sidebar of places that tucks away while browsing, icon buttons rather than hints, and focus that returns to where
  you were.
- Home: what's on for your teams, what to continue, recent channels and favorites, with logos.
- Search for events, movies, shows and channels.
- History in Library, with a button to remove each item or everything.

### Security

- The login is encrypted on the device and excluded from backups.
- Details sent from a phone are encrypted with a key that exists only in the QR code. The TV listens only while the code
  is shown, for one submission and at most five minutes.
