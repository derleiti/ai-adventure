#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
cache_tmp=
trap 'rm -f -- "${cache_tmp:-}"; rm -rf -- "$work"' EXIT
javac --release 17 -d "$work" app/src/main/java/me/ailinux/adventure/UpdateCheckPolicy.java tests/UpdateCheckPolicyTest.java
java -cp "$work" me.ailinux.adventure.UpdateCheckPolicyTest
json_version=20240303
json_sha=3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed
cache_dir=${AI_ADVENTURE_JAVA_TEST_CACHE_DIR:-${XDG_CACHE_HOME:-$HOME/.cache}/ai-adventure/java-test}
cache_jar=$cache_dir/json-$json_version.jar
jar=$work/json.jar

check_jar() {
    printf '%s  %s\n' "$json_sha" "$jar" | sha256sum --check --status
}

# Verify the private copy whether restored from CI cache or downloaded.
if [[ ! -f "$cache_jar" ]] || ! cp -- "$cache_jar" "$jar" || ! check_jar; then
    curl -fsSL --retry 3 --retry-max-time 30 --max-time 30 \
        "https://repo.maven.apache.org/maven2/org/json/json/$json_version/json-$json_version.jar" \
        -o "$jar"
    if ! check_jar; then
        echo "Checksum mismatch for the Java test dependency org.json:$json_version" >&2
        exit 1
    fi
    # The cache is optional. Only publish fully verified bytes, atomically.
    if mkdir -p -- "$cache_dir" && cache_tmp=$(mktemp "$cache_dir/.json-$json_version.XXXXXX"); then
        if cp -- "$jar" "$cache_tmp" && mv -fT -- "$cache_tmp" "$cache_jar"; then
            cache_tmp=
        fi
    fi
fi
javac --release 17 -cp "$work/json.jar" -d "$work" app/src/main/java/me/ailinux/adventure/{GameState,Dungeon,LlmProvider,Provider,FallbackProvider,Journal,SaveTransfer,SnapshotStore,RunRandom,CuratedCatalog,Mechanics,Manifest,Effect,Registry,Relics,CampWorld,QuestBook}.java tests/CombatIntegrityTest.java tests/SnapshotTest.java tests/EquipmentTest.java tests/ManifestMechanicsTest.java tests/CampWorldTest.java tests/EnergyBarsTest.java tests/SmartButtonsTest.java tests/EffectTest.java tests/RegistryTest.java tests/ResearchTest.java tests/RelicsTest.java tests/FreeCatalogTest.java tests/WorldRulesTest.java tests/RescueTest.java tests/BackgroundTest.java tests/BalanceTest.java tests/AllianceTest.java tests/EnduranceTest.java tests/BurnTest.java tests/CampLoadoutTest.java tests/PeaceCatalogTest.java tests/EffectDslTest.java tests/QuestBookTest.java
java -cp "$work:$work/json.jar" me.ailinux.adventure.CombatIntegrityTest

java -cp "$work:$work/json.jar" me.ailinux.adventure.SnapshotTest

java -cp "$work:$work/json.jar" me.ailinux.adventure.EquipmentTest

java -cp "$work:$work/json.jar" me.ailinux.adventure.ManifestMechanicsTest

java -cp "$work:$work/json.jar" me.ailinux.adventure.CampWorldTest
javac --release 17 -cp "$work:$work/json.jar" -d "$work" tests/JorinTest.java
java -cp "$work:$work/json.jar" me.ailinux.adventure.JorinTest

java -cp "$work:$work/json.jar" me.ailinux.adventure.EnergyBarsTest

java -cp "$work:$work/json.jar" me.ailinux.adventure.SmartButtonsTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.EffectTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.RegistryTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.ResearchTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.RelicsTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.FreeCatalogTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.WorldRulesTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.RescueTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.BackgroundTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.BalanceTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.AllianceTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.EnduranceTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.BurnTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.CampLoadoutTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.PeaceCatalogTest
java -cp "$work:$work/json.jar" me.ailinux.adventure.EffectDslTest

java -cp "$work:$work/json.jar" me.ailinux.adventure.QuestBookTest
