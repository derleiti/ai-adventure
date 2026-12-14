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
        "angriff", "verteidigen", "verhandeln", "brumo_heil", "heiltrank", "manatrank",
        "wirbelwind", "feuerball", "eislanze", "schattenschritt", "blutrausch",
        "donnerfaust", "giftpfeil", "honigregen", "schildwall", "steinhaut",
        "flammenklinge", "baerensegen"
    };
    public static final String[] SKILL_NAMES = {
        "Angriff", "Verteidigen", "Verhandeln", "Brumo: Heilzauber", "Heiltrank", "Manatrank",
        "Wirbelwind", "Feuerball", "Eislanze", "Schattenschritt", "Blutrausch",
        "Donnerfaust", "Giftpfeil", "Honigregen", "Schildwall", "Steinhaut",
        "Flammenklinge", "Bärensegen"
    };
    public static final String[] SKILL_ICONS = {
        "⚔", "🛡", "🤝", "🐻", "🧪", "🔮",
        "🌪", "🔥", "❄", "🌑", "🩸", "⚡", "☠", "🍯", "🧱", "🪨", "🗡", "✨"
    };
    public static final int[] SKILL_MANA = {0,0,0,0,0,0, 3,4,3,3,0,4,2,4,2,3,3,5};
    public static final int[] SKILL_CD = {0,1,2,3,1,1, 3,2,3,4,4,4,3,4,4,5,5,6};
    public static final String[] SKILL_DESC = {
        "Waffenangriff mit deiner ausgerüsteten Waffe.",
        "Brumo stellt sich vor dich: nächster Treffer halber Schaden.",
        "Charisma-Wurf: Frieden, Loot und Ruf – oder Wut.",
        "Brumo heilt dich für 3 von seinem Mana.",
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
    public String chapterTitle = "Kapitel 1: Das Erwachen";
    public String chapterGoal = "Finde: Honigkrone beim vergessenen Thron.";
    public String chapterEnemyAdj = "";
    public String chapterLootPrefix = "";
    public String enemyDisplayName = "Goblin";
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
        for (int i = 0; i < 6; i++) skills.add(SKILL_IDS[i]);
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
            if (id.equals("brumo_heil")) usable = companionMana >= 3 && healCooldown == 0;
            if (usable) skillCooldowns.put(id, SKILL_CD[idx]);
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

    public String companionTurn() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (companionHp <= 0 || enemyHp <= 0) return "Brumo hält Wache.";
        int roll = rollD20();
        if (roll >= enemyAc() - 1) {
            int dmg = rng.nextInt(6) + 2;
            enemyHp = Math.max(0, enemyHp - dmg);
            return "Brumo würfelt " + roll + ", stürmt vor und trifft für " + dmg
                + ". Gegner HP: " + enemyHp;
        }
        return "Brumo würfelt " + roll + " und stolpert über seine Tatzen.";
    }

    public String enemyTurn() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (enemyHp <= 0) return claimLoot();
        if (enemyStunned) {
            enemyStunned = false;
            return enemyName + " ist betäubt und setzt aus." + statusTick();
        }
        int atkBonus = Math.min(6, depth - 1);
        int roll = rollD20();
        if (roll + atkBonus >= playerAc()) {
            int[] d = enemyBaseDmg();
            int dmg = d[0] + enemyDmgBonus
                + rng.nextInt(d[1] - d[0] + 1);
            if (enemyAngry) dmg += 2;
            if (enemySlowed) { dmg = Math.max(1, dmg - 3); enemySlowed = false; }
            if (guarding) { dmg = Math.max(1, dmg / 2); guarding = false; }
            playerHp = Math.max(0, playerHp - dmg);
            String msg = enemyName + " würfelt " + roll + " (gegen deine RK "
                + playerAc() + ") und trifft dich für " + dmg + ". Deine HP: " + playerHp;
            if (hasSpecial("Dornen") && enemyHp > 0) {
                enemyHp = Math.max(0, enemyHp - 2);
                msg += " Dornen werfen 2 Schaden zurück. Gegner HP: " + enemyHp + ".";
            }
            if (playerHp <= 0) {
                finished = true;
                msg += " Du fällst. Brumo zieht dich heraus. Durchlauf beendet – "
                    + "neuer Durchlauf, neue Assets, neues Glück.";
            }
            return msg + statusTick();
        }
        return enemyName + " würfelt " + roll + " (gegen deine RK " + playerAc()
            + ") und verfehlt dich." + statusTick();
    }

    private String statusTick() {
        String notes = "";
        if (enemyPoisonTurns > 0 && enemyHp > 0) {
            enemyPoisonTurns--;
            int poison = 3 + depth;
            enemyHp = Math.max(0, enemyHp - poison);
            notes += " Gift wirkt: -" + poison + " HP beim Gegner (HP " + enemyHp + ").";
        }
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
            if (!current.isEmpty() && itemPower(current) > 0) items.add(current);
            return itemText(item) + "." + note;
        }
        items.add(item);
        return itemText(item) + " (im Loot-Beutel, Wert " + itemValue(item) + " Gold).";
    }

    /** source: "kill" | "negotiate" | "chest". */
    public String rollLoot(String source, boolean boss) {
        int gained = "negotiate".equals(source)
            ? (rng.nextInt(13) + 8) * depth
            : (rng.nextInt(11) + 5) * depth + (boss ? 25 * depth : 0);
        gold += gained;
        StringBuilder sb = new StringBuilder("Loot: +" + gained + " Gold (jetzt " + gold + ")");
        int potionChance = "kill".equals(source) ? 35 : 20;
        if (rng.nextInt(100) + 1 <= potionChance) {
            inventory.add("Heiltrank");
        for (int i = 0; i < 6; i++) skills.add(SKILL_IDS[i]);
            sb.append(" · +1 Heiltrank");
        }
        if (rng.nextInt(100) + 1 <= 15) {
            inventory.add("Manatrank");
            sb.append(" · +1 Manatrank");
        }
        int itemChance = (boss || "chest".equals(source)) ? 100
            : "kill".equals(source) ? 65 : 50;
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
        return sb.toString();
    }

    public String claimLoot() {
        if (lootClaimed) return "Der Gegner ist besiegt. Der Loot ist schon eingesammelt.";
        lootClaimed = true;
        kills++;
        boolean boss = room >= ROOM_NAMES.length - 1;
        String msg = "Gegner besiegt! " + rollLoot("kill", boss);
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
                    if (!current.isEmpty() && itemPower(current) > 0) items.add(current);
                    if (sb.length() > 0) sb.append("; ");
                    sb.append(itemText(best));
                }
            }
        }
        return sb.length() > 0 ? "Ausgerüstet: " + sb
            : "Brumo: Nichts Besseres im Loot-Beutel, Spetzl.";
    }

    public String sellLoot() {
        if (items.isEmpty())
            return "Brumo: Loot-Beutel leer. Erst Gegner looten, dann verkaufen.";
        int total = 0;
        for (String item : items) total += itemValue(item);
        int count = items.size();
        items.clear();
        gold += total;
        return "Brumo feilscht wie ein Profi: " + count + " Item(s) verkauft für "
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
            + " | Amulett " + itemText(amuletItem) + ". Inventar: " + inventory
            + ". Loot-Beutel: " + (bag.length() == 0 ? "leer" : bag.toString()) + ".";
    }

    private void spawnRoom() {
        if (room >= ROOM_NAMES.length - 1) {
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
        if ("combat".equals(encounter)) {
            spawnEnemy();
        } else {
            enemyHp = 0; enemyMaxHp = 0;
            enemyNeutral = false; enemyAngry = false; lootClaimed = true;
        }
    }

    public String encounterText() {
        if ("crossroads".equals(encounter))
            return "Wegkreuzung: Links riecht es nach Kampf und Loot, rechts ist es "
                + "still, geradeaus glänzt etwas im Dunkeln. Wohin?";
        if ("trader".equals(encounter))
            return "Mira die Händlerin klappt ihren Karren auf. \u201eHeiltrank 15, "
                + "Manatrank 12, ein ausgewürfeltes Item 60 Gold. Oder verkauf mir "
                + "deinen Loot, Held.\u201c";
        if ("shrine".equals(encounter))
            return "Ein alter Schrein. Schreinwächterin Luma nickt dir zu. "
                + "\u201eBete, opfere 20 Gold – oder zieh weiter.\u201c";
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
                playerHp = playerMaxHp;
                companionHp = companionMaxHp;
                reputation += 1;
                encounterResolved = true;
                return "Opfer angenommen: Gruppe voll geheilt, Ruf +1. Luma lächelt.";
            }
            if (a.contains("bet")) {
                int heal = Math.min(8, playerMaxHp - playerHp);
                playerHp += heal;
                playerMana = playerMaxMana;
                companionMana = companionMaxMana;
                encounterResolved = true;
                return "Gebet: +" + heal + " HP, Mana für dich und Brumo voll.";
            }
            return "Luma: \u201eBeten, opfern oder gehen.\u201c";
        }
        if ("wanderer".equals(encounter)) {
            if (a.contains("gehen") || a.contains("verlassen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Jorin: \u201ePass auf dich und den Bären auf.\u201c Dialog beendet.";
            }
            if (a.contains("red") || a.contains("geschichte") || a.contains("erzähl")) {
                int roll = rollD20() + luckBonus();
                if (roll >= 12 && !inventory.contains("Heiltrank")) {
                    inventory.add("Heiltrank");
        for (int i = 0; i < 6; i++) skills.add(SKILL_IDS[i]);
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
    }

    public String nextRoom() {
        if (finished) return "Das Abenteuer ist beendet. Starte einen neuen Durchlauf.";
        if ("combat".equals(encounter) && enemyHp > 0 && !enemyNeutral)
            return "Der Gegner lebt noch. Erst kämpfen oder verhandeln, dann weiter.";
        if (!"combat".equals(encounter) && !encounterResolved)
            return "Brumo: Erst hier entscheiden oder den Dialog beenden, dann weiter.";
        String prefix = "";
        if (enemyHp <= 0 && !lootClaimed) prefix = claimLoot() + " ";
        roomsCompleted++;
        if (roomsCompleted % 10 == 0) {
            chapter++;
            prefix += generateChapter() + " ";
            prefix += "Kapitel-Belohnung: " + rollLoot("chest", true) + " ";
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
                    ? "Gegner " + enemyDisplayName + " HP " + enemyHp + "."
                    : encounterText());
        }
        room++;
        spawnRoom();
        String msg = prefix + "Ebene " + depth + ", Raum " + (room + 1) + ": "
            + ROOM_NAMES[room] + ". " + ROOM_TEXTS[room] + " "
            + ("combat".equals(encounter)
                ? "Gegner: " + enemyDisplayName + " HP " + enemyHp
                : encounterText());
        if (room == 3 && inventory.remove("Knochenschlüssel")) {
            msg += " Der Knochenschlüssel passt! Geheime Truhe: " + rollLoot("chest", true);
        }
        return msg;
    }

    // Speaking is never forbidden. Dialog coordinates the fight; the state
    // machine decides what a request actually does, the LLM only narrates.
    public String companionHealSpell() {
        if (playerHp >= playerMaxHp)
            return "Brumo: Du bist unverletzt, Spetzl. Ich spare mein Mana.";
        if (healCooldown > 0)
            return "Brumo: Heilzauber lädt noch (" + healCooldown + " Züge). Halte durch!";
        if (companionMana < 3)
            return "Brumo: Kein Mana mehr für Heilzauber (" + companionMana
                + "/3). Ein Heiltrank wäre jetzt die Alternative.";
        companionMana -= 3;
        healCooldown = 3;
        int heal = rng.nextInt(5) + 6;
        playerHp = Math.min(playerMaxHp, playerHp + heal);
        return "Brumo wirkt Heilzauber (+" + heal + " HP, Mana " + companionMana + "/"
            + companionMaxMana + "). Deine HP: " + playerHp + "/" + playerMaxHp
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
                || t.contains("opfern") || t.contains("dialog beenden")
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

    public String usePotion() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (!inventory.remove("Heiltrank")) return "Kein Heiltrank mehr im Inventar.";
        int heal = rng.nextInt(7) + 10;
        playerHp = Math.min(playerMaxHp, playerHp + heal);
        return "Du trinkst den Heiltrank (+" + heal + " HP). Deine HP: "
            + playerHp + "/" + playerMaxHp + ".";
    }

    public String useManaPotion() {
        if (!inventory.remove("Manatrank")) return "Kein Manatrank im Inventar.";
        playerMana = playerMaxMana;
        companionMana = companionMaxMana;
        return "Manatrank: Dein und Brumos Mana sind wieder voll.";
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
