# Architecture

| Module | Holds | May depend on |
|---|---|---|
| `domain` | Models, interfaces (`port`), use cases, reconnect rules | Coroutines only |
| `data` | Xtream client, SQLite storage | `domain` |
| `presentation` | View models and UI state | `domain` |
| `core` | The wiring every platform shares: stores, use cases, per-profile services | `data`, `presentation` |
| `pairing` | QR sign-in, backups, and pairing and syncing devices: the local servers and their encryption | `presentation` |
| `tv` | Compose for TV screens, player, keystore, Android's wiring | all of the above |
| `mac` | The Mac app: SwiftUI screens on `core`, built as the `ZapitchCore` framework with SKIE | `core` |

`domain`, `data` and `presentation` are Kotlin Multiplatform, built for the JVM (Android) and macOS, and contain no
Android code. Their tests are shared too, so they run on both; what a platform does differently lives in its own source
set, such as unzipping in `appleMain`.

`Core` is the composition root every platform shares, built from what a `Platform` gives: its database driver, HTTP
client, vault, PIN hasher and settings. Each app adds only what it alone has: on Android, `AppContainer`. They are the
only classes that name concrete implementations.

## Decisions

- **Small interfaces.** For example, `CatalogReader` and `CatalogWriter` are separate, so screens can't write.
- **Adding a provider** means a `ProviderAccount` type, a `ProviderAdapter` and a `SignInMethod`. The compiler points
  out every place that must handle it.
- **Stream URLs are requested for each start**, including reconnects, because portal links expire.
- **Refresh replaces everything or nothing.** A failed download keeps the previous catalog.
- **User choices live in separate tables** and survive a refresh.
- **Every choice notes when it last changed**, for a person's other devices, in one `change` table that triggers fill,
  so no query can forget to and no list reads a column more. What's removed keeps its note; what's only dropped for its
  age doesn't. A change is always later than the one it follows, even if that came from a clock that's ahead. Logins and
  guide addresses are kept outside the database, so `NotedAccountVault` and `NotedGuideAddresses` note them, never what
  they are.
- **Profiles and sources have a shared id** (`uid`), because each device numbers its own. Backups and synced changes
  name them by it.
- **Errors never carry a URL or cause**, because provider URLs contain the login.
- **One stream, one connection.** Every provider connection, the player's or a recorder's, opens through one gate
  (`StreamSources`), and waits until the last stream's have closed: a player closes its own a moment after it's
  stopped. A refusal right after that is the provider still counting it (`ProviderLag`), so it's asked again a few
  times. Players are released when the app leaves the screen. `ReconnectPolicy` alone decides retries of other HTTP
  errors.
- **The system sees a player only through `SystemControls`**, and on the Mac through `NowPlaying`. Its media session
  lets the TV's controls, the assistant and media keys play and pause the way the screen does, seek only in films, and
  never choose what plays. It lives and ends with the player, so nothing plays or holds a connection once the app is
  left.
- **A live channel belongs to a visit, not to the full screen.** `LiveVisits` keeps its view model and player above the
  screens, so the picture shrinks beside Live TV's lists and comes back on the same connection, with what's kept to go
  back in. Only one visit plays: opening anything else, another place, or leaving the app ends it, and so do some
  minutes without a press, since downloads wait until nothing plays. Moving through the lists reads the guide and never
  opens a stream. `LiveWatch` does the same on the Mac, where the player's one view moves from place to place, and the
  minutes count from the last use of the Mac in any app.
- **The Mac app has one window**, so one player: there's no New Window and no tabs. Leaving a film or closing the
  window ends it at once, since SwiftUI keeps a closed window's views.
- **On the Mac, films are read by `TitleFile`, not by mpv.** To seek, mpv's own reader opens a second connection before
  closing the first, which a provider that allows one refuses. `TitleFile` keeps to one, in a fixed 6 MB block that
  holds up the download when it's full.
- **Live TV is paused by keeping it, not by asking the provider.** A recorder holds the one connection and writes what
  arrives in segments of about two seconds, cut at keyframes, to the cache; the player reads them as one MPEG-TS
  stream, waiting at its end as it would for the provider. The same TS reader as for a channel played directly keeps
  every language and subtitle, which HLS made from the recording would drop, and playback stays as close to live. The
  segments are where seeking lands, so the reader never searches a stream that has no end. Going back moves within them
  (`KeptLive`), so it opens no connection. At most 30 minutes are kept,
  less when space is short, and all of it is deleted on the next channel, on leaving, or when the app next starts.
- **The Mac keeps live TV the same way**, with the TV's `TsSegmenter` and limits: `LiveRecorder` holds the connection,
  `KeptStream` the segments, and mpv reads them through `KeptFiles`. mpv's own cache on disk isn't used, as its file
  only grows. A channel that isn't one MPEG-TS stream, such as HLS, plays straight from the provider and can't be
  paused. `LivePlayback` decides for the Mac what's kept and when; an iPhone or iPad app would share it.
- **The keyboard is detached unless a field is being edited**, because some TV keyboards keep swallowing arrow keys.
- **QR sign-in stays on the local network.** The TV listens on one private address, only while the code is shown, for
  one submission and at most five minutes. The form is encrypted with a key that exists only in the QR code, which
  protects against eavesdropping but not against someone who can alter the page in transit. A backup comes back from a
  phone the same way (`PhonePage`).
- **A backup is one JSON text (`CopyText`), encrypted with its recovery code.** `BackupFile` has the format, once in
  Kotlin and once in Swift, since Kotlin/Native has no AES-GCM; `scripts/check-backup-format.sh` checks that they make
  the same file. The code is 100 random bits, new for each backup, so it needs no slow hash. It's only ever on the
  screen: the TV encrypts before serving, so a phone or the network never sees what opens the file.
- **Automatic backups share one code**, kept in the Keychain and handed to the next version with the logins: nobody would
  write down a new one every hour. `BackupShelf` names the files and says which old ones go. It knows its own by the
  device in their name, so other devices can use the same folder, and a file made by hand is never deleted. Old files go
  only once the new one was read back.
- **Restoring adds.** It finds profiles and sources by their shared id or a former one, replaces only the profiles
  chosen, and never replaces a login or a PIN that's here, which may be newer than the backup's. A profile is never
  replaced by one whose source the backup lacks, as its favorites there would be lost, and another person's locked one
  needs its PIN.
- **A removed profile is kept whole for 30 days**, as the same JSON a backup has for it, in `removedProfile`. Every device
  that removes it keeps its own, whether the person did it there or a sync did, so any of them can bring it back even if
  the others never open again. Bringing it back is a restore, which the others hear of as a change. Folding two profiles
  into one keeps nothing, as nothing is lost.
- **Devices are kept the same by exchanging changes** (`GatherChanges`, `MergeChanges`). Each device asks another for
  what's new since it last heard it, and the latest change to each thing wins. What's merged keeps the time it was
  made, so it can be passed on, and merging twice changes nothing. `SyncTest` has devices do random things in random
  order, and expects them to end the same.
- **What's removed on one device goes from the others, but only once they know each other.** Each remembers its last
  change when it met another, and earlier removals don't count between those two, so pairing never erases a profile or
  a source.
- **Two devices set up on their own settle on one id** for the same login, or for profiles of the same name, and keep
  the other as a former one, which a third device or an older backup may still use. Whoever learns a new id, takes
  back something it had removed, or gets a source from a device it had already heard, asks for everything again, as it
  may have skipped choices that belong to it. A source without a login, such as one being added, isn't taken until it
  has one.
- **Paired devices keep a key, and every sync has its own.** In pairing, the person compares six digits
  (`CodeExchange`), and leaves both with a key kept like a login. A sync makes new keys from it and another P-256
  agreement (`SyncSession`), so a recorded one can't be repeated, or read if the paired key gets out later.
- **A TV answers, and a Mac asks.** The TV listens only while the app is open, only once it's paired, and doesn't read
  what a device it isn't paired with sends. Both then run the same `SyncTalk`: each says how far it has heard the
  other and what's new for it, until neither has more. The Mac asks when it finds the TV, two seconds after a change
  of its own, and every 30 seconds, which is one question and answer of a few hundred bytes when nothing is new. Two
  TVs have nobody to ask, so they meet through a Mac.
- **The Mac's side is written in Swift**, as Kotlin/Native has no AES-GCM or P-256. `scripts/check-tv-links.sh` runs
  it against the TV's, for pairing and syncing.
- **Merging asks nothing of a provider.** The channels of a source that's new, or has a new login, and then its guide,
  load once nothing plays, as the provider may allow one connection (`LoadArrivals`). A download that a new login or
  guide address overtakes starts again with it.
- **What can go away while it's open closes.** A player follows the sources of its profile, and stops when its own is
  removed elsewhere, so a login that's gone isn't used. A download that ends after its source was removed writes nothing
  (`writingFor`).
- **A profile can use several sources.** Channel ids are unique only within a source, so keys always include it.
- **Qualities are grouped strictly.** Same source, same country and the same name apart from quality; event channels
  never. A missed match leaves a duplicate, while a wrong one would hide a channel. The rules are in `domain/catalog`
  and run while loading, so browsing stays fast.
- **Events come from channel names.** Times with a zone are exact. Others use the channel's country and are marked as
  unclear, and a bare clock time needs another channel to confirm it. A time beats a "LIVE" or "END" label, which are
  often wrong. The rules are in `domain/sports`.
- **Events respect hidden countries**, like channels do.
- **Each place has one job and its own view model.** The shell holds the sidebar, and knows nothing about what places
  show. `FocusMemory` remembers the focused item, so coming back from the player or an event lands where the user was.
- **Focus entry is explicit.** The sidebar always opens at the current place, and settings panes at their top.
- **Movies and shows load as they're opened.** A category loads when it's looked at and is kept for a day. Loading
  everything, for search, only happens when asked. The rows of Movies and Shows (`TitleRowsViewModel`) load one category
  at a time, two rows ahead of the one in focus. A row never changes once shown, and none appears above another. Kinds of provider without any simply have no categories.
- **Suggestions come from what's stored** (`SuggestTitles`, `FindSimilarTitles`), never from the provider. Lists of movies
  carry no genre and ratings can't be trusted, so `Themes` reads genres and category names in many languages, `TitleName`
  tells a series and copies of one title by name, and `Likeness` favors titles in many of a provider's lists. SQLite
  hands over numbers only, for one group; names and posters are read for the few that win. Home works them out when
  something else was watched, while the player covers it, so its rows don't change under anyone.
- **A profile's place in a title is stored with what's needed to show it**, so Home's rows don't ask
  the provider. Only the title someone stops on does, for the top of the screen, through the same remembered answers as
  its page (`GetTitleDetails`). Those also give its wide picture, kept in `titlePicture` for its card.
- **The TV's home screen is told what to continue when the app is left** (`UpdateHomeScreen`), the only time it can be
  seen, so nothing is written there while something plays. Anyone in the room sees it, before any PIN, so a profile
  that needs one to enter shows nothing. It gets small copies of the pictures, not their addresses, which can be the
  provider's, and entries name a title by the app's own numbers.
- **Details are saved, then brought up to date.** What a provider said about a title is one JSON text in `titleDetails`,
  read whole and never by a list. It's used however old, and its page asks again when it's more than an hour old for a
  show, or a week for a movie. Those saved longest ago go once it all passes 8 MB.
- **Focus never strays.** When the focused item disappears, the shell puts focus back into the place. Don't nest a
  focusable panel inside another focusable area, or Back first steps out of it.
- **A guide is read as a stream and kept only for channels the user has.** It's written in short transactions under the
  next version number, so the previous guide stays until the new one is complete. Readers follow the small `guide`
  table, because the programmes change hundreds of times while one loads.
- **The guide grid is one focusable thing with its own cursor**, a row and a moment. Its rules are in `GuideCursor`.
- **Large downloads take turns** (`LargeWork`), and images have fixed limits, because a TV gives an app little memory.
- **Titles are searched by a second name** (`SearchText`), without accents or marks, kept in the one index search
  reads. When few match, `NearName` looks for mistyped words: the database keeps the names with an intact piece of the
  longest two, and only those are compared.
- **Channels keep no second name.** When few have what was typed, `NearChannels` reads every channel's name from the index
  and compares it with `ChannelWords`. A refresh writes all channels again, and every list reads whole rows, so a column
  would cost more often than a search needs it.
- **A search can also be a topic** (`Topic`), when each of its words is a genre `Themes` knows or is in a category's name.
  Few movies have a genre until their page is opened, so categories speak for them. `SqlTopicSearch` narrows the ids a
  word at a time and reads whole titles only for the few that are shown.
- **Migrations also run on Android's SQLite in a test** (`DatabaseUpgradeTest`), which refuses deeply nested statements
  that the desktop's takes.
- **A guide download never starts while something plays**, and only on its own when that's the setting.
- **Recordings are addressed by the server's clock**, which is asked for each time, since a source can move. They go on
  after the listed end, because live events run over.
- **Updates come only from the project's GitHub releases, and only to copies signed with the release key.** Home
  checks once a day while nothing plays. A download must have the published size and SHA-256, be newer, and be signed
  with that key, and Android's installer asks the person to confirm. Trial builds and builds signed with someone else's
  key never check, so they're never offered a release they couldn't install.
- **A PIN protects against someone at the remote, not someone with the database.** Four digits fall to any hash, so
  what protects them is the wait after wrong tries, kept with the profile. The PIN is salted and hashed through
  `PinHasher`, which each platform implements. `ProfileLock` alone decides which actions need which PIN, and a kids
  profile and its PIN are saved together, so one never exists without the other.
- **Hidden groups hide movies and shows too.** Live, movie and show categories share one choice of groups per source.
- **A source that moves keeps its kind and its id.** The new address must work before the old one is replaced.
