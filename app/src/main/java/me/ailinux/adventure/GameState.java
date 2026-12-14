package me.ailinux.adventure;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * State machine is truth. Dice, damage and loot come from code, not the model.
 * Slice 1.6: endless game. Clearing the throne room opens the next Ebene
 * (depth) with a new theme, scaled enemies and freshly rolled loot. Death
 * ends the run; "Neu" starts a new seed with new assets. The gamemaster
 * loot tables below are rolled with dice here, so item stats are real
 * state the LLM can narrate but never invent or change.
 * Items are encoded as name|slot|rarity|power|special|value.
 */
public class GameState {
    public static final String[] ROOM_NAMES = {
        "Eingangshalle", "Bibliothek", "Krypta", "Schatzkammer", "Thronsaal"
    };
    public static final String[] ROOM_TEXTS = {
        "Fackeln flackern. Brumo schnuppert Honig in der Luft.",
        "Staubige Regale, ein Flüstern zwischen den Seiten.",
        "Kalte Luft. Knochen klappern in der Dunkelheit.",
        "Gold glänzt, aber etwas bewacht es.",
        "Der letzte Gegner dieser Ebene wartet. Brumo stellt sich neben dich."
    };
    public static final String[] THEMES = {
        "Vergessene Krypta", "Glut-Tiefen", "Eisgewölbe",
        "Wurzel-Labyrinth", "Schatten-Festung"
    };
    public static final String[] THEME_TEXTS = {
        "Kalte Luft, alte Knochen, ein Hauch Honig.",
        "Hitze flimmert, Asche rieselt von der Decke.",
        "Reif auf den Wänden, jeder Atemzug eine Wolke.",
        "Wurzeln brechen durch Stein, es riecht nach Wald.",
        "Fackeln brennen blau, Schatten bewegen sich falsch."
    };
    private static final String[] ROOM_ENEMIES = {
        "Goblin", "Höhlenspinne", "Skelett", "Kultist", "Steingolem"
    };
    private static final String[] RARITIES = {"gewöhnlich", "selten", "episch", "legendär"};
    private static final int[] RARITY_POWER = {1, 2, 4, 6};
    private static final int[] RARITY_VALUE = {8, 25, 80, 220};
    private static final String[] SLOTS = {"weapon", "armor", "amulet"};
    private static final String[][] ITEM_BASES = {
        {"Schwert", "Axt", "Dolch", "Streitkolben", "Speer", "Kriegsbeil"},
        {"Kettenhemd", "Lederrüstung", "Plattenpanzer", "Schuppenrüstung", "Umhang"},
        {"Amulett", "Ring", "Talisman", "Anhänger", "Siegel"}
    };
    private static final String[][] ITEM_PREFIX = {
        {"Alt", "Eisen", "Grau", "Wanderer"},
        {"Runen", "Silber", "Mond", "Kristall"},
        {"Drachen", "Sternen", "Sturm", "Seelen"},
        {"Götter", "Welten", "Ewigkeits", "Mythen"}
    };
    private static final String[] ITEM_SUFFIX = {
        "der Krypta", "des Bären", "der Tiefe", "des Wanderers",
        "der Glut", "des Eises", "der Schatten", "des Honigs"
    };
    private static final String[][] SPECIALS = {
        {"Vampir", "Honigsegen", "Glück"},
        {"Dornen", "Honigsegen", "Manafluss"},
        {"Glück", "Manafluss", "Vampir"}
    };


    // Unified skill system: attack/defend/negotiate/potions are skills like
    // any other. Learnable skills drop as Fertigkeitsrollen from enemies;
    // duplicate scrolls raise the skill level.
    public static final String[] SKILL_IDS = {
        "angriff", "verteidigen", "verhandeln", "brumo_heil", "daemonenform", "heiltrank", "manatrank",
        "wirbelwind", "feuerball", "eislanze", "schattenschritt", "blutrausch",
        "donnerfaust", "giftpfeil", "honigregen", "schildwall", "steinhaut",
        "flammenklinge", "baerensegen"
    };
    public static final String[] SKILL_NAMES = {
        "Angriff", "Verteidigen", "Verhandeln", "Brumo: Heilzauber", "Dämonenform", "Heiltrank", "Manatrank",
        "Wirbelwind", "Feuerball", "Eislanze", "Schattenschritt", "Blutrausch",
        "Donnerfaust", "Giftpfeil", "Honigregen", "Schildwall", "Steinhaut",
        "Flammenklinge", "Bärensegen"
    };
    public static final String[] SKILL_ICONS = {
        "⚔", "🛡", "🤝", "🐻", "😈", "🧪", "🔮",
        "🌪", "🔥", "❄", "🌑", "🩸", "⚡", "☠", "🍯", "🧱", "🪨", "🗡", "✨"
    };
    public static final int[] SKILL_MANA = {0,0,0,0,0,0,0, 3,4,3,3,0,4,2,4,2,3,3,5};
    public static final int[] SKILL_CD = {0,1,2,3,0,1,1, 3,2,3,4,4,4,3,4,4,5,5,6};
    public static final String[] SKILL_DESC = {
        "Waffenangriff mit deiner ausgerüsteten Waffe.",
        "Brumo stellt sich vor dich: nächster Treffer halber Schaden.",
        "Charisma-Wurf: Frieden, Loot und Ruf – oder Wut.",
        "Brumo heilt dich für 3 von seinem Mana.",
        "Seelengebundener Dämon: ab 50 Dämonenkraft 3 Runden +6 Schaden und Lebensraub. Sprüche mit Skills laden Kraft.",
        "Heilt 10-16 HP aus dem Inventar.",
        "Füllt dein und Brumos Mana.",
        "Zwei schnelle Hiebe mit Waffenschaden.",
        "Magie gegen RK-2, 6-14 Schaden plus Ebene.",
        "Schaden und Gegner macht nächsten Zug -3 Schaden.",
        "Garantierter Treffer aus dem Schatten, kritisch.",
        "Opfere 5 HP für einen gewaltigen Hieb.",
        "Schaden und Chance, den Gegner zu betäuben.",
        "Treffer plus Gift: Schaden über 3 Züge.",
        "Heilt dich und Brumo.",
        "Blocken plus kleine Heilung.",
        "+3 RK für 3 Züge.",
        "Waffe brennt: +4 Schaden für 3 Züge.",
        "Brumos Segen: Heilung, Mana und Mana voll."
    };
    public static int skillIndex(String id) {
        for (int i = 0; i < SKILL_IDS.length; i++) if (SKILL_IDS[i].equals(id)) return i;
        return -1;
    }

    private static final String[] CHAPTER_ENEMY_ADJ = {
        "Asche", "Frost", "Schatten", "Dornen", "Blut", "Nebel",
        "Sturm", "Gift", "Knochen", "Glut", "Eis", "Wurzel"
    };
    private static final String[] CHAPTER_LOOT_PREFIX = {
        "Aschen", "Frost", "Schatten", "Dornen", "Blut", "Nebel",
        "Sturm", "Gift", "Knochen", "Glut", "Eis", "Wurzel"
    };
    private static final String[] CHAPTER_ARTIFACTS = {
        "Honigkrone", "Sternensplitter", "Bärenherz", "Tiefenschlüssel",
        "Mondkelch", "Seelenlaterne", "Weltensamen", "Glutring"
    };
    private static final String[] CHAPTER_PLACES = {
        "vergessenen Thron", "singenden Abgrund", "stillen Garten",
        "brennenden Bibliothek", "gefrorenen See", "Wurzelherz"
    };
    private static final String[] CHAPTER_TITLES = {
        "Das Erwachen", "Die Prüfung", "Der Abstieg", "Das Flüstern",
        "Die Jagd", "Das Opfer", "Die Rückkehr", "Der Sturm"
    };

    public final long seed;
    private Random rng;
    public int room = 0;
    public int depth = 1;
    public int playerHp = 30;
    public int playerMaxHp = 30;
    public int playerMana = 10;
    public int playerMaxMana = 10;
    public int companionHp = 24;
    public int companionMaxHp = 24;
    public int companionMana = 6;
    public int companionMaxMana = 6;
    public int enemyHp = 14;
    public int enemyMaxHp = 14;
    public int enemyAcBonus = 0;
    public int enemyDmgBonus = 0;
    public int turn = 0;
    public boolean finished = false;
    public int healCooldown = 0;
    public boolean guarding = false;
    public boolean enemyNeutral = false;
    public boolean enemyAngry = false;
    public int reputation = 0;
    public int gold = 0;
    public int kills = 0;
    public boolean lootClaimed = false;
    public String enemyName = "Goblin";
    public String encounter = "combat"; // combat|crossroads|trader|shrine|wanderer
    public String npcName = "";
    public boolean encounterResolved = false;
    public final List<String> skills = new ArrayList<>();
    public final Map<String, Integer> skillLevels = new HashMap<>();
    public final Map<String, Integer> skillCooldowns = new HashMap<>();
    public int enemyPoisonTurns = 0;
    public boolean enemyStunned = false;
    public boolean enemySlowed = false;
    public int stoneSkinTurns = 0;
    public int flameBladeTurns = 0;
    public int roomsCompleted = 0;
    public int chapter = 1;
    public String chapterTitle = "Chapter 1: The Awakening";
    public String areaName = "Forgotten Crypt";
    public String bossName = "The Hollow Warden";
    public String questText = "Find the Honey Crown";
    public String imagePrompt = "dark fantasy crypt, torchlight, bear companion";
    public String monsterNames = "goblins and skeletons";
    public String partyQuest = "Survive together";
    public final java.util.List<String> scriptLines = new java.util.ArrayList<>();
    public String dungeonIntrigue = "";
    public String chapterGoal = "Finde: Honigkrone beim vergessenen Thron.";
    public String chapterEnemyAdj = "";
    public String chapterLootPrefix = "";
    public String enemyDisplayName = "Goblin";
    // Party: hero + Brumo + hired companions, max 5 heroes. Encoded strings.
    public final List<String> companions = new ArrayList<>();
    public final List<String> extraEnemies = new ArrayList<>();
    public final List<String> traderStock = new ArrayList<>();
    public boolean passageTrader = false;
    public int playerDown = 0;
    public int brumoDown = 0;
    public int partyBuffTurns = 0;
    public int demonCharge = 40;
    public int demonFormTurns = 0;
    public String lastLoot = "";
    public static final int MAX_PARTY = 5;
    public static final int MAX_ENEMIES = 5;
    public static final int DOWN_ROUNDS = 10;
    public static final String[][] COMPANION_POOL = {
        {"Fenn", "Waldläufer", "22", "6", "3", "9"},
        {"Sella", "Klerikerin", "20", "10", "2", "6"},
        {"Rok", "Krieger", "34", "4", "4", "11"},
        {"Nyx", "Schattenmagierin", "18", "12", "3", "10"},
        {"Tam", "Barde", "21", "8", "2", "7"}
    };
    public static final String[] COMBAT_SCROLLS = {
        "Feuersturm", "Blitzschlag", "Giftwolke", "Bärenmut", "Heiliger Segen"
    };
    public static String combatScrollDesc(String name) {
        switch (name) {
            case "Feuersturm": return "Schaden an allen Gegnern.";
            case "Blitzschlag": return "Schwerer Schaden an einem Gegner.";
            case "Giftwolke": return "Gift über mehrere Runden an allen Gegnern.";
            case "Bärenmut": return "Gruppe macht mehrere Runden mehr Schaden.";
            default: return "Heilt die ganze Gruppe.";
        }
    }
    public String weaponItem = "Rostiges Schwert|weapon|gewöhnlich|0||2";
    public String armorItem = "Stoffrüstung|armor|gewöhnlich|0||2";
    public String amuletItem = "";
    public final List<String> inventory = new ArrayList<>();
    public final List<String> items = new ArrayList<>(); // unequipped loot, encoded
    public final List<String> log = new ArrayList<>();

    public GameState(long seed) {
        this.seed = seed;
        this.rng = new Random(seed);
        inventory.add("Heiltrank");
        for (int i = 0; i < 7; i++) skills.add(SKILL_IDS[i]);
        log.add("Ebene 1: " + theme() + ". " + THEME_TEXTS[0] + " " + ROOM_TEXTS[0]
            + " Ein Goblin tritt aus dem Schatten. HP: " + enemyHp);
    }

    public String theme() { return THEMES[(depth - 1) % THEMES.length]; }

    /** Gamemaster expands loot/enemy/story tables every 10 completed rooms. */
    public String generateChapter() {
        Random r = new Random(seed + chapter * 10007L);
        chapterEnemyAdj = CHAPTER_ENEMY_ADJ[r.nextInt(CHAPTER_ENEMY_ADJ.length)];
        chapterLootPrefix = CHAPTER_LOOT_PREFIX[r.nextInt(CHAPTER_LOOT_PREFIX.length)];
        String artifact = CHAPTER_ARTIFACTS[r.nextInt(CHAPTER_ARTIFACTS.length)];
        String place = CHAPTER_PLACES[r.nextInt(CHAPTER_PLACES.length)];
        chapterTitle = "Kapitel " + chapter + ": "
            + CHAPTER_TITLES[r.nextInt(CHAPTER_TITLES.length)];
        chapterGoal = "Finde: " + artifact + " beim " + place + ".";
        return "Spielmeister: " + chapterTitle + ". " + chapterGoal
            + " Neue Gegner-Tabelle: " + chapterEnemyAdj + "-Kreaturen streifen umher."
            + " Neue Loot-Tabelle: " + chapterLootPrefix
            + "-Ausrüstung und Fertigkeitsrollen."
            + " Die Umgebung verändert sich sichtbar.";
    }
    public int rollD20() { return rng.nextInt(20) + 1; }

    // --- item encoding helpers ---
    private static String[] parts(String item) { return item.split("\\|", -1); }
    public static String itemName(String item) { return item.isEmpty() ? "—" : parts(item)[0]; }
    private static String itemSlot(String item) { return parts(item)[1]; }
    private static String itemRarity(String item) { return parts(item)[2]; }
    public static int itemPower(String item) {
        return item.isEmpty() ? 0 : Integer.parseInt(parts(item)[3]);
    }
    private static String itemSpecial(String item) {
        return item.isEmpty() ? "" : parts(item)[4];
    }
    private static int itemValue(String item) { return Integer.parseInt(parts(item)[5]); }

    public static String specialText(String special) {
        if ("Vampir".equals(special)) return "heilt dich bei jedem Treffer um 1 HP";
        if ("Honigsegen".equals(special)) return "heilt dich bei jedem Sieg um 4 HP";
        if ("Glück".equals(special)) return "+2 auf Verhandeln";
        if ("Dornen".equals(special)) return "wirft 2 Schaden auf den Angreifer zurück";
        if ("Manafluss".equals(special)) return "+1 Mana pro Zug für dich und Brumo";
        return "";
    }

    public static String itemText(String item) {
        if (item.isEmpty()) return "—";
        String stat = "weapon".equals(itemSlot(item)) ? "+" + itemPower(item) + " Schaden"
            : "armor".equals(itemSlot(item)) ? "+" + itemPower(item) + " RK"
            : "+" + itemPower(item) + " Max-Mana";
        String special = itemSpecial(item);
        return itemName(item) + " [" + itemRarity(item) + ", " + stat
            + (special.isEmpty() ? "" : ", " + special + " (" + specialText(special) + ")") + "]";
    }

    // --- derived stats: equipment is real, not decoration ---
    public int weaponPower() { return itemPower(weaponItem); }
    public int armorPower() { return itemPower(armorItem); }
    public int playerAc() {
        return 11 + Math.min(6, armorPower()) + (stoneSkinTurns > 0 ? 3 : 0);
    }

    public int enemyBaseAc() {
        if ("Skelett".equals(enemyName) || "Ork".equals(enemyName)
                || "Kultist".equals(enemyName)) return 12;
        if ("Höhlenspinne".equals(enemyName)) return 13;
        if ("Steingolem".equals(enemyName)) return 14;
        return 11;
    }
    public int enemyAc() { return enemyBaseAc() + enemyAcBonus; }

    private int enemyBaseHp() {
        if ("Skelett".equals(enemyName)) return 18;
        if ("Höhlenspinne".equals(enemyName)) return 12;
        if ("Ork".equals(enemyName)) return 22;
        if ("Kultist".equals(enemyName)) return 16;
        if ("Steingolem".equals(enemyName)) return 30;
        return 14;
    }
    private int[] enemyBaseDmg() {
        if ("Skelett".equals(enemyName)) return new int[]{1, 8};
        if ("Ork".equals(enemyName)) return new int[]{2, 8};
        if ("Kultist".equals(enemyName)) return new int[]{2, 7};
        if ("Steingolem".equals(enemyName)) return new int[]{3, 10};
        return new int[]{1, 6};
    }
    public String enemyDamageRange() {
        int[] d = enemyBaseDmg();
        return (d[0] + enemyDmgBonus) + "-" + (d[1] + enemyDmgBonus);
    }

    public boolean hasSpecial(String special) {
        return special.equals(itemSpecial(weaponItem))
            || special.equals(itemSpecial(armorItem))
            || special.equals(itemSpecial(amuletItem));
    }
    public int luckBonus() { return hasSpecial("Glück") ? 2 : 0; }

    public static int percent(int value, int maximum) {
        return Math.max(0, Math.min(100, value * 100 / Math.max(1, maximum)));
    }
    public static String condition(int hp, int maxHp) {
        if (hp <= 0) return "Besiegt";
        int pct = percent(hp, maxHp);
        if (pct > 60) return "Gesund";
        if (pct > 30) return "Verletzt";
        return "Kritisch";
    }

    public String initiativeText() {
        Random r = new Random(seed + depth * 1009L + room * 97L);
        String[] names = {"Du", "Brumo", enemyName};
        int[] rolls = {r.nextInt(20) + 3, r.nextInt(20) + 2, r.nextInt(20) + 1};
        for (int i = 0; i < 3; i++) {
            for (int j = i + 1; j < 3; j++) {
                if (rolls[j] > rolls[i]) {
                    int t = rolls[i]; rolls[i] = rolls[j]; rolls[j] = t;
                    String n = names[i]; names[i] = names[j]; names[j] = n;
                }
            }
        }
        return "Initiative: " + names[0] + " " + rolls[0] + " · "
            + names[1] + " " + rolls[1] + " · " + names[2] + " " + rolls[2];
    }


    private void beginTurn() {
        turn++;
        healCooldown = Math.max(0, healCooldown - 1);
        for (String id : new ArrayList<>(skillCooldowns.keySet()))
            skillCooldowns.put(id, Math.max(0, skillCooldowns.get(id) - 1));
        if (partyBuffTurns > 0) partyBuffTurns--;
        if (demonFormTurns > 0) demonFormTurns--;
        if (playerDown > 0 && --playerDown == 0 && playerHp <= 0)
            playerHp = playerMaxHp / 2;
        if (brumoDown > 0 && --brumoDown == 0 && companionHp <= 0)
            companionHp = companionMaxHp / 2;
        for (int i = 0; i < companions.size(); i++) {
            String[] c = companions.get(i).split("\\|", -1);
            int down = Integer.parseInt(c[7]);
            if (down > 0) {
                down--;
                c[7] = String.valueOf(down);
                if (down == 0 && Integer.parseInt(c[2]) <= 0)
                    c[2] = String.valueOf(Integer.parseInt(c[3]) / 2);
                companions.set(i, String.join("|", c));
            }
        }
        int regen = hasSpecial("Manafluss") ? 2 : 1;
        playerMana = Math.min(playerMaxMana, playerMana + regen);
        companionMana = Math.min(companionMaxMana, companionMana + regen);
    }

    public int skillLevel(String id) {
        Integer lvl = skillLevels.get(id);
        return lvl == null ? 1 : lvl;
    }
    public int skillCooldown(String id) {
        Integer cd = skillCooldowns.get(id);
        return cd == null ? 0 : cd;
    }

    public String skillsText() {
        StringBuilder sb = new StringBuilder("Fertigkeiten: ");
        for (int i = 0; i < skills.size(); i++) {
            String id = skills.get(i);
            int idx = skillIndex(id);
            if (i > 0) sb.append(", ");
            sb.append(SKILL_ICONS[idx]).append(" ").append(SKILL_NAMES[idx])
                .append(" Lv").append(skillLevel(id))
                .append(" (").append(SKILL_MANA[idx]).append(" Mana");
            if (skillCooldown(id) > 0) sb.append(", lädt ").append(skillCooldown(id));
            sb.append(")");
        }
        StringBuilder scrolls = new StringBuilder();
        for (String item : inventory)
            if (item.startsWith("Fertigkeitsrolle:")) {
                if (scrolls.length() > 0) scrolls.append(", ");
                scrolls.append(item);
            }
        if (scrolls.length() > 0)
            sb.append(". Rollen im Inventar: ").append(scrolls)
                .append(" – 'Rolle lernen' zum Lernen.");
        return sb.append(".").toString();
    }

    public String learnScroll() {
        for (String item : new ArrayList<>(inventory)) {
            if (item.startsWith("Fertigkeitsrolle:")) {
                String name = item.substring("Fertigkeitsrolle:".length()).trim();
                String id = null;
                for (int i = 0; i < SKILL_IDS.length; i++)
                    if (SKILL_NAMES[i].equals(name)) id = SKILL_IDS[i];
                inventory.remove(item);
                if (id == null) return "Brumo: Die Rolle '" + name + "' ist unleserlich.";
                int idx = skillIndex(id);
                if (skills.contains(id)) {
                    skillLevels.put(id, skillLevel(id) + 1);
                    return "📜 Rolle gelesen: " + SKILL_ICONS[idx] + " " + name
                        + " steigt auf Level " + skillLevels.get(id) + ". Stärker als zuvor!";
                }
                skills.add(id);
                skillLevels.put(id, 1);
                return "📜 Neue Fertigkeit gelernt: " + SKILL_ICONS[idx] + " " + name
                    + "! " + SKILL_DESC[idx] + " Sie liegt jetzt in deiner Skill-Leiste.";
            }
        }
        return "Brumo: Keine Fertigkeitsrolle im Inventar. Gegner droppen sie, Spetzl.";
    }

    public String learnAllScrolls() {
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        while (true) {
            boolean has = false;
            for (String item : inventory)
                if (item.startsWith("Fertigkeitsrolle:")) { has = true; break; }
            if (!has) break;
            if (sb.length() > 0) sb.append(" ");
            sb.append(learnScroll());
            any = true;
        }
        return any ? sb.toString()
            : "Brumo: Keine Fertigkeitsrollen im Inventar, Spetzl.";
    }

    private int[] skillHit(String id, int acMod, int dmgLo, int dmgHi) {
        int roll = rollD20();
        int ac = enemyAc() + acMod;
        int dmg = 0;
        if (roll >= ac) {
            dmg = dmgLo + rng.nextInt(dmgHi - dmgLo + 1) + (skillLevel(id) - 1) * 2;
            if (flameBladeTurns > 0) dmg += 4;
            enemyHp = Math.max(0, enemyHp - dmg);
        }
        return new int[]{roll, ac, dmg};
    }

    /** Unified entry: every action is a skill with mana/cooldown/level. */
    public int promptComboScore(String line) {
        java.util.Set<String> unique = new java.util.HashSet<>();
        int violent = 0;
        for (String w : line.toLowerCase().split("\\s+")) {
            String clean = w.replaceAll("[.,!?]", "");
            if (!clean.isEmpty()) unique.add(clean);
            if (clean.matches("kill|murder|blood|death|demon|rage|burn|tear|töte|mord|blut|tod|dämon|wut|brenn|reiß")) violent++;
        }
        return Math.min(35, 5 + unique.size() * 2 + violent * 4 + (line.length() > 40 ? 5 : 0));
    }
    public static String comboTier(int score) {
        return score >= 30 ? "LEGENDARY" : score >= 22 ? "BRUTAL" : score >= 15 ? "WILD" : "WHISPER";
    }

    public int chargeDemon(int amount) {
        demonCharge = Math.min(100, demonCharge + amount);
        return demonCharge;
    }

    public String useSkill(String id) {
        int idx = skillIndex(id);
        if (idx < 0) return "Brumo: Diese Fertigkeit gibt es nicht.";
        if (!skills.contains(id))
            return "Brumo: " + SKILL_NAMES[idx] + " kennst du noch nicht. "
                + "Finde eine Fertigkeitsrolle bei Gegnern.";
        if (finished) return "Das Abenteuer ist beendet. Starte einen neuen Durchlauf.";
        if (skillCooldown(id) > 0)
            return "⏳ " + SKILL_ICONS[idx] + " " + SKILL_NAMES[idx]
                + " noch " + skillCooldown(id)
                + (skillCooldown(id) == 1 ? " Runde" : " Runden") + " warten.";
        if (SKILL_MANA[idx] > playerMana)
            return "Brumo: Nicht genug Mana für " + SKILL_NAMES[idx]
                + " (" + playerMana + "/" + SKILL_MANA[idx] + "). Manatrank oder warten.";
        boolean combatOnly = !id.equals("heiltrank") && !id.equals("manatrank")
            && !id.equals("brumo_heil") && !id.equals("honigregen")
            && !id.equals("baerensegen") && !id.equals("verteidigen");
        if (combatOnly && !"combat".equals(encounter))
            return "Brumo: Kein Kampf hier, Spetzl. Die Fertigkeit wartet auf Gegner.";
        // Cooldowns also apply to dispatched starter skills.
        if ((id.equals("verhandeln") || id.equals("brumo_heil")
                || id.equals("heiltrank") || id.equals("manatrank"))
                && SKILL_CD[idx] > 0) {
            boolean usable = true;
            if (id.equals("heiltrank")) usable = inventory.contains("Heiltrank");
            if (id.equals("manatrank")) usable = inventory.contains("Manatrank");
            if (id.equals("brumo_heil")) usable = companionMana >= 3 && healCooldown == 0 && !healTarget().isEmpty();
            if (usable) skillCooldowns.put(id, SKILL_CD[idx]);
        }
        if (id.equals("daemonenform")) {
            if (demonFormTurns > 0)
                return "😈 Dämon: Ich bin schon wach, Held. Noch " + demonFormTurns + " Runden.";
            if (demonCharge < 50)
                return "😈 Dämon flüstert: Sprich mit mir, wirf Sprüche mit deinen Skills. Dämonenkraft " + demonCharge + "/50.";
            beginTurn();
            demonCharge -= 50;
            demonFormTurns = 3;
            return "😈 DÄMONENFORM! Dein innerer Dämon übernimmt: +6 Schaden und Lebensraub für 3 Runden.";
        }
        if (id.equals("angriff")) return playerAttack();
        if (id.equals("verhandeln")) return negotiate();
        if (id.equals("brumo_heil")) return companionHealSpell();
        if (id.equals("heiltrank")) return usePotion();
        if (id.equals("manatrank")) return useManaPotion();
        beginTurn();
        playerMana -= SKILL_MANA[idx];
        if (SKILL_CD[idx] > 0) skillCooldowns.put(id, SKILL_CD[idx]);
        int wp = weaponPower();
        int lvl = skillLevel(id);
        int[] hit;
        switch (id) {
            case "verteidigen":
                guarding = true;
                return "🛡 Verteidigen: Brumo stellt sich vor dich. Nächster Treffer halber Schaden.";
            case "wirbelwind": {
                int total = skillHit(id, 1, 2 + wp, 7 + wp)[2]
                    + skillHit(id, 1, 2 + wp, 7 + wp)[2];
                return "🌪 Wirbelwind Lv" + lvl + ": zwei Hiebe für insgesamt "
                    + total + ". Gegner HP: " + enemyHp;
            }
            case "feuerball":
                hit = skillHit(id, -2, 6 + depth, 14 + depth);
                return "🔥 Feuerball Lv" + lvl + ": Wurf " + hit[0] + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", Treffer für " + hit[2] + ". Gegner HP: " + enemyHp
                                  : ", verfehlt.");
            case "eislanze":
                hit = skillHit(id, 0, 4, 10);
                if (hit[2] > 0) enemySlowed = true;
                return "❄ Eislanze Lv" + lvl + ": Wurf " + hit[0] + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", " + hit[2] + " Schaden und Gegner verlangsamt. HP: " + enemyHp
                                  : ", verfehlt.");
            case "schattenschritt": {
                int dmg = 8 + rng.nextInt(7) + wp + (lvl - 1) * 2;
                enemyHp = Math.max(0, enemyHp - dmg);
                return "🌑 Schattenschritt Lv" + lvl
                    + ": garantierter kritischer Treffer für " + dmg + ". Gegner HP: " + enemyHp;
            }
            case "blutrausch":
                playerHp = Math.max(1, playerHp - 5);
                hit = skillHit(id, 0, 10 + wp, 18 + wp);
                return "🩸 Blutrausch Lv" + lvl + ": -5 HP, Wurf " + hit[0]
                    + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", gewaltiger Hieb für " + hit[2] + ". Gegner HP: " + enemyHp
                                  : ", verfehlt.");
            case "donnerfaust": {
                hit = skillHit(id, 0, 5, 11);
                boolean stunned = hit[2] > 0 && rng.nextInt(100) + 1 <= 60;
                if (stunned) enemyStunned = true;
                return "⚡ Donnerfaust Lv" + lvl + ": Wurf " + hit[0] + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", " + hit[2] + " Schaden"
                        + (stunned ? " und Gegner betäubt!" : ".") + " Gegner HP: " + enemyHp
                                  : ", verfehlt.");
            }
            case "giftpfeil":
                hit = skillHit(id, 0, 3, 7);
                if (hit[2] > 0) enemyPoisonTurns = 3;
                return "☠ Giftpfeil Lv" + lvl + ": Wurf " + hit[0] + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", " + hit[2] + " Schaden, Gift wirkt 3 Züge. Gegner HP: " + enemyHp
                                  : ", verfehlt.");
            case "honigregen": {
                int heal = 8 + rng.nextInt(6) + (lvl - 1) * 2;
                playerHp = Math.min(playerMaxHp, playerHp + heal);
                companionHp = Math.min(companionMaxHp, companionHp + heal / 2);
                return "🍯 Honigregen Lv" + lvl + ": +" + heal
                    + " HP für dich, Brumo heilt mit. Deine HP: " + playerHp;
            }
            case "schildwall": {
                guarding = true;
                int heal = Math.min(4 + lvl, playerMaxHp - playerHp);
                playerHp += heal;
                return "🧱 Schildwall Lv" + lvl + ": Blocken aktiv, +" + heal + " HP.";
            }
            case "steinhaut":
                stoneSkinTurns = 3;
                return "🪨 Steinhaut Lv" + lvl + ": +3 RK für 3 Züge (jetzt RK " + playerAc() + ").";
            case "flammenklinge":
                flameBladeTurns = 3;
                return "🗡 Flammenklinge Lv" + lvl + ": Waffe brennt, +4 Schaden für 3 Züge.";
            case "baerensegen": {
                int heal = 10 + rng.nextInt(7) + (lvl - 1) * 2;
                playerHp = Math.min(playerMaxHp, playerHp + heal);
                companionHp = Math.min(companionMaxHp, companionHp + heal);
                playerMana = playerMaxMana;
                companionMana = companionMaxMana;
                return "✨ Bärensegen Lv" + lvl + ": Gruppe +" + heal
                    + " HP, Mana voll. Brumo brummt zufrieden.";
            }
            default:
                return "Brumo: Fertigkeit ohne Wirkung? Das melde ich als Bug.";
        }
    }

    public String playerAttack() {
        if (finished) return "Das Abenteuer ist beendet. Starte einen neuen Durchlauf.";
        if (!"combat".equals(encounter))
            return "Brumo: Kein Kampf hier, Spetzl. Entscheide dich oder sprich mit den Leuten.";
        if (enemyNeutral) {
            enemyNeutral = false;
            enemyAngry = true;
            reputation -= 1;
            log.add("Du brichst den Frieden. Der Gegner ist wütend! Ruf -1.");
        }
        if (enemyHp <= 0) return "Der Gegner ist schon besiegt. Weiter geht es mit dem nächsten Raum.";
        beginTurn();
        int roll = rollD20();
        if (roll >= enemyAc()) {
            int dmg = rng.nextInt(8) + 3 + weaponPower()
                + (flameBladeTurns > 0 ? 4 : 0);
            enemyHp = Math.max(0, enemyHp - dmg);
            String msg = "Du würfelst " + roll + " (gegen RK " + enemyAc()
                + ") und triffst für " + dmg + ". Gegner HP: " + enemyHp;
            if (hasSpecial("Vampir") && playerHp < playerMaxHp) {
                playerHp++;
                msg += " Vampir heilt dich um 1 HP.";
            }
            return msg;
        }
        return "Du würfelst " + roll + " (gegen RK " + enemyAc() + ") und verfehlst.";
    }

    // --- party & enemy groups ---
    public int partySize() { return 2 + companions.size(); }
    public int hireCost() { return 80 + 40 * companions.size(); }

    public String hireCompanion() {
        if (partySize() >= MAX_PARTY)
            return "Brumo: Gruppe voll (" + MAX_PARTY + " Helden), Spetzl.";
        int cost = hireCost();
        if (gold < cost) return "Anheuern kostet " + cost + " Gold, du hast " + gold + ".";
        for (String[] cand : COMPANION_POOL) {
            boolean hired = false;
            for (String c : companions)
                if (c.startsWith(cand[0] + "|")) hired = true;
            if (!hired) {
                gold -= cost;
                companions.add(cand[0] + "|" + cand[1] + "|" + cand[2] + "|" + cand[2]
                    + "|" + cand[3] + "|" + cand[4] + "|" + cand[5] + "|0");
                return "🎉 " + cand[0] + " (" + cand[1] + ") schließt sich an für "
                    + cost + " Gold! Gruppe jetzt " + partySize() + "/" + MAX_PARTY + ".";
            }
        }
        return "Brumo: Niemand mehr anzuheuern.";
    }

    public String reviveFallen() {
        StringBuilder revived = new StringBuilder();
        if (playerHp <= 0 || playerDown > 0) {
            playerHp = playerMaxHp / 2; playerDown = 0; revived.append("Du");
        }
        if (companionHp <= 0 || brumoDown > 0) {
            companionHp = companionMaxHp / 2; brumoDown = 0;
            if (revived.length() > 0) revived.append(", ");
            revived.append("Brumo");
        }
        for (int i = 0; i < companions.size(); i++) {
            String[] c = companions.get(i).split("\\|", -1);
            if (Integer.parseInt(c[2]) <= 0 || Integer.parseInt(c[7]) > 0) {
                c[2] = String.valueOf(Integer.parseInt(c[3]) / 2);
                c[7] = "0";
                companions.set(i, String.join("|", c));
                if (revived.length() > 0) revived.append(", ");
                revived.append(c[0]);
            }
        }
        return revived.toString();
    }

    public int partyPower() {
        int power = partySize() * 10;
        power += itemPower(weaponItem) + itemPower(armorItem) + itemPower(amuletItem);
        for (String id : skills) power += skillLevel(id);
        power += gold / 50;
        return power;
    }

    /** schonend / fair / elite, scaled to chapter expectation. */
    public String difficulty() {
        int expected = 25 + (chapter - 1) * 18 + (depth - 1) * 10;
        int power = partyPower();
        if (power < expected * 0.75) return "schonend";
        if (power > expected * 1.45) return "elite";
        return "fair";
    }

    /** Big-LLM chapter invention, validated by the state machine. */
    public String applyGamemasterChapter(org.json.JSONObject data) {
        if (data == null) return "";
        java.util.function.Function<String, String> clean = key -> {
            String v = data.optString(key, "").trim().replaceAll("\\d+", "");
            return v.length() > 90 ? v.substring(0, 90) : v;
        };
        String title = clean.apply("title"), goal = clean.apply("goal");
        String adj = clean.apply("enemy_adj"), loot = clean.apply("loot_prefix");
        String combo = clean.apply("combo"), skill = clean.apply("skill");
        String area = clean.apply("area"), boss = clean.apply("boss");
        String quest = clean.apply("quest"), image = clean.apply("image_prompt");
        String monsters = clean.apply("monster_names"), party = clean.apply("party_quest");
        if (!area.isEmpty()) areaName = area;
        if (!boss.isEmpty()) bossName = boss;
        if (!quest.isEmpty()) questText = quest;
        if (!image.isEmpty()) imagePrompt = image;
        if (!monsters.isEmpty()) monsterNames = monsters;
        if (!party.isEmpty()) partyQuest = party;
        if (!title.isEmpty()) chapterTitle = title;
        if (!goal.isEmpty()) chapterGoal = goal;
        if (!adj.isEmpty() && adj.length() <= 24) chapterEnemyAdj = adj;
        if (!loot.isEmpty() && loot.length() <= 24) chapterLootPrefix = loot;
        String note = "";
        for (String name : SKILL_NAMES) {
            if (name.equals(skill)) {
                inventory.add("Fertigkeitsrolle: " + skill);
                note = " Spielmeister-Rolle: " + skill + ".";
            }
        }
        return "Gamemaster chapter: " + chapterTitle + " · Area: " + areaName
            + " · Boss: " + bossName + " · Quest: " + questText
            + " · Party quest: " + partyQuest + " · Monsters: " + monsterNames + "."
            + (combo.isEmpty() ? "" : " Gegner-Kombination: " + combo + ".") + note;
    }

    /** Apply a full LLM-generated 10-room dungeon script. */
    public String applyDungeonScript(org.json.JSONObject data) {
        if (data == null) return "";
        java.util.function.Function<String,String> clean = key -> {
            String v = data.optString(key, "").trim().replaceAll("\\d+", "");
            return v.length() > 140 ? v.substring(0, 140) : v;
        };
        String title = clean.apply("title");
        if (!title.isEmpty()) chapterTitle = title;
        String area = clean.apply("area"); if (!area.isEmpty()) areaName = area;
        String boss = clean.apply("boss"); if (!boss.isEmpty()) bossName = boss;
        String quest = clean.apply("quest"); if (!quest.isEmpty()) questText = quest;
        String party = clean.apply("party_quest"); if (!party.isEmpty()) partyQuest = party;
        String intrigue = clean.apply("intrigue"); if (!intrigue.isEmpty()) dungeonIntrigue = intrigue;
        String image = clean.apply("image_prompt"); if (!image.isEmpty()) imagePrompt = image;
        scriptLines.clear();
        org.json.JSONArray rooms = data.optJSONArray("rooms");
        if (rooms != null) {
            for (int i = 0; i < rooms.length() && i < 10; i++) {
                org.json.JSONObject r = rooms.optJSONObject(i);
                if (r == null) continue;
                String speaker = r.optString("speaker", "Gamemaster").replaceAll("\\d+", "");
                String line = r.optString("line", "").replaceAll("\\d+", "");
                String enemy = r.optString("enemy", "").replaceAll("\\d+", "");
                String taunt = r.optString("taunt", "").replaceAll("\\d+", "");
                String secret = r.optString("secret", "").replaceAll("\\d+", "");
                String roomTitle = r.optString("title", "").replaceAll("\\d+", "");
                scriptLines.add(roomTitle + " · " + speaker + ": " + line
                    + (enemy.isEmpty() ? "" : " · Enemy: " + enemy + " – " + taunt)
                    + (secret.isEmpty() ? "" : " · Secret: " + secret));
            }
        }
        return "🗺 Dungeon generated: " + chapterTitle + " · " + areaName
            + " · Boss " + bossName + " · Quest: " + questText
            + " · Intrigue: " + dungeonIntrigue
            + " · Rooms scripted: " + scriptLines.size();
    }

    public String scriptLineForRoom() {
        if (scriptLines.isEmpty()) return "";
        int idx = Math.min(scriptLines.size() - 1, roomsCompleted % 10);
        return scriptLines.get(idx);
    }

    public int enemiesAlive() {
        int n = enemyHp > 0 ? 1 : 0;
        for (String e : extraEnemies)
            if (Integer.parseInt(e.split("\\|", -1)[2]) > 0) n++;
        return n;
    }

    public String enemyGroupText() {
        StringBuilder sb = new StringBuilder(
            enemyDisplayName + " HP " + enemyHp + "/" + enemyMaxHp);
        for (String e : extraEnemies) {
            String[] p = e.split("\\|", -1);
            if (Integer.parseInt(p[2]) > 0)
                sb.append(" · ").append(p[0]).append(" HP ").append(p[2])
                  .append("/").append(p[3]);
        }
        return sb.toString();
    }

    public String partyText() {
        StringBuilder sb = new StringBuilder("Du HP " + playerHp + "/" + playerMaxHp
            + (playerDown > 0 ? " (gefallen, noch " + playerDown + " Runden)" : "")
            + " · Brumo HP " + companionHp + "/" + companionMaxHp
            + (brumoDown > 0 ? " (gefallen, noch " + brumoDown + " Runden)" : ""));
        for (String comp : companions) {
            String[] c = comp.split("\\|", -1);
            sb.append(" · ").append(c[0]).append(" (").append(c[1]).append(") HP ")
              .append(c[2]).append("/").append(c[3]);
            if (Integer.parseInt(c[7]) > 0)
                sb.append(" (gefallen, noch ").append(c[7]).append(" Runden)");
        }
        return sb.toString();
    }

    public String promoteEnemy() {
        if (enemyHp > 0) return "";
        for (int i = 0; i < extraEnemies.size(); i++) {
            String[] e = extraEnemies.get(i).split("\\|", -1);
            if (Integer.parseInt(e[2]) > 0) {
                extraEnemies.remove(i);
                enemyDisplayName = e[0];
                enemyName = e[1];
                enemyHp = Integer.parseInt(e[2]);
                enemyMaxHp = Integer.parseInt(e[3]);
                enemyPoisonTurns = Integer.parseInt(e[7]);
                return " " + e[0] + " tritt vor! Noch " + enemiesAlive() + " Gegner.";
            }
        }
        return "";
    }

    public List<String> combatScrolls() {
        List<String> out = new ArrayList<>();
        for (String item : inventory)
            if (item.startsWith("Kampfrolle: "))
                out.add(item.substring("Kampfrolle: ".length()));
        return out;
    }

    public String useCombatScroll(String name) {
        String item = "Kampfrolle: " + name;
        if (!inventory.remove(item))
            return "Brumo: Keine Kampfrolle " + name + " im Inventar.";
        String msg;
        switch (name) {
            case "Feuersturm": {
                int dmg = rng.nextInt(7) + 6 + depth;
                enemyHp = Math.max(0, enemyHp - dmg);
                for (int i = 0; i < extraEnemies.size(); i++) {
                    String[] e = extraEnemies.get(i).split("\\|", -1);
                    e[2] = String.valueOf(Math.max(0, Integer.parseInt(e[2]) - dmg));
                    extraEnemies.set(i, String.join("|", e));
                }
                msg = "📜🔥 Feuersturm: " + dmg + " Schaden an allen Gegnern! "
                    + enemyGroupText();
                break;
            }
            case "Blitzschlag": {
                int dmg = rng.nextInt(11) + 12 + depth;
                enemyHp = Math.max(0, enemyHp - dmg);
                msg = "📜⚡ Blitzschlag: " + dmg + " Schaden an " + enemyDisplayName
                    + " (HP " + enemyHp + ").";
                break;
            }
            case "Giftwolke": {
                enemyPoisonTurns = Math.max(enemyPoisonTurns, 3);
                for (int i = 0; i < extraEnemies.size(); i++) {
                    String[] e = extraEnemies.get(i).split("\\|", -1);
                    e[7] = String.valueOf(Math.max(Integer.parseInt(e[7]), 3));
                    extraEnemies.set(i, String.join("|", e));
                }
                msg = "📜☠ Giftwolke: alle Gegner vergiftet für 3 Runden.";
                break;
            }
            case "Bärenmut":
                partyBuffTurns = 3;
                msg = "📜🐻 Bärenmut: Gruppe macht 3 Runden lang mehr Schaden.";
                break;
            default: {
                int heal = 10 + depth * 2;
                if (playerHp > 0) playerHp = Math.min(playerMaxHp, playerHp + heal);
                if (companionHp > 0)
                    companionHp = Math.min(companionMaxHp, companionHp + heal);
                for (int i = 0; i < companions.size(); i++) {
                    String[] c = companions.get(i).split("\\|", -1);
                    if (Integer.parseInt(c[2]) > 0) {
                        c[2] = String.valueOf(Math.min(Integer.parseInt(c[3]),
                            Integer.parseInt(c[2]) + heal));
                        companions.set(i, String.join("|", c));
                    }
                }
                msg = "📜✨ Heiliger Segen: Gruppe heilt " + heal + " HP.";
            }
        }
        return msg + promoteEnemy();
    }


    /** Automatic party turn: every companion acts individually. */
    public String companionTurn() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (enemiesAlive() == 0) return "Die Gruppe hält Wache.";
        int buff = partyBuffTurns > 0 ? 3 : 0;
        StringBuilder sb = new StringBuilder();
        if (companionHp > 0 && brumoDown == 0) {
            if (playerHp > 0 && playerHp <= playerMaxHp / 3
                    && companionMana >= 3 && healCooldown == 0) {
                sb.append(companionHealSpell());
            } else {
                int roll = rollD20();
                if (roll >= enemyAc() - 1) {
                    int dmg = rng.nextInt(6) + 2 + buff;
                    enemyHp = Math.max(0, enemyHp - dmg);
                    sb.append("Brumo würfelt ").append(roll)
                      .append(", stürmt vor und trifft für ").append(dmg)
                      .append(". Gegner HP: ").append(enemyHp);
                } else {
                    sb.append("Brumo würfelt ").append(roll)
                      .append(" und stolpert über seine Tatzen.");
                }
            }
        } else if (brumoDown > 0) {
            sb.append("Brumo ist gefallen (noch ").append(brumoDown).append(" Runden).");
        }
        for (int i = 0; i < companions.size(); i++) {
            if (enemiesAlive() == 0) break;
            String[] c = companions.get(i).split("\\|", -1);
            int hp = Integer.parseInt(c[2]);
            int down = Integer.parseInt(c[7]);
            if (sb.length() > 0) sb.append(" ");
            if (hp <= 0 || down > 0) {
                sb.append(c[0]).append(" ist gefallen (noch ").append(down)
                  .append(" Runden).");
                continue;
            }
            int mana = Integer.parseInt(c[4]);
            if ("Klerikerin".equals(c[1]) && mana >= 3
                    && playerHp > 0 && playerHp <= playerMaxHp / 2) {
                c[4] = String.valueOf(mana - 3);
                companions.set(i, String.join("|", c));
                int heal = rng.nextInt(6) + 6;
                playerHp = Math.min(playerMaxHp, playerHp + heal);
                sb.append("Sella wirkt Heiliges Licht auf dich (+").append(heal)
                  .append(" HP).");
                continue;
            }
            if ("Barde".equals(c[1]) && partyBuffTurns == 0 && mana >= 2) {
                c[4] = String.valueOf(mana - 2);
                companions.set(i, String.join("|", c));
                partyBuffTurns = 2;
                sb.append(c[0]).append(" spielt ein Kampflied: Gruppe macht mehr Schaden!");
                continue;
            }
            int acMod = ("Waldläufer".equals(c[1]) || "Schattenmagierin".equals(c[1]))
                ? -2 : 0;
            int roll = rollD20();
            if (roll >= enemyAc() + acMod) {
                int lo = Integer.parseInt(c[5]) + buff;
                int hi = Integer.parseInt(c[6]) + buff;
                int dmg = lo + rng.nextInt(hi - lo + 1);
                if ("Waldläufer".equals(c[1]) && roll >= 18) {
                    dmg += 4;
                    sb.append(c[0]).append(" landet einen gezielten Schuss für ")
                      .append(dmg).append("!");
                } else {
                    String verb = "Krieger".equals(c[1]) ? "schlägt zu"
                        : "Schattenmagierin".equals(c[1]) ? "wirkt Schattenblitz"
                        : "Waldläufer".equals(c[1]) ? "schießt"
                        : "Barde".equals(c[1]) ? "sticht zu" : "greift an";
                    sb.append(c[0]).append(" ").append(verb).append(" für ")
                      .append(dmg).append(".");
                }
                enemyHp = Math.max(0, enemyHp - dmg);
                if (enemyHp <= 0) sb.append(promoteEnemy());
            } else {
                sb.append(c[0]).append(" verfehlt.");
            }
        }
        return sb.length() > 0 ? sb.toString() : "Die Gruppe hält Wache.";
    }

    public String enemyTurn() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (enemiesAlive() == 0) return claimLoot();
        StringBuilder sb = new StringBuilder();
        List<String[]> attackers = new ArrayList<>();
        if (enemyHp > 0) {
            if (enemyStunned) {
                enemyStunned = false;
                sb.append(enemyDisplayName).append(" ist betäubt und setzt aus.");
            } else {
                attackers.add(new String[]{enemyDisplayName, enemyName, "1"});
            }
        }
        for (String e : extraEnemies) {
            String[] p = e.split("\\|", -1);
            if (Integer.parseInt(p[2]) > 0)
                attackers.add(new String[]{p[0], p[1], "0"});
        }
        int atkBonus = Math.min(6, depth - 1);
        for (String[] atk : attackers) {
            if (partyAllDown()) break;
            String target = randomPartyTarget();
            if (target == null) break;
            int ac = "player".equals(target) ? playerAc() : 11;
            int roll = rollD20();
            if (sb.length() > 0) sb.append(" ");
            if (roll + atkBonus < ac) {
                sb.append(atk[0]).append(" würfelt ").append(roll)
                  .append(" und verfehlt.");
                continue;
            }
            int[] d = enemyDmgFor(atk[1]);
            int dmg = d[0] + enemyDmgBonus + rng.nextInt(d[1] - d[0] + 1);
            boolean primary = "1".equals(atk[2]);
            if (primary && enemyAngry) dmg += 2;
            if (primary && enemySlowed) {
                dmg = Math.max(1, dmg - 3); enemySlowed = false;
            }
            if ("player".equals(target) && guarding) {
                dmg = Math.max(1, dmg / 2); guarding = false;
            }
            sb.append(hurtParty(target, dmg, atk[0]));
            if ("player".equals(target) && hasSpecial("Dornen") && primary
                    && enemyHp > 0) {
                enemyHp = Math.max(0, enemyHp - 2);
                sb.append(" Dornen werfen 2 Schaden zurück. Gegner HP: ")
                  .append(enemyHp).append(".");
            }
        }
        String msg = sb.toString() + statusTick();
        if (partyAllDown()) {
            finished = true;
            msg += " Die ganze Gruppe ist gefallen. Durchlauf beendet – "
                + "neuer Durchlauf, neue Assets, neues Glück.";
        }
        return msg;
    }

    private int[] enemyDmgFor(String name) {
        if ("Skelett".equals(name)) return new int[]{1, 8};
        if ("Ork".equals(name)) return new int[]{2, 8};
        if ("Kultist".equals(name)) return new int[]{2, 7};
        if ("Steingolem".equals(name)) return new int[]{3, 10};
        return new int[]{1, 6};
    }

    public boolean partyAllDown() {
        if (playerHp > 0 || companionHp > 0) return false;
        for (String c : companions)
            if (Integer.parseInt(c.split("\\|", -1)[2]) > 0) return false;
        return true;
    }

    private String randomPartyTarget() {
        List<String> targets = new ArrayList<>();
        if (playerHp > 0) targets.add("player");
        if (companionHp > 0) targets.add("brumo");
        for (String c : companions) {
            String[] p = c.split("\\|", -1);
            if (Integer.parseInt(p[2]) > 0) targets.add(p[0]);
        }
        return targets.isEmpty() ? null : targets.get(rng.nextInt(targets.size()));
    }

    /** Fallen heroes sit out 10 rounds; prayer shrine revives instantly. */
    private String hurtParty(String target, int dmg, String attacker) {
        if ("player".equals(target)) {
            playerHp = Math.max(0, playerHp - dmg);
            String line = attacker + " trifft dich für " + dmg
                + ". Deine HP: " + playerHp + ".";
            if (playerHp <= 0 && playerDown == 0) {
                playerDown = DOWN_ROUNDS;
                line += " Du fällst! " + DOWN_ROUNDS
                    + " Runden aussetzen – oder ein Betschrein belebt dich wieder.";
            }
            return line;
        }
        if ("brumo".equals(target)) {
            companionHp = Math.max(0, companionHp - dmg);
            String line = attacker + " trifft Brumo für " + dmg
                + ". Brumo HP: " + companionHp + ".";
            if (companionHp <= 0 && brumoDown == 0) {
                brumoDown = DOWN_ROUNDS;
                line += " Brumo fällt! " + DOWN_ROUNDS
                    + " Runden aussetzen oder Betschrein.";
            }
            return line;
        }
        for (int i = 0; i < companions.size(); i++) {
            String[] c = companions.get(i).split("\\|", -1);
            if (c[0].equals(target)) {
                int hp = Math.max(0, Integer.parseInt(c[2]) - dmg);
                c[2] = String.valueOf(hp);
                String line = attacker + " trifft " + target + " für " + dmg
                    + ". " + target + " HP: " + hp + ".";
                if (hp <= 0 && Integer.parseInt(c[7]) == 0) {
                    c[7] = String.valueOf(DOWN_ROUNDS);
                    line += " " + target + " fällt! " + DOWN_ROUNDS
                        + " Runden aussetzen oder Betschrein.";
                }
                companions.set(i, String.join("|", c));
                return line;
            }
        }
        return "";
    }

    private String statusTick() {
        String notes = "";
        if (enemyPoisonTurns > 0 && enemyHp > 0) {
            enemyPoisonTurns--;
            int poison = 3 + depth;
            enemyHp = Math.max(0, enemyHp - poison);
            notes += " Gift wirkt: -" + poison + " HP beim Gegner (HP " + enemyHp + ").";
        }
        for (int i = 0; i < extraEnemies.size(); i++) {
            String[] e = extraEnemies.get(i).split("\\|", -1);
            int poisonTurns = Integer.parseInt(e[7]);
            int hp = Integer.parseInt(e[2]);
            if (poisonTurns > 0 && hp > 0) {
                int poison = 3 + depth;
                hp = Math.max(0, hp - poison);
                e[2] = String.valueOf(hp);
                e[7] = String.valueOf(poisonTurns - 1);
                extraEnemies.set(i, String.join("|", e));
                notes += " Gift wirkt bei " + e[0] + ": -" + poison
                    + " HP (HP " + hp + ").";
            }
        }
        notes += promoteEnemy();
        if (stoneSkinTurns > 0) stoneSkinTurns--;
        if (flameBladeTurns > 0) flameBladeTurns--;
        return notes;
    }

    // --- loot: the gamemaster rolls, the state machine owns the result ---
    public String rollItem(boolean boss) {
        int roll = rng.nextInt(100) + 1 + (depth - 1) * 3 + (boss ? 30 : 0);
        int rarity = roll > 97 ? 3 : roll > 85 ? 2 : roll > 55 ? 1 : 0;
        int slot = rng.nextInt(3);
        int power = RARITY_POWER[rarity] + (depth - 1) / 2 + rng.nextInt(2);
        String special = rarity == 0 ? "" : SPECIALS[slot][rng.nextInt(3)];
        String prefix = (!chapterLootPrefix.isEmpty() && rng.nextInt(100) + 1 <= 60)
            ? chapterLootPrefix : ITEM_PREFIX[rarity][rng.nextInt(4)];
        String name = prefix + "-"
            + ITEM_BASES[slot][rng.nextInt(ITEM_BASES[slot].length)] + " "
            + ITEM_SUFFIX[rng.nextInt(ITEM_SUFFIX.length)];
        int value = RARITY_VALUE[rarity] + power * 3;
        return name + "|" + SLOTS[slot] + "|" + RARITIES[rarity] + "|"
            + power + "|" + special + "|" + value;
    }

    private String equippedInSlot(String slot) {
        if ("weapon".equals(slot)) return weaponItem;
        if ("armor".equals(slot)) return armorItem;
        return amuletItem;
    }
    private void setEquipped(String slot, String item) {
        if ("weapon".equals(slot)) weaponItem = item;
        else if ("armor".equals(slot)) armorItem = item;
        else {
            int oldPower = itemPower(amuletItem);
            playerMaxMana = Math.max(1, playerMaxMana
                - Math.min(6, oldPower) + Math.min(6, itemPower(item)));
            playerMana = Math.min(playerMana, playerMaxMana);
            amuletItem = item;
        }
    }

    /** Auto-equip when strictly better; otherwise it waits in the loot bag. */
    public String addItem(String item) {
        String slot = itemSlot(item);
        String current = equippedInSlot(slot);
        if (current.isEmpty() || itemPower(item) > itemPower(current)) {
            setEquipped(slot, item);
            String note = current.isEmpty() ? " Direkt ausgerüstet."
                : " Direkt ausgerüstet statt " + itemName(current) + ".";
            if (!current.isEmpty()) items.add(current); // replaced gear = plunder
            return itemText(item) + "." + note;
        }
        items.add(item);
        return itemText(item) + " (Plunder, Wert " + itemValue(item) + " Gold).";
    }

    /** source: "kill" | "negotiate" | "chest". */
    public String rollLoot(String source, boolean boss) {
        int gained = "negotiate".equals(source)
            ? (rng.nextInt(13) + 8) * depth
            : (rng.nextInt(11) + 5) * depth + (boss ? 25 * depth : 0);
        gold += gained;
        StringBuilder sb = new StringBuilder("Loot: +" + gained + " Gold (jetzt " + gold + ")");
        if ("kill".equals(source)) {
            // Enemies always drop supplies: 2-5 heal and 2-5 mana potions.
            int healPotions = 2 + rng.nextInt(4) + (boss ? 3 : 0);
            int manaPotions = 2 + rng.nextInt(4) + (boss ? 3 : 0);
            for (int i = 0; i < healPotions; i++) inventory.add("Heiltrank");
            for (int i = 0; i < manaPotions; i++) inventory.add("Manatrank");
            sb.append(" · +").append(healPotions).append(" Heiltränke");
            sb.append(" · +").append(manaPotions).append(" Manatränke");
            if (rng.nextInt(100) + 1 <= 20) {
                inventory.add("Wiederbelebungsrolle");
                sb.append(" · +1 Wiederbelebungsrolle");
            }
        } else {
            if (rng.nextInt(100) + 1 <= 20) {
                inventory.add("Heiltrank");
                sb.append(" · +1 Heiltrank");
            }
            if (rng.nextInt(100) + 1 <= 15) {
                inventory.add("Manatrank");
                sb.append(" · +1 Manatrank");
            }
        }
        // Enemies always drop gear/plunder.
        int itemChance = (boss || "chest".equals(source)
            || "kill".equals(source)) ? 100 : 50;
        if (rng.nextInt(100) + 1 <= itemChance) {
            sb.append(" · ").append(addItem(rollItem(boss)));
        }
        int scrollChance = boss ? 100 : "chest".equals(source) ? 50
            : "kill".equals(source) ? 30 : 15;
        if (rng.nextInt(100) + 1 <= scrollChance) {
            String skillId = SKILL_IDS[6 + rng.nextInt(SKILL_IDS.length - 6)];
            String scroll = "Fertigkeitsrolle: " + SKILL_NAMES[skillIndex(skillId)];
            inventory.add(scroll);
            sb.append(" · 📜 ").append(scroll)
                .append(skills.contains(skillId)
                    ? " (Level steigt beim Lesen)" : " (neue Fertigkeit!)");
        }
        if (rng.nextInt(100) + 1 <= 25) {
            String scroll = COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)];
            inventory.add("Kampfrolle: " + scroll);
            sb.append(" · 📜 Kampfrolle: ").append(scroll)
              .append(" (").append(combatScrollDesc(scroll)).append(")");
        }
        lastLoot = sb.toString();
        return lastLoot;
    }

    /** Cleared 10-room passage: rich guaranteed dungeon reward. */
    public String chapterReward() {
        int gained = 150 + rng.nextInt(151) + chapter * 50;
        gold += gained;
        int healPotions = 10 + rng.nextInt(6);
        int manaPotions = 10 + rng.nextInt(6);
        for (int i = 0; i < healPotions; i++) inventory.add("Heiltrank");
        for (int i = 0; i < manaPotions; i++) inventory.add("Manatrank");
        StringBuilder sb = new StringBuilder("Passagen-Belohnung: +" + gained
            + " Gold (jetzt " + gold + ") · +" + healPotions + " Heiltränke · +"
            + manaPotions + " Manatränke");
        String[] slots = {"weapon", "weapon", "armor", "amulet"};
        for (String slot : slots) {
            String[] f = rollItem(true).split("\\|", -1);
            f[1] = slot;
            sb.append(" · ").append(addItem(String.join("|", f)));
        }
        for (int i = 0; i < 3; i++) {
            String scroll = COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)];
            inventory.add("Kampfrolle: " + scroll);
            sb.append(" · 📜 Kampfrolle: ").append(scroll);
        }
        for (int i = 0; i < 2; i++) {
            String skillId = SKILL_IDS[6 + rng.nextInt(SKILL_IDS.length - 6)];
            String scroll = "Fertigkeitsrolle: " + SKILL_NAMES[skillIndex(skillId)];
            inventory.add(scroll);
            sb.append(" · 📜 ").append(scroll);
        }
        lastLoot = sb.toString();
        return lastLoot;
    }

    public String traderStockText() {
        if (traderStock.isEmpty()) return "leer";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < traderStock.size(); i++) {
            if (i > 0) sb.append("; ");
            sb.append(i + 1).append(". ").append(itemText(traderStock.get(i)))
              .append(" für ").append(40 + itemPower(traderStock.get(i)) * 15)
              .append(" Gold");
        }
        return sb.toString();
    }

    public String buyStock(int index) {
        if (index < 0 || index >= traderStock.size())
            return "Mira: \u201eDas Stück ist weg, Held.\u201c";
        String item = traderStock.get(index);
        int price = 40 + itemPower(item) * 15;
        if (gold < price)
            return "Mira: \u201e" + price + " Gold, du hast " + gold
                + ". Plunder verkaufen hilft.\u201c";
        gold -= price;
        traderStock.remove(index);
        return "Mira verkauft für " + price + " Gold: " + addItem(item);
    }

    public String claimLoot() {
        if (lootClaimed) return "Der Gegner ist besiegt. Der Loot ist schon eingesammelt.";
        lootClaimed = true;
        kills++;
        boolean boss = room >= ROOM_NAMES.length - 1;
        String msg = "Gegnergruppe besiegt! " + rollLoot("kill", boss);
        lastLoot = msg;
        if (hasSpecial("Honigsegen")) {
            int heal = Math.min(4, playerMaxHp - playerHp);
            if (heal > 0) {
                playerHp += heal;
                msg += " Honigsegen heilt dich um " + heal + " HP.";
            }
        }
        return msg;
    }

    public String equipBest() {
        StringBuilder sb = new StringBuilder();
        for (String slot : SLOTS) {
            String best = "";
            for (String item : items) {
                if (slot.equals(itemSlot(item))
                        && (best.isEmpty() || itemPower(item) > itemPower(best))) best = item;
            }
            if (!best.isEmpty()) {
                String current = equippedInSlot(slot);
                if (current.isEmpty() || itemPower(best) > itemPower(current)) {
                    items.remove(best);
                    setEquipped(slot, best);
                    if (!current.isEmpty()) items.add(current); // replaced gear = plunder
                    if (sb.length() > 0) sb.append("; ");
                    sb.append(itemText(best));
                }
            }
        }
        return sb.length() > 0 ? "Beste Ausrüstung angelegt: " + sb
            + ". Abgelegtes ist jetzt Plunder."
            : "Brumo: Nichts Besseres im Plunder, Spetzl.";
    }

    public String sellLoot() {
        if (items.isEmpty())
            return "Brumo: Kein Plunder da. Erst Gegner looten, dann verkaufen.";
        int total = 0;
        for (String item : items) total += itemValue(item);
        int count = items.size();
        items.clear();
        gold += total;
        return "Plunder verkauft: " + count + " Item(s) für "
            + total + " Gold. Gold jetzt: " + gold + ".";
    }

    public String inventoryText() {
        StringBuilder bag = new StringBuilder();
        for (String item : items) {
            if (bag.length() > 0) bag.append("; ");
            bag.append(itemText(item));
        }
        return chapterTitle + ". Ziel: " + chapterGoal
            + " Räume abgeschlossen: " + roomsCompleted
            + " (nächstes Kapitel in " + (10 - roomsCompleted % 10) + "). "
            + skillsText() + " Ebene " + depth + " (" + theme() + "), Gold " + gold + ", Ruf "
            + reputation + ", Siege " + kills + ". Ausrüstung: Waffe "
            + itemText(weaponItem) + " | Rüstung " + itemText(armorItem)
            + " | Amulett " + itemText(amuletItem) + ". Gruppe: " + partyText()
            + ". Inventar: " + inventory
            + ". Plunder: " + (bag.length() == 0 ? "leer" : bag.toString()) + ".";
    }

    private void spawnRoom() {
        if (passageTrader) {
            passageTrader = false;
            encounter = "trader";
        } else if (room >= ROOM_NAMES.length - 1) {
            encounter = "combat";
        } else {
            int roll = rng.nextInt(100) + 1;
            encounter = roll <= 50 ? "combat" : roll <= 65 ? "crossroads"
                : roll <= 80 ? "trader" : roll <= 90 ? "shrine" : "wanderer";
        }
        encounterResolved = false;
        npcName = "trader".equals(encounter) ? "Mira"
            : "wanderer".equals(encounter) ? "Jorin"
            : "shrine".equals(encounter) ? "Schreinwächterin Luma" : "";
        if ("trader".equals(encounter)) {
            traderStock.clear();
            for (int i = 0; i < 6; i++) traderStock.add(rollItem(false));
        }
        if ("combat".equals(encounter)) {
            spawnEnemy();
        } else {
            enemyHp = 0; enemyMaxHp = 0;
            extraEnemies.clear();
            enemyNeutral = false; enemyAngry = false; lootClaimed = true;
        }
    }

    public String encounterText() {
        if ("crossroads".equals(encounter))
            return "Wegkreuzung: Links riecht es nach Kampf und Loot, rechts ist es "
                + "still, geradeaus glänzt etwas im Dunkeln. Wohin?";
        if ("trader".equals(encounter))
            return "Mira die Händlerin klappt ihren Karren auf. \u201eHeiltrank 15, "
                + "Manatrank 12, Item 60, Kampfrolle 50, Fertigkeitsrolle 80, "
                + "Gefährte anheuern " + hireCost() + " Gold. Oder verkauf mir "
                + "deinen Plunder, Held.\u201c";
        if ("shrine".equals(encounter))
            return "Ein alter Schrein. Schreinwächterin Luma nickt dir zu. "
                + "\u201eBete am Betschrein – Gefallene kommen zurück. "
                + "Oder opfere 20 Gold.\u201c";
        if ("wanderer".equals(encounter))
            return "Jorin der Wanderer teilt sein Feuer. \u201eSetz dich. Ich kenne "
                + "Geschichten über diese Ebene.\u201c";
        return "";
    }

    private String buy(int price, String item) {
        if (gold < price) return "Mira: \u201e" + item + " kostet " + price
            + " Gold, du hast " + gold + ".\u201c";
        gold -= price;
        inventory.add(item);
        return "Gekauft: " + item + " für " + price + " Gold. Gold jetzt: " + gold + ".";
    }

    public String encounterAction(String action) {
        String a = action.toLowerCase();
        if ("crossroads".equals(encounter)) {
            if (a.contains("links")) {
                encounter = "combat";
                spawnEnemy();
                enemyMaxHp += 4; enemyHp = enemyMaxHp;
                return "Links: " + enemyDisplayName + " (HP " + enemyHp
                    + ") versperrt den Weg. Kampf um besseren Loot!";
            }
            if (a.contains("rechts")) {
                int heal = Math.min(6, playerMaxHp - playerHp);
                playerHp += heal;
                encounterResolved = true;
                return "Rechts: ruhiger Weg, Brumo findet Honig. Du heilst " + heal + " HP.";
            }
            if (a.contains("geradeaus")) {
                int roll = rollD20();
                encounterResolved = true;
                if (roll >= 11)
                    return "Geradeaus: Geschick " + roll + " – du entschärfst die Falle. "
                        + rollLoot("chest", false);
                playerHp = Math.max(1, playerHp - 5);
                return "Geradeaus: Geschick " + roll
                    + " – Falle! 5 Schaden. Brumo zieht dich raus.";
            }
            return "Brumo: Links, rechts oder geradeaus, Spetzl?";
        }
        if ("trader".equals(encounter)) {
            if (a.contains("gehen") || a.contains("verlassen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Mira: \u201eGute Reise. Komm wieder, wenn der Beutel schwer ist.\u201c Dialog beendet.";
            }
            if (a.contains("verkauf")) return sellLoot();
            if (a.contains("heiltrank")) return buy(15, "Heiltrank");
            if (a.contains("manatrank")) return buy(12, "Manatrank");
            if (a.contains("sortiment")) {
                int idx = 0;
                for (char c : a.toCharArray()) if (Character.isDigit(c)) idx = c - '1';
                return buyStock(idx);
            }
            if (a.contains("anheuer") || a.contains("gefährte")) return hireCompanion();
            if (a.contains("kampfrolle")) {
                if (gold < 50) return "Mira: \u201eKampfrolle kostet 50 Gold, du hast "
                    + gold + ".\u201c";
                gold -= 50;
                String scroll = COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)];
                inventory.add("Kampfrolle: " + scroll);
                return "Mira verkauft: 📜 Kampfrolle: " + scroll
                    + " (" + combatScrollDesc(scroll) + ")";
            }
            if (a.contains("rolle") || a.contains("fertigkeit") || a.contains("skill")) {
                if (gold < 80) return "Mira: \u201eFertigkeitsrolle kostet 80 Gold, du hast "
                    + gold + ".\u201c";
                gold -= 80;
                String skillId = SKILL_IDS[6 + rng.nextInt(SKILL_IDS.length - 6)];
                String scroll = "Fertigkeitsrolle: " + SKILL_NAMES[skillIndex(skillId)];
                inventory.add(scroll);
                return "Mira zieht eine Rolle hervor: 📜 " + scroll + ". Lies sie im Inventar.";
            }
            if (a.contains("item") || a.contains("ausrüstung")) {
                if (gold < 60) return "Mira: \u201e60 Gold fürs Item, du hast " + gold
                    + ". Loot verkaufen hilft.\u201c";
                gold -= 60;
                return "Mira würfelt ein Item aus ihrem Karren: " + addItem(rollItem(false));
            }
            return "Mira: \u201eHeiltrank, Manatrank, Item – oder verkauf mir deinen Loot.\u201c";
        }
        if ("shrine".equals(encounter)) {
            if (a.contains("gehen") || a.contains("verlassen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Luma: \u201eDer Schrein bleibt. Du gehst.\u201c Dialog beendet.";
            }
            if (a.contains("opfer")) {
                if (gold < 20) return "Luma: \u201e20 Gold Opfer, du hast " + gold
                    + ". Beten ist frei.\u201c";
                gold -= 20;
                String revived = reviveFallen();
                playerHp = playerMaxHp;
                companionHp = companionMaxHp;
                for (int i = 0; i < companions.size(); i++) {
                    String[] c = companions.get(i).split("\\|", -1);
                    c[2] = c[3];
                    companions.set(i, String.join("|", c));
                }
                reputation += 1;
                encounterResolved = true;
                return "Opfer angenommen: Gruppe voll geheilt, Ruf +1. Luma lächelt."
                    + (revived.isEmpty() ? "" : " Wiederbelebt: " + revived + ".");
            }
            if (a.contains("bet")) {
                String revived = reviveFallen();
                int heal = Math.min(8, playerMaxHp - playerHp);
                playerHp += heal;
                playerMana = playerMaxMana;
                companionMana = companionMaxMana;
                encounterResolved = true;
                return "Betschrein: +" + heal + " HP, Mana voll."
                    + (revived.isEmpty() ? ""
                        : " Verlorene Helden wiederbelebt: " + revived + "!");
            }
            return "Luma: \u201eBeten, opfern oder gehen.\u201c";
        }
        if ("wanderer".equals(encounter)) {
            if (a.contains("gehen") || a.contains("verlassen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Jorin: \u201ePass auf dich und den Bären auf.\u201c Dialog beendet.";
            }
            if (a.contains("anheuer") || a.contains("mitkommen")
                    || a.contains("gefährte")) return hireCompanion();
            if (a.contains("red") || a.contains("geschichte") || a.contains("erzähl")) {
                int roll = rollD20() + luckBonus();
                if (roll >= 12 && !inventory.contains("Heiltrank")) {
                    inventory.add("Heiltrank");
                    return "Jorin (Charisma " + roll + "): \u201eDu gefällst mir.\u201c "
                        + "Er schenkt dir einen Heiltrank und warnt: Der Boss hasst "
                        + "Verhandlungen, wenn er noch stark ist.";
                }
                return "Jorin (Charisma " + roll + "): \u201eTipp vom Weg: Schwäche "
                    + "Gegner erst, dann verhandle. Und verkauf Loot, statt ihn zu horten.\u201c";
            }
            return "Jorin: \u201eFrag mich nach einer Geschichte – oder zieh weiter.\u201c";
        }
        return "Brumo: Hier ist Kampf, keine Begegnung.";
    }

    private void spawnEnemy() {
        enemyName = ROOM_ENEMIES[room % ROOM_ENEMIES.length];
        if (depth > 1 && room == 0) enemyName = "Ork";
        enemyMaxHp = enemyBaseHp() + rng.nextInt(5) + (depth - 1) * 6 + room * 2;
        enemyHp = enemyMaxHp;
        enemyAcBonus = Math.min(4, (depth - 1) / 2);
        enemyDmgBonus = Math.min(5, depth - 1);
        enemyDisplayName = (chapter > 1 && !chapterEnemyAdj.isEmpty())
            ? chapterEnemyAdj + "-" + enemyName : enemyName;
        if (chapter > 1) {
            enemyMaxHp += (chapter - 1) * 3;
            enemyHp = enemyMaxHp;
        }
        enemyNeutral = false;
        enemyAngry = false;
        lootClaimed = false;
        // Enemy group grows with depth/chapter/room, up to 5; boss gets minions.
        boolean bossRoom = room >= ROOM_NAMES.length - 1;
        int count;
        if (bossRoom) {
            count = Math.min(MAX_ENEMIES, 1 + (chapter - 1) + (depth > 1 ? 1 : 0));
        } else {
            count = 1 + rng.nextInt(Math.min(2, depth - 1 + chapter - 1) + 1);
            if (room >= 3 && rng.nextInt(100) + 1 <= 35) count++;
            String diff = difficulty();
            if ("schonend".equals(diff)) count = Math.max(1, count - 1);
            else if ("elite".equals(diff) && room >= 2) count++;
            count = Math.min(MAX_ENEMIES, count);
        }
        extraEnemies.clear();
        String[] minions = {"Goblin", "Skelett", "Höhlenspinne", "Kultist"};
        for (int i = 0; i < count - 1; i++) {
            String mtype = minions[rng.nextInt(minions.length)];
            int baseHp = "Skelett".equals(mtype) ? 18
                : "Höhlenspinne".equals(mtype) ? 12
                : "Kultist".equals(mtype) ? 16 : 14;
            int mhp = baseHp + (depth - 1) * 4 + (chapter - 1) * 3;
            String mname = (chapter > 1 && !chapterEnemyAdj.isEmpty())
                ? chapterEnemyAdj + "-" + mtype : mtype;
            extraEnemies.add(mname + " " + (i + 2) + "|" + mtype + "|" + mhp
                + "|" + mhp + "|0|0|0|0");
        }
    }

    public String nextRoom() {
        if (finished) return "Das Abenteuer ist beendet. Starte einen neuen Durchlauf.";
        if ("combat".equals(encounter) && enemiesAlive() > 0 && !enemyNeutral)
            return "Die Gegnergruppe lebt noch. Erst kämpfen oder verhandeln, dann weiter.";
        if (!"combat".equals(encounter) && !encounterResolved)
            return "Brumo: Erst hier entscheiden oder den Dialog beenden, dann weiter.";
        String prefix = "";
        if (enemiesAlive() == 0 && !lootClaimed && "combat".equals(encounter)) prefix = claimLoot() + " ";
        roomsCompleted++;
        if (roomsCompleted % 10 == 0) {
            chapter++;
            prefix += generateChapter() + " ";
            prefix += chapterReward() + " ";
            passageTrader = true;
            prefix += "Die Passage ist frei – und da wartet schon ein Händler. ";
        }
        if (room >= ROOM_NAMES.length - 1) {
            // Endless: throne room cleared -> next Ebene, new assets.
            depth++;
            room = 0;
            int heal = playerMaxHp / 2;
            playerHp = Math.min(playerMaxHp, playerHp + heal);
            companionHp = companionMaxHp;
            playerMana = playerMaxMana;
            companionMana = companionMaxMana;
            spawnRoom();
            return prefix + "Ebene gemeistert! Brumo findet einen Honigtopf. "
                + "Ihr steigt hinab: Ebene " + depth + " – " + theme() + ". "
                + THEME_TEXTS[(depth - 1) % THEME_TEXTS.length]
                + " Du heilst " + heal + " HP, Brumo ist wieder fit. "
                + "Neue Gegner, neuer Loot. " + ROOM_NAMES[0] + ": "
                + ("combat".equals(encounter)
                    ? "Gegnergruppe: " + enemyGroupText() + "."
                    : encounterText());
        }
        room++;
        spawnRoom();
        String msg = prefix + "Ebene " + depth + ", Raum " + (room + 1) + ": "
            + ROOM_NAMES[room] + ". " + ROOM_TEXTS[room] + " "
            + ("combat".equals(encounter)
                ? "Gegnergruppe: " + enemyGroupText()
                : encounterText());
        if (room == 3 && inventory.remove("Knochenschlüssel")) {
            msg += " Der Knochenschlüssel passt! Geheime Truhe: " + rollLoot("chest", true);
        }
        return msg;
    }

    // Speaking is never forbidden. Dialog coordinates the fight; the state
    // machine decides what a request actually does, the LLM only narrates.
    /** Resource principle: least HP left benefits first. "" = all full. */
    public String healTarget() {
        String best = "";
        int bestHp = Integer.MAX_VALUE;
        if (playerDown == 0 && playerHp < playerMaxHp && playerHp < bestHp) {
            bestHp = playerHp; best = "du";
        }
        if (brumoDown == 0 && companionHp < companionMaxHp && companionHp < bestHp) {
            bestHp = companionHp; best = "Brumo";
        }
        for (String c : companions) {
            String[] f = c.split("\\|", -1);
            int hp = Integer.parseInt(f[2]), max = Integer.parseInt(f[3]);
            int down = Integer.parseInt(f[7]);
            if (down == 0 && hp < max && hp < bestHp) {
                bestHp = hp; best = f[0];
            }
        }
        return best;
    }

    public String applyHeal(String target, int heal) {
        if (target.equals("du")) {
            playerHp = Math.min(playerMaxHp, playerHp + heal);
            return playerHp + "/" + playerMaxHp;
        }
        if (target.equals("Brumo")) {
            companionHp = Math.min(companionMaxHp, companionHp + heal);
            return companionHp + "/" + companionMaxHp;
        }
        for (int i = 0; i < companions.size(); i++) {
            String[] f = companions.get(i).split("\\|", -1);
            if (f[0].equals(target)) {
                int max = Integer.parseInt(f[3]);
                int now = Math.min(max, Integer.parseInt(f[2]) + heal);
                f[2] = String.valueOf(now);
                companions.set(i, String.join("|", f));
                return now + "/" + max;
            }
        }
        return "";
    }

    /** Least absolute mana first. "" = all full. */
    public String manaTarget() {
        String best = "";
        int bestMana = Integer.MAX_VALUE;
        if (playerMana < playerMaxMana && playerMana < bestMana) {
            bestMana = playerMana; best = "du";
        }
        if (companionMana < companionMaxMana && companionMana < bestMana) {
            bestMana = companionMana; best = "Brumo";
        }
        for (String c : companions) {
            String[] f = c.split("\\|", -1);
            int mana = Integer.parseInt(f[4]);
            int max = mana;
            for (String[] cand : COMPANION_POOL)
                if (cand[0].equals(f[0])) max = Integer.parseInt(cand[3]);
            if (mana < max && mana < bestMana) {
                bestMana = mana; best = f[0];
            }
        }
        return best;
    }

    public String companionHealSpell() {
        String target = healTarget();
        if (target.isEmpty())
            return "Brumo: Alle unverletzt, Spetzl. Ich spare Mana und Zauber.";
        if (healCooldown > 0)
            return "Brumo: Heilzauber lädt noch (" + healCooldown + " Züge). Halte durch!";
        if (companionMana < 3)
            return "Brumo: Kein Mana mehr für Heilzauber (" + companionMana
                + "/3). Ein Heiltrank wäre jetzt die Alternative.";
        companionMana -= 3;
        healCooldown = 3;
        int heal = rng.nextInt(5) + 6;
        String hp = applyHeal(target, heal);
        return "Brumo: Ich heile dich, " + target + "! Brumo wirkt Heilzauber auf "
            + target + " (+" + heal + " HP, Mana " + companionMana + "/"
            + companionMaxMana + "). " + target + " HP: " + hp
            + ". Kein Heiltrank geopfert.";
    }

    /** Returns null for free speech: provider/LLM narrates, no state change. */
    public String parseCommand(String text) {
        String t = text.toLowerCase();
        // Damage numbers from dialogue are ignored: only skills hurt mobs.
        if (t.matches(".*\\d+\\s*(schaden|hp|treffer|punkte).*")
                || t.matches(".*(schaden|hp|treffer)\\D{0,12}\\d+.*"))
            return "Brumo: Schadenszahlen aus dem Dialog zählen nicht, Spetzl. "
                + "Nur Fertigkeiten wie Angriff machen Schaden am Gegner.";
        if (t.contains("kampfrolle")) {
            for (String name : COMBAT_SCROLLS)
                if (t.contains(name.toLowerCase())) return useCombatScroll(name);
            List<String> scrolls = combatScrolls();
            return scrolls.isEmpty()
                ? "Brumo: Keine Kampfrollen. Gegner und Mira haben welche."
                : "Brumo: Kampfrollen im Inventar: " + scrolls;
        }
        if (t.contains("alle") && t.contains("rolle")) return learnAllScrolls();
        if (t.contains("rolle") && (t.contains("lern") || t.contains("les")
                || t.contains("öffne") || t.contains("benutz")))
            return learnScroll();
        if (t.contains("fertigkeiten") || t.contains("skills") || t.contains("fähigkeiten"))
            return "Brumo: " + skillsText();
        for (String id : new ArrayList<>(skills)) {
            if (t.contains(SKILL_NAMES[skillIndex(id)].toLowerCase())
                    && !id.equals("angriff") && !id.equals("verteidigen")
                    && !id.equals("verhandeln") && !id.equals("heiltrank")
                    && !id.equals("manatrank"))
                return useSkill(id);
        }
        if (!"combat".equals(encounter) && (t.contains("links") || t.contains("rechts")
                || t.contains("geradeaus") || t.contains("kauf") || t.contains("beten")
                || t.contains("opfern") || t.contains("anheuer")
                || t.contains("kampfrolle") || t.contains("dialog beenden")
                || t.contains("verlassen") || t.contains("weitergehen")))
            return encounterAction(t);
        if (t.contains("verkauf") || t.contains("sell")) return sellLoot();
        if (t.contains("inventar") || t.contains("loot") || t.contains("ausrüstung")
                || t.contains("gold"))
            return "Brumo: " + inventoryText();
        if (t.contains("ausrüst") || t.contains("ausruest") || t.contains("equip"))
            return equipBest();
        if (t.contains("manatrank")) return useManaPotion();
        if (t.contains("heil") || t.contains("heal") || t.contains("kurier"))
            return companionHealSpell();
        if (t.contains("verteidig") || t.contains("beschütz") || t.contains("schutz")
                || t.contains("guard")) {
            guarding = true;
            return "Brumo stellt sich vor dich. Nächster Gegnertreffer: halber Schaden.";
        }
        if (t.contains("verhandel") || t.contains("frieden") || t.contains("verschon")
                || t.contains("aufgeben") || t.contains("gnade"))
            return negotiate();
        if (t.contains("greif an") || t.contains("angriff") || t.contains("attack")
                || t.contains("hau drauf"))
            return companionTurn();
        if (t.contains("trank") || t.contains("potion")) {
            if (inventory.contains("Heiltrank") && playerHp > playerMaxHp * 0.6)
                return "Brumo: Nur leicht verletzt. Frag mich lieber nach Heilzauber, "
                    + "statt den Trank zu opfern.";
            return "Brumo: Wenn es sein muss, nimm den Trank. Ich halte Wache.";
        }
        if (t.contains("status") || t.contains("wie geht"))
            return "Brumo: Ebene " + depth + ", du " + playerHp + "/" + playerMaxHp
                + " HP, ich " + companionHp + "/" + companionMaxHp + " HP und "
                + companionMana + " Mana, " + enemyName + " " + enemyHp + "/"
                + enemyMaxHp + " HP (" + condition(enemyHp, enemyMaxHp)
                + "), Gold " + gold + ".";
        return null;
    }

    /** Talking has consequences: a real Charisma roll in the state machine. */
    public String negotiate() {
        if (enemyHp <= 0) return "Brumo: Der ist schon besiegt, Spetzl. Verhandeln ist vorbei.";
        if (enemyNeutral) return "Der Gegner nickt friedlich. Der Weg ist frei.";
        int roll = rollD20() + 2 + luckBonus();
        int dc = enemyHp > enemyMaxHp / 2 ? 13 : 10;
        if (roll >= dc) {
            enemyNeutral = true;
            lootClaimed = true;
            reputation += 1;
            String key = ("Skelett".equals(enemyName) || "Steingolem".equals(enemyName))
                ? "Knochenschlüssel" : "Goblin-Goldbeutel";
            if (!inventory.contains(key)) inventory.add(key);
            return "Verhandlung: Du würfelst " + roll + " gegen SG " + dc + ". " + enemyName
                + " senkt die Waffe, überlässt dir " + key
                + " und lässt euch ziehen. Ruf +1 (jetzt " + reputation + "). "
                + rollLoot("negotiate", false);
        }
        enemyAngry = true;
        return "Verhandlung: Du würfelst " + roll + " gegen SG " + dc + ". " + enemyName
            + " lacht nur und wird wütend (+2 Schaden). Reden hat Folgen, Spetzl.";
    }

    public static String addressee(String text, String enemyName) {
        return addressee(text, enemyName, "");
    }

    /**
     * Dialogue only by name: Brumo, active enemy or active NPC.
     * Earliest mentioned name wins; no name -> no dialogue ("").
     */
    public static String addressee(String text, String enemyName, String npcName) {
        String t = text.toLowerCase();
        String best = "";
        int bestIdx = Integer.MAX_VALUE;
        int idx = t.indexOf("brumo");
        if (idx >= 0 && idx < bestIdx) { bestIdx = idx; best = "Brumo"; }
        if (npcName != null && !npcName.isEmpty()) {
            idx = t.indexOf(npcName.split(" ")[0].toLowerCase());
            if (idx >= 0 && idx < bestIdx) { bestIdx = idx; best = npcName; }
        }
        if (enemyName != null && !enemyName.isEmpty()) {
            idx = t.indexOf(enemyName.toLowerCase());
            if (idx < 0) {
                String[] parts = enemyName.split("-");
                idx = t.indexOf(parts[parts.length - 1].toLowerCase());
            }
            if (idx >= 0 && idx < bestIdx) { bestIdx = idx; best = enemyName; }
        }
        return best;
    }

    public String useReviveScroll() {
        if (!inventory.contains("Wiederbelebungsrolle"))
            return "Keine Wiederbelebungsrolle im Inventar.";
        String name = ""; int hp = 0;
        if (playerHp <= 0 || playerDown > 0) {
            playerHp = playerMaxHp / 2; playerDown = 0; name = "du"; hp = playerHp;
        } else if (companionHp <= 0 || brumoDown > 0) {
            companionHp = companionMaxHp / 2; brumoDown = 0; name = "Brumo"; hp = companionHp;
        } else {
            for (int i = 0; i < companions.size(); i++) {
                String[] f = companions.get(i).split("\\|", -1);
                int chp = Integer.parseInt(f[2]);
                int down = f.length > 6 ? Integer.parseInt(f[6]) : 0;
                if (chp <= 0 || down > 0) {
                    int max = Integer.parseInt(f[3]);
                    f[2] = String.valueOf(max / 2);
                    if (f.length > 6) f[6] = "0";
                    companions.set(i, String.join("|", f));
                    name = f[0]; hp = max / 2; break;
                }
            }
        }
        if (name.isEmpty())
            return "Brumo: Niemand gefallen, Spetzl. Rolle bleibt im Inventar.";
        inventory.remove("Wiederbelebungsrolle");
        finished = false;
        return "✨ Wiederbelebungsrolle: " + name + " steht wieder auf mit " + hp + " HP!";
    }

    public String usePotion() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (!inventory.contains("Heiltrank")) return "Kein Heiltrank mehr im Inventar.";
        String target = healTarget();
        if (target.isEmpty())
            return "Brumo: Alle unverletzt, Spetzl. Trank bleibt im Inventar.";
        inventory.remove("Heiltrank");
        int heal = rng.nextInt(7) + 10;
        String hp = applyHeal(target, heal);
        return "Heiltrank für " + target + " (+" + heal
            + " HP, wenigste HP zuerst). " + target + " HP: " + hp + ".";
    }

    public String useManaPotion() {
        if (!inventory.contains("Manatrank")) return "Kein Manatrank im Inventar.";
        String target = manaTarget();
        if (target.isEmpty())
            return "Brumo: Mana überall voll, Spetzl. Trank bleibt im Inventar.";
        inventory.remove("Manatrank");
        String mana;
        if (target.equals("du")) {
            playerMana = playerMaxMana;
            mana = playerMana + "/" + playerMaxMana;
        } else if (target.equals("Brumo")) {
            companionMana = companionMaxMana;
            mana = companionMana + "/" + companionMaxMana;
        } else {
            mana = "";
            for (int i = 0; i < companions.size(); i++) {
                String[] f = companions.get(i).split("\\|", -1);
                if (f[0].equals(target)) {
                    int max = Integer.parseInt(f[4]);
                    for (String[] cand : COMPANION_POOL)
                        if (cand[0].equals(f[0])) max = Integer.parseInt(cand[3]);
                    f[4] = String.valueOf(max);
                    companions.set(i, String.join("|", f));
                    mana = max + "/" + max;
                }
            }
        }
        return "Manatrank für " + target + " (wenigstes Mana zuerst). "
            + target + " Mana: " + mana + ".";
    }

    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("seed", seed);
            o.put("room", room);
            o.put("depth", depth);
            o.put("turn", turn);
            o.put("playerHp", playerHp);
            o.put("playerMaxHp", playerMaxHp);
            o.put("playerMana", playerMana);
            o.put("playerMaxMana", playerMaxMana);
            o.put("companionHp", companionHp);
            o.put("companionMana", companionMana);
            o.put("enemyHp", enemyHp);
            o.put("enemyMaxHp", enemyMaxHp);
            o.put("enemyAcBonus", enemyAcBonus);
            o.put("enemyDmgBonus", enemyDmgBonus);
            o.put("healCooldown", healCooldown);
            o.put("guarding", guarding);
            o.put("enemyNeutral", enemyNeutral);
            o.put("enemyAngry", enemyAngry);
            o.put("reputation", reputation);
            o.put("gold", gold);
            o.put("kills", kills);
            o.put("lootClaimed", lootClaimed);
            o.put("enemyName", enemyName);
            o.put("encounter", encounter);
            o.put("npcName", npcName);
            o.put("encounterResolved", encounterResolved);
            o.put("weaponItem", weaponItem);
            o.put("armorItem", armorItem);
            o.put("amuletItem", amuletItem);
            o.put("finished", finished);
            o.put("skills", new JSONArray(skills));
            JSONObject levels = new JSONObject();
            for (Map.Entry<String, Integer> e : skillLevels.entrySet())
                levels.put(e.getKey(), e.getValue());
            o.put("skillLevels", levels);
            JSONObject cooldowns = new JSONObject();
            for (Map.Entry<String, Integer> e : skillCooldowns.entrySet())
                cooldowns.put(e.getKey(), e.getValue());
            o.put("skillCooldowns", cooldowns);
            o.put("roomsCompleted", roomsCompleted);
            o.put("chapter", chapter);
            o.put("chapterTitle", chapterTitle);
            o.put("chapterGoal", chapterGoal);
            o.put("chapterEnemyAdj", chapterEnemyAdj);
            o.put("chapterLootPrefix", chapterLootPrefix);
            o.put("enemyDisplayName", enemyDisplayName);
            o.put("enemyPoisonTurns", enemyPoisonTurns);
            o.put("stoneSkinTurns", stoneSkinTurns);
            o.put("flameBladeTurns", flameBladeTurns);
            o.put("companions", new JSONArray(companions));
            o.put("extraEnemies", new JSONArray(extraEnemies));
            o.put("playerDown", playerDown);
            o.put("brumoDown", brumoDown);
            o.put("partyBuffTurns", partyBuffTurns);
            o.put("demonCharge", demonCharge);
            o.put("demonFormTurns", demonFormTurns);
            o.put("lastLoot", lastLoot);
            o.put("traderStock", new JSONArray(traderStock));
            o.put("passageTrader", passageTrader);
            o.put("inventory", new JSONArray(inventory));
            o.put("items", new JSONArray(items));
            o.put("log", new JSONArray(log));
            return o.toString();
        } catch (JSONException e) {
            return "{}";
        }
    }

    public static GameState fromJson(String text) {
        try {
            JSONObject o = new JSONObject(text);
            GameState g = new GameState(o.optLong("seed", System.currentTimeMillis()));
            g.room = o.optInt("room", 0);
            g.depth = o.optInt("depth", 1);
            g.turn = o.optInt("turn", 0);
            g.playerHp = o.optInt("playerHp", 30);
            g.playerMaxHp = o.optInt("playerMaxHp", 30);
            g.playerMana = o.optInt("playerMana", 10);
            g.playerMaxMana = o.optInt("playerMaxMana", 10);
            g.companionHp = o.optInt("companionHp", 24);
            g.companionMana = o.optInt("companionMana", 6);
            g.enemyHp = o.optInt("enemyHp", 14);
            g.enemyMaxHp = o.optInt("enemyMaxHp", Math.max(14, g.enemyHp));
            g.enemyAcBonus = o.optInt("enemyAcBonus", 0);
            g.enemyDmgBonus = o.optInt("enemyDmgBonus", 0);
            g.healCooldown = o.optInt("healCooldown", 0);
            g.guarding = o.optBoolean("guarding", false);
            g.enemyNeutral = o.optBoolean("enemyNeutral", false);
            g.enemyAngry = o.optBoolean("enemyAngry", false);
            g.reputation = o.optInt("reputation", 0);
            g.gold = o.optInt("gold", 0);
            g.kills = o.optInt("kills", 0);
            g.lootClaimed = o.optBoolean("lootClaimed", false);
            g.enemyName = o.optString("enemyName", "Goblin");
            g.encounter = o.optString("encounter", "combat");
            g.npcName = o.optString("npcName", "");
            g.encounterResolved = o.optBoolean("encounterResolved", false);
            g.weaponItem = o.optString("weaponItem", g.weaponItem);
            g.armorItem = o.optString("armorItem", g.armorItem);
            g.amuletItem = o.optString("amuletItem", "");
            g.finished = o.optBoolean("finished", false);
            JSONArray sk = o.optJSONArray("skills");
            if (sk != null && sk.length() > 0) {
                g.skills.clear();
                for (int i = 0; i < sk.length(); i++) g.skills.add(sk.optString(i));
                if (!g.skills.contains("daemonenform")) g.skills.add(4, "daemonenform");
            }
            JSONObject levels = o.optJSONObject("skillLevels");
            if (levels != null) {
                java.util.Iterator<String> keys = levels.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    g.skillLevels.put(k, levels.optInt(k, 1));
                }
            }
            JSONObject cooldowns = o.optJSONObject("skillCooldowns");
            if (cooldowns != null) {
                java.util.Iterator<String> keys = cooldowns.keys();
                while (keys.hasNext()) {
                    String k = keys.next();
                    g.skillCooldowns.put(k, cooldowns.optInt(k, 0));
                }
            }
            g.roomsCompleted = o.optInt("roomsCompleted", 0);
            g.chapter = o.optInt("chapter", 1);
            g.chapterTitle = o.optString("chapterTitle", g.chapterTitle);
            g.chapterGoal = o.optString("chapterGoal", g.chapterGoal);
            g.chapterEnemyAdj = o.optString("chapterEnemyAdj", "");
            g.chapterLootPrefix = o.optString("chapterLootPrefix", "");
            g.enemyDisplayName = o.optString("enemyDisplayName", g.enemyName);
            g.enemyPoisonTurns = o.optInt("enemyPoisonTurns", 0);
            g.stoneSkinTurns = o.optInt("stoneSkinTurns", 0);
            g.flameBladeTurns = o.optInt("flameBladeTurns", 0);
            JSONArray comp = o.optJSONArray("companions");
            if (comp != null) for (int i = 0; i < comp.length(); i++)
                g.companions.add(comp.optString(i));
            JSONArray extra = o.optJSONArray("extraEnemies");
            if (extra != null) for (int i = 0; i < extra.length(); i++)
                g.extraEnemies.add(extra.optString(i));
            g.playerDown = o.optInt("playerDown", 0);
            g.brumoDown = o.optInt("brumoDown", 0);
            g.partyBuffTurns = o.optInt("partyBuffTurns", 0);
            g.demonCharge = o.optInt("demonCharge", 40);
            g.demonFormTurns = o.optInt("demonFormTurns", 0);
            g.lastLoot = o.optString("lastLoot", "");
            JSONArray stock = o.optJSONArray("traderStock");
            if (stock != null) for (int i = 0; i < stock.length(); i++)
                g.traderStock.add(stock.optString(i));
            g.passageTrader = o.optBoolean("passageTrader", false);
            g.inventory.clear();
            JSONArray inv = o.optJSONArray("inventory");
            if (inv != null) for (int i = 0; i < inv.length(); i++) g.inventory.add(inv.optString(i));
            g.items.clear();
            JSONArray it = o.optJSONArray("items");
            if (it != null) for (int i = 0; i < it.length(); i++) g.items.add(it.optString(i));
            g.log.clear();
            JSONArray lg = o.optJSONArray("log");
            if (lg != null) for (int i = 0; i < lg.length(); i++) g.log.add(lg.optString(i));
            g.rng = new Random(g.seed + g.turn + g.depth * 7919L);
            return g;
        } catch (JSONException e) {
            return new GameState(System.currentTimeMillis());
        }
    }
}
