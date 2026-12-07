#!/bin/bash
# One-time: create the Pegel release keystore and keep its password only in the macOS Keychain.
# Back up ~/.config/pegel/release.jks: losing it means users must uninstall to update.
set -euo pipefail

KS="$HOME/.config/pegel/release.jks"
if [ -e "$KS" ]; then
    echo "$KS exists, not touching it" >&2
    exit 1
fi
mkdir -p "$(dirname "$KS")"
chmod 700 "$(dirname "$KS")"
PW="$(openssl rand -base64 30 | tr -d '/+=' | cut -c1-32)"
security add-generic-password -a pegel -s pegel-release-keystore -w "$PW" -U
JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@21}"
# password via the environment, never on a command line
export PW
"$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KS" -storetype PKCS12 -storepass:env PW \
    -alias pegel -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Pegel, O=fishingpvalues"
chmod 600 "$KS"
"$JAVA_HOME/bin/keytool" -list -v -keystore "$KS" -storepass:env PW | grep -m1 'SHA256'
unset PW
