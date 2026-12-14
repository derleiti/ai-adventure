# AI Adventure – Brainstorm: Von der Sandbox zum Spiel mit Auswirkungen

Stand: 2026-12-14, nach Hardwaretest auf dem Pixel (Raum 2, Skelett, Brumo spricht per LLM)

## Befund aus dem Selbsttest
- Balken, Gegnerkarte, Initiative und LLM-Dialog funktionieren auf dem Handy.
- Aber: Entscheidungen ändern kaum etwas. Angriff ist fast immer die beste Option.
- Log wird von der Tastatur verdeckt; Szene fehlt visuell komplett.
- NPCs haben kein Gedächtnis, Räume keine Alternativen, Beute keine Wirkung.

## Leitidee
Jede Aktion verändert einen sichtbaren Zustand, der später wieder auftaucht.
Reden ist eine Mechanik mit Wurf und Folgen, kein Flavour-Text.

## Slice 1.5 (gebaut): Verhandeln mit Folgen
- Charisma-Wurf gegen SG, leichter wenn Gegner angeschlagen ist.
- Erfolg: Gegner friedlich, Beute (Knochenschlüssel/Goldbeutel), Ruf +1, Durchgang frei.
- Misserfolg: Gegner wütend, +2 Schaden.
- Frieden brechen: Ruf -1, Gegner wütend.
- Adressaten-Fix: „Brumo, das Skelett …“ geht an Brumo, nicht ans Skelett.

## Nächste Hebel, nach Wirkung sortiert
1. **Ausrüstung wirkt**: Waffe ändert Schadenswürfel, Rüstung die RK, Knochenschlüssel öffnet die Schatzkammer ohne Kampf. Beute wird Entscheidung, nicht Deko.
2. **Karte statt Schlauch**: 2-3 Wege pro Raum (Kampf, Falle, Händler, Schrein), Spielmeister beschreibt, Zustand merkt sich besuchte Räume und Rückkehr.
3. **NPC-Gedächtnis**: Jeder NPC speichert Stimmung, letzte Gespräche und ob man ihn verschont/betrogen hat. LLM bekommt das als Kontext, Zustand entscheidet die Fakten.
4. **Quests vom Spielmeister**: Großes Modell plant asynchron ein Ziel pro Ebene (z. B. „Finde den Honigtopf des Krypta-Wächters“), Belohnung und Scheitern sind Zustände.
5. **Brumo mit Eigenleben**: Eigene Ziele (Honig!), widerspricht bei Ruf-Schaden, schlägt von sich aus Heilzauber oder Rückzug vor, Beziehungswert sichtbar.
6. **Ereignisse**: Zufalls-Events zwischen Räumen – Falle (Geschick-Wurf), Händler (Gold ausgeben), Schrein (Mana gegen HP), Wanderer (Gerücht = Quest-Hinweis).
7. **Szenenbilder**: FLUX schnell pro Raum/Kampf, gecacht, als Hintergrund mit Overlay. Bild-Prompt aus Zustand, nicht aus Modell-Laune.
8. **Stimme**: Push-to-talk, Spracherkennung auf dem Gerät, Brumo antwortet als TTS. Sprechen bleibt nie verboten.
9. **Autopilot**: Spieler-KI kämpft im Regelrahmen, Eingriff jederzeit – auch per Zuruf mitten im Zug.
10. **Tod hat Gewicht**: Fallen = Narben, Ruf-Verlust, Brumo zieht dich raus, Dungeon merkt sich den Versuch.

## Regeln, die bleiben
- Zustandsmaschine ist Wahrheit. LLM erzählt, entscheidet nie Würfe/Schaden/Inventar.
- Sprechen ist nie verboten, auch mitten im Kampf.
- Kein Secret in App oder Repo; LLM-Key bleibt serverseitig.
- Jede Slice: Tests, Handy-Workspace, Git-Sync, CI, APK aufs Pixel.
