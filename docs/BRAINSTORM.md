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

## Slice 1.6 (gebaut): Endlos-Spiel + Loot-System
Markus' Vorgabe: immer ein Endlos-Spiel; wenn man es beendet, geht es von
neuem mit neuen Assets los. Loot von Ausrüstung über Heiltränke bis Gold und
Items mit Spezial-Eigenschaften, vom Spielmeister ausgewürfelt und als Drops
von Gegnern zu bekommen. Alle Brainstorm-Ideen sind in Ordnung.

- **Endlos:** Thronsaal gemeistert = nächste Ebene (neues Thema: Krypta,
  Glut-Tiefen, Eisgewölbe, Wurzel-Labyrinth, Schatten-Festung), stärkere
  Gegner (HP/RK/Schaden skalieren), Heilung zwischen Ebenen, Ausrüstung und
  Gold bleiben. Tod beendet den Durchlauf; „Neu" = neuer Seed, neue Assets.
- **Loot-Drops:** Jeder Sieg würfelt Gold (skaliert mit Ebene), Chance auf
  Heil-/Manatrank und 65 % Item (Boss/Truhe: garantiert, bessere Seltenheit).
  Verhandeln gibt ebenfalls Loot plus Schlüssel/Goldbeutel.
- **Spielmeister-Tabellen:** Seltenheit (gewöhnlich/selten/episch/legendär),
  Slot (Waffe/Rüstung/Amulett), Name, Stärke und Spezial-Eigenschaft werden
  in der Zustandsmaschine ausgewürfelt. Das LLM beschreibt Loot dramatisch,
  erfindet aber keine Werte.
- **Ausrüstung wirkt:** Waffe = +Schaden, Rüstung = +RK (gedeckelt),
  Amulett = +Max-Mana. Besseres wird direkt ausgerüstet, der Rest landet im
  Loot-Beutel (ausrüsten/verkaufen per Button oder Zuruf).
- **Spezial-Eigenschaften sind Mechanik:** Vampir (Heilung bei Treffer),
  Dornen (Schaden zurück), Glück (+2 Verhandeln), Manafluss (+Mana/Zug),
  Honigsegen (Heilung bei Sieg).
- **Knochenschlüssel wirkt:** Öffnet in der Schatzkammer eine geheime Truhe
  mit garantiertem Boss-Loot.
- Neue Gegner: Höhlenspinne, Ork, Kultist, Steingolem (Boss).

## Slice 1.7 (gebaut): Interface-Debug + Begegnungen
Probe-Play auf dem Pixel (0.1.6): Story-Log auf 14px gequetscht und damit
unsichtbar – Inventar schrieb ins Nichts, LLM-/Manatrank-Button aus dem Bild
gedrängt, Status-Textwand. Markus' Vorgabe: clean und aufgeräumt,
Untertitel mit Sprechername Satz für Satz durchklicken, Prompt bleibt,
Gespräche mit mehreren NPCs/Händlern, Dialogende zurück ins Spiel, nicht
jede Runde Kampf (Wegkreuzung, Bekanntschaft, Händler, Interaktion),
Szenenbild als Underlay passend zu Stimmung/Situation.

- **Neues Interface:** Szenen-Underlay (Theme-Gradient, Mond, Ruinen,
  Fackel-Glow; Mood-Farbe je Begegnung) hinter kompakten Karten.
  Untertitel-Bühne: Sprechername + ein Satz, Tippen = nächster Satz,
  lange drücken = Verlauf. Kontext-Buttons in gleicher Breite je Lage.
  Prompt-Zeile immer sichtbar, Tastatur schiebt Layout (adjustResize).
- **Inventar öffnet wirklich:** Eigenes Fenster mit Ausrüstung, Loot-Beutel,
  Ausrüsten/Verkaufen/Tränke direkt darin.
- **Begegnungen statt nur Kampf:** Raum würfelt 50 % Kampf, sonst
  Wegkreuzung (links Kampf um besseren Loot, rechts Ruhe/Heilung,
  geradeaus Falle oder Truhe), Händlerin Mira (kaufen/verkaufen/reden,
  Gold wird Wirtschaft), Schrein mit Luma (beten/opfern), Wanderer Jorin
  (Geschichten, Charisma-Geschenk). Boss bleibt immer Kampf.
  „Dialog beenden“ führt zurück ins Spiel, Weiter erst nach Entscheidung.
- **Mehrere NPCs:** Mira, Jorin, Luma und Gegner haben eigene Personas;
  Ansprache per Name im Prompt, Standard ist der aktuelle NPC.

## Slice 1.8 (gebaut): Einheitliches Fähigkeitensystem + Fertigkeitsrollen
Markus' Vorgabe: Skills wie Angreifen vereinheitlichen und scrollbar machen,
durch Fertigkeitsrollen, die bei Gegnern droppen, neue Skills lernen –
umfangreiches Fähigkeitensystem statt immer nur rostiges Schwert.

- **Alles ist ein Skill:** Angriff, Verteidigen, Verhandeln, Brumos
  Heilzauber, Heil-/Manatrank plus 12 lernbare Fertigkeiten laufen über
  dieselbe `useSkill`-Engine mit Mana, Cooldown und Level.
- **Scrollbare Skill-Leiste:** Horizontal wischbar über den Kontext-Buttons,
  Chips mit Icon, Level, Mana/Cooldown, ausgegraut wenn nicht bereit,
  lange drücken zeigt Beschreibung.
- **Fertigkeitsrollen droppen:** 30 % bei Kills, 50 % Truhe, 100 % Boss,
  15 % Verhandeln; Mira verkauft Rollen für 80 Gold. Rolle im Inventar
  lernen; doppelte Rolle erhöht das Skill-Level (+Schaden/Heilung).
- **Lernbare Skills:** Wirbelwind, Feuerball, Eislanze (Slow),
  Schattenschritt (garantierter Crit), Blutrausch, Donnerfaust (Betäubung),
  Giftpfeil (Gift über Züge), Honigregen, Schildwall, Steinhaut (+RK),
  Flammenklinge (+Schaden), Bärensegen. Status-Effekte ticken in der
  Zustandsmaschine, LLM erzählt nur.
- **Kapitel alle 10 Räume:** Nach je 10 abgeschlossenen Räumen erweitert und
  lost der Spielmeister die Tabellen neu aus: neue Gegner-Varianten
  (z. B. Asche-Goblin, Frost-Skelett, stärker), neue Loot-Affixe in der
  Loot-Tabelle, neue Geschichte mit Kapitel-Titel und Ziel-Artefakt,
  Kapitel-Belohnung (Truhe + garantierte Fertigkeitsrolle) und ein neues
  Interface-Bild: Palette und Silhouetten (Bogen/Kristalle/Bäume/Türme)
  der Umgebung wechseln sichtbar. Fortschritt x/10 steht oben im Interface.
- **Slice 2.0 Gruppen & Inventar:** Start nur Held + Brumo, Gefährten
  anheuern (Mira/Jorin) bis 5 Helden, Gegnergruppen bis 5. Gefallene
  setzen 10 Runden aus, Betschrein belebt Verlorene sofort wieder.
  Nach jedem Kampf Loot-Übersicht; Plunder verkaufen, beste Ausrüstung
  anlegen (Abgelegtes wird Plunder), alle Fertigkeitsrollen auf einmal
  lernen. Heil-/Manatrank nur im Inventar, nicht in der Skill-Leiste.
  Kampfrollen (Feuersturm, Blitzschlag, Giftwolke, Bärenmut, Heiliger
  Segen) als Dropdown im Inventar und als Chips nach den Skills;
  Gefährten handeln im Automatik-Modus individuell nach Klasse.
- **Slice 2.2 Dialog-Züge & Spielmeister:** Prompt wirkt im Kampf nur
  am Zug des Helden: Satz schreiben, Senden, Skill drücken – der Satz
  fliegt mit Angriff/Zauber, die Dialog-KI des Gegners richtet sich neu
  aus. Brumo/Gefährten und Gegner sprechen ihre Zeilen zu ihren Aktionen
  (z. B. Heilzauber). Außerhalb des Kampfes Gruppendialog jederzeit,
  Gefährten beim Namen. Alle 10 Räume würfelt das große Spielmeister-
  Modell (Nemotron Ultra, Fallback Mistral Medium, sonst lokale
  Tabellen) Ort, Loot-Flavour, Gegner-Kombinationen/-Namen und eine
  Fertigkeitsrolle; Validierung und Werte bleiben Zustandsmaschine.
  Schwierigkeit folgt der Gruppenstärke: untergeartete Gruppe bekommt
  keinen Elite-Trupp, starke Gruppe wird gefordert.
- **Slice 2.5 Passagen-Belohnung & Händler:** Nach je 10 geclearten
  Räumen reiche garantierte Belohnung: dreistellig Gold, Heil- und
  Manatränke im zweistelligen Bereich, konkurrierende Ausrüstung
  (zwei Waffen, Rüstung, Amulett), Kampf- und Fertigkeitsrollen.
  Danach landet man garantiert bei Mira, die immer ein gewürfeltes
  Sortiment aus drei Items verkauft. Auto-RPG mit Survival-Elementen,
  textbasiert.

## Slice 3.1 direction (Markus, 2026-12-14)
- Convert the whole game to English (UI, LLM personas, dialogues); key labels started in 0.3.1, full string pass next.
- More randomness: images, dialogues, encounters, fates and decision paths as a group working on legendary quests in dialogue between fights.
- Companion motivations: cold-blooded murderers, revenge seekers, honorable guild members, caste-bound; LLM dialogue between fights, state machine decides facts.
- In combat the dialogue box becomes a vertical combat/loot log: damage, loot, buffs, potion counts, demon charge at a glance. Dialogue mode outside combat.
- Companions retire when their personal quest goal is reached: fluctuation, new skills and members.
- Named bosses and small quests that resolve through play/story.
- Autoplay with character decisions and development.
- Resurrection scrolls inside and outside combat revive fallen heroes one by one (0.3.1).
