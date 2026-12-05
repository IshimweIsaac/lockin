#!/bin/sh
# Builds a signed release and puts it live on lockin.isaacishimwe.com.
# Needs LOCKIN_KEYSTORE and LOCKIN_KEYSTORE_PASS (the release key is never in this repo),
# and wrangler logged in to the Cloudflare account that owns isaacishimwe.com.
set -e
cd "$(dirname "$0")"
./test.sh
./build.sh release
VERSION=$(sed -n 's/^VERSION_NAME=//p' build.sh)
SIZE="$(( $(stat -c %s build/lockin.apk) / 1024 )) KB"
SHA=$(sha256sum build/lockin.apk | cut -d' ' -f1)
rm -rf site/dist && mkdir -p site/dist
cp site/src/* site/src/_headers site/dist/ 2>/dev/null || true
cp build/lockin.apk site/dist/lockin.apk
sed -i "s/{{VERSION}}/$VERSION/; s/{{SIZE}}/$SIZE/; s/{{SHA256}}/$SHA/" site/dist/index.html
echo "$SHA  lockin-$VERSION.apk" > site/dist/lockin.apk.sha256
cd site && npx -y wrangler@4.165.0 deploy
echo "Live: https://lockin.isaacishimwe.com  (v$VERSION, $SHA)"
