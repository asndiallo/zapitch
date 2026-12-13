# Zapitch

A fast, full-featured IPTV player for Android TV, built for a remote.

Zapitch is only a player. It comes with no channels: you sign in to your own provider, and you are responsible for
having the right to watch what it offers.

## Screenshots

| | |
|---|---|
| ![Home, with a followed team's match on now, what to continue with the time left, and your list](docs/screenshots/home.jpg) | ![Live TV, with countries, categories and what each channel shows now, and a button to see them as tiles](docs/screenshots/live.jpg) |
| ![The guide, a grid of channels and times with a line at now, and the days it reaches](docs/screenshots/guide.jpg) | ![A paused live channel with its favorite number, what's on and how far behind live it is, with buttons to play, go back to live, its channel list, a star, and More, which holds the way back to the last channel, a number pad, its qualities and a sleep timer](docs/screenshots/live-player.jpg) |
| ![Movies, with categories and posters](docs/screenshots/movies.jpg) | ![A show over a still from it, with where to resume and its episodes as pictures](docs/screenshots/show.jpg) |
| ![The player, with next episode selected](docs/screenshots/player.jpg) | ![Sports, with a match of a followed team](docs/screenshots/sports.jpg) |

Channels, programmes and most titles are invented. The video is [Big Buck Bunny](https://peach.blender.org), and the
films with real posters are [Blender open movies](https://studio.blender.org/films), © Blender Foundation, under
Creative Commons Attribution licenses. [THIRD_PARTY.md](THIRD_PARTY.md) credits each one.

## Features

- Xtream, M3U and Stalker/MAG portals; sign in on the TV, or from your phone with a QR code
- Profiles, each with its own favorites, countries, teams and sources, a PIN if you like, and kids profiles
- Live TV you can pause, with numbered favorites, a channel list in the player, back to the last channel, and a choice
  of language and subtitles
- A guide you can search, with reminders and extra XMLTV guides, and catch-up for recorded programmes
- Movies and shows with resume, next episode, audio and subtitles
- Sports: what's live and when, on which channels, with your teams first
- A picture that fits your TV, its refresh rate matched, AC-3, DTS and more on any TV, and a sleep timer
- Updates from its releases, offered on Home and checked before they install

[Everything Zapitch does](docs/features.md)

## Privacy

Your login is encrypted with a key in the device's keystore and excluded from backups. On a Mac it's in the Keychain,
except while the app updates itself: it's then in a file only your user can read, until the new version opens. Stream
links from an M3U playlist can contain a login too; they're kept unencrypted in the app's private database, which other
apps can't read. Setting up a Mac from your TV sends your logins and profiles straight from one to the other, encrypted,
and only once you've said on the TV that both show the same number. Zapitch has no analytics. It talks only to your
provider, the servers it redirects to, the hosts of channel logos, and GitHub, once a day, to look for a new release.
That check sends nothing about you, and Settings, About turns it off. Many providers offer only HTTP, which lets the
network you're on see your login.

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

Zapitch looks for a new release once a day and offers it on Home: choose **Update**, allow Zapitch to install apps the
first time the TV asks, and confirm. It checks that the download is the published file, signed with the release key,
before the TV installs it. You can also install the newer release the same way as the first time. If you build it yourself, get the new code and repeat step 3 **on the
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

## Install on a Mac

The Mac app needs a Mac with Apple silicon and macOS 14 or newer. It's newer than the TV app and does less: live TV
with what's on now, movies, shows and your library, without the full guide or sports yet.

1. Download `Zapitch-…-mac.zip` from the [latest release](https://github.com/asndiallo/zapitch/releases/latest), open
   it, and move Zapitch to Applications.
2. Open it. Apple hasn't checked it, which needs a paid membership, so macOS refuses the first time: open
   **System Settings → Privacy & Security** and choose **Open Anyway** next to Zapitch.

It looks for a new release once a day, never while something plays, and offers it; **Zapitch → Check for Updates…**
looks now. It installs only a release signed with the project's key, and you stay signed in.

## Develop

Builds for trying things out: `./gradlew :tv:installDebug`. Checks:

    ./gradlew ktlintCheck jvmTest :tv:lintDebug
    ./gradlew :tv:connectedDebugAndroidTest   # needs an Android TV device or emulator; resets app data
    ./gradlew macosArm64Test                  # the shared code on macOS; needs Xcode
    cd mac && xcodegen && open Zapitch.xcodeproj   # the Mac app, a work in progress; needs XcodeGen

See [CHANGELOG.md](CHANGELOG.md), [docs/architecture.md](docs/architecture.md) and [CONTRIBUTING.md](CONTRIBUTING.md).
Report security problems as described in [SECURITY.md](SECURITY.md).

## License

[GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). You may use, study, change and share Zapitch. If
you distribute it, changed or not, you must pass on the source under the same license. It comes with no warranty.
[THIRD_PARTY.md](THIRD_PARTY.md) lists what others made.

The license covers the code, not the name: please give a changed version another name and icon.
