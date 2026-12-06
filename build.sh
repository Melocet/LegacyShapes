#!/usr/bin/env bash
# Builds LegacyShapes-<version>.jar against the local Paper copy (C:\we\s2test). Only the Bukkit API
# is needed at compile time; the Minecraft classes are reached by reflection at runtime.
set -euo pipefail
cd "$(dirname "$0")"
JDK=/c/we/jdk-25.0.4.1+1/bin
VERSION=$(grep -m1 '^version:' res/plugin.yml | sed "s/version: *'\(.*\)'/\1/")
rm -rf out && mkdir -p out/classes
# every library jar (paper-api, adventure, annotations...) through an argfile: too long for a command line
{
  printf -- '-cp\n"'
  find /c/we/s2test/libraries -name '*.jar' | while read -r j; do cygpath -w "$j"; done \
    | sed 's/\\/\\\\/g' | paste -sd ';' | tr -d '\n'
  printf '"\n'
} > out/cp.txt
"$JDK/javac" --release 21 -d out/classes @out/cp.txt $(find src -name '*.java')
cp res/* LICENSE out/classes/
"$JDK/jar" --create --file "LegacyShapes-$VERSION.jar" -C out/classes .
echo "built LegacyShapes-$VERSION.jar"
