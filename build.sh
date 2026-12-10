#!/usr/bin/env bash
# Builds LegacyShapes-<version>.jar: one jar for Paper and Velocity (Java 21+).
# Compiles against a Paper server folder that has been started once (it unpacks its libraries there)
# and a Velocity jar: PAPER=... VELOCITY=... JDK=... override the defaults below.
# Only the APIs are needed at compile time; the Minecraft classes are reached by reflection at runtime.
set -euo pipefail
cd "$(dirname "$0")"
VERSION=1.4.0
JDK=${JDK:-/c/we/jdk-25.0.4.1+1/bin}
PAPER=${PAPER:-/c/we/s2test}
VELOCITY=${VELOCITY:-/c/we/stage-proxy-bot/velocity.jar}
SEP=":"; case "$(uname -s)" in MINGW*|MSYS*|CYGWIN*) SEP=";";; esac
w() { if command -v cygpath >/dev/null; then cygpath -w "$1"; else echo "$1"; fi; }
BSTATS="lib/bstats-bukkit-3.2.1.jar lib/bstats-base-3.2.1.jar"      # bStats (MIT), shaded and relocated below
rm -rf out && mkdir -p out/classes
# every library jar (paper-api, adventure, ...) and Velocity through an argfile: too long for a command line
{
  printf -- '-cp\n"'
  { find "$PAPER/libraries" -name '*.jar'; echo "$VELOCITY"; for j in $BSTATS; do echo "$j"; done; } | while read -r j; do w "$j"; done \
    | sed 's/\\/\\\\/g' | paste -sd "$SEP" | tr -d '\n'
  printf '"\n'
} > out/cp.txt
find src -name '*.java' > out/sources.txt
"$JDK/javac" --release 21 -proc:none -d out/classes @out/cp.txt @out/sources.txt
mkdir -p out/bstats out/classes/com/melocet/legacyshapes/libs
for j in $BSTATS; do (cd out/bstats && "$JDK/jar" -xf "../../$j"); done
cp -r out/bstats/org/bstats out/classes/com/melocet/legacyshapes/libs/bstats
python tools/relocate.py out/classes org/bstats/ com/melocet/legacyshapes/libs/bstats/
for f in res/*; do sed "s/\${version}/$VERSION/g" "$f" > "out/classes/$(basename "$f")"; done
cp LICENSE out/classes/
"$JDK/jar" --create --file "LegacyShapes-$VERSION.jar" -C out/classes .
echo "built LegacyShapes-$VERSION.jar"
