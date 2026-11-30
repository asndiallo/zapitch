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
- Every behavior change needs a test. Every screen must be fully usable with a remote.
- Put user-facing text in `strings.xml`.
- Never commit, log or put in a test a real provider address or login.
- Add user-visible changes to `[Unreleased]` in `CHANGELOG.md`, in words a user would understand.

## Versions

Only a release changes `versionName`: a fix raises the last number and features the middle one, however many there are.
Increase `versionCode` for every build that goes on a TV, because Android refuses an update whose number isn't higher.
About shows both.

## Releasing

1. In a pull request, rename `[Unreleased]` to the version and date, add an empty `[Unreleased]` above it, set the same
   `versionName` in `tv/build.gradle.kts` and increase `versionCode`.
2. Once it's merged, run `scripts/build-release.sh` on `main`. It needs the release key, which only the maintainer has.
3. Install that APK over the previous release on a TV and try it.
4. Tag the commit `v` and the version, and publish a GitHub release with the APK and its checksum.
