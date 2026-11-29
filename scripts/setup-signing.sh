#!/bin/sh
# One-time setup for maintainers: create the release signing key and store it as GitHub Actions secrets.
# Android only installs updates signed with the SAME key, so keep the key safe (back it up in a password manager).
# Needs: openssl, gh (logged in, with admin rights on the repo). Run from the repo root.
set -e

dir="${SIGNING_DIR:-$HOME/.config/projectivy-url-video}"
alias_name="projectivy-url-video"

mkdir -p "$dir"
chmod 700 "$dir"
umask 077

if [ -f "$dir/release.p12" ]; then
  echo "Key already exists in $dir, reusing it."
else
  openssl rand -hex 24 > "$dir/keystore-password.txt"
  openssl req -x509 -newkey rsa:4096 -nodes -days 10950 \
    -subj "/CN=$alias_name" -keyout "$dir/key.pem" -out "$dir/cert.pem" 2>/dev/null
  openssl pkcs12 -export -name "$alias_name" \
    -in "$dir/cert.pem" -inkey "$dir/key.pem" \
    -certpbe PBE-SHA1-3DES -keypbe PBE-SHA1-3DES -macalg sha1 \
    -passout "file:$dir/keystore-password.txt" -out "$dir/release.p12"
  rm -f "$dir/key.pem"
  echo "Created $dir/release.p12"
fi

base64 < "$dir/release.p12" | tr -d '\n' | gh secret set RELEASE_KEYSTORE_BASE64
gh secret set RELEASE_KEYSTORE_PASSWORD < "$dir/keystore-password.txt"
printf '%s' "$alias_name" | gh secret set RELEASE_KEY_ALIAS

echo "Secrets set. Back up $dir/release.p12 and $dir/keystore-password.txt in your password manager."
