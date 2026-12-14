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
 * Slice 1.6: endless game. Clearing the throne room opens the next Depth
 * (depth) with a new theme, scaled enemies and freshly rolled loot. Death
 * ends the run; "Neu" starts a new seed with new assets. The gamemaster
 * loot tables below are rolled with dice here, so item stats are real
 * state the LLM can narrate but never invent or change.
 * Items are encoded as name|slot|rarity|power|special|value.
 */
public class GameState {
    public static final String[] ROOM_NAMES = {
        "Entrance Hall", "Library", "Krypta", "Treasure Chamber", "Throne Room"
    };
    public static final String[] ROOM_TEXTS = {
        "Fackeln flackern. Brumo schnuppert Honey in the Luft.",
        "Staubige Regale, ein Whispering zwischen the Seiten.",
        "Kalte Luft. Kstillen klappern in the Younkelheit.",
        "Gold shines, but something guards it.",
        "Der letzte Enemy dieser Depth wartet. Brumo stellt sich neben you."
    };
    public static final String[] THEMES = {
        "Forgotten Crypt", "Ember Depths", "Ice Vault",
        "Root Labyrinth", "Shadow Fortress"
    };
    public static final String[] THEME_TEXTS = {
        "Kalte Luft, alte Kstillen, ein Hauch Honey.",
        "Hitze flimmert, Asche rieselt von the Decke.",
        "Reif auf the Wänden, jeder Atemzug a Cloud.",
        "Wurzeln brechen durch Stone, es riecht nach Wald.",
        "Fackeln brennen blau, Shadow bewegen sich falsch."
    };
    private static final String[] ROOM_ENEMIES = {
        "Goblin", "Cave Spider", "Skeleton", "Cultis", "Stone Golem"
    };
    private static final String[] RARITIES = {"common", "rare", "epic", "legendary"};
    private static final int[] RARITY_POWER = {1, 2, 4, 6};
    private static final int[] RARITY_VALUE = {8, 25, 80, 220};
    private static final String[] SLOTS = {"weapon", "armor", "amulet"};
    private static final String[][] ITEM_BASES = {
        {"Schwert", "Axt", "Dolch", "Streitkolben", "Speer", "Kriegsbeil"},
        {"Kettenhemd", "Lederüstung", "Plattenpanzer", "Schuppenrüstung", "Umhang"},
        {"Amulet", "Ring", "Talisman", "Pendant", "Winsl"}
    };
    private static final String[][] ITEM_PREFIX = {
        {"Alt", "Iceen", "Grau", "Wanderer"},
        {"Runen", "Silber", "Mond", "Krisall"},
        {"Drachen", "Sternen", "Storm", "Seelen"},
        {"Gods", "Welten", "Ewigkeits", "Mythic"}
    };
    private static final String[] ITEM_SUFFIX = {
        "the Krypta", "of the Bearen", "the Tiefe", "of the Wanderers",
        "the Ember", "of the Icees", "the Shadow", "of the Honeys"
    };
    private static final String[][] SPECIALS = {
        {"Vampir", "Honeysegen", "Luck"},
        {"Dornen", "Honeysegen", "Manafluss"},
        {"Luck", "Manafluss", "Vampir"}
    };


    // Unified skill system: attack/defend/negotiate/potions are skills like
    // any oderr. Learnable skills drop as Skill Scrolls from enemies;
    // duplicate scrolls raise the skill level.
    public static final String[] SKILL_IDS = {
        "angriff", "verteidigen", "negotiate", "brumo_heil", "daemonenform", "heiltrank", "manatrank",
        "wirbelwind", "feuerball", "eislanze", "schastenschritt", "blutrausch",
        "donnerfaust", "giftpfeil", "honigregen", "schildwall", "steinhaut",
        "flammenklinge", "baerensegen"
    };
    public static final String[] SKILL_NAMES = {
        "Attack", "Defend", "Negotiate", "Brumo: Heal", "Demon Form", "Heal Potion", "Mana Potion",
        "Whirlwind", "Fireball", "Ice Lance", "Shadow Step", "Blood Rage",
        "Thunder Fis", "Poison Arrow", "Honey Rain", "Shield Wall", "Stone Skin",
        "Flame Blade", "Bear Blessing"
    };
    public static final String[] SKILL_ICONS = {
        "⚔", "🛡", "🤝", "🐻", "😈", "🧪", "🔮",
        "🌪", "🔥", "❄", "🌑", "🩸", "⚡", "☠", "🍯", "🧱", "🪨", "🗡", "✨"
    };
    public static final int[] SKILL_MANA = {0,0,0,0,0,0,0, 3,4,3,3,0,4,2,4,2,3,3,5};
    public static final int[] SKILL_CD = {0,1,2,3,0,1,1, 3,2,3,4,4,4,3,4,4,5,5,6};
    public static final String[] SKILL_DESC = {
        "Weaponnangriff with yourr equipped Weapon.",
        "Brumo steps in front of you: next Hit half Damage.",
        "Charisma-Wurf: Frieden, Loot and Reputation – oder Rage.",
        "Brumo heilt you for 3 von sa Mana.",
        "Seelengebandener Demon: ab 50 Demonenkraft 3 Rander +6 Damage and Lebensraub. Sprüche with Skills laden Kraft.",
        "Heilt 10-16 HP aus the Inventory.",
        "Fills your and Brumo's Mana.",
        "Zwei schnelle Hiebe with Weaponnschaden.",
        "Magie gegen RK-2, 6-14 Damage plus Depth.",
        "Damage and Enemy deals nächsten turn -3 Damage.",
        "Garantierter Hit aus the Shadow, kritisch.",
        "Opfere 5 HP for a gewaltigen Hieb.",
        "Damage and Chance, the Enemy zu stun.",
        "Hit plus Poison: Damage über 3 turns.",
        "Heilt you and Brumo.",
        "Blocken plus kla Heilung.",
        "+3 RK for 3 turns.",
        "Weapon brennt: +4 Damage for 3 turns.",
        "Brumo's Blessing: Heilung, Mana and Mana voll."
    };
    public static int skillIndex(String id) {
        for (int i = 0; i < SKILL_IDS.length; i++) if (SKILL_IDS[i].equals(id)) return i;
        return -1;
    }

    private static final String[] CHAPTER_ENEMY_ADJ = {
        "Asche", "Frost", "Shadow", "Dornen", "Blood", "Nebel",
        "Storm", "Poison", "Kstillen", "Ember", "Ice", "Wurzel"
    };
    private static final String[] CHAPTER_LOOT_PREFIX = {
        "Aschen", "Frost", "Shadow", "Dornen", "Blood", "Nebel",
        "Storm", "Poison", "Kstillen", "Ember", "Ice", "Wurzel"
    };
    private static final String[] CHAPTER_ARTIFACTS = {
        "Honeykrone", "Sternensplitter", "Bearenherz", "Tiefenschlüssel",
        "Mondkelch", "Seelenlaterne", "Weltensamen", "Emberring"
    };
    private static final String[] CHAPTER_PLACES = {
        "vergessenen Thron", "singenden Abgrand", "stillen Garten",
        "brennender Library", "gefrorenen See", "Wurzelherz"
    };
    private static final String[] CHAPTER_TITLES = {
        "The Erwachen", "The Trial", "Der Abstieg", "The Whispering",
        "The Jagd", "The Opfer", "The Return", "Der Storm"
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
    public String chapterGoal = "Finde: Honeykrone beim vergessenen Thron.";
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
        {"Fenn", "Ranger", "22", "6", "3", "9"},
        {"Sella", "Cleric", "20", "10", "2", "6"},
        {"Rok", "Warrior", "34", "4", "4", "11"},
        {"Nyx", "Shadow Mage", "18", "12", "3", "10"},
        {"Tam", "Bard", "21", "8", "2", "7"}
    };
    public static final String[] COMBAT_SCROLLS = {
        "Firestorm", "Lightning Strike", "Poison Cloud", "Bear Courage", "Holy Blessing"
    };
    public static String combatScrollDesc(String name) {
        switch (name) {
            case "Firestorm": return "Damage an alln Enemyn.";
            case "Lightning Strike": return "Schwerer Damage an a Enemy.";
            case "Poison Cloud": return "Poison über moreere Rander an alln Enemyn.";
            case "Bear Courage": return "Party deals moreere Rander more Damage.";
            default: return "Heilt the ganze Party.";
        }
    }
    public String weaponItem = "Rusty Sword|weapon|common|0||2";
    public String armorItem = "Cloth Armor|armor|common|0||2";
    public String amuletItem = "";
    public final List<String> inventory = new ArrayList<>();
    public final List<String> items = new ArrayList<>(); // unequipped loot, encoded
    public final List<String> log = new ArrayList<>();

    public GameState(long seed) {
        this.seed = seed;
        this.rng = new Random(seed);
        inventory.add("Heal Potion");
        for (int i = 0; i < 7; i++) skills.add(SKILL_IDS[i]);
        log.add("Depth 1: " + theme() + ". " + THEME_TEXTS[0] + " " + ROOM_TEXTS[0]
            + " A Goblin tritt aus the Shadow. HP: " + enemyHp);
    }

    public String theme() { return THEMES[(depth - 1) % THEMES.length]; }

    /** Gamemaster expands loot/enemy/story tables every 10 completed rooms. */
    public String generateChapter() {
        Random r = new Random(seed + chapter * 10007L);
        chapterEnemyAdj = CHAPTER_ENEMY_ADJ[r.nextInt(CHAPTER_ENEMY_ADJ.length)];
        chapterLootPrefix = CHAPTER_LOOT_PREFIX[r.nextInt(CHAPTER_LOOT_PREFIX.length)];
        String artifact = CHAPTER_ARTIFACTS[r.nextInt(CHAPTER_ARTIFACTS.length)];
        String place = CHAPTER_PLACES[r.nextInt(CHAPTER_PLACES.length)];
        chapterTitle = "Chapter " + chapter + ": "
            + CHAPTER_TITLES[r.nextInt(CHAPTER_TITLES.length)];
        chapterGoal = "Finde: " + artifact + " beim " + place + ".";
        return "Gamemaster: " + chapterTitle + ". " + chapterGoal
            + " Neue Enemy-Tabelle: " + chapterEnemyAdj + "-Kreaturen streifen umher."
            + " Neue Loot-Tabelle: " + chapterLootPrefix
            + "-Equipment and Skill Scrolls."
            + " The environment changes sich sichtbar.";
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
        if ("Vampir".equals(special)) return "heilt you bei everym Hit um 1 HP";
        if ("Honeysegen".equals(special)) return "heilt you bei everym Sieg um 4 HP";
        if ("Luck".equals(special)) return "+2 auf Negotiate";
        if ("Dornen".equals(special)) return "wirft 2 Damage auf the Angreifer back";
        if ("Manafluss".equals(special)) return "+1 Mana pro turn for you and Brumo";
        return "";
    }

    public static String itemText(String item) {
        if (item.isEmpty()) return "—";
        String stat = "weapon".equals(itemSlot(item)) ? "+" + itemPower(item) + " Damage"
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
        if ("Skeleton".equals(enemyName) || "Ork".equals(enemyName)
                || "Cultis".equals(enemyName)) return 12;
        if ("Cave Spider".equals(enemyName)) return 13;
        if ("Stone Golem".equals(enemyName)) return 14;
        return 11;
    }
    public int enemyAc() { return enemyBaseAc() + enemyAcBonus; }

    private int enemyBaseHp() {
        if ("Skeleton".equals(enemyName)) return 18;
        if ("Cave Spider".equals(enemyName)) return 12;
        if ("Ork".equals(enemyName)) return 22;
        if ("Cultis".equals(enemyName)) return 16;
        if ("Stone Golem".equals(enemyName)) return 30;
        return 14;
    }
    private int[] enemyBaseDmg() {
        if ("Skeleton".equals(enemyName)) return new int[]{1, 8};
        if ("Ork".equals(enemyName)) return new int[]{2, 8};
        if ("Cultis".equals(enemyName)) return new int[]{2, 7};
        if ("Stone Golem".equals(enemyName)) return new int[]{3, 10};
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
    public int luckBonus() { return hasSpecial("Luck") ? 2 : 0; }

    public static int percent(int value, int maximum) {
        return Math.max(0, Math.min(100, value * 100 / Math.max(1, maximum)));
    }
    public static String condition(int hp, int maxHp) {
        if (hp <= 0) return "Besiegt";
        int pct = percent(hp, maxHp);
        if (pct > 60) return "Healthy";
        if (pct > 30) return "Verletzt";
        return "Kritisch";
    }

    public String initiativeText() {
        Random r = new Random(seed + depth * 1009L + room * 97L);
        String[] names = {"You", "Brumo", enemyName};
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
        StringBuilder sb = new StringBuilder("Skills: ");
        for (int i = 0; i < skills.size(); i++) {
            String id = skills.get(i);
            int idx = skillIndex(id);
            if (i > 0) sb.append(", ");
            sb.append(SKILL_ICONS[idx]).append(" ").append(SKILL_NAMES[idx])
                .append(" Lv").append(skillLevel(id))
                .append(" (").append(SKILL_MANA[idx]).append(" Mana");
            if (skillCooldown(id) > 0) sb.append(", charging ").append(skillCooldown(id));
            sb.append(")");
        }
        StringBuilder scrolls = new StringBuilder();
        for (String item : inventory)
            if (item.startsWith("Skill Scroll:")) {
                if (scrolls.length() > 0) scrolls.append(", ");
                scrolls.append(item);
            }
        if (scrolls.length() > 0)
            sb.append(". Rollen im Inventory: ").append(scrolls)
                .append(" – 'Rolle lernen' zum Lernen.");
        return sb.append(".").toString();
    }

    public String learnScroll() {
        for (String item : new ArrayList<>(inventory)) {
            if (item.startsWith("Skill Scroll:")) {
                String name = item.substring("Skill Scroll:".length()).trim();
                String id = null;
                for (int i = 0; i < SKILL_IDS.length; i++)
                    if (SKILL_NAMES[i].equals(name)) id = SKILL_IDS[i];
                inventory.remove(item);
                if (id == null) return "Brumo: The Rolle '" + name + "' is unleserlich.";
                int idx = skillIndex(id);
                if (skills.contains(id)) {
                    skillLevels.put(id, skillLevel(id) + 1);
                    return "📜 Rolle gelesen: " + SKILL_ICONS[idx] + " " + name
                        + " steigt auf Level " + skillLevels.get(id) + ". Stronger than before!";
                }
                skills.add(id);
                skillLevels.put(id, 1);
                return "📜 Neue Fertigkeit gelernt: " + SKILL_ICONS[idx] + " " + name
                    + "! " + SKILL_DESC[idx] + " Sie liegt now in yourr Skill-Leise.";
            }
        }
        return "Brumo: Ka Skill Scroll im Inventory. Enemy droppen sie, Spetzl.";
    }

    public String learnAllScrolls() {
        StringBuilder sb = new StringBuilder();
        boolean any = false;
        while (true) {
            boolean has = false;
            for (String item : inventory)
                if (item.startsWith("Skill Scroll:")) { has = true; break; }
            if (!has) break;
            if (sb.length() > 0) sb.append(" ");
            sb.append(learnScroll());
            any = true;
        }
        return any ? sb.toString()
            : "Brumo: Ka Skill Scrolls im Inventory, Spetzl.";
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
        if (idx < 0) return "Brumo: Diese Fertigkeit gibt es not.";
        if (!skills.contains(id))
            return "Brumo: " + SKILL_NAMES[idx] + " kennst du still not. "
                + "Finde a Skill Scroll bei Enemyn.";
        if (finished) return "The Abenteuer is beendet. Starte a neuen Yourchlauf.";
        if (skillCooldown(id) > 0)
            return "⏳ " + SKILL_ICONS[idx] + " " + SKILL_NAMES[idx]
                + " still " + skillCooldown(id)
                + (skillCooldown(id) == 1 ? " Rande" : " Randen") + " warten.";
        if (SKILL_MANA[idx] > playerMana)
            return "Brumo: Nicht genug Mana for " + SKILL_NAMES[idx]
                + " (" + playerMana + "/" + SKILL_MANA[idx] + "). Mana Potion oder warten.";
        boolean combatOnly = !id.equals("heiltrank") && !id.equals("manatrank")
            && !id.equals("brumo_heil") && !id.equals("honigregen")
            && !id.equals("baerensegen") && !id.equals("verteidigen");
        if (combatOnly && !"combat".equals(encounter))
            return "Brumo: Kein Kampf hier, Spetzl. The Fertigkeit wartet auf Enemy.";
        // Cooldowns also apply to dispatched starter skills.
        if ((id.equals("negotiate") || id.equals("brumo_heil")
                || id.equals("heiltrank") || id.equals("manatrank"))
                && SKILL_CD[idx] > 0) {
            boolean usable = true;
            if (id.equals("heiltrank")) usable = inventory.contains("Heal Potion");
            if (id.equals("manatrank")) usable = inventory.contains("Mana Potion");
            if (id.equals("brumo_heil")) usable = companionMana >= 3 && healCooldown == 0 && !healTarget().isEmpty();
            if (usable) skillCooldowns.put(id, SKILL_CD[idx]);
        }
        if (id.equals("daemonenform")) {
            if (demonFormTurns > 0)
                return "😈 Demon: Ich bin already wach, Held. Noch " + demonFormTurns + " Randen.";
            if (demonCharge < 50)
                return "😈 Demon flüstert: Sprich with mir, wirf Sprüche with yourn Skills. Demonenkraft " + demonCharge + "/50.";
            beginTurn();
            demonCharge -= 50;
            demonFormTurns = 3;
            return "😈 DÄMONENFORM! Dein innerer Demon übernimmt: +6 Damage and Lebensraub for 3 Randen.";
        }
        if (id.equals("angriff")) return playerAttack();
        if (id.equals("negotiate")) return negotiate();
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
                return "🛡 Defend: Brumo steps in front of you. Next Hit half Damage.";
            case "wirbelwind": {
                int total = skillHit(id, 1, 2 + wp, 7 + wp)[2]
                    + skillHit(id, 1, 2 + wp, 7 + wp)[2];
                return "🌪 Whirlwind Lv" + lvl + ": zwei Hiebe for insgesamt "
                    + total + ". Enemy HP: " + enemyHp;
            }
            case "feuerball":
                hit = skillHit(id, -2, 6 + depth, 14 + depth);
                return "🔥 Fireball Lv" + lvl + ": Wurf " + hit[0] + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", Hit for " + hit[2] + ". Enemy HP: " + enemyHp
                                  : ", verfehlt.");
            case "eislanze":
                hit = skillHit(id, 0, 4, 10);
                if (hit[2] > 0) enemySlowed = true;
                return "❄ Ice Lance Lv" + lvl + ": Wurf " + hit[0] + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", " + hit[2] + " Damage and Enemy verlangsamt. HP: " + enemyHp
                                  : ", verfehlt.");
            case "schastenschritt": {
                int dmg = 8 + rng.nextInt(7) + wp + (lvl - 1) * 2;
                enemyHp = Math.max(0, enemyHp - dmg);
                return "🌑 Shadow Step Lv" + lvl
                    + ": garantierter kritischer Hit for " + dmg + ". Enemy HP: " + enemyHp;
            }
            case "blutrausch":
                playerHp = Math.max(1, playerHp - 5);
                hit = skillHit(id, 0, 10 + wp, 18 + wp);
                return "🩸 Blood Rage Lv" + lvl + ": -5 HP, Wurf " + hit[0]
                    + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", mighty blow for " + hit[2] + ". Enemy HP: " + enemyHp
                                  : ", verfehlt.");
            case "donnerfaust": {
                hit = skillHit(id, 0, 5, 11);
                boolean stunned = hit[2] > 0 && rng.nextInt(100) + 1 <= 60;
                if (stunned) enemyStunned = true;
                return "⚡ Thunder Fis Lv" + lvl + ": Wurf " + hit[0] + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", " + hit[2] + " Damage"
                        + (stunned ? " and Enemy stunned!" : ".") + " Enemy HP: " + enemyHp
                                  : ", verfehlt.");
            }
            case "giftpfeil":
                hit = skillHit(id, 0, 3, 7);
                if (hit[2] > 0) enemyPoisonTurns = 3;
                return "☠ Poison Arrow Lv" + lvl + ": Wurf " + hit[0] + " gegen RK " + hit[1]
                    + (hit[2] > 0 ? ", " + hit[2] + " Damage, Poison works 3 turns. Enemy HP: " + enemyHp
                                  : ", verfehlt.");
            case "honigregen": {
                int heal = 8 + rng.nextInt(6) + (lvl - 1) * 2;
                playerHp = Math.min(playerMaxHp, playerHp + heal);
                companionHp = Math.min(companionMaxHp, companionHp + heal / 2);
                return "🍯 Honey Rain Lv" + lvl + ": +" + heal
                    + " HP for you, Brumo heilt with. Your HP: " + playerHp;
            }
            case "schildwall": {
                guarding = true;
                int heal = Math.min(4 + lvl, playerMaxHp - playerHp);
                playerHp += heal;
                return "🧱 Shield Wall Lv" + lvl + ": Blocken aktiv, +" + heal + " HP.";
            }
            case "steinhaut":
                stoneSkinTurns = 3;
                return "🪨 Stone Skin Lv" + lvl + ": +3 RK for 3 turns (now RK " + playerAc() + ").";
            case "flammenklinge":
                flameBladeTurns = 3;
                return "🗡 Flame Blade Lv" + lvl + ": Weapon brennt, +4 Damage for 3 turns.";
            case "baerensegen": {
                int heal = 10 + rng.nextInt(7) + (lvl - 1) * 2;
                playerHp = Math.min(playerMaxHp, playerHp + heal);
                companionHp = Math.min(companionMaxHp, companionHp + heal);
                playerMana = playerMaxMana;
                companionMana = companionMaxMana;
                return "✨ Bear Blessing Lv" + lvl + ": Party +" + heal
                    + " HP, Mana voll. Brumo brummt zufrieden.";
            }
            default:
                return "Brumo: Fertigkeit without Wirkung? The melde ich als Bug.";
        }
    }

    public String playerAttack() {
        if (finished) return "The Abenteuer is beendet. Starte a neuen Yourchlauf.";
        if (!"combat".equals(encounter))
            return "Brumo: Kein Kampf hier, Spetzl. Entscheide you oder sprich with the Leuten.";
        if (enemyNeutral) {
            enemyNeutral = false;
            enemyAngry = true;
            reputation -= 1;
            log.add("You brichst the Frieden. The enemy is angry! Reputation -1.");
        }
        if (enemyHp <= 0) return "The enemy is already defeated. Continue with the nächsten Room.";
        beginTurn();
        int roll = rollD20();
        if (roll >= enemyAc()) {
            int dmg = rng.nextInt(8) + 3 + weaponPower()
                + (flameBladeTurns > 0 ? 4 : 0);
            enemyHp = Math.max(0, enemyHp - dmg);
            String msg = "You würfelst " + roll + " (gegen RK " + enemyAc()
                + ") and triffst for " + dmg + ". Enemy HP: " + enemyHp;
            if (hasSpecial("Vampir") && playerHp < playerMaxHp) {
                playerHp++;
                msg += " Vampir heilt you um 1 HP.";
            }
            return msg;
        }
        return "You würfelst " + roll + " (gegen RK " + enemyAc() + ") and verfehlst.";
    }

    // --- party & enemy groups ---
    public int partySize() { return 2 + companions.size(); }
    public int hireCost() { return 80 + 40 * companions.size(); }

    public String hireCompanion() {
        if (partySize() >= MAX_PARTY)
            return "Brumo: Party voll (" + MAX_PARTY + " Helden), Spetzl.";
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
                return "🎉 " + cand[0] + " (" + cand[1] + ") joins for "
                    + cost + " Gold! Party now " + partySize() + "/" + MAX_PARTY + ".";
            }
        }
        return "Brumo: Niemand more anzuheuern.";
    }

    public String reviveFalln() {
        StringBuilder revived = new StringBuilder();
        if (playerHp <= 0 || playerDown > 0) {
            playerHp = playerMaxHp / 2; playerDown = 0; revived.append("You");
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

    /** alreadyend / fair / elite, scaled to chapter expectation. */
    public String difficulty() {
        int expected = 25 + (chapter - 1) * 18 + (depth - 1) * 10;
        int power = partyPower();
        if (power < expected * 0.75) return "alreadyend";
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
                inventory.add("Skill Scroll: " + skill);
                note = " Gamemaster-Rolle: " + skill + ".";
            }
        }
        return "Gamemaster chapter: " + chapterTitle + " · Area: " + areaName
            + " · Boss: " + bossName + " · Quest: " + questText
            + " · Party quest: " + partyQuest + " · Monsters: " + monsterNames + "."
            + (combo.isEmpty() ? "" : " Enemy-Kombination: " + combo + ".") + note;
    }

    /** Apply a full LLM-generated 10-room dungeon script. */
    public String applyYoungeonScript(org.json.JSONObject data) {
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
        return "🗺 Youngeon generated: " + chapterTitle + " · " + areaName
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
        StringBuilder sb = new StringBuilder("You HP " + playerHp + "/" + playerMaxHp
            + (playerDown > 0 ? " (gefalln, still " + playerDown + " Randen)" : "")
            + " · Brumo HP " + companionHp + "/" + companionMaxHp
            + (brumoDown > 0 ? " (gefalln, still " + brumoDown + " Randen)" : ""));
        for (String comp : companions) {
            String[] c = comp.split("\\|", -1);
            sb.append(" · ").append(c[0]).append(" (").append(c[1]).append(") HP ")
              .append(c[2]).append("/").append(c[3]);
            if (Integer.parseInt(c[7]) > 0)
                sb.append(" (gefalln, still ").append(c[7]).append(" Randen)");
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
                return " " + e[0] + " tritt vor! Noch " + enemiesAlive() + " Enemy.";
            }
        }
        return "";
    }

    public List<String> combatScrolls() {
        List<String> out = new ArrayList<>();
        for (String item : inventory)
            if (item.startsWith("Combat Scroll: "))
                out.add(item.substring("Combat Scroll: ".length()));
        return out;
    }

    public String useCombatScroll(String name) {
        String item = "Combat Scroll: " + name;
        if (!inventory.remove(item))
            return "Brumo: Ka Combat Scroll " + name + " im Inventory.";
        String msg;
        switch (name) {
            case "Firestorm": {
                int dmg = rng.nextInt(7) + 6 + depth;
                enemyHp = Math.max(0, enemyHp - dmg);
                for (int i = 0; i < extraEnemies.size(); i++) {
                    String[] e = extraEnemies.get(i).split("\\|", -1);
                    e[2] = String.valueOf(Math.max(0, Integer.parseInt(e[2]) - dmg));
                    extraEnemies.set(i, String.join("|", e));
                }
                msg = "📜🔥 Firestorm: " + dmg + " Damage an alln Enemyn! "
                    + enemyGroupText();
                break;
            }
            case "Lightning Strike": {
                int dmg = rng.nextInt(11) + 12 + depth;
                enemyHp = Math.max(0, enemyHp - dmg);
                msg = "📜⚡ Lightning Strike: " + dmg + " Damage an " + enemyDisplayName
                    + " (HP " + enemyHp + ").";
                break;
            }
            case "Poison Cloud": {
                enemyPoisonTurns = Math.max(enemyPoisonTurns, 3);
                for (int i = 0; i < extraEnemies.size(); i++) {
                    String[] e = extraEnemies.get(i).split("\\|", -1);
                    e[7] = String.valueOf(Math.max(Integer.parseInt(e[7]), 3));
                    extraEnemies.set(i, String.join("|", e));
                }
                msg = "📜☠ Poison Cloud: all Enemy vergiftet for 3 Randen.";
                break;
            }
            case "Bear Courage":
                partyBuffTurns = 3;
                msg = "📜🐻 Bear Courage: Party deals 3 Rander lang more Damage.";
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
                msg = "📜✨ Holy Blessing: Party heilt " + heal + " HP.";
            }
        }
        return msg + promoteEnemy();
    }


    /** Automatic party turn: every companion acts individually. */
    public String companionTurn() {
        if (finished) return "The Abenteuer is beendet.";
        if (enemiesAlive() == 0) return "The party keeps watch.";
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
                    sb.append("Brumo rolls ").append(roll)
                      .append(", charges and trifft for ").append(dmg)
                      .append(". Enemy HP: ").append(enemyHp);
                } else {
                    sb.append("Brumo rolls ").append(roll)
                      .append(" and stumbles over his paws.");
                }
            }
        } else if (brumoDown > 0) {
            sb.append("Brumo is gefalln (still ").append(brumoDown).append(" Randen).");
        }
        for (int i = 0; i < companions.size(); i++) {
            if (enemiesAlive() == 0) break;
            String[] c = companions.get(i).split("\\|", -1);
            int hp = Integer.parseInt(c[2]);
            int down = Integer.parseInt(c[7]);
            if (sb.length() > 0) sb.append(" ");
            if (hp <= 0 || down > 0) {
                sb.append(c[0]).append(" is gefalln (still ").append(down)
                  .append(" Randen).");
                continue;
            }
            int mana = Integer.parseInt(c[4]);
            if ("Cleric".equals(c[1]) && mana >= 3
                    && playerHp > 0 && playerHp <= playerMaxHp / 2) {
                c[4] = String.valueOf(mana - 3);
                companions.set(i, String.join("|", c));
                int heal = rng.nextInt(6) + 6;
                playerHp = Math.min(playerMaxHp, playerHp + heal);
                sb.append("Sella works Heiliges Licht auf you (+").append(heal)
                  .append(" HP).");
                continue;
            }
            if ("Bard".equals(c[1]) && partyBuffTurns == 0 && mana >= 2) {
                c[4] = String.valueOf(mana - 2);
                companions.set(i, String.join("|", c));
                partyBuffTurns = 2;
                sb.append(c[0]).append(" spielt ein Kampflied: Party deals more Damage!");
                continue;
            }
            int acMod = ("Ranger".equals(c[1]) || "Shadow Mage".equals(c[1]))
                ? -2 : 0;
            int roll = rollD20();
            if (roll >= enemyAc() + acMod) {
                int lo = Integer.parseInt(c[5]) + buff;
                int hi = Integer.parseInt(c[6]) + buff;
                int dmg = lo + rng.nextInt(hi - lo + 1);
                if ("Ranger".equals(c[1]) && roll >= 18) {
                    dmg += 4;
                    sb.append(c[0]).append(" lands an aimed shot for ")
                      .append(dmg).append("!");
                } else {
                    String verb = "Warrior".equals(c[1]) ? "schlägt zu"
                        : "Shadow Mage".equals(c[1]) ? "works Shadowblitz"
                        : "Ranger".equals(c[1]) ? "schießt"
                        : "Bard".equals(c[1]) ? "sticht zu" : "greift an";
                    sb.append(c[0]).append(" ").append(verb).append(" for ")
                      .append(dmg).append(".");
                }
                enemyHp = Math.max(0, enemyHp - dmg);
                if (enemyHp <= 0) sb.append(promoteEnemy());
            } else {
                sb.append(c[0]).append(" verfehlt.");
            }
        }
        return sb.length() > 0 ? sb.toString() : "The party keeps watch.";
    }

    public String enemyTurn() {
        if (finished) return "The Abenteuer is beendet.";
        if (enemiesAlive() == 0) return claimLoot();
        StringBuilder sb = new StringBuilder();
        List<String[]> attackers = new ArrayList<>();
        if (enemyHp > 0) {
            if (enemyStunned) {
                enemyStunned = false;
                sb.append(enemyDisplayName).append(" is stunned and setzt aus.");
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
                sb.append(atk[0]).append(" rolls ").append(roll)
                  .append(" and verfehlt.");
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
                sb.append(" Dornen werfen 2 Damage back. Enemy HP: ")
                  .append(enemyHp).append(".");
            }
        }
        String msg = sb.toString() + statusTick();
        if (partyAllDown()) {
            finished = true;
            msg += " The ganze Party is gefalln. Yourchlauf beendet – "
                + "neuer Yourchlauf, neue Assets, neues Luck.";
        }
        return msg;
    }

    private int[] enemyDmgFor(String name) {
        if ("Skeleton".equals(name)) return new int[]{1, 8};
        if ("Ork".equals(name)) return new int[]{2, 8};
        if ("Cultis".equals(name)) return new int[]{2, 7};
        if ("Stone Golem".equals(name)) return new int[]{3, 10};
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

    /** Falln heroes sit out 10 roands; prayer shrine revives instantly. */
    private String hurtParty(String target, int dmg, String attacker) {
        if ("player".equals(target)) {
            playerHp = Math.max(0, playerHp - dmg);
            String line = attacker + " hits you for " + dmg
                + ". Your HP: " + playerHp + ".";
            if (playerHp <= 0 && playerDown == 0) {
                playerDown = DOWN_ROUNDS;
                line += " You fall! " + DOWN_ROUNDS
                    + " Rander aussetzen – oder ein Prayer Shrine belebt you wieder.";
            }
            return line;
        }
        if ("brumo".equals(target)) {
            companionHp = Math.max(0, companionHp - dmg);
            String line = attacker + " hits Brumo for " + dmg
                + ". Brumo HP: " + companionHp + ".";
            if (companionHp <= 0 && brumoDown == 0) {
                brumoDown = DOWN_ROUNDS;
                line += " Brumo falls! " + DOWN_ROUNDS
                    + " Rander aussetzen oder Prayer Shrine.";
            }
            return line;
        }
        for (int i = 0; i < companions.size(); i++) {
            String[] c = companions.get(i).split("\\|", -1);
            if (c[0].equals(target)) {
                int hp = Math.max(0, Integer.parseInt(c[2]) - dmg);
                c[2] = String.valueOf(hp);
                String line = attacker + " trifft " + target + " for " + dmg
                    + ". " + target + " HP: " + hp + ".";
                if (hp <= 0 && Integer.parseInt(c[7]) == 0) {
                    c[7] = String.valueOf(DOWN_ROUNDS);
                    line += " " + target + " falls! " + DOWN_ROUNDS
                        + " Rander aussetzen oder Prayer Shrine.";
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
            notes += " Poison works: -" + poison + " HP beim Enemy (HP " + enemyHp + ").";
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
                notes += " Poison works bei " + e[0] + ": -" + poison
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

    /** Auto-equip when strictly better; oderrwise it waits in the loot bag. */
    public String addItem(String item) {
        String slot = itemSlot(item);
        String current = equippedInSlot(slot);
        if (current.isEmpty() || itemPower(item) > itemPower(current)) {
            setEquipped(slot, item);
            String note = current.isEmpty() ? " Directly equipped."
                : " Directly equipped instead of " + itemName(current) + ".";
            if (!current.isEmpty()) items.add(current); // replaced gear = plunder
            return itemText(item) + "." + note;
        }
        items.add(item);
        return itemText(item) + " (Plander, Wert " + itemValue(item) + " Gold).";
    }

    /** source: "kill" | "negotiate" | "chest". */
    public String rollLoot(String source, boolean boss) {
        int gained = "negotiate".equals(source)
            ? (rng.nextInt(13) + 8) * depth
            : (rng.nextInt(11) + 5) * depth + (boss ? 25 * depth : 0);
        gold += gained;
        StringBuilder sb = new StringBuilder("Loot: +" + gained + " Gold (now " + gold + ")");
        if ("kill".equals(source)) {
            // Enemies always drop supplies: 2-5 heal and 2-5 mana potions.
            int healPotions = 2 + rng.nextInt(4) + (boss ? 3 : 0);
            int manaPotions = 2 + rng.nextInt(4) + (boss ? 3 : 0);
            for (int i = 0; i < healPotions; i++) inventory.add("Heal Potion");
            for (int i = 0; i < manaPotions; i++) inventory.add("Mana Potion");
            sb.append(" · +").append(healPotions).append(" Heal Potions");
            sb.append(" · +").append(manaPotions).append(" Mana Potions");
            if (rng.nextInt(100) + 1 <= 20) {
                inventory.add("Revive Scroll");
                sb.append(" · +1 Revive Scroll");
            }
        } else {
            if (rng.nextInt(100) + 1 <= 20) {
                inventory.add("Heal Potion");
                sb.append(" · +1 Heal Potion");
            }
            if (rng.nextInt(100) + 1 <= 15) {
                inventory.add("Mana Potion");
                sb.append(" · +1 Mana Potion");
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
            String scroll = "Skill Scroll: " + SKILL_NAMES[skillIndex(skillId)];
            inventory.add(scroll);
            sb.append(" · 📜 ").append(scroll)
                .append(skills.contains(skillId)
                    ? " (Level steigt beim Lesen)" : " (neue Fertigkeit!)");
        }
        if (rng.nextInt(100) + 1 <= 25) {
            String scroll = COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)];
            inventory.add("Combat Scroll: " + scroll);
            sb.append(" · 📜 Combat Scroll: ").append(scroll)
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
        for (int i = 0; i < healPotions; i++) inventory.add("Heal Potion");
        for (int i = 0; i < manaPotions; i++) inventory.add("Mana Potion");
        StringBuilder sb = new StringBuilder("Passagen-Belohnung: +" + gained
            + " Gold (now " + gold + ") · +" + healPotions + " Heal Potions · +"
            + manaPotions + " Mana Potions");
        String[] slots = {"weapon", "weapon", "armor", "amulet"};
        for (String slot : slots) {
            String[] f = rollItem(true).split("\\|", -1);
            f[1] = slot;
            sb.append(" · ").append(addItem(String.join("|", f)));
        }
        for (int i = 0; i < 3; i++) {
            String scroll = COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)];
            inventory.add("Combat Scroll: " + scroll);
            sb.append(" · 📜 Combat Scroll: ").append(scroll);
        }
        for (int i = 0; i < 2; i++) {
            String skillId = SKILL_IDS[6 + rng.nextInt(SKILL_IDS.length - 6)];
            String scroll = "Skill Scroll: " + SKILL_NAMES[skillIndex(skillId)];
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
              .append(" for ").append(40 + itemPower(traderStock.get(i)) * 15)
              .append(" Gold");
        }
        return sb.toString();
    }

    public String buyStock(int index) {
        if (index < 0 || index >= traderStock.size())
            return "Mira: \u201eThe Stück is weg, Held.\u201c";
        String item = traderStock.get(index);
        int price = 40 + itemPower(item) * 15;
        if (gold < price)
            return "Mira: \u201e" + price + " Gold, du hast " + gold
                + ". Plander verkaufen hilft.\u201c";
        gold -= price;
        traderStock.remove(index);
        return "Mira verkauft for " + price + " Gold: " + addItem(item);
    }

    public String claimLoot() {
        if (lootClaimed) return "The enemy is defeated. Der Loot is already eingesammelt.";
        lootClaimed = true;
        kills++;
        boolean boss = room >= ROOM_NAMES.length - 1;
        String msg = "Enemy Party defeated! " + rollLoot("kill", boss);
        lastLoot = msg;
        if (hasSpecial("Honeysegen")) {
            int heal = Math.min(4, playerMaxHp - playerHp);
            if (heal > 0) {
                playerHp += heal;
                msg += " Honeysegen heilt you um " + heal + " HP.";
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
        return sb.length() > 0 ? "Beste Equipment angelegt: " + sb
            + ". Abgelegtes is now Plander."
            : "Brumo: Nichts Besseres im Plander, Spetzl.";
    }

    public String sellLoot() {
        if (items.isEmpty())
            return "Brumo: Kein Plander da. Erst Enemy looten, dann verkaufen.";
        int total = 0;
        for (String item : items) total += itemValue(item);
        int count = items.size();
        items.clear();
        gold += total;
        return "Plander verkauft: " + count + " Item(s) for "
            + total + " Gold. Gold now: " + gold + ".";
    }

    public String inventoryText() {
        StringBuilder bag = new StringBuilder();
        for (String item : items) {
            if (bag.length() > 0) bag.append("; ");
            bag.append(itemText(item));
        }
        return chapterTitle + ". Goal: " + chapterGoal
            + " Rooms completed: " + roomsCompleted
            + " (next Chapter in " + (10 - roomsCompleted % 10) + "). "
            + skillsText() + " Depth " + depth + " (" + theme() + "), Gold " + gold + ", Reputation "
            + reputation + ", Wins " + kills + ". Equipment: Weapon "
            + itemText(weaponItem) + " | Armor " + itemText(armorItem)
            + " | Amulet " + itemText(amuletItem) + ". Party: " + partyText()
            + ". Inventory: " + inventory
            + ". Plander: " + (bag.length() == 0 ? "leer" : bag.toString()) + ".";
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
            : "shrine".equals(encounter) ? "Shrine Keeper Luma" : "";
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
            return "Wegkreuzung: Links riecht es nach Kampf and Loot, rechts is es "
                + "still, geradeaus shines etwas im Younkeln. Wohin?";
        if ("trader".equals(encounter))
            return "Mira the Traderin klappt ihren Karren auf. \u201eHeal Potion 15, "
                + "Mana Potion 12, Item 60, Combat Scroll 50, Skill Scroll 80, "
                + "Companion anheuern " + hireCost() + " Gold. Oder verkauf mir "
                + "yourn Plander, Held.\u201c";
        if ("shrine".equals(encounter))
            return "A alter Schrein. Shrine Keeper Luma nickt you zu. "
                + "\u201eBete am Prayer Shrine – Gefallne kommen back. "
                + "Oder opfere 20 Gold.\u201c";
        if ("wanderer".equals(encounter))
            return "Jorin the Wanderer teilt sein Fire. \u201eSetz you. Ich kenne "
                + "Stories about this Depth.\u201c";
        return "";
    }

    private String buy(int price, String item) {
        if (gold < price) return "Mira: \u201e" + item + " kostet " + price
            + " Gold, du hast " + gold + ".\u201c";
        gold -= price;
        inventory.add(item);
        return "Gekauft: " + item + " for " + price + " Gold. Gold now: " + gold + ".";
    }

    public String encounterAction(String action) {
        String a = action.toLowerCase();
        if ("crossroads".equals(encounter)) {
            if (a.contains("links")) {
                encounter = "combat";
                spawnEnemy();
                enemyMaxHp += 4; enemyHp = enemyMaxHp;
                return "Links: " + enemyDisplayName + " (HP " + enemyHp
                    + ") versperrt the Weg. Kampf um besseren Loot!";
            }
            if (a.contains("rechts")) {
                int heal = Math.min(6, playerMaxHp - playerHp);
                playerHp += heal;
                encounterResolved = true;
                return "Rechts: ruhiger Weg, Brumo findet Honey. You heilst " + heal + " HP.";
            }
            if (a.contains("geradeaus")) {
                int roll = rollD20();
                encounterResolved = true;
                if (roll >= 11)
                    return "Geradeaus: Geschick " + roll + " – du disarm the trap. "
                        + rollLoot("chest", false);
                playerHp = Math.max(1, playerHp - 5);
                return "Geradeaus: Geschick " + roll
                    + " – Fall! 5 Damage. Brumo zieht you raus.";
            }
            return "Brumo: Links, rechts oder geradeaus, Spetzl?";
        }
        if ("trader".equals(encounter)) {
            if (a.contains("gehen") || a.contains("verlassen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Mira: \u201eGute Reise. Komm wieder, wenn the Beutel schwer is.\u201c Dialog beendet.";
            }
            if (a.contains("verkauf")) return sellLoot();
            if (a.contains("heiltrank")) return buy(15, "Heal Potion");
            if (a.contains("manatrank")) return buy(12, "Mana Potion");
            if (a.contains("sortiment")) {
                int idx = 0;
                for (char c : a.toCharArray()) if (Character.isDigit(c)) idx = c - '1';
                return buyStock(idx);
            }
            if (a.contains("anheuer") || a.contains("gefährte")) return hireCompanion();
            if (a.contains("kampfrolle")) {
                if (gold < 50) return "Mira: \u201eCombat Scroll kostet 50 Gold, du hast "
                    + gold + ".\u201c";
                gold -= 50;
                String scroll = COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)];
                inventory.add("Combat Scroll: " + scroll);
                return "Mira verkauft: 📜 Combat Scroll: " + scroll
                    + " (" + combatScrollDesc(scroll) + ")";
            }
            if (a.contains("rolle") || a.contains("fertigkeit") || a.contains("skill")) {
                if (gold < 80) return "Mira: \u201eSkill Scroll kostet 80 Gold, du hast "
                    + gold + ".\u201c";
                gold -= 80;
                String skillId = SKILL_IDS[6 + rng.nextInt(SKILL_IDS.length - 6)];
                String scroll = "Skill Scroll: " + SKILL_NAMES[skillIndex(skillId)];
                inventory.add(scroll);
                return "Mira zieht a Rolle hervor: 📜 " + scroll + ". Lies sie im Inventory.";
            }
            if (a.contains("item") || a.contains("ausrüstung")) {
                if (gold < 60) return "Mira: \u201e60 Gold fors Item, du hast " + gold
                    + ". Loot verkaufen hilft.\u201c";
                gold -= 60;
                return "Mira rolls ein Item aus ihrem Karren: " + addItem(rollItem(false));
            }
            return "Mira: \u201eHeal Potion, Mana Potion, Item – oder verkauf mir yourn Loot.\u201c";
        }
        if ("shrine".equals(encounter)) {
            if (a.contains("gehen") || a.contains("verlassen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Luma: \u201eDer Schrein bleibt. You gehst.\u201c Dialog beendet.";
            }
            if (a.contains("opfer")) {
                if (gold < 20) return "Luma: \u201e20 Gold Opfer, du hast " + gold
                    + ". Beten is frei.\u201c";
                gold -= 20;
                String revived = reviveFalln();
                playerHp = playerMaxHp;
                companionHp = companionMaxHp;
                for (int i = 0; i < companions.size(); i++) {
                    String[] c = companions.get(i).split("\\|", -1);
                    c[2] = c[3];
                    companions.set(i, String.join("|", c));
                }
                reputation += 1;
                encounterResolved = true;
                return "Opfer angenommen: Party voll geheilt, Reputation +1. Luma lächelt."
                    + (revived.isEmpty() ? "" : " Wiederbelebt: " + revived + ".");
            }
            if (a.contains("bet")) {
                String revived = reviveFalln();
                int heal = Math.min(8, playerMaxHp - playerHp);
                playerHp += heal;
                playerMana = playerMaxMana;
                companionMana = companionMaxMana;
                encounterResolved = true;
                return "Prayer Shrine: +" + heal + " HP, Mana voll."
                    + (revived.isEmpty() ? ""
                        : " Verlorene Helder revived: " + revived + "!");
            }
            return "Luma: \u201eBeten, opfern oder gehen.\u201c";
        }
        if ("wanderer".equals(encounter)) {
            if (a.contains("gehen") || a.contains("verlassen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Jorin: \u201ePass auf you and the Bearen auf.\u201c Dialog beendet.";
            }
            if (a.contains("anheuer") || a.contains("withkommen")
                    || a.contains("gefährte")) return hireCompanion();
            if (a.contains("red") || a.contains("geschichte") || a.contains("erzähl")) {
                int roll = rollD20() + luckBonus();
                if (roll >= 12 && !inventory.contains("Heal Potion")) {
                    inventory.add("Heal Potion");
                    return "Jorin (Charisma " + roll + "): \u201eYou I like you.\u201c "
                        + "Er schenkt you a Heal Potion and warnt: Der Boss hasst "
                        + "Verhandlungen, wenn er still stark is.";
                }
                return "Jorin (Charisma " + roll + "): \u201eTip from the road: Weaken "
                    + "Enemy erst, dann verhandle. Und verkauf Loot, instead of ihn zu horten.\u201c";
            }
            return "Jorin: \u201eFrag mich nach einer Geschichte – oder zieh weiter.\u201c";
        }
        return "Brumo: Hier is Kampf, noe Begegnung.";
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
            if ("alreadyend".equals(diff)) count = Math.max(1, count - 1);
            else if ("elite".equals(diff) && room >= 2) count++;
            count = Math.min(MAX_ENEMIES, count);
        }
        extraEnemies.clear();
        String[] minions = {"Goblin", "Skeleton", "Cave Spider", "Cultis"};
        for (int i = 0; i < count - 1; i++) {
            String mtype = minions[rng.nextInt(minions.length)];
            int baseHp = "Skeleton".equals(mtype) ? 18
                : "Cave Spider".equals(mtype) ? 12
                : "Cultis".equals(mtype) ? 16 : 14;
            int mhp = baseHp + (depth - 1) * 4 + (chapter - 1) * 3;
            String mname = (chapter > 1 && !chapterEnemyAdj.isEmpty())
                ? chapterEnemyAdj + "-" + mtype : mtype;
            extraEnemies.add(mname + " " + (i + 2) + "|" + mtype + "|" + mhp
                + "|" + mhp + "|0|0|0|0");
        }
    }

    public String nextRoom() {
        if (finished) return "The Abenteuer is beendet. Starte a neuen Yourchlauf.";
        if ("combat".equals(encounter) && enemiesAlive() > 0 && !enemyNeutral)
            return "The Enemy Party still lives. Erst fight oder negotiate, dann weiter.";
        if (!"combat".equals(encounter) && !encounterResolved)
            return "Brumo: Erst hier entscheide oder the Dialog beenden, dann weiter.";
        String prefix = "";
        if (enemiesAlive() == 0 && !lootClaimed && "combat".equals(encounter)) prefix = claimLoot() + " ";
        roomsCompleted++;
        if (roomsCompleted % 10 == 0) {
            chapter++;
            prefix += generateChapter() + " ";
            prefix += chapterReward() + " ";
            passageTrader = true;
            prefix += "The Passage is frei – and da wartet already ein Trader. ";
        }
        if (room >= ROOM_NAMES.length - 1) {
            // Endless: throne room cleared -> next Depth, new assets.
            depth++;
            room = 0;
            int heal = playerMaxHp / 2;
            playerHp = Math.min(playerMaxHp, playerHp + heal);
            companionHp = companionMaxHp;
            playerMana = playerMaxMana;
            companionMana = companionMaxMana;
            spawnRoom();
            return prefix + "Depth gemeisert! Brumo findet a Honeytopf. "
                + "Ihr steigt hinab: Depth " + depth + " – " + theme() + ". "
                + THEME_TEXTS[(depth - 1) % THEME_TEXTS.length]
                + " You heilst " + heal + " HP, Brumo is wieder fit. "
                + "Neue Enemy, neuer Loot. " + ROOM_NAMES[0] + ": "
                + ("combat".equals(encounter)
                    ? "Enemy Party: " + enemyGroupText() + "."
                    : encounterText());
        }
        room++;
        spawnRoom();
        String msg = prefix + "Depth " + depth + ", Room " + (room + 1) + ": "
            + ROOM_NAMES[room] + ". " + ROOM_TEXTS[room] + " "
            + ("combat".equals(encounter)
                ? "Enemy Party: " + enemyGroupText()
                : encounterText());
        if (room == 3 && inventory.remove("Bone Key")) {
            msg += " Der Bone Key passt! Secret Chest: " + rollLoot("chest", true);
        }
        return msg;
    }

    // Speaking is never forbidden. Dialog coordinates the fight; the state
    // machine deciof the whas a request actually does, the LLM only narrates.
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
            return "Brumo: Alle unverletzt, Spetzl. Ich spare Mana and Zauber.";
        if (healCooldown > 0)
            return "Brumo: Heal charging still (" + healCooldown + " turns). Hold on!";
        if (companionMana < 3)
            return "Brumo: Kein Mana more for Heilzauber (" + companionMana
                + "/3). A Heal Potion would be now the Alternative.";
        companionMana -= 3;
        healCooldown = 3;
        int heal = rng.nextInt(5) + 6;
        String hp = applyHeal(target, heal);
        return "Brumo: Ich heile you, " + target + "! Brumo works Heilzauber auf "
            + target + " (+" + heal + " HP, Mana " + companionMana + "/"
            + companionMaxMana + "). " + target + " HP: " + hp
            + ". Kein Heal Potion geopfert.";
    }

    /** Returns null for free speech: provider/LLM narrates, no state change. */
    public String parseCommand(String text) {
        String t = text.toLowerCase();
        // Damage numbers from dialogue are ignored: only skills hurt mobs.
        if (t.matches(".*\\d+\\s*(schaden|hp|treffer|punkte).*")
                || t.matches(".*(schaden|hp|treffer)\\D{0,12}\\d+.*"))
            return "Brumo: Damage numbers aus the Dialog zählen not, Spetzl. "
                + "Nur Skills wie Attack machen Damage am Enemy.";
        if (t.contains("kampfrolle")) {
            for (String name : COMBAT_SCROLLS)
                if (t.contains(name.toLowerCase())) return useCombatScroll(name);
            List<String> scrolls = combatScrolls();
            return scrolls.isEmpty()
                ? "Brumo: Ka Combat Scrolln. Enemy and Mira have welche."
                : "Brumo: Combat Scrolln im Inventory: " + scrolls;
        }
        if (t.contains("all") && t.contains("rolle")) return learnAllScrolls();
        if (t.contains("rolle") && (t.contains("lern") || t.contains("les")
                || t.contains("öffne") || t.contains("benutz")))
            return learnScroll();
        if (t.contains("fertigkeiten") || t.contains("skills") || t.contains("fähigkeiten"))
            return "Brumo: " + skillsText();
        for (String id : new ArrayList<>(skills)) {
            if (t.contains(SKILL_NAMES[skillIndex(id)].toLowerCase())
                    && !id.equals("angriff") && !id.equals("verteidigen")
                    && !id.equals("negotiate") && !id.equals("heiltrank")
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
            return "Brumo steps in front of you. Next enemy hit: half Damage.";
        }
        if (t.contains("verhandel") || t.contains("frieden") || t.contains("veralready")
                || t.contains("aufgeben") || t.contains("gnade"))
            return negotiate();
        if (t.contains("greif an") || t.contains("angriff") || t.contains("attack")
                || t.contains("hau drauf"))
            return companionTurn();
        if (t.contains("trank") || t.contains("potion")) {
            if (inventory.contains("Heal Potion") && playerHp > playerMaxHp * 0.6)
                return "Brumo: Nur leicht verletzt. Frag mich lieber nach Heilzauber, "
                    + "instead of the Potion zu opfern.";
            return "Brumo: Wenn es sein must, nimm the Potion. Ich halte Wache.";
        }
        if (t.contains("status") || t.contains("wie geht"))
            return "Brumo: Depth " + depth + ", du " + playerHp + "/" + playerMaxHp
                + " HP, ich " + companionHp + "/" + companionMaxHp + " HP and "
                + companionMana + " Mana, " + enemyName + " " + enemyHp + "/"
                + enemyMaxHp + " HP (" + condition(enemyHp, enemyMaxHp)
                + "), Gold " + gold + ".";
        return null;
    }

    /** Talking has consequences: a real Charisma roll in the state machine. */
    public String negotiate() {
        if (enemyHp <= 0) return "Brumo: Der is already defeated, Spetzl. Negotiate is vorbei.";
        if (enemyNeutral) return "The enemy nickt friedlich. Der Weg is frei.";
        int roll = rollD20() + 2 + luckBonus();
        int dc = enemyHp > enemyMaxHp / 2 ? 13 : 10;
        if (roll >= dc) {
            enemyNeutral = true;
            lootClaimed = true;
            reputation += 1;
            String key = ("Skeleton".equals(enemyName) || "Stone Golem".equals(enemyName))
                ? "Bone Key" : "Goblin-Gold Pouch";
            if (!inventory.contains(key)) inventory.add(key);
            return "Verhandlung: You würfelst " + roll + " gegen SG " + dc + ". " + enemyName
                + " senkt the Weapon, leaves you " + key
                + " and lets you go. Reputation +1 (now " + reputation + "). "
                + rollLoot("negotiate", false);
        }
        enemyAngry = true;
        return "Verhandlung: You würfelst " + roll + " gegen SG " + dc + ". " + enemyName
            + " only laughs and becomes angry (+2 Damage). Reder has Folgen, Spetzl.";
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
        if (!inventory.contains("Revive Scroll"))
            return "Ka Revive Scroll im Inventory.";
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
            return "Brumo: Niemand gefalln, Spetzl. Rolle stays in the Inventory.";
        inventory.remove("Revive Scroll");
        finished = false;
        return "✨ Revive Scroll: " + name + " steht wieder auf with " + hp + " HP!";
    }

    public String usePotion() {
        if (finished) return "The Abenteuer is beendet.";
        if (!inventory.contains("Heal Potion")) return "Kein Heal Potion more im Inventory.";
        String target = healTarget();
        if (target.isEmpty())
            return "Brumo: Alle unverletzt, Spetzl. Potion stays in the Inventory.";
        inventory.remove("Heal Potion");
        int heal = rng.nextInt(7) + 10;
        String hp = applyHeal(target, heal);
        return "Heal Potion for " + target + " (+" + heal
            + " HP, wenigste HP zuerst). " + target + " HP: " + hp + ".";
    }

    public String useManaPotion() {
        if (!inventory.contains("Mana Potion")) return "Kein Mana Potion im Inventory.";
        String target = manaTarget();
        if (target.isEmpty())
            return "Brumo: Mana full everywhere, Spetzl. Potion stays in the Inventory.";
        inventory.remove("Mana Potion");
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
        return "Mana Potion for " + target + " (wenigstes Mana zuerst). "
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
