# Zapitch

A simple, fast IPTV player for Android TV, built for a remote.

Zapitch is only a player. It comes with no channels: you sign in to your own provider, and you are responsible for
having the right to watch what it offers.

## Screenshots

| | |
|---|---|
| ![Home, with a followed team's match, what to continue and recent channels](docs/screenshots/home.jpg) | ![Live TV, with countries, categories and what each channel shows now](docs/screenshots/live.jpg) |
| ![The guide, a grid of channels and times](docs/screenshots/guide.jpg) | ![A live channel with what's on, its channel list, a star, a way back to the last channel and its qualities](docs/screenshots/live-player.jpg) |
| ![Movies, with categories and posters](docs/screenshots/movies.jpg) | ![A show, with seasons and episodes](docs/screenshots/show.jpg) |
| ![The player, with next episode selected](docs/screenshots/player.jpg) | ![Sports, with a match of a followed team](docs/screenshots/sports.jpg) |

Everything shown is invented. The video is [Big Buck Bunny](https://peach.blender.org), © 2008 Blender Foundation,
[CC BY 3.0](https://creativecommons.org/licenses/by/3.0/).

## Features

- Sign in with Xtream, an M3U link, or a Stalker/MAG portal; HTTPS is tried first when you don't give a scheme
- Type on the TV, or scan a QR code and type on your phone
- Profiles with their own favorites, and several sources per profile
- Pick the countries and themes you watch; everything else is hidden
- One row per channel, with its qualities together and automatic fallback when one fails
- Movies and shows (Xtream), with search, resume, next episode, audio and subtitle choice
- Guide: what's on now and later, by favorites or country, and what's on now in lists and the player
- Reminders: pick a later programme in the guide, and a card offers its channel when it starts, over whatever is on screen
- More guides per source (XMLTV addresses) to fill in channels the provider's guide lacks
- Catch-up: watch recorded programmes of the past days, with Xtream or an M3U playlist that says where they are
- Sports finder: what's live, later today and upcoming, on which channels, with your teams first
- A sidebar of places: Search, Home, Live TV, Guide, Sports, Movies, Shows, Library and Settings
- Search, favorites and recently watched
- Channel up/down, automatic reconnect, and a choice of fast or stable start
- A picture that's whole, fills the screen or is stretched, for channels whose shape isn't your TV's
- Sound in AC-3, E-AC-3, DTS and MP2 even on TVs that can't decode it themselves
- Matches the TV's refresh rate to the video, such as 50 Hz for European sport, on boxes that can switch it
- Back to the last channel with one button, or the remote's last-channel key
- A channel list inside the player, with what's on each channel, so changing channel doesn't stop the picture
- Choice of language and subtitles on live channels too, kept from one channel to the next

## Privacy

Your login is encrypted with a key in the device's keystore and excluded from backups. Stream links from an M3U
playlist can contain a login too; they're kept unencrypted in the app's private database, which other apps can't read. Zapitch has no analytics.
It talks only to your provider, the servers it redirects to, and the hosts of channel logos. Many providers offer
only HTTP, which lets the network you're on see your login.

## Install on your TV

You need a TV or box with Android TV or Google TV (Android 8 or newer). Apple TV, Roku, Fire TV's newer Vega OS, and
Samsung and LG TVs can't run it. There's no store version yet, so you install an APK, in one of these ways:

- **Without a computer:** open the [latest release](https://github.com/asndiallo/zapitch/releases/latest) on a phone or
  computer, and send its APK to the TV with a file-sending app or a USB drive. Open it there with a file manager, and
  allow that app to install apps when the TV asks.
- **With a computer:** download the APK of the [latest release](https://github.com/asndiallo/zapitch/releases/latest),
  do step 2, then install it as in step 3, without building.
- **Build it yourself:** follow every step.

To check a download, compare `shasum -a 256` of the APK with the checksum next to it.

### 1. Get the computer ready

Install [JDK 21](https://adoptium.net), the [Android SDK](https://developer.android.com/studio) and its
[platform tools](https://developer.android.com/tools/releases/platform-tools), which include `adb`. If the build can't
find the SDK, set `ANDROID_HOME` to its folder.

Then get the code, with `git clone` or **Code → Download ZIP** on GitHub, and open a terminal in its folder.

### 2. Let the TV accept apps from the computer

Menu names differ a little between brands.

1. Open **Settings → System** (or **Device Preferences**) **→ About**, and press OK on **Build** seven times, until it
   says you're a developer.
2. Go back one step, open **Developer options**, and turn on **USB debugging** or **ADB debugging**.
3. Find the TV's address under **Settings → Network & internet**, in your network's details. It looks like
   `192.168.1.50`.

### 3. Build and install

In that terminal, with your TV's address:

    ./gradlew :tv:assembleRelease
    adb connect 192.168.1.50:5555
    adb -s 192.168.1.50:5555 install -r tv/build/outputs/apk/release/tv-release.apk

The first time, the TV asks whether to allow the computer. Choose **Always allow**, then run the last command again.

If your TV has **Wireless debugging** instead, open it, choose **Pair device with pairing code**, and use the addresses
it shows. The pairing address and the one for connecting have different ports:

    adb pair 192.168.1.50:37123
    adb connect 192.168.1.50:41567

### 4. Finish

Open **Zapitch** from the TV's apps and sign in, on the TV or with the QR code. Then turn debugging off again, since it
lets other devices on your network ask for control of the TV.

### Update or remove

To update, install the newer release the same way. If you build it yourself, get the new code and repeat step 3 **on the
same computer**. You stay signed in, and keep favorites and history.

Releases and the builds of each computer are signed with different keys, and a TV refuses to switch from one to another
(`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). You'd have to remove the app first, which erases its data. Remove it like any other
app, from the TV's settings.

### If it doesn't work

| Problem | Try |
|---|---|
| `failed to connect` or it hangs | Check that debugging is on, the address is right, and both are on the same network, not a guest one |
| `unauthorized` | Accept the question on the TV. If it doesn't appear, turn debugging off and on |
| `more than one device` | Keep `-s` and the TV's address in the command |
| `INSUFFICIENT_STORAGE` | Remove apps you don't use |
| Not in the TV's apps | Look under **Settings → Apps**, or restart the TV |

## Develop

Builds for trying things out: `./gradlew :tv:installDebug`. Checks:

    ./gradlew ktlintCheck jvmTest :tv:lintDebug
    ./gradlew :tv:connectedDebugAndroidTest   # needs an Android TV device or emulator; resets app data

See [CHANGELOG.md](CHANGELOG.md), [docs/architecture.md](docs/architecture.md) and [CONTRIBUTING.md](CONTRIBUTING.md).
Report security problems as described in [SECURITY.md](SECURITY.md).

## License

[GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). You may use, study, change and share Zapitch. If
you distribute it, changed or not, you must pass on the source under the same license. It comes with no warranty.
[THIRD_PARTY.md](THIRD_PARTY.md) lists what others made.

The license covers the code, not the name: please give a changed version another name and icon.
