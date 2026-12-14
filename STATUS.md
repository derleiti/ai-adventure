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

## Repo & CI
- Öffentliches Repo: https://github.com/derleiti/ai-adventure (main)
- Commit 0f8cc5a: Slice 1. Erster CI-Lauf rot: Gradle 9.9.3 vertrug das einzeilige buildscript nicht.
- Commit 88310ab: Build-Dateien mehrzeilig, Gradle 8.7 gepinnt. CI-Lauf 49249532206 grün: Kerntests + assembleDebug + APK-Artefakt.
- Debug-APK 0.1.0 gebaut und geprüft (13.273 Bytes, SHA256 e5e636d478b56faa0eac2d2e3eb767750f77fb231315c0287d39357abf1ad071), liegt lokal in `releases/`.

## Offen / ehrlich
- APK noch nicht auf dem Pixel installiert und hardwaregetestet.
- LLM-Anbindung (NVIDIA NIM schnell/groß), Szenenbilder, Sprache/Mikrofon und Autopilot sind Schnittstelle bzw. Konzept, noch nicht live verdrahtet.
- Kein Tag/Release ohne Markus' Go. Lizenz noch zu entscheiden.
