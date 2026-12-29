#!/bin/bash
# Builds everything and puts the test for a Windows PC into build/language-test.zip. Needs Java 25, Rust with the target
# x86_64-pc-windows-gnu, and the MinGW linker. Nothing of Minecraft goes into it.
set -euo pipefail
cd "$(dirname "$0")"
(cd .. && ./gradlew :mc1.21.11:remapJar -q && ./gradlew -p language-test :mod:remapJar :java:jar -q)
(cd rust && cargo build --release --locked --target x86_64-pc-windows-gnu)
test=build/language-test
rm -rf "$test" "$test.zip"
mkdir -p "$test"/{client,mods,programs}
cp ../benchmark/Bench.java LanguageTest.java run-test.bat README.md "$test"
cp ../mc1.21.11/build/libs/pneumono-*+mc1.21.11.jar "$test/client"
cp mod/build/libs/language-test-mod-1.0.0.jar "$test/mods"
cp java/build/libs/small-java-1.0.0.jar "$test/programs/small-java.jar"
cp rust/target/x86_64-pc-windows-gnu/release/{small-rust.exe,small.dll} "$test/programs"
(cd build && zip -qr language-test.zip language-test)
echo "$PWD/$test.zip"
