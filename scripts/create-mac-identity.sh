#!/bin/sh
# Makes the certificate the Mac app's releases are signed with, once:
#   scripts/create-mac-identity.sh <path of the PKCS12 file to write>
# Its password goes in the Keychain item "zapitch-mac-identity", where scripts/build-mac-release.sh finds it.
#
# It's self-signed: Apple's Developer ID needs a paid membership. It's still enough for macOS to see that each release
# comes from the same place, so a new version can read the login the last one saved, and Sparkle accepts it as an
# update. Keep the file and its password as safe as Android's release key: copies signed with it can't be updated by a
# release signed with another.
set -eu
# The key is readable by its owner only.
umask 077
out=${1:?Give the path of the file to write.}
fail() {
    echo "$1" >&2
    exit 1
}
[ ! -e "$out" ] || fail "$out already exists."
if security find-generic-password -s zapitch-mac-identity > /dev/null 2>&1; then
    fail "The Keychain already has a password for zapitch-mac-identity."
fi
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
cat > "$work/certificate.cnf" <<'CNF'
[req]
distinguished_name = name
x509_extensions = signing
prompt = no
[name]
CN = Zapitch
[signing]
basicConstraints = critical, CA:false
keyUsage = critical, digitalSignature
extendedKeyUsage = critical, codeSigning
CNF
# macOS's own OpenSSL, whose PKCS12 files the Keychain can read. Thirty years, so it outlives the app.
/usr/bin/openssl req -x509 -newkey rsa:3072 -nodes -days 10950 -config "$work/certificate.cnf" \
    -keyout "$work/key.pem" -out "$work/certificate.pem" 2> /dev/null
password=$(/usr/bin/openssl rand -base64 32)
ZAPITCH_PASSWORD=$password /usr/bin/openssl pkcs12 -export -name Zapitch -inkey "$work/key.pem" \
    -in "$work/certificate.pem" -out "$out" -passout env:ZAPITCH_PASSWORD
security add-generic-password -s zapitch-mac-identity -a zapitch -w "$password"
echo "Wrote $out. Its SHA-256 fingerprint, which the release notes give:"
/usr/bin/openssl x509 -in "$work/certificate.pem" -noout -fingerprint -sha256
