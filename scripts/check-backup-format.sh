#!/bin/sh
# Fails unless the Mac app's code makes, and opens, the backup that the TV's tests keep. Run it after changing either
# BackupFile.swift or BackupFile.kt. It needs a Mac. With --print, shows the file the Mac's code makes instead.
set -eu
cd "$(dirname "$0")/.."

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cat > "$work/main.swift" <<'SWIFT'
import Foundation

let code = "0123456789ABCDEFGHJK"
let text = #"{"name":"Été"}"#
let made = BackupFile.seal(text, code: code, salt: Data(0..<16), nonce: Data(16..<28))
if CommandLine.arguments.contains("--print") {
    print(made.base64EncodedString())
    exit(0)
}
let kept = try String(contentsOfFile: CommandLine.arguments[1], encoding: .utf8)
    .trimmingCharacters(in: .whitespacesAndNewlines)
precondition(made.base64EncodedString() == kept, "makes a different file")
precondition(try! BackupFile.open(made, code: code) == text, "doesn't open its own")
precondition((try? BackupFile.open(made, code: "0000")) == nil, "opens with any code")
precondition(try! BackupFile.open(BackupFile.seal(text, code: code), code: code) == text, "random salt")
print("The Mac and the TV make the same backups.")
SWIFT
xcrun swiftc -swift-version 6 -o "$work/check" "$work/main.swift" mac/Zapitch/Backup/BackupFile.swift
"$work/check" "${1:-pairing/src/jvmTest/resources/backup-1.txt}"
