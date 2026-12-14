# Contributing

## Before you start

Open an issue first for anything larger than a fix.

On your first pull request, accept the [contributor agreement](CLA.md) in a comment, with the sentence it gives. It lets
the maintainer also offer Zapitch under other terms, such as in app stores whose rules conflict with the GPL. Your work
stays yours, and stays available under the GPL. Pull requests with code can't be merged without it. Bug reports and ideas
need no agreement.

## How

- Use [Conventional Commits](https://www.conventionalcommits.org).
- Warnings are errors. Run the checks in the README before committing.
- Every behavior change needs a test. Every TV screen must be fully usable with a remote, and every Mac
  screen with the keyboard.
- Put the TV app's user-facing text in `strings.xml`.
- Never commit, log or put in a test a real provider address or login.
- Add user-visible changes to `[Unreleased]` in `CHANGELOG.md`, in words a user would understand.
- Add a new feature to [docs/features.md](docs/features.md), and to the README's short list only if it's among the
  main reasons to use Zapitch.
- A pull request must pass two checks. `verify` waits for the checks, lint and build, a scan of the whole history for
  secrets, and an audit of the workflows. `Connected tests` runs the tests on an Android TV emulator, and passes at once
  when only docs change; a failed run keeps its report for a week. Pin new actions to a full commit SHA, with the
  version in a comment.
- After changing Media3's version, run `scripts/build-ffmpeg-decoder.sh` to rebuild the FFmpeg decoder that matches it.
- After changing `BackupFile`, in Kotlin or in Swift, run `scripts/check-backup-format.sh`. Backups people have kept must
  always open, so a new format needs a new version byte.
- After changing how streams open or close, change channels quickly with `scripts/demo-provider.py --live-ts
  --one-connection`, which refuses a stream while another is open, as most providers do, and logs each refusal.

## Screenshots

The README's screenshots show what the app looks like now, so a change to a screen they show comes with new ones. Take
them from a release build on the emulator, at 1280×720. Show only invented content, or work its makers let anyone show
with credit (CC BY or public domain), credited in `THIRD_PARTY.md`. Never a real channel, its logo or its programmes,
and nothing from a real provider:

1. Download [Big Buck Bunny](https://peach.blender.org) as an MP4. It's the video every screenshot shows.
2. Run `scripts/demo-provider.py path/to/video.mp4`, a made-up Xtream provider on this computer. Its channel times and
   events follow the clock, so take all the screenshots in one sitting.
3. On the emulator, sign in with Xtream, the server address `http://10.0.2.2:8765` and any username and password, and
   choose Done to show everything.
4. Set up what the screenshots show:
   - In Sports, open Northgate – Vale United and follow Northgate.
   - In Live TV, US, News, watch Harbor News and Daybreak 24 and star them, then watch Capital Desk.
   - Watch a little of the film Sintel and of Winter Signal S1 E1.
5. Take each screenshot with `adb exec-out screencap -p > shot.png`, and resize it to 1280×720 before saving it as JPEG
   in `docs/screenshots`. Each screenshot's caption in the README says what to show.

The demo provider's films include the [Blender open movies](https://studio.blender.org/films), with their real posters,
backdrops (`backdrop-<name>.jpg`, 1280×720) and episode stills (`still-<show>-<number>.jpg`, 480×270) in
`scripts/demo/open-movies`. A film without a backdrop shows its poster instead, which the demo keeps for Spring and Sprite
Fright. A new picture needs a source that states its license, such as its page on Wikimedia Commons, and a line in
`THIRD_PARTY.md`. Prefer CC BY to share-alike licenses, which would bind the resized copy. The invented logos and posters are drawn on a Mac, after changing the invented titles or
channels in `scripts/demo-provider.py`:

    rm -r scripts/demo/art
    scripts/demo-provider.py --art | swift scripts/demo/draw-art.swift scripts/demo/art

## Versions

Only a release changes `versionName`: a fix raises the last number and features the middle one, however many there are.
Increase `versionCode` for every build that goes on a TV, because Android refuses an update whose number isn't higher.
About shows both.

## Releasing

1. In a pull request, rename `[Unreleased]` to the version and date, add an empty `[Unreleased]` above it, set the same
   `versionName` in `tv/build.gradle.kts` and increase `versionCode`.
2. Once it's merged, run `scripts/build-release.sh` on `main`. It needs the release key, which only the maintainer has,
   and it never leaves their computer.
   Then run `scripts/build-mac-release.sh` on the same commit, for the Mac app. It needs the Mac release certificate
   and Sparkle's private key, which only the maintainer has (see below). Every release needs it: the Mac apps read
   the latest release's appcast, and a release without one would leave them without updates.
3. Install that APK over the previous release on a TV and try it, and the Mac app over the previous one on a Mac. Once published, every TV running a release offers
   it within a day, so this is the last chance to stop it. Its `versionCode` must be higher than any build installed
   on a TV, or the TVs that have that build will refuse it.
4. Run `scripts/publish-release.sh --dry-run` to read the release notes, then `scripts/publish-release.sh`. It checks
   that the APK was built from `main` as it is on GitHub, tags that commit `v` and the version with an annotated tag,
   and publishes a GitHub release with the APK, its checksum and the changelog's section as notes. Git signs the tag
   too when `tag.gpgSign` is set. The release carries the Mac app's zip and its checksum too, and `appcast.xml`,
   which the Mac apps read to offer the update; the notes say how to install it. It refuses to publish without a
   Mac build of the same commit. If it stops on the way, run it again: it goes on from what GitHub already has, and
   publishes only once every file is there, whole. `scripts/check-publish.sh` tests that without publishing anything.

The Mac app is signed with a self-signed certificate rather than Apple's Developer ID, which needs a paid membership.
Each release must be signed with the same one, so macOS lets the new version read the login the last one saved, and
the same Sparkle key, or the Mac apps refuse the update. Make both once and keep them as safe as the APK's key:

1. `scripts/create-mac-identity.sh <path>.p12` writes the certificate, and puts its password in the Keychain.
   `scripts/build-mac-release.sh` reads it from `ZAPITCH_MAC_IDENTITY`.
2. Build the Mac app once, then run Sparkle's `generate_keys`, which Xcode downloaded into
   `~/Library/Developer/Xcode/DerivedData/Zapitch-*/SourcePackages/artifacts/sparkle/Sparkle/bin`. It keeps the private
   key in the Keychain; `generate_keys -x <file>` makes a copy to back up. Put the public key it prints in
   `SUPublicEDKey` in `mac/project.yml` and commit it.

Release tags can't be moved or deleted, and a published release's files can't be replaced.
