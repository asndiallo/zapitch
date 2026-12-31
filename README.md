# Zapitch

A fast, full-featured IPTV player for Android TV and Mac, with more platforms to come. Each app is made for its device:
the remote on a TV, the keyboard and mouse on a Mac.

> [!IMPORTANT]
> Zapitch is only a player. It comes with no channels: you sign in to your own provider, and you are responsible for
> having the right to watch what it offers.

| | Android TV | Mac |
|---|---|---|
| **Needs** | Android TV or Google TV, Android 8 or newer | Apple silicon, macOS 14 or newer |
| **Get it** | [Latest release](https://github.com/asndiallo/zapitch/releases/latest), the `.apk` | [Latest release](https://github.com/asndiallo/zapitch/releases/latest), the `-mac.zip` |
| **Install** | [On your TV](#install-on-your-tv) | [On a Mac](#install-on-a-mac) |
| **Update** | [Offered on Home](#update) | [Offered by the app](#update-the-mac-app) |
| **Help** | [If it doesn't work](#if-it-doesnt-work) | [Keyboard shortcuts](docs/features.md#mac-keyboard-shortcuts) |

**More:** [Screenshots](#screenshots) · [Features](#features) · [Back up](#back-up-and-restore) ·
[Privacy](#privacy) · [Develop](#develop) · [License](#license)

## Screenshots

The TV app:

| | |
|---|---|
| ![Home, with the movie in focus shown large over a picture from it, and below it what to continue, with the time left](docs/screenshots/home.jpg) | ![Live TV, with a channel still playing beside the list, and what's on the channel in focus now and next](docs/screenshots/live.jpg) |
| ![The guide, a grid of channels and times with a line at now, and the days it reaches](docs/screenshots/guide.jpg) | ![A live channel being watched behind live: its favorite number, what's on, a line with what's kept and what's live, buttons to go back, play, return to live, its channel list, a star and More, and the favorites below](docs/screenshots/live-player.jpg) |
| ![Movies, in rows of posters, with the one in focus shown large over a picture from it](docs/screenshots/movies.jpg) | ![A show over a still from it, with where to resume and its episodes as pictures](docs/screenshots/show.jpg) |
| ![The player, with next episode selected](docs/screenshots/player.jpg) | ![Sports, with a match of a followed team](docs/screenshots/sports.jpg) |

Channels, programmes and most titles are invented. The video is [Big Buck Bunny](https://peach.blender.org), and the
films with real posters are [Blender open movies](https://studio.blender.org/films), © Blender Foundation, under
Creative Commons Attribution licenses. [THIRD_PARTY.md](THIRD_PARTY.md) credits each one.

## Features

| | Android TV | Mac |
|---|:---:|:---:|
| Xtream, M3U and Stalker/MAG portals | ✓ | ✓ |
| Profiles with their own favorites, countries and sources, a PIN if you like, and kids profiles | ✓ | ✓ |
| Live TV that plays on while you browse, with what's on now, numbered favorites, and back to the last channel | ✓ | ✓ |
| Movies and shows with resume, next episode, audio and subtitles | ✓ | ✓ |
| My list and history | ✓ | ✓ |
| A Home with what to continue, your list and your channels | ✓ | ✓ |
| A picture that's whole, fills the screen or is stretched | ✓ | ✓ |
| Updates from its releases, checked before they install | ✓ | ✓ |
| Logins, profiles, favorites and history kept the same on your TV and your Mac | ✓ | ✓ |
| An encrypted backup of everything, restored on any TV or Mac | ✓ | ✓ |
| Backups that make themselves, into a folder you choose | | ✓ |
| A removed profile brought back, for 30 days | ✓ | ✓ |
| Sign in from your phone with a QR code | ✓ | |
| Pause live TV and go back in it | ✓ | ✓ |
| Films and shows faster or slower | ✓ | ✓ |
| Channels, movies and shows found despite typos and missing accents, and movies and shows by genre | ✓ | ✓ |
| The full guide, with a search, reminders and extra XMLTV guides | ✓ | |
| Catch-up for recorded programmes | ✓ | |
| Sports: what's live and when, on which channels, with your teams first | ✓ | |
| Refresh rate matched, AC-3 and DTS on any TV, and a sleep timer | ✓ | |
| Keyboard shortcuts | | ✓ |

[Everything Zapitch does](docs/features.md)

## Install on your TV

> [!NOTE]
> Apple TV, Roku, Fire TV's newer Vega OS, and Samsung and LG TVs can't run it. There's no store version yet, so you
> install an APK.

### Without a computer

1. Open the [latest release](https://github.com/asndiallo/zapitch/releases/latest) on your phone and download the APK.
2. Send it to the TV with a file-sending app or a USB drive.
3. Open it there with a file manager, and allow that app to install apps when the TV asks.
4. Open **Zapitch** from the TV's apps and sign in, on the TV or with the QR code.

### With a computer

1. Install Android's [platform tools](https://developer.android.com/tools/releases/platform-tools), which include `adb`,
   and download the APK of the [latest release](https://github.com/asndiallo/zapitch/releases/latest).
2. On the TV, open **Settings → System** (or **Device Preferences**) **→ About**, and press OK on **Build** seven times,
   until it says you're a developer. Names differ a little between brands.
3. Go back one step, open **Developer options**, and turn on **USB debugging** or **ADB debugging**.
4. Find the TV's address under **Settings → Network & internet**, in your network's details. It looks like
   `192.168.1.50`.
5. On the computer, with your TV's address and the path of the APK:

   ```sh
   adb connect 192.168.1.50:5555
   adb -s 192.168.1.50:5555 install -r path/to/zapitch.apk
   ```

   The first time, the TV asks whether to allow the computer. Choose **Always allow**, then run the last command again.
6. Open **Zapitch** from the TV's apps and sign in, on the TV or with the QR code,
   [sync with your Mac](#sync-your-tv-and-your-mac), or [restore a backup](#back-up-and-restore).
7. Turn debugging off again, since it lets other devices on your network ask for control of the TV.

<details>
<summary><strong>Your TV has Wireless debugging instead</strong></summary>

Open it, choose **Pair device with pairing code**, and use the addresses it shows. The pairing address and the one for
connecting have different ports:

```sh
adb pair 192.168.1.50:37123
adb connect 192.168.1.50:41567
```

</details>

<details>
<summary><strong>Check the download</strong></summary>

Compare the checksum next to the APK in the release with:

```sh
shasum -a 256 path/to/zapitch.apk
```

</details>

<details>
<summary><strong>Build it yourself</strong></summary>

1. Install [JDK 21](https://adoptium.net) and the [Android SDK](https://developer.android.com/studio). If the build
   can't
   find the SDK, set `ANDROID_HOME` to its folder.
2. Get the code, with `git clone` or **Code → Download ZIP** on GitHub, and open a terminal in its folder.
3. Build it, then follow the steps above with `tv/build/outputs/apk/release/tv-release.apk`:

   ```sh
   ./gradlew :tv:assembleRelease
   ```

To update, get the new code and do the same **on the same computer**.

</details>

### Update

Zapitch looks for a new release once a day and offers it on Home:

1. Choose **Update**.
2. Allow Zapitch to install apps, the first time the TV asks.
3. Confirm.

It checks that the download is the published file, signed with the release key, before the TV installs it. You can also
install the newer release the same way as the first time. You stay signed in, and keep favorites and history.

> [!WARNING]
> A TV refuses to switch between a release and a build of your own, or between builds of two computers, as each is
> signed
> with a different key (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`). You'd have to remove the app first, which erases its
> data, so [make a backup](#back-up-and-restore) before.

To remove it, use the TV's settings, as for any other app.

### If it doesn't work

| Problem | Try |
|---|---|
| `failed to connect` or it hangs | Check that debugging is on, the address is right, and both are on the same network, not a guest one |
| `unauthorized` | Accept the question on the TV. If it doesn't appear, turn debugging off and on |
| `more than one device` | Keep `-s` and the TV's address in the command |
| `INSUFFICIENT_STORAGE` | Remove apps you don't use |
| Not in the TV's apps | Look under **Settings → Apps**, or restart the TV |

## Install on a Mac

1. Download `Zapitch-…-mac.zip` from the [latest release](https://github.com/asndiallo/zapitch/releases/latest), open
   it, and move Zapitch to Applications.
2. Open it. Apple hasn't checked it, which needs a paid membership, so macOS refuses the first time.
3. Open **System Settings → Privacy & Security** and choose **Open Anyway** next to Zapitch.
4. Sign in, [sync with your TV](#sync-your-tv-and-your-mac), or [restore a backup](#back-up-and-restore).

### Update the Mac app

It looks for a new release once a day, never while something plays, and offers it. **Zapitch → Check for Updates…**
looks
now. It installs only a release signed with the project's key, and you stay signed in.

## Sync your TV and your Mac

Logins, profiles, favorites, history and choices stay the same on both, while Zapitch is open on them.

1. On the TV, choose **Sync with your Mac**, in **Settings → Other devices** or beside **Sign in** on a new TV.
2. On the Mac, choose **Sync with Your TV**, at the bottom of the side bar or beside **Sign in** on a new Mac. Allow
   Zapitch to find devices on your network if macOS asks, then pick your TV.
3. Check that both show the same number, and say so on each.

From then on it's automatic, and **File → Sync Now** on the Mac doesn't wait. Both need to be on the same network, with
the same version of Zapitch. If yours keeps devices from finding each other, as guest networks do, they can't sync.

To keep several TVs the same, pair each with the Mac: they get each other's changes through it.

> [!WARNING]
> A profile or a source you remove on one goes from the others too. To keep it on the others, stop syncing first. You can
> bring a profile back for 30 days, in **Settings → Profiles** on a TV or **File → Bring Back a Profile** on a Mac. For a
> source, only a [backup](#back-up-and-restore) does.

## Back up and restore

A backup is an encrypted file with your logins, profiles, favorites, history and choices. One made on a TV also works on
a Mac, and the other way round.

| | Android TV | Mac |
|---|---|---|
| **Make one** | **Settings → Other devices → Make a backup**. Write down the recovery code, then scan the QR code to save the file with your phone | **File → Make a Backup…**. Write down the recovery code, then save the file |
| **Restore it** | **Restore a backup**, in the same place, or beside **Sign in** on a new TV. Your phone sends the file | **File → Restore a Backup…**, or beside **Sign in** on a new Mac |

A Mac can also back up by itself while Zapitch is open, with **File → Automatic Backups…**: every hour, day or week, into
a folder you choose, such as one in iCloud Drive. What your synced TV has is in them too.

You choose which profiles to bring back, and the others stay as they are. On a new device, restore instead of signing in
first, or you'll have two profiles.

> [!IMPORTANT]
> Nothing opens a backup without its recovery code. The code of one you make yourself is shown only once. Automatic ones
> share a code, which you can see again on that Mac: write it down, as you'd need it without the Mac.

## Privacy

Zapitch has no analytics.

| | |
|---|---|
| **It talks to** | Your provider, the servers it redirects to, the hosts of pictures, and GitHub, once a day, to look for a new release |
| **The update check** | Sends nothing about you. On the TV, **Settings → About** turns it off |
| **Your login, on the TV** | Encrypted with a key in the device's keystore, and left out of Android's own backups |
| **Your login, on a Mac** | In the Keychain. While the app updates itself, in a file only your user can read, until the app next opens |
| **A backup** | Holds your logins, encrypted with its recovery code. The code is nowhere but on your screen, or for automatic backups, in the Mac's Keychain |
| **A removed profile** | Kept on each device for 30 days, so you can bring it back, then erased |
| **Syncing your TV and your Mac** | Goes straight from one to the other, encrypted, and only once you've said on both that they show the same number. The TV answers only while Zapitch is open on it |

> [!CAUTION]
> Many providers offer only HTTP, which lets the network you're on see your login. Stream links from an M3U playlist can
> contain a login too: they're kept unencrypted in the app's private database, which other apps can't read on a TV.

## Develop

| To | Run |
|---|---|
| Try the TV app | `./gradlew :tv:installDebug` |
| Check style, tests and lint | `./gradlew ktlintCheck jvmTest :tv:lintDebug` |
| Test on a TV or an emulator, which **resets the app's data** | `./gradlew :tv:connectedDebugAndroidTest` |
| Test the shared code on macOS, with Xcode | `./gradlew macosArm64Test` |
| Open the Mac app, with Xcode and XcodeGen | `cd mac && xcodegen && open Zapitch.xcodeproj` |

| Read | For |
|---|---|
| [CONTRIBUTING.md](CONTRIBUTING.md) | How to propose a change |
| [docs/architecture.md](docs/architecture.md) | How the code is laid out, and why |
| [CHANGELOG.md](CHANGELOG.md) | What changed in each release |
| [SECURITY.md](SECURITY.md) | Reporting a security problem |

## License

[GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). You may use, study, change and share Zapitch. If
you distribute it, changed or not, you must pass on the source under the same license. It comes with no warranty.
[THIRD_PARTY.md](THIRD_PARTY.md) lists what others made.

The license covers the code, not the name: please give a changed version another name and icon.
