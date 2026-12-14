# AI Adventure – Status

Stand: 2026-12-14, Slice 1

## Verbunden
- Pixel 10, Helper 2.91.3, Write-Modus, Capabilities u. a. App-Ops, Input, Observe, Vision, Datei- und Code-Zugriff im freigegebenen Workspace.
- Pairing über Workspace-MCP mit einmaliger Share ID erfolgreich, Device-Info geprüft.

## Gebaut
- Python-Kern `core/engine.py`: 5 Räume, Begleiter Brumo, Goblin/Skelett, D&D-W20 gegen Rüstungsklasse, Inventar, HP/Mana, Seed-Zufall, Save/Load JSON, ehrlicher Offline-Fallback-Provider.
- Android-App `app/`: Vollbild-Interface, Angriff löst autonomen Brumo-Zug und Gegnerzug aus, Heiltrank, Weiter nur nach Sieg, Sieg/Tod als Endzustand, Save/Load über SharedPreferences + JSON, Dialog über Provider-Schnittstelle mit Fallback.
- GitHub-Workflow `.github/workflows/build-apk.yml`: baut Debug-APK als Artefakt bei Push oder manuellem Lauf.

## Geprüft
- 7 Python-Tests bestanden: Seed reproduzierbar, 20 Züge ohne Zustandsverlust, Save/Load, 5 Räume bis Sieg, Provider-Fallback ehrlich, kein Raumwechsel bei lebendem Gegner, Endzustand terminal.
- Start bis erste Szene lokal: unter 1 ms (Messkriterium < 10 s erfüllt).
- Simulierter kompletter Durchlauf mit Seed 42: Dungeon in 28 Schritten beendet, Beute im Inventar.

## Offen / ehrlich
- Keine APK gebaut oder auf dem Handy installiert: Auf dieser Maschine gibt es kein Java, kein Gradle, kein Android SDK. `releases/` ist leer.
- Android-Code ist nicht kompiliert geprüft. Erster echter Build über GitHub-Workflow oder Maschine mit Android SDK, danach Installation und Hardwaretest auf dem Pixel.
- LLM-Anbindung (NVIDIA NIM schnell/groß), Szenenbilder, Sprache/Mikrofon und Autopilot sind Schnittstelle bzw. Konzept, noch nicht live verdrahtet.
- Kein Git-Repo, kein Commit, kein CI-Lauf, kein Merge/Release ohne Markus' Go.
