#!/bin/sh
# Runs the rule tests on your computer. Needs only a JDK (17 or newer).
set -e
cd "$(dirname "$0")"
out=build/test
rm -rf "$out" && mkdir -p "$out"
javac -d "$out" app/src/com/isaacishimwe/lockin/core/*.java test/com/isaacishimwe/lockin/core/*.java
java -cp "$out" com.isaacishimwe.lockin.core.RulesTest
