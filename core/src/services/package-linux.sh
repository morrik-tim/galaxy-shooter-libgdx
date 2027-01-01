#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../../.."
version=$(tr -d '[:space:]' < assets/com/mrtGames/res/version.txt)
name="Galaxy-Shooter-$version-Linux-x64"
[[ $(uname -sm) == 'Linux x86_64' ]]
bash gradlew :lwjgl3:installDist -PbuildChannel=experimental
out=core/src/services/build/distributions
mkdir -p "$out"
stage=$(mktemp -d)
mkdir -p "$stage/$name/lib"
for jar in core/src/services/build/install/lwjgl3/lib/*.jar; do
  case "$jar" in
    *-natives-linux.jar|*-natives-desktop.jar) ;;
    *-natives-*) continue ;;
  esac
  cp "$jar" "$stage/$name/lib/"
done
compgen -G "$stage/$name/lib/lwjgl-glfw-*-natives-linux.jar" >/dev/null
install -m 755 core/src/services/linux/GalaxyShooter "$stage/$name/"
"$JAVA_HOME/bin/jlink" --add-modules java.se,jdk.unsupported,jdk.crypto.ec \
  --strip-debug --no-header-files --no-man-pages --output "$stage/$name/runtime"
tar -C "$stage" -czf "$out/$name.tar.gz" "$name"
cd "$out"
sha256sum "$name.tar.gz" > "$name.sha256"
