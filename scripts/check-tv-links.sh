#!/bin/sh
# Fails unless the Mac app's code can copy from, pair with and sync with the code the TV runs. Run it after changing
# TvLink.swift or SyncLink.swift, or what they match in the pairing module. It needs a Mac.
set -eu
cd "$(dirname "$0")/.."

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cat > "$work/main.swift" <<'SWIFT'
import Foundation

setvbuf(stdout, nil, _IOLBF, 0)
let arguments = CommandLine.arguments
switch arguments[1] {
case "copy":
    let link = try await TvLink.open(arguments[2], for: .copy)
    print(link.code)
    print(try await link.receive())
case "pair":
    let link = try await TvLink.open(arguments[2], for: .pair)
    print(link.code)
    let (tv, key) = try await link.pair(as: TvLink.Who(id: arguments[3], name: arguments[4]))
    print(tv.id, tv.name)
    print(key.base64EncodedString())
default:
    let key = Data(base64Encoded: arguments[4])!
    var link = try await SyncLink(arguments[2], me: arguments[3], paired: key)
    print(try await link.say("été"))
    print(try await link.say(String(repeating: "x", count: 3_000_000)))
    do { _ = try await link.say("newer") } catch { print(error) }
    do { _ = try await SyncLink(arguments[2], me: arguments[3], paired: Data(count: 32)) } catch { print(error) }
}
SWIFT
xcrun swiftc -swift-version 6 -o "$work/guest" "$work/main.swift" \
    mac/Zapitch/Copy/TvLink.swift mac/Zapitch/Copy/TvRequest.swift mac/Zapitch/Sync/SyncLink.swift
ZAPITCH_SWIFT_GUEST="$work/guest" ./gradlew :pairing:jvmTest --tests '*SwiftGuestTest*' --rerun -q
echo "The Mac and the TV understand each other."
