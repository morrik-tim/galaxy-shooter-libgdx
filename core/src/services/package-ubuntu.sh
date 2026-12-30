#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
version=$(tr -d '[:space:]' < assets/com/mrtGames/res/version.txt)
[[ $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ && $(dpkg --print-architecture) == amd64 ]]
out=core/src/services/build/distributions
pkg=galaxy-shooter-lab
title="Galaxy Shooter Lab"
archive="Galaxy-Shooter-$version-Linux-x64.tar.gz"
stage=$(mktemp -d)
chmod 755 "$stage"
install -d "$stage"/{DEBIAN,usr/bin,usr/share/applications,opt/"$pkg"}
tar -xzf "$out/$archive" --strip-components=1 -C "$stage/opt/$pkg"
ln -s "/opt/$pkg/GalaxyShooter" "$stage/usr/bin/$pkg"
for size in 16 32 48; do
  install -Dm644 "assets/com/mrtGames/res/img/logo-$size.png" \
    "$stage/usr/share/icons/hicolor/${size}x$size/apps/$pkg.png"
done
cat > "$stage/usr/share/applications/$pkg.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=$title
Comment=Arcade space shooter
Comment[ru]=Аркадный космический шутер
Exec=/usr/bin/$pkg
Icon=$pkg
Terminal=false
Categories=Game;ArcadeGame;
EOF
cat > "$stage/DEBIAN/control" <<EOF
Package: $pkg
Version: $version-1
Architecture: amd64
Maintainer: MRT Games <morrik-tim@users.noreply.github.com>
Section: games
Priority: optional
Installed-Size: $(du -sk "$stage" | cut -f1)
Depends: libc6, libstdc++6, libgcc-s1, libgl1, libx11-6, libxext6, libxi6, libxrender1, libxtst6, libxrandr2, libxcursor1, libxinerama1, libxxf86vm1, libxkbcommon0, libfontconfig1, libfreetype6, libasound2t64 | libasound2, libpulse0, zlib1g
Recommends: xwayland, fonts-dejavu-core
Description: $title with bundled Java 17
 Endless arcade space battles with ship evolution and upgrades.
EOF
cd "$out"
deb="${pkg}_${version}-1_amd64.deb"
dpkg-deb --root-owner-group --build "$stage" "$deb"
sha256sum "$deb" > "$deb.sha256"
