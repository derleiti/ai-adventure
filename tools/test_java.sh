#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d)
curl -fsSL --max-time 60 https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$work/json.jar"
echo "3cf6cd6892e32e2b4c1c39e0f52f5248a2f5b37646fdfbb79a66b46b618414ed  $work/json.jar" | sha256sum -c -
javac --release 17 -cp "$work/json.jar" -d "$work" app/src/main/java/me/ailinux/adventure/{GameState,Dungeon,LlmProvider,Provider,FallbackProvider,Journal,SaveTransfer,SnapshotStore,RunRandom,CuratedCatalog,Mechanics,Manifest,Effect,Registry,Relics,CampWorld}.java tests/CombatIntegrityTest.java tests/SnapshotTest.java tests/EquipmentTest.java tests/ManifestMechanicsTest.java tests/CampWorldTest.java tests/EnergyBarsTest.java tests/SmartButtonsTest.java tests/EffectTest.java tests/RegistryTest.java tests/ResearchTest.java tests/RelicsTest.java tests/FreeCatalogTest.java tests/WorldRulesTest.java tests/RescueTest.java tests/BackgroundTest.java tests/BalanceTest.java tests/AllianceTest.java tests/EnduranceTest.java tests/BurnTest.java tests/CampLoadoutTest.java tests/PeaceCatalogTest.java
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
