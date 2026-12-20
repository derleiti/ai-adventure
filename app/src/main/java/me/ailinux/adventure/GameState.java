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
        "Entrance Hall", "Library", "Crypt", "Treasure Chamber", "Throne Room"
    };
    public static final String[] ROOM_TEXTS = {
        "Torches flicker. Brumo sniffs honey in the air.",
        "Dusty shelves, a whisper between the pages.",
        "Cold air. Bones rattle in the dark.",
        "Gold shines, but something guards it.",
        "The last enemy of this depth waits. Brumo stands beside you."
    };
    public static final String[] THEMES = {
        "Forgotten Crypt", "Ember Depths", "Ice Vault",
        "Root Labyrinth", "Shadow Fortress"
    };
    public static final String[] THEME_TEXTS = {
        "Cold air, old bones, a hint of honey.",
        "Heat shimmers, ash drifts from the ceiling.",
        "Frost on the walls, every breath a cloud.",
        "Roots break through stone, it smells of forest.",
        "Torches burn blue, shadows move wrong."
    };
    private static final String[] ROOM_ENEMIES = {
        "Goblin", "Cave Spider", "Skeleton", "Cultist", "Stone Golem"
    };
    private static final String[] RARITIES = {"common", "uncommon", "rare", "epic", "legendary"};
    private static final int[] RARITY_POWER = {1, 2, 3, 5, 7};
    private static final int[] RARITY_VALUE = {8, 20, 45, 100, 220};
    private static final String[] SLOTS = {"weapon", "armor", "amulet"};
    private static final String[][] ITEM_BASES = {
        {"Sword", "Axe", "Dagger", "Mace", "Spear", "War Axe"},
        {"Chainmail", "Leather Armor", "Plate Armor", "Scale Armor", "Cloak"},
        {"Amulet", "Ring", "Talisman", "Pendant", "Sigil"}
    };
    private static final String[][] ITEM_PREFIX = {
        {"Old", "Iron", "Grey", "Wanderer"},
        {"Fine", "Steel", "Forest", "Guardian"},
        {"Rune", "Silver", "Moon", "Crystal"},
        {"Dragon", "Star", "Storm", "Soul"},
        {"God", "World", "Eternity", "Mythic"}
    };
    private static final String[] ITEM_SUFFIX = {
        "the Crypt", "of the Bear", "the Deep", "of the Wanderers",
        "the Ember", "of the Ice", "the Shadow", "of the Honey"
    };
    private static final String[][] SPECIALS = {
        {"Vampir", "Honeysegen", "Luck", "Lockpick", "ResistFire", "ResistThunder"},
        {"Dornen", "Honeysegen", "Manafluss", "ResistIce", "ResistPoison", "ResistShadow"},
        {"Luck", "Manafluss", "Vampir", "Charisma", "ResistArcane", "ResistWater", "ResistAir"}
    };


    // Unified skill system: attack/defend/negotiate/potions are skills like
    // any other. Learnable skills drop as Skill Scrolls from enemies;
    // duplicate scrolls raise the skill level.
    public static final String[] SKILL_IDS = {
        "angriff", "verteidigen", "negotiate", "brumo_heil", "daemonenform", "heiltrank", "manatrank",
        "wirbelwind", "feuerball", "eislanze", "schattenschritt", "blutrausch",
        "donnerfaust", "giftpfeil", "honigregen", "schildwall", "steinhaut",
        "flammenklinge", "baerensegen"
    };
    public static final String[] SKILL_NAMES = {
        "Attack", "Defend", "Negotiate", "Brumo: Heal", "Demon Form", "Heal Potion", "Mana Potion",
        "Whirlwind", "Fireball", "Ice Lance", "Shadow Step", "Blood Rage",
        "Thunder Fist", "Poison Arrow", "Honey Rain", "Shield Wall", "Stone Skin",
        "Flame Blade", "Bear Blessing"
    };
    public static final String[] SKILL_ICONS = {
        "⚔", "🛡", "🤝", "🐻", "😈", "🧪", "🔮",
        "🌪", "🔥", "❄", "🌑", "🩸", "⚡", "☠", "🍯", "🧱", "🪨", "🗡", "✨"
    };
    public static final int[] SKILL_MANA = {0,0,0,0,0,0,0, 3,4,3,3,0,4,2,4,2,3,3,5};
    public static final int[] SKILL_CD = {0,1,2,3,0,1,1, 3,2,3,4,4,4,3,4,4,5,5,6};
    public static final String[] SKILL_DESC = {
        "Weapon attack with your equipped weapon.",
        "Brumo steps in front of you: next hit deals half damage.",
        "Charisma roll: peace, loot and reputation - or rage.",
        "Brumo heals whoever has the fewest hit points.",
        "Soulbound demon: from 50 demon power, 3 rounds of +6 damage and lifesteal. Battle lines charge power.",
        "Heals from your inventory, least hit points first.",
        "Restores mana, least mana first.",
        "Two quick strikes with weapon damage.",
        "Magic against AC-2, heavy damage plus depth.",
        "Damage, and the enemy deals less damage next turn.",
        "Guaranteed hit from the shadows, critical.",
        "Sacrifice hit points for one massive strike.",
        "Damage with a chance to stun the enemy.",
        "Hit plus poison damage over several rounds.",
        "Heals the whole party over time.",
        "Block plus a small heal.",
        "Stone skin: bonus armor for several rounds.",
        "Your weapon burns: bonus damage for several rounds.",
        "Brumo's blessing: healing, mana and protection."
    };
    public static int skillIndex(String id) {
        if ("schattenschritt".equals(id)) id = "schattenschritt"; // old saves
        for (int i = 0; i < SKILL_IDS.length; i++) if (SKILL_IDS[i].equals(id)) return i;
        return -1;
    }

    private static final String[] CHAPTER_ENEMY_ADJ = {
        "Ash", "Frost", "Shadow", "Thorn", "Blood", "Mist",
        "Storm", "Poison", "Bone", "Ember", "Ice", "Root"
    };
    private static final String[] CHAPTER_LOOT_PREFIX = {
        "Ash", "Frost", "Shadow", "Thorn", "Blood", "Mist",
        "Storm", "Poison", "Bone", "Ember", "Ice", "Root"
    };
    private static final String[] CHAPTER_ARTIFACTS = {
        "Honey Crown", "Star Shard", "Bear Heart", "Deep Key",
        "Moon Chalice", "Soul Lantern", "World Seed", "Ember Ring"
    };
    private static final String[] CHAPTER_PLACES = {
        "the forgotten throne", "the singing abyss", "the silent garden",
        "the burning library", "the frozen lake", "the root heart"
    };
    private static final String[] CHAPTER_TITLES = {
        "The Awakening", "The Trial", "The Descent", "The Whispering",
        "The Hunt", "The Sacrifice", "The Return", "The Storm"
    };

    public final long seed;
    private RunRandom rng;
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
    public int enemyMana = 8;
    public int enemyMaxMana = 8;
    public int irritation = 0;
    public int smartUses = 0;
    private int partialPowerPercent = 100;
    public String lastPartialNote = "";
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
    private int lastJorinStoryRoom = -1;
    private int nextJorinTale = 0;
    private static final String[] JORIN_TALES = {
        "I once offered a man my last crust. He split it three ways. That was how I found out he had a dog.",
        "I followed a trail of coins for a mile. Then I found the hole in my pocket.",
        "A stranger kept watch while I slept. At dawn she asked me to do the same for the next traveller.",
        "My brother and I used to argue about who led the way. We both knew the mule was in charge."
    };

    public boolean canHearStory() {
        return !finished && "wanderer".equals(encounter) && !encounterResolved
            && lastJorinStoryRoom != roomsCompleted;
    }
    public final List<String> skills = new ArrayList<>();
    public final Map<String, Integer> skillLevels = new HashMap<>();
    public final Map<String, Integer> skillCooldowns = new HashMap<>();
    public int enemyPoisonTurns = 0;
    int burnTurns;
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
    public Dungeon dungeon = null; // schema v1 asset, see Dungeon.java
    // Slice 2: the asset drives rooms. scriptIndex = next script room to
    // spawn; currentScriptIndex = room we are standing in (-1 = legacy).
    public int scriptIndex = 0;
    public int currentScriptIndex = -1;
    public String roomKind = "combat"; // combat|elite|boss|trader|...
    public String currentRoomTitle = "";
    public String currentTaunt = "";
    public boolean secretClaimed = true;
    public String dungeonPalette = "crypt";
    public String dungeonIntrigue = "";
    public String chapterGoal = "Find: Honey Crown at the forgotten throne.";
    public String chapterEnemyAdj = "";
    public String chapterLootPrefix = "";
    public String enemyDisplayName = "Goblin";
    // Autopilot Manifest v1 state (declarative, validator-owned).
    public Manifest.State manifest = new Manifest.State();
    // Campfire world: style, roster/alliances, rolling camp, Game-MCP.
    public CampWorld camp = new CampWorld();
    // Quest book Slice 0+1: state machine owns progress/rewards.
    public QuestBook questBook = QuestBook.starter();
    public int growthThisDungeon = 0;
    public boolean lockedChest = false;
    // Party: hero + Brumo + hired companions, max 5 heroes. Encoded strings.
    public final List<String> companions = new ArrayList<>();
    public final Map<String,String> partyGear = new java.util.LinkedHashMap<>();

    private String gearKey(String name,String slot) { return name + ":" + slot; }
    public boolean companionSpecial(String name,String special) {
        for(String slot:SLOTS)if(special.equals(itemSpecial(partyGear.getOrDefault(gearKey(name,slot),""))))return true;
        return false;
    }
    private void healLivingCompanion(String name,int amount) {
        if("Brumo".equals(name)){
            if(companionHp>0)companionHp=Math.min(companionMaxHp,companionHp+amount);
            return;
        }
        for(int i=0;i<companions.size();i++){
            String[] c=companions.get(i).split("\\|",-1);
            if(name.equals(c[0])&&Integer.parseInt(c[2])>0){
                c[2]=String.valueOf(Math.min(Integer.parseInt(c[3]),Integer.parseInt(c[2])+amount));
                companions.set(i,String.join("|",c));
            }
        }
    }
    public int companionGearPower(String name,String slot) {
        return itemPower(partyGear.getOrDefault(gearKey(name,slot),""));
    }
    private List<String> gearRecipients() {
        List<String> names = new ArrayList<>();
        names.add("Brumo");
        for(String c:companions) names.add(c.split("\\|",-1)[0]);
        return names;
    }
    private String distributeGear(String item) {
        String slot=itemSlot(item);
        // Hired actors have no separate mana capacity in the legacy encoding.
        // Amulets improve their healing/damage focus rather than mutate that encoding.
        String target=null;
        int weakest=itemPower(item);
        for(String name:gearRecipients()) {
            int power=companionGearPower(name,slot);
            if(power<weakest){weakest=power;target=name;}
        }
        if(target==null)return "";
        String old=partyGear.put(gearKey(target,slot),item);
        if(old!=null&&!old.isEmpty())items.add(old);
        return target;
    }
    private void equipPartyBag() {
        List<String> remaining=new ArrayList<>(items);
        remaining.sort((a,b)->Integer.compare(itemPower(b),itemPower(a)));
        for(String item:remaining) {
            if(!items.remove(item))continue;
            if(distributeGear(item).isEmpty())items.add(item);
        }
    }
    public String partyGearText() {
        StringBuilder text=new StringBuilder();
        for(String name:gearRecipients()){
            text.append("\n").append(name).append(": ");
            for(String slot:SLOTS)text.append(slot).append(" ").append(itemText(partyGear.getOrDefault(gearKey(name,slot),""))).append(" · ");
        }
        return text.toString();
    }
    public final List<String> extraEnemies = new ArrayList<>();
    public final List<String> traderStock = new ArrayList<>();
    public boolean passageTrader = false;
    public int playerDown = 0;
    public int brumoDown = 0;
    public int partyBuffTurns = 0;
    /** Smart Attack may spend Demon Form only at/below this party HP %. */
    public static final int DEMON_SMART_CRITICAL_HP_PERCENT = 35;
    public int demonCharge = 40;
    public int demonFormTurns = 0;
    public final List<String> recentBattleLines = new ArrayList<>();
    public String lastLoot = "";
    public static final int MAX_PARTY = 5;
    public static final int MAX_ENEMIES = 5;
    public static final int DOWN_ROUNDS = 10;
    public static final int REVIVE_LIMIT = 5;
    public static final int REVIVE_PRICE = 120;
    public static final int REVIVE_DROP_PERCENT = 4;
    public int monstersDefeated = 0;
    public final List<String> chapterChronicle = new ArrayList<>();
    private static final int CHRONICLE_LIMIT = 6;

    // Persistent milestones are factual outcomes, not model-generated claims.
    private void rememberChapter() {
        String result = "passage completed";
        if ("combat".equals(encounter)) {
            if (enemyNeutral) result = "peaceful passage negotiated";
            else if (enemiesAlive() == 0) result = "enemy party defeated";
        }
        chapterChronicle.add("Chapter " + chapter + ": " + Journal.clip(chapterTitle, 80)
            + " / " + Journal.clip(areaName, 50)
            + ". Quest: " + Journal.clip(questText, 110)
            + ". Party goal: " + Journal.clip(partyQuest, 80)
            + ". Intrigue: " + Journal.clip(dungeonIntrigue, 70)
            + ". Boss: " + Journal.clip(bossName, 45) + ". Outcome: " + result
            + ". Reputation: " + reputation + ".");
        while (chapterChronicle.size() > CHRONICLE_LIMIT) chapterChronicle.remove(0);
    }

    /** Bounded narrative context only. The journal itself is never truncated. */
    public String storyContext() {
        return Journal.storyContext(this);
    }

    public int reviveCount() {
        return java.util.Collections.frequency(inventory, "Revive Scroll");
    }

    private void monsterDefeated(String name) {
        monstersDefeated++;
        questEvent("kill",1);
        if (rng.nextInt(100) >= REVIVE_DROP_PERCENT) return;
        if (reviveCount() >= REVIVE_LIMIT) {
            recordJournal(name + " dropped a Revive Scroll, but your pouch is full (5/5).", Journal.LOOT);
            return;
        }
        inventory.add("Revive Scroll");
        recordJournal("Loot: " + name + " dropped a Revive Scroll (" + reviveCount() + "/5).", Journal.LOOT);
    }

    // Only the living-to-dead transition rolls loot. Promotion and claimLoot
    // must not roll it again. Includes AoE, poison and reflected damage.
    void signal(String event,int value){
        for(CampWorld.Trigger t:new ArrayList<>(camp.triggers)){
            if(!event.equals(t.condition))continue;
            if(event.equals("on_boss_hp_below")&&value>=t.threshold)continue;
            if(event.equals("on_stat_threshold")&&value<t.threshold)continue;
            camp.triggers.remove(t);
            welcome(t);
        }
    }

    private void welcome(CampWorld.Trigger t){
        camp.visitors.add(new CampWorld.Visitor(t.label,"asks the rolling camp for help",100));
        camp.campOpen=true;
        recordJournal("Trigger fired: "+t.label+" · "+t.condition+" · visitor arrived.",Journal.STORY);
    }

    /** Returns damage actually dealt, incl. Boss Hunter +3 vs bosses,
        so combat messages never under-report. */
    int damagePrimary(int damage) {
        if ("boss".equals(roomKind) && camp.skillNodes.contains("boss_hunter")
                && damage > 0) damage += 3;
        enemyHp = damageMonster(enemyDisplayName, enemyHp, damage);
        if("boss".equals(roomKind)&&enemyMaxHp>0)signal("on_boss_hp_below",enemyHp*100/enemyMaxHp);
        return damage;
    }
    String bossHunterNote(){
        return "boss".equals(roomKind)&&camp.skillNodes.contains("boss_hunter")
            ?" (incl. +3 Boss Hunter)":"";
    }

    int damageMonster(String name, int hp, int damage) {
        int next = Math.max(0, hp - Math.max(0, damage));
        if (hp > 0 && next == 0) monsterDefeated(name);
        return next;
    }

    public String buyReviveScroll() {
        if (finished || !"trader".equals(encounter) || encounterResolved)
            return "Mira is not trading right now.";
        if (reviveCount() >= REVIVE_LIMIT) return "Revive pouch full (5/5). No gold spent.";
        return buy(REVIVE_PRICE, "Revive Scroll");
    }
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
            case "Firestorm": return "Damage to all enemies.";
            case "Lightning Strike": return "Heavy damage to one enemy.";
            case "Poison Cloud": return "Poison over several rounds, all enemies.";
            case "Bear Courage": return "Party deals more damage for several rounds.";
            default: return "Heals the whole party.";
        }
    }
    public String weaponItem = "Rusty Sword|weapon|common|0||2";
    public String armorItem = "Cloth Armor|armor|common|0||2";
    public String amuletItem = "";
    public final List<String> inventory = new ArrayList<>();
    public final List<String> items = new ArrayList<>(); // unequipped loot, encoded
    public final List<String> log = new ArrayList<>();
    // Optional presentation metadata indexed by the existing immutable log position.
    public final Map<Integer, Integer> journalTags = new HashMap<>();

    public void recordJournal(String line, int kind) {
        if (line == null || line.isEmpty()) return;
        // Dedup: the same dialogue-ending line twice in a row is one event.
        if (line.endsWith("Dialogue ended.") && !log.isEmpty()
                && line.equals(log.get(log.size() - 1))) return;
        int mask = Journal.validMask(kind);
        if (mask != 0) journalTags.put(log.size(), mask);
        log.add(line);
    }

    public int journalKind(int index) {
        Integer kind = journalTags.get(index);
        return kind != null ? kind : Journal.classify(log.get(index));
    }

    public GameState(long seed) {
        this.seed = seed;
        this.rng = new RunRandom(seed);
        inventory.add("Heal Potion");
        for (int i = 0; i < 7; i++) skills.add(SKILL_IDS[i]);
        log.add("Depth 1: " + theme() + ". " + THEME_TEXTS[0] + " " + ROOM_TEXTS[0]
            + " A goblin steps from the shadows. HP: " + enemyHp);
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
        chapterGoal = "Find: " + artifact + " at " + place + ".";
        return "Gamemaster: " + chapterTitle + ". " + chapterGoal
            + " New enemy table: " + chapterEnemyAdj + " creatures roam here."
            + " New loot table: " + chapterLootPrefix
            + " equipment and skill scrolls."
            + " The environment changes visibly.";
    }
    public int rollD20() { return rng.nextInt(20) + 1; }

    // --- item encoding helpers ---
    private static String[] parts(String item) { return item.split("\\|", -1); }
    public static String itemName(String item) { return item.isEmpty() ? "—" : parts(item)[0]; }
    private static String itemSlot(String item) { return parts(item)[1]; }
    public static String itemRarity(String item) { return item.isEmpty() ? "common" : parts(item)[2]; }
    public static int shopPrice(String item) { return 40 + itemPower(item)*15 + Math.max(0,itemValue(item)-11)*2; }
    public static int itemPower(String item) {
        return item.isEmpty() ? 0 : Integer.parseInt(parts(item)[3]);
    }
    private static String itemSpecial(String item) {
        return item.isEmpty() ? "" : parts(item)[4];
    }
    private static int itemValue(String item) { return Integer.parseInt(parts(item)[5]); }

    /** Display name; internal ids stay stable for old saves. */
    public static String specialDisplay(String special) {
        switch (special) {
            case "Vampir": return "Vampire";
            case "Honeysegen": return "Honey Blessing";
            case "Dornen": return "Thorns";
            case "Manafluss": return "Mana Flow";
            case "Charisma": return "Charisma";
            case "Lockpick": return "Lockpicking";
            default:
                String element = Mechanics.elementOfResistSpecial(special);
                if (!element.isEmpty())
                    return Character.toUpperCase(element.charAt(0))
                        + element.substring(1) + " Resistance";
                return special;
        }
    }

    public static String specialText(String special) {
        if ("Vampir".equals(special)) return "heals you by 1 HP on every hit";
        if ("Honeysegen".equals(special)) return "heals you by 4 HP on every victory";
        if ("Luck".equals(special)) return "+2 to Negotiate";
        if ("Dornen".equals(special)) return "reflects 2 damage to the attacker";
        if ("Manafluss".equals(special)) return "+1 mana per turn for you and Brumo";
        if ("Charisma".equals(special)) return "+2 to dialogue and negotiation rolls";
        if ("Lockpick".equals(special)) return "+3 to lockpicking rolls";
        String element = Mechanics.elementOfResistSpecial(special);
        if (!element.isEmpty())
            return "reduces " + element + " damage (cap "
                + Mechanics.RESIST_CAP_PERCENT + "%)";
        return "";
    }

    public static String itemText(String item) {
        if (item.isEmpty()) return "—";
        String stat = "weapon".equals(itemSlot(item)) ? "+" + itemPower(item) + " Damage"
            : "armor".equals(itemSlot(item)) ? "+" + itemPower(item) + " AC"
            : "+" + itemPower(item) + " mana focus (hero: +max mana)";
        String special = itemSpecial(item);
        return itemName(item) + " [" + itemRarity(item) + ", " + stat
            + (special.isEmpty() ? "" : ", " + specialDisplay(special)
                + " (" + specialText(special) + ")") + "]";
    }

    // --- derived stats: equipment is real, not decoration ---
    public int weaponPower() { return itemPower(weaponItem); }
    public int armorPower() { return itemPower(armorItem); }
    public int playerAc() {
        return 11 + Math.min(6, armorPower()) + (stoneSkinTurns > 0 ? 3 : 0);
    }

    public int enemyBaseAc() {
        if ("Skeleton".equals(enemyName) || "Orc".equals(enemyName)
                || "Cultist".equals(enemyName) || "Feral Beast".equals(enemyName)) return 12;
        if ("Cave Spider".equals(enemyName) || "Wraith".equals(enemyName)) return 13;
        if ("Stone Golem".equals(enemyName)) return 14;
        return 11;
    }
    public int enemyAc() { return enemyBaseAc() + enemyAcBonus; }

    private int enemyBaseHp() {
        if ("Skeleton".equals(enemyName)) return 18;
        if ("Cave Spider".equals(enemyName)) return 12;
        if ("Orc".equals(enemyName)) return 22;
        if ("Cultist".equals(enemyName)) return 16;
        if ("Stone Golem".equals(enemyName)) return 30;
        if ("Feral Beast".equals(enemyName)) return 20;
        if ("Wraith".equals(enemyName)) return 16;
        return 14;
    }
    private int[] enemyBaseDmg() {
        return enemyDmgFor(enemyName);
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

    public int countInventory(String name) {
        int n = 0;
        for (String item : inventory) if (name.equals(item)) n++;
        return n;
    }

    private List<String> equippedSpecials() {
        List<String> out = new ArrayList<>();
        for (String item : new String[]{weaponItem, armorItem, amuletItem})
            if (!item.isEmpty()) out.add(itemSpecial(item));
        return out;
    }

    private List<Integer> equippedPowers() {
        List<Integer> out = new ArrayList<>();
        for (String item : new String[]{weaponItem, armorItem, amuletItem})
            if (!item.isEmpty()) out.add(itemPower(item));
        return out;
    }

    /** Resistance percent against an element from equipped gear. */
    public int resistance(String element) {
        return Mechanics.resistPercent(element, equippedSpecials(),
            equippedPowers());
    }

    public String resistanceText() {
        StringBuilder sb = new StringBuilder();
        for (String element : Mechanics.ELEMENTS) {
            int pct = resistance(element);
            if (pct > 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(element).append(" ").append(pct).append("%");
            }
        }
        return sb.length() == 0 ? "none" : sb.toString();
    }

    /** Item stats act on dialogue: amulet power + Charisma specials. */
    public int charismaBonus() {
        return Mechanics.charismaBonus(itemPower(amuletItem),
            equippedSpecials());
    }

    /** Item stats act on lockpicking: weapon power + Lockpick specials. */
    public int lockpickBonus() {
        return Mechanics.lockpickBonus(weaponPower(), equippedSpecials());
    }

    public int livingCompanions() {
        int n = companionHp > 0 && brumoDown == 0 ? 1 : 0;
        for (String c : companions) {
            String[] f = c.split("\\|", -1);
            if (Integer.parseInt(f[2]) > 0 && Integer.parseInt(f[7]) == 0) n++;
        }
        return n;
    }

    /**
     * Add capped consumables. Overflow is sold visibly for gold,
     * never silently destroyed. Returns a journal fragment.
     */
    public String addConsumable(String name, int count) {
        int cap = "Heal Potion".equals(name) ? Mechanics.HEAL_POTION_CAP
            : "Mana Potion".equals(name) ? Mechanics.MANA_POTION_CAP
            : "Lockpick".equals(name) ? Mechanics.LOCKPICK_CAP
            : Integer.MAX_VALUE;
        int room = Math.max(0, cap - countInventory(name));
        int added = Math.min(room, Math.max(0, count));
        for (int i = 0; i < added; i++) inventory.add(name);
        int overflow = Math.max(0, count) - added;
        String text = "+" + added + " " + name
            + (added == 1 ? "" : "s") + " (" + countInventory(name)
            + "/" + cap + ")";
        if (overflow > 0) {
            int goldGain = overflow * Mechanics.POTION_OVERFLOW_GOLD;
            gold += goldGain;
            text += ", " + overflow + " over cap sold for +" + goldGain
                + " Gold";
        }
        return text;
    }

    /**
     * Progression: max HP/mana grow at milestones, capped per dungeon.
     * Current HP rises only by the growth amount, never to full.
     */
    public String grow(String milestone, String label) {
        int[] growth = Mechanics.milestoneGrowth(milestone);
        int hpGrowth = Math.min(growth[0],
            Math.max(0, Mechanics.dungeonGrowthCap(depth)
                - growthThisDungeon));
        hpGrowth = Math.min(hpGrowth,
            Math.max(0, Mechanics.MAX_PLAYER_HP - playerMaxHp));
        int manaGrowth = Math.min(growth[1],
            Math.max(0, Mechanics.MAX_PLAYER_MANA - playerMaxMana));
        if (hpGrowth <= 0 && manaGrowth <= 0) return "";
        growthThisDungeon += hpGrowth;
        playerMaxHp += hpGrowth;
        playerHp = Math.min(playerMaxHp, playerHp + hpGrowth);
        playerMaxMana += manaGrowth;
        playerMana = Math.min(playerMaxMana, playerMana + manaGrowth);
        int companionGrowth = Math.max(1, hpGrowth / 2);
        companionMaxHp += companionGrowth;
        companionHp = Math.min(companionMaxHp,
            companionHp + companionGrowth);
        for (int i = 0; i < companions.size(); i++) {
            String[] c = companions.get(i).split("\\|", -1);
            int max = Integer.parseInt(c[3]) + companionGrowth;
            c[3] = String.valueOf(max);
            c[2] = String.valueOf(Math.min(max,
                Integer.parseInt(c[2]) + companionGrowth));
            companions.set(i, String.join("|", c));
        }
        return " Progression: +" + hpGrowth + " max HP (now "
            + playerMaxHp + "), +" + manaGrowth + " max mana (now "
            + playerMaxMana + ") - " + label + ".";
    }

    /**
     * Mana is a battle resource: full after victory and agreement,
     * no refill after fleeing (Markus' small punishment).
     */
    public String resetManaAfterBattle(String outcome) {
        if ("flee".equals(outcome))
            return " Mana stays at " + playerMana + "/" + playerMaxMana
                + " - fleeing earns no refill.";
        playerMana = playerMaxMana;
        companionMana = companionMaxMana;
        for (int i = 0; i < companions.size(); i++) {
            String[] c = companions.get(i).split("\\|", -1);
            for (String[] base : COMPANION_POOL)
                if (base[0].equals(c[0])) c[4] = base[3];
            companions.set(i, String.join("|", c));
        }
        return " Mana restored to full (" + playerMana + "/"
            + playerMaxMana + ") after " + outcome + ".";
    }

    /** Fleeing ends the fight without loot and without mana refill. */
    public String flee() {
        if (!fighting()) return "Brumo: Nothing to flee from here, friend.";
        beginTurn();
        int roll = rollD20() + luckBonus();
        if (roll < 8) {
            return "Flee roll " + roll + ": the way is blocked! "
                + enemyTurn();
        }
        if(onRescue())return advanceRescue(true);
        encounter = "crossroads";
        roomKind = "crossroads";
        encounterResolved = false;
        enemyNeutral = false;
        enemyAngry = false;
        lootClaimed = true;
        extraEnemies.clear();
        return "You flee (roll " + roll + ") and lose the trail of "
            + enemyDisplayName + "." + resetManaAfterBattle("flee");
    }

    /** Lockpicking: failure consumes a lockpick, success keeps it. */
    public String lockpick() {
        if (!lockedChest)
            return "Brumo: No lock here, friend. I checked with my nose.";
        if ("combat".equals(encounter) && enemiesAlive() > 0
                && !enemyNeutral)
            return "Brumo: Fight or negotiate first, then pick locks.";
        if (countInventory("Lockpick") <= 0)
            return "Brumo: No lockpicks. Mira sells them (max "
                + Mechanics.LOCKPICK_CAP + "), enemies drop them.";
        beginTurn();
        int roll = rollD20() + lockpickBonus() + luckBonus();
        int dc = Mechanics.lockDc(depth);
        if (roll < dc) {
            inventory.remove("Lockpick");
            return "Lockpicking roll " + roll + " vs DC " + dc
                + ": the lockpick snaps (" + countInventory("Lockpick")
                + "/" + Mechanics.LOCKPICK_CAP + " left). Try again.";
        }
        lockedChest = false;
        return "Lockpicking roll " + roll + " vs DC " + dc
            + ": click! The locked chest opens. " + rollLoot("chest", false)
            + grow("lockpick", "lock picked");
    }

    /** Segmented party bar model: names, values, maxima, down rounds. */
    public List<Mechanics.Segment> partySegments(boolean mana) {
        List<String> names = new ArrayList<>();
        List<Integer> values = new ArrayList<>();
        List<Integer> maxima = new ArrayList<>();
        List<Integer> down = new ArrayList<>();
        names.add("You");
        values.add(mana ? playerMana : playerHp);
        maxima.add(mana ? playerMaxMana : playerMaxHp);
        down.add(playerDown);
        names.add("Brumo");
        values.add(mana ? companionMana : companionHp);
        maxima.add(mana ? companionMaxMana : companionMaxHp);
        down.add(brumoDown);
        for (String c : companions) {
            if (!companionActive(c)) continue;
            String[] f = c.split("\\|", -1);
            names.add(f[0]);
            if (mana) {
                int max = 0;
                for (String[] base : COMPANION_POOL)
                    if (base[0].equals(f[0]))
                        max = Integer.parseInt(base[3]);
                values.add(Integer.parseInt(f[4]));
                maxima.add(Math.max(1, max));
            } else {
                values.add(Integer.parseInt(f[2]));
                maxima.add(Integer.parseInt(f[3]));
            }
            down.add(Integer.parseInt(f[7]));
        }
        return Mechanics.segments(names, values, maxima, down);
    }

    /** Segmented enemy bar model: same 5-slot allocation as the party. */
    public List<Mechanics.Segment> enemySegments(boolean mana) {
        List<String> names = new ArrayList<>();
        List<Integer> values = new ArrayList<>();
        List<Integer> maxima = new ArrayList<>();
        List<Integer> down = new ArrayList<>();
        if (enemyMaxHp > 0) {
            names.add(enemyDisplayName);
            values.add(mana ? enemyMana : enemyHp);
            maxima.add(mana ? enemyMaxMana : enemyMaxHp);
            down.add(enemyHp <= 0 ? 1 : 0);
        }
        for (String e : extraEnemies) {
            String[] f = e.split("\\|", -1);
            names.add(f[0]);
            if (mana) {
                values.add(f.length > 8 ? Integer.parseInt(f[8]) : 6);
                maxima.add(f.length > 9 ? Integer.parseInt(f[9]) : 6);
            } else {
                values.add(Integer.parseInt(f[2]));
                maxima.add(Integer.parseInt(f[3]));
            }
            down.add(Integer.parseInt(f[2]) <= 0 ? 1 : 0);
        }
        return Mechanics.segments(names, values, maxima, down);
    }

    /** Irritation: low energy makes you noticeably tougher. */
    public int irritationHpBonus() {
        int deficit = Math.max(0, playerMaxMana - playerMana);
        return Math.min(15, irritation / 2 + deficit / 2);
    }
    public String gainIrritation(int amount) {
        irritation = Math.min(30, irritation + amount);
        if (irritation >= 20 && playerHp > 0 && playerHp < playerMaxHp) {
            int bonus = Math.max(3, irritationHpBonus());
            int heal = Math.min(bonus, playerMaxHp - playerHp);
            playerHp += heal;
            irritation /= 2;
            return " 😤 Irritation boils over: +" + heal
                + " HP (low-energy toughness).";
        }
        return "";
    }

    public static int percent(int value, int maximum) {
        return Math.max(0, Math.min(100, value * 100 / Math.max(1, maximum)));
    }
    public static String condition(int hp, int maxHp) {
        if (hp <= 0) return "Defeated";
        int pct = percent(hp, maxHp);
        if (pct > 60) return "Healthy";
        if (pct > 30) return "Wounded";
        return "Critical";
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
        // Mana is energy: fast regeneration when not under load.
        int regen = hasSpecial("Manafluss") ? 5 : 3;
        playerMana = Math.min(playerMaxMana, playerMana + regen);
        companionMana = Math.min(companionMaxMana, companionMana
            + (companionSpecial("Brumo","Manafluss") ? 5 : 3));
        for(int i=0;i<companions.size();i++){
            String[] c=companions.get(i).split("\\|",-1);
            if(Integer.parseInt(c[2])<=0)continue;
            for(String[] base:COMPANION_POOL)if(base[0].equals(c[0]))
                c[4]=String.valueOf(Math.min(Integer.parseInt(base[3]),
                    Integer.parseInt(c[4]) + (companionSpecial(c[0],"Manafluss") ? 4 : 2)));
            companions.set(i,String.join("|",c));
        }
        enemyMana = Math.min(enemyMaxMana, enemyMana + 3);
        for(int i=0;i<extraEnemies.size();i++){
            String[] e=extraEnemies.get(i).split("\\|",-1);
            if(e.length>9 && Integer.parseInt(e[2])>0){
                e[8]=String.valueOf(Math.min(Integer.parseInt(e[9]),
                    Integer.parseInt(e[8])+2));
                extraEnemies.set(i,String.join("|",e));
            }
        }
    }

    Registry registry = new Registry();
    Effect effect(String id) { return registry.effects.get(id); }

    List<String> applyTools(JSONArray calls) {
        List<String> lines=new ArrayList<>();
        if(calls==null)return lines;
        for(int i=0;i<Math.min(8,calls.length());i++){
            JSONObject o=calls.optJSONObject(i);
            if(o==null)continue;
            String tool=o.optString("tool");
            if("grant_experience".equals(tool)){
                if(camp.lastGrantChapter==chapter||camp.experience>=999){
                    lines.add("Rejected: one camp insight per chapter");continue;
                }
                camp.lastGrantChapter=chapter;
                camp.experience++;
                lines.add("Game-MCP: shared insight +1 camp XP.");continue;
            }
            if(java.util.Arrays.asList("create_ally","create_stranger","set_focus","camp_event",
                    "set_world_variable","schedule_trigger","grant_experience").contains(tool)){
                List<String> result=camp.applyToolCalls(new JSONArray().put(o));
                if(result.isEmpty())lines.add("Rejected: invalid "+tool);
                else lines.addAll(result);
                for(CampWorld.Person person:camp.roster)registry.talent(person,turn);
            }else try{lines.add(registry.propose(o));}
            catch(JSONException ex){lines.add("Rejected: invalid proposal");}
        }
        registry.feedback=Journal.clip(String.join(" / ",lines),480);
        return lines;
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
        StringBuilder sb = new StringBuilder(registry.relics.summary()+"\nParty bonuses: damage +"
            +statPercent("damage_pct")+"%, defense +"+statPercent("defense_pct")+"%, healing +"
            +statPercent("heal_pct")+"%\nSkills: ");
        for (int i = 0; i < skills.size(); i++) {
            String id = skills.get(i);
            Effect e=effect(id);
            if (i > 0) sb.append(", ");
            sb.append(e.icon).append(" ").append(e.name)
                .append(" Lv").append(skillLevel(id))
                .append(" (").append(e.cost).append(" Mana");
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
            sb.append(". Scrolls in inventory: ").append(scrolls)
                .append(" – 'learn scroll' to learn.");
        return sb.append(".").toString();
    }

    public String learnScroll() {
        for (String item : new ArrayList<>(inventory)) {
            if (item.startsWith("Skill Scroll:")) {
                String name = item.substring("Skill Scroll:".length()).trim();
                String id = null;
                for (int i = 0; i < SKILL_IDS.length; i++)
                    if (SKILL_NAMES[i].equals(name)) id = SKILL_IDS[i];
                if(id==null)for(Effect candidate:registry.effects.values())
                    if(candidate.name.equals(name)&&!candidate.id.equals(project)&&registry.usable(candidate.id))id=candidate.id;
                if (id == null) return "Brumo: The scroll '" + name + "' is unreadable.";
                inventory.remove(item);
                Effect learned=effect(id);
                if (skills.contains(id)) {
                    skillLevels.put(id, skillLevel(id) + 1);
                    return "📜 Scroll read: " + learned.icon + " " + name
                        + " reaches level " + skillLevels.get(id) + ". Stronger than before!";
                }
                skills.add(id);
                equipFreeSlot(id);
                skillLevels.put(id, 1);
                return "📜 New skill learned: " + learned.icon + " " + name
                    + "! " + learned.description + (equipped(id)?" Find it in your skill bar.":" In reserve. Equip at camp.");
            }
        }
        return "Brumo: No skill scrolls in the bag. Try defeating enemies.";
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
            int before=inventory.size();
            sb.append(learnScroll());
            if(inventory.size()==before)return sb.toString();
            any = true;
        }
        return any ? sb.toString()
            : "Brumo: No skill scrolls in the bag, friend.";
    }

    private int[] skillHit(String id, int acMod, int dmgLo, int dmgHi) {
        int roll = rollD20();
        int ac = enemyAc() + acMod + Integer.signum(camp.variable("weather"));
        int dmg = 0;
        if (roll >= ac) {
            dmg = dmgLo + rng.nextInt(dmgHi - dmgLo + 1) + (skillLevel(id) - 1) * 2;
            if (flameBladeTurns > 0) dmg += 4;
            // Special attacks are upgraded by living group members.
            int idx = skillIndex(id);
            if (effect(id).cost > 0)
                dmg += Mechanics.synergyBonus(livingCompanions());
            // Enemies resist their own element.
            String element = effect(id).element;
            if (!element.isEmpty()
                    && element.equals(Mechanics.enemyElement(enemyName)))
                dmg = Mechanics.applyResistance(dmg, 30);
            if (partialPowerPercent < 100)
                dmg = Math.max(1, dmg * partialPowerPercent / 100);
            dmg=boosted(dmg,"damage_pct");
            dmg=damagePrimary(dmg);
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
    public int acceptBattleLine(String line) {
        String normalized = line.toLowerCase(java.util.Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        if (normalized.isEmpty() || recentBattleLines.contains(normalized)) return 0;
        recentBattleLines.add(normalized);
        if (recentBattleLines.size() > 8) recentBattleLines.remove(0);
        int score = promptComboScore(line);
        chargeDemon(score);
        return score;
    }

    public static String comboTier(int score) {
        return score >= 30 ? "LEGENDARY" : score >= 22 ? "BRUTAL" : score >= 15 ? "WILD" : "WHISPER";
    }

    public int chargeDemon(int amount) {
        if (camp.skillNodes.contains("demon_pact")) amount = amount * 3 / 2;
        demonCharge = Math.min(100, demonCharge + amount);
        return demonCharge;
    }

    public boolean fighting() {
        return !finished && "combat".equals(encounter) && enemiesAlive() > 0 && !enemyNeutral;
    }

    /** Null means the action is legal. No mutation or RNG. */
    public String skillRejection(String id) {
        Effect e = effect(id);
        if (e == null || !skills.contains(id)) return "Skill not learned.";
        if (finished) return "The adventure is over.";
        if (playerHp <= 0 || playerDown > 0) return "You are down. Let the party fight.";
        if(!equipped(id))return "Skill in reserve. Equip it in camp.";
        if(!owner(id).isEmpty()&&!readyMember(owner(id)))return owner(id)+" cannot act.";
        if (skillCooldown(id) > 0) return "Skill is on cooldown.";
        boolean support = id.equals("heiltrank") || id.equals("manatrank")
            || id.equals("brumo_heil") || id.equals("honigregen") || id.equals("baerensegen");
        if(!fighting()&&playerMana*3<e.cost)return "Recover energy before healing outside combat.";
        if (e.operation.equals("mend") && healTarget().isEmpty()) return "Everyone is healthy.";
        if (!support && !fighting()) return "There is no active fight.";
        if (id.equals("heiltrank") && (!inventory.contains("Heal Potion") || healTarget().isEmpty()))
            return "No healing potion needed or available.";
        if (id.equals("manatrank") && (!inventory.contains("Mana Potion") || manaTarget().isEmpty()))
            return "No mana potion needed or available.";
        if (id.equals("brumo_heil") && (companionHp <= 0 || brumoDown > 0
                || companionMana < 3 || healCooldown > 0 || healTarget().isEmpty()))
            return "Brumo cannot heal right now.";
        if (id.equals("honigregen") && healTarget().isEmpty()) return "Everyone is healthy.";
        if (id.equals("baerensegen") && healTarget().isEmpty() && manaTarget().isEmpty())
            return "The party is already full.";
        if (id.equals("daemonenform") && (demonCharge < 50 || demonFormTurns > 0))
            return "Demon form is not ready.";
        return null;
    }

    /** Only the wait button advances a round while the hero is down. */
    public String waitWhileDown() {
        if (!fighting() || playerDown <= 0) return "No downed turn to advance.";
        beginTurn();
        return playerDown == 0 ? "You rise again!" : "The party fights on. You are down for "
            + playerDown + " more rounds.";
    }

    public String useSkill(String id) {
        Effect e = effect(id);
        String rejection = skillRejection(id);
        if (rejection != null) return rejection;
        if (e == null) return "Unknown skill.";
        if (!skills.contains(id))
            return "Brumo: " + e.name + " is not learned yet. "
                + "Look for a skill scroll after combat.";
        if (finished) return "The adventure is over. Start a new run.";
        if (skillCooldown(id) > 0)
            return "⏳ " + e.icon + " " + e.name
                + " still " + skillCooldown(id)
                + (skillCooldown(id) == 1 ? " round" : " rounds") + " to wait.";
        int manaCost = e.cost;
        partialPowerPercent = 100;
        String partialNote = "";
        if (manaCost > 0 && playerMana < manaCost) {
            if (playerMana * 3 < manaCost) {
                // Not enough energy to shape the spell: it collapses into
                // a desperate different attack instead of a clean cast.
                beginTurn();
                playerMana = 0;
                if (e.cooldown > 0) skillCooldowns.put(id, e.cooldown / 2);
                int dmg = Math.max(1, (rng.nextInt(6) + 2 + weaponPower()) / 2);
                dmg=damagePrimary(dmg);
                return "💥 " + e.name + " fizzles for lack of energy"
                    + " and collapses into a desperate strike for " + dmg
                    + ". Enemy HP: " + enemyHp + gainIrritation(6);
            }
            partialPowerPercent = Math.max(35, playerMana * 100 / manaCost);
            lastPartialNote = partialNote = " (partial energy " + playerMana + "/" + manaCost
                + ", weaker cast)";
        }
        boolean combatOnly = !id.equals("heiltrank") && !id.equals("manatrank")
            && !id.equals("brumo_heil") && !id.equals("honigregen")
            && !id.equals("baerensegen") && !id.equals("verteidigen");
        if (combatOnly && !"combat".equals(encounter))
            return "Brumo: No fight here, friend. That skill waits for an enemy.";
        // Cooldowns also apply to dispatched starter skills.
        if ((id.equals("negotiate") || id.equals("brumo_heil")
                || id.equals("heiltrank") || id.equals("manatrank"))
                && e.cooldown > 0) {
            boolean usable = true;
            if (id.equals("heiltrank")) usable = inventory.contains("Heal Potion");
            if (id.equals("manatrank")) usable = inventory.contains("Mana Potion");
            if (id.equals("brumo_heil")) usable = companionMana >= 3 && healCooldown == 0 && !healTarget().isEmpty();
            if (usable) skillCooldowns.put(id, e.cooldown);
        }
        if (id.equals("daemonenform")) {
            if (demonFormTurns > 0)
                return "😈 Demon: I am already awake, hero. " + demonFormTurns + " rounds left.";
            if (demonCharge < 50)
                return "😈 Demon whispers: Speak with me, throw lines with your skills. Demon power " + demonCharge + "/50.";
            beginTurn();
            demonCharge -= 50;
            demonFormTurns = 3;
            return "😈 DEMON FORM! Your inner demon takes over: +6 damage and lifesteal for 3 rounds.";
        }
        if (id.equals("angriff")) return playerAttack();
        if (id.equals("negotiate")) {
            beginTurn();
            skillCooldowns.put(id, e.cooldown);
            return negotiate();
        }
        if (id.equals("brumo_heil")) return companionHealSpell();
        if (id.equals("heiltrank")) return usePotion();
        if (id.equals("manatrank")) return useManaPotion();
        beginTurn();
        playerMana = Math.max(0, playerMana - manaCost);
        if (e.cooldown > 0) skillCooldowns.put(id, e.cooldown);
        return (owner(id).isEmpty()?"":owner(id)+" · ")+execute(e)+partialNote;
    }

    private String execute(Effect e) {
        if(e.id.startsWith("scroll_"))return executeScroll(e);
        int lvl = skillLevel(e.id);
        int bonus = (e.weapon ? weaponPower() : 0) + (e.depth ? depth : 0);
        String label = e.icon + " " + e.name + " Lv" + lvl + ": ";
        String op = e.operation;
        switch (op) {
            case "verteidigen":
                guarding = true;
                return label + "Next hit deals half damage.";
            case "stone":
                stoneSkinTurns = e.low;
                return label + "+3 AC for " + e.low + " turns.";
            case "flame":
                flameBladeTurns = e.low;
                return label + "+4 damage for " + e.low + " turns.";
            case "wall":
                guarding = true;
                int hp = Math.min((e.low + lvl - 1)*partialPowerPercent/100, playerMaxHp - playerHp);
                playerHp += hp;
                return label + "blocking active, +" + hp + " HP.";
            case "honey":
            case "blessing":
                int heal = boosted(scaled(e,lvl),"heal_pct");
                boolean full = op.equals("blessing");
                if (playerHp > 0) playerHp = Math.min(playerMaxHp, playerHp + heal);
                if (companionHp > 0) companionHp = Math.min(companionMaxHp,
                    companionHp + (full ? heal : heal / 2));
                if (full) {
                    playerMana = playerMaxMana;
                    companionMana = companionMaxMana;
                }
                return label + "party healing " + heal + (full ? ", energy restored." : ".");
            case "critical":
                int crit = scaled(e,lvl) + bonus;
                crit=damagePrimary(crit);
                return label + "guaranteed critical hit for " + crit+bossHunterNote() + ". Enemy HP: " + enemyHp;
            case "blood":
                playerHp = Math.max(1, playerHp - 5);
                label += "-5 HP, ";
                break;
            case "mend":
                String target = healTarget();
                return label + target + " " + applyHeal(target, boosted(scaled(e,lvl),"heal_pct"));
        }
        int total = 0;
        for (int i=0; i<e.strikes; i++) {
            int[] hit = skillHit(e.id,e.accuracy,e.low+bonus,e.high+bonus);
            total += hit[2];
            if (e.strikes == 1) label += "roll " + hit[0] + " vs AC " + hit[1] + ", ";
        }
        if (total == 0) return label + "missed.";
        if ("burn".equals(op)&&enemyHp>0){burnTurns=2;label+="burning for two rounds, ";}
        if ("slow".equals(op)) { enemySlowed=true; label+="slowed, "; }
        if ("stun".equals(op) && rng.nextInt(100)<60) { enemyStunned=true; label+="stunned, "; }
        if ("poison".equals(op)) { enemyPoisonTurns=3; label+="poisoned, "; }
        return label + "Hit for " + total + ". Enemy HP: " + enemyHp;
    }

    private int scaled(Effect e,int lvl) {
        int power=e.low + rng.nextInt(e.high-e.low+1) + (lvl-1)*2;
        return Math.max(1,power*partialPowerPercent/100);
    }

    public String playerAttack() {
        if (finished) return "The adventure is over. Start a new run.";
        if (!"combat".equals(encounter))
            return "Brumo: No fight here, friend. Decide, or talk to the people.";
        if (enemyNeutral) {
            enemyNeutral = false;
            enemyAngry = true;
            reputation -= 1;
            log.add("You break the peace. The enemy is angry! Reputation -1.");
        }
        if (enemyHp <= 0) return "The enemy is already defeated. Move to the next room.";
        if (playerDown > 0 || playerHp <= 0) return "You are down. Let the party fight.";
        beginTurn();
        int roll = rollD20();
        if (roll >= enemyAc()) {
            int setBonus = CampWorld.setBonus(java.util.Arrays.asList(
                itemName(weaponItem), itemName(armorItem), itemName(amuletItem)));
            int dmg = rng.nextInt(8) + 3 + weaponPower() + setBonus
                + irritation / 10
                + (camp.skillNodes.contains("battle_cohesion") ? 2 : 0)
                + (flameBladeTurns > 0 ? 4 : 0);
            if (demonFormTurns > 0) {
                dmg += 6;
                playerHp = Math.min(playerMaxHp, playerHp + 2);
            }
            dmg=boosted(dmg+Math.min(5,skillLevel("angriff")-1),"damage_pct");
            chargeDemon(8);
            dmg=damagePrimary(dmg);
            String msg = "⚔ Party volley! You roll " + roll + " (vs AC " + enemyAc()
                + ") and hit for " + dmg + bossHunterNote()
                + (setBonus > 0 ? " (set bonus +" + setBonus + ")" : "")
                + ". Enemy HP: " + enemyHp;
            if (hasSpecial("Vampir") && playerHp < playerMaxHp) {
                playerHp++;
                msg += " Vampire heals you by 1 HP.";
            }
            return msg;
        }
        return "You roll " + roll + " (vs AC " + enemyAc() + ") and miss.";
    }

    // --- party & enemy groups ---
    public int partySize() { return 2 + activeCompanions(); }
    public int activeCompanions() {
        int n = 0;
        for (String c : companions) if (companionActive(c)) n++;
        return n;
    }
    public static boolean companionActive(String encoded) {
        String[] f = encoded.split("\\|", -1);
        return f.length < 9 || !"0".equals(f[8]);
    }
    /** Group manager: choose who is around when it gets serious. */
    public String toggleCompanion(String name) {
        if ("combat".equals(encounter) && enemiesAlive() > 0 && !enemyNeutral)
            return "No swapping mid-combat, friend.";
        for (int i = 0; i < companions.size(); i++) {
            String[] c = companions.get(i).split("\\|", -1);
            if (!c[0].equals(name)) continue;
            boolean active = companionActive(companions.get(i));
            if (!active && partySize() >= MAX_PARTY)
                return "Active party full (" + MAX_PARTY + "). Bench someone first.";
            String[] out = java.util.Arrays.copyOf(c, Math.max(9, c.length));
            for (int k = c.length; k < 9; k++) out[k] = "0";
            out[8] = active ? "0" : "1";
            companions.set(i, String.join("|", out));
            if(active)reassign(name);
            return name + (active
                ? " rests at the rolling camp and recovers."
                : " joins the active party.");
        }
        return name + " is not in the roster.";
    }
    public boolean canHireCompanion() {
        if (gold < hireCost() || companions.size() >= CampWorld.MAX_ROSTER) return false;
        outer: for (String[] candidate : COMPANION_POOL) {
            if (camp.retired.contains(candidate[0])) continue;
            for (String actor : companions) if (actor.startsWith(candidate[0]+"|")) continue outer;
            return true;
        }
        return false;
    }

    public int hireCost() { return 80 + 40 * companions.size(); }

    String motivation(String name){
        String[] motives={"I owe the camp my life.","I still search for my family.",
            "I want a road that children can travel safely.","I promised to bring everyone home."};
        return motives[Math.floorMod(name.hashCode(),motives.length)];
    }

    String retireCompanion(String name){
        if(finished||fighting()||!camp.campOpen)return "Wait for a quiet campfire.";
        for(String actor:new ArrayList<>(companions)){
            if(!actor.startsWith(name+"|"))continue;
            for(String slot:SLOTS){
                String gear=partyGear.remove(gearKey(name,slot));
                if(gear!=null&&!gear.isEmpty())items.add(gear);
            }
            companions.remove(actor);camp.retired.add(name);reassign(name);
            return name+": "+motivation(name)+" My road ends here. My gear is yours.";
        }
        return "Already retired.";
    }

    public String hireCompanion() {
        if (companions.size() >= CampWorld.MAX_ROSTER)
            return "Brumo: Camp roster full, friend.";
        int cost = hireCost();
        if (gold < cost) return "Hiring costs " + cost + " gold, you have " + gold + ".";
        for (String[] cand : COMPANION_POOL) {
            boolean hired = false;
            for (String c : companions)
                if (c.startsWith(cand[0] + "|")) hired = true;
            if (!hired&&!camp.retired.contains(cand[0])) {
                gold -= cost;
                companions.add(cand[0] + "|" + cand[1] + "|" + cand[2] + "|" + cand[2]
                    + "|" + cand[3] + "|" + cand[4] + "|" + cand[5] + "|0|"
                    + (partySize() < MAX_PARTY ? "1" : "0"));
                equipBest();
                return "🎉 " + cand[0] + " (" + cand[1] + ") joins for "
                    + cost + " Gold! Party now " + partySize() + "/" + MAX_PARTY + ".";
            }
        }
        return "Brumo: Nobody else is available to hire.";
    }

    public String reviveFallen() {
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
        int living = (playerHp > 0 && playerDown == 0 ? 1 : 0)
            + (companionHp > 0 && brumoDown == 0 ? 1 : 0);
        for (String c : companions) {
            String[] f = c.split("\\|", -1);
            if (Integer.parseInt(f[2]) > 0 && Integer.parseInt(f[7]) == 0) living++;
        }
        int power = living * 10;
        power += itemPower(weaponItem) + itemPower(armorItem) + itemPower(amuletItem);
        for(String item:partyGear.values()) power += Math.min(7,itemPower(item));
        for (String id : skills) power += skillLevel(id);
        return power;
    }

    /** gentle / fair / elite, scaled to chapter expectation. */
    public String difficulty() {
        int expected = 25 + (chapter - 1) * 18 + (depth - 1) * 10;
        int power = partyPower();
        if (power < expected * 0.75) return "gentle";
        if (power > expected * 1.45) return "elite";
        return "fair";
    }

    /**
     * Apply a schema-v1 dungeon asset (LLM or procedural producer).
     * Validation/repair lives in Dungeon.validate; stats, loot and
     * outcomes stay in the state machine. A valid skill_scroll asset
     * grants exactly one scroll.
     */
    public String applyDungeon(org.json.JSONObject data) {
        dungeon = Dungeon.validate(data, seed, chapter);
        chapterTitle = dungeon.title;
        areaName = dungeon.area;
        bossName = dungeon.boss;
        questText = dungeon.quest;
        partyQuest = dungeon.partyQuest;
        dungeonIntrigue = dungeon.intrigue;
        dungeonPalette = dungeon.palette;
        imagePrompt = dungeon.imagePrompt;
        scriptIndex = roomsCompleted % 10;
        // Fresh run, fight untouched while the gamemaster wrote: room 1
        // becomes the scripted room. Mid-fight or chapter applies never
        // reset a room the player is standing in.
        if (roomsCompleted == 0 && kills == 0 && enemyHp >= enemyMaxHp) {
            spawnRoom();
        } else if (roomsCompleted == 0) {
            scriptIndex = 1;
        }
        String note = "";
        org.json.JSONObject proposal = data.optJSONObject("manifest");
        if (proposal != null) {
            for (String line : Manifest.apply(manifest, proposal)) {
                recordJournal(line, Journal.STORY);
                note += " " + line;
            }
        }
        if (!dungeon.skillScroll.isEmpty()) {
            inventory.add("Skill Scroll: " + dungeon.skillScroll);
            note = " Gamemaster scroll: " + dungeon.skillScroll + ".";
        }
        return "Dungeon generated: " + dungeon.title + " · " + dungeon.area
            + " · Boss " + dungeon.boss + " · Quest: " + dungeon.quest
            + " · Intrigue: " + dungeon.intrigue
            + " · Rooms scripted: " + dungeon.rooms.size() + "." + note;
    }

    /** Offline fallback: same schema, seeded local tables. */
    public String applyProceduralDungeon() {
        return applyDungeon(Dungeon.procedural(seed, chapter).toJson());
    }

    public String scriptLineForRoom() {
        if (dungeon == null || currentScriptIndex < 0) return "";
        return dungeon.roomLine(currentScriptIndex);
    }

    /** The script room we are standing in, or null in legacy rooms. */
    public Dungeon.Room currentScriptRoom() {
        if (dungeon == null || currentScriptIndex < 0
                || currentScriptIndex >= dungeon.rooms.size()) return null;
        return dungeon.rooms.get(currentScriptIndex);
    }

    public int enemiesAlive() {
        int n = enemyHp > 0 ? 1 : 0;
        for (String e : extraEnemies)
            if (Integer.parseInt(e.split("\\|", -1)[2]) > 0) n++;
        return n;
    }

    public String enemyGroupText() {
        String element = Mechanics.enemyElement(enemyName);
        StringBuilder sb = new StringBuilder(
            enemyDisplayName + " HP " + enemyHp + "/" + enemyMaxHp
            + (element.isEmpty() ? "" : " · " + element));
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
            + (playerDown > 0 ? " (down, still " + playerDown + " rounds)" : "")
            + " · Brumo HP " + companionHp + "/" + companionMaxHp
            + (brumoDown > 0 ? " (down, still " + brumoDown + " rounds)" : ""));
        for (String comp : companions) {
            String[] c = comp.split("\\|", -1);
            sb.append(" · ").append(c[0]).append(" (").append(c[1]).append(") HP ")
              .append(c[2]).append("/").append(c[3]);
            if (Integer.parseInt(c[7]) > 0)
                sb.append(" (down, still ").append(c[7]).append(" rounds)");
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
                burnTurns=0;
                enemyPoisonTurns = Integer.parseInt(e[7]);
                enemyMana = e.length > 8 ? Integer.parseInt(e[8]) : 6;
                enemyMaxMana = e.length > 9 ? Integer.parseInt(e[9]) : 6;
                enemyAcBonus = Math.min(4, (depth - 1) / 2);
                enemyDmgBonus = Math.min(5, depth - 1);
                enemyStunned = false;
                enemySlowed = false;
                enemyAngry = false;
                currentTaunt = "";
                return " " + e[0] + " steps forward! Remaining foes: " + enemiesAlive() + " Enemy.";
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
        Effect spec=effect(registry.scrolls.get(name));
        if(spec==null||!fighting()||playerDown>0||playerHp<=0
                ||(spec.kind.equals("heal")&&healTarget().isEmpty())||!inventory.remove(item))
            return "Combat scroll cannot be used right now.";
        beginTurn();
        partialPowerPercent=100;
        return execute(spec)+promoteEnemy();
    }

    private String executeScroll(Effect spec){
        String msg;
        switch(spec.operation){
            case "area":
            case "bolt": {
                int dmg=spec.low+rng.nextInt(spec.high-spec.low+1)+depth;
                if(spec.element.equals(Mechanics.enemyElement(enemyName)))
                    dmg=Mechanics.applyResistance(dmg,30);
                if(spec.operation.equals("bolt")){
                    dmg=damagePrimary(dmg);
                    return "📜 "+spec.name+": "+dmg+bossHunterNote()+" damage to "+enemyDisplayName+".";
                }
                damagePrimary(dmg);
                for (int i = 0; i < extraEnemies.size(); i++) {
                    String[] e = extraEnemies.get(i).split("\\|", -1);
                    e[2] = String.valueOf(damageMonster(e[0], Integer.parseInt(e[2]), dmg));
                    extraEnemies.set(i, String.join("|", e));
                }
                msg = "📜🔥 Firestorm: " + dmg + " damage to all enemies! "
                    + enemyGroupText();
                break;
            }
            case "cloud": {
                enemyPoisonTurns = Math.max(enemyPoisonTurns, spec.low);
                for (int i = 0; i < extraEnemies.size(); i++) {
                    String[] e = extraEnemies.get(i).split("\\|", -1);
                    e[7] = String.valueOf(Math.max(Integer.parseInt(e[7]), spec.low));
                    extraEnemies.set(i, String.join("|", e));
                }
                msg = "📜☠ Poison Cloud: all enemies poisoned for 3 rounds.";
                break;
            }
            case "courage":
                partyBuffTurns = spec.low;
                msg = "📜🐻 Bear Courage: party deals more damage for 3 rounds.";
                break;
            case "party": {
                int heal = boosted(spec.low + depth * 2,"heal_pct");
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
                msg = "📜✨ Holy Blessing: party heals " + heal + " HP.";
                break;
            }
            default:throw new IllegalArgumentException("Invalid scroll operation");
        }
        return msg;
    }


    /** Automatic party turn: every companion acts individually. */
    public String companionTurn() {
        if (finished) return "The adventure is over.";
        if (enemyNeutral || !"combat".equals(encounter) || enemiesAlive() == 0)
            return "The party keeps watch.";
        int buff = partyBuffTurns > 0 ? 3 : 0;
        StringBuilder sb = new StringBuilder();
        if (companionHp > 0 && brumoDown == 0) {
            if (playerHp > 0 && playerHp <= playerMaxHp / 3
                    && companionMana >= 3 && healCooldown == 0) {
                sb.append(companionHealSpell());
            } else {
                int roll = rollD20();
                if (roll >= enemyAc() - 1) {
                    int dmg = rng.nextInt(6) + 2 + buff + Math.min(7,companionGearPower("Brumo","weapon"));
                    dmg=damagePrimary(dmg);
                    if(companionSpecial("Brumo","Vampir"))healLivingCompanion("Brumo",1);
                    sb.append("Brumo rolls ").append(roll)
                      .append(", charges and hits for ").append(dmg)
                      .append(". Enemy HP: ").append(enemyHp);
                } else {
                    sb.append("Brumo rolls ").append(roll)
                      .append(" and stumbles over his paws.");
                }
            }
        } else if (brumoDown > 0) {
            sb.append("Brumo is fallen (still ").append(brumoDown).append(" rounds).");
        }
        if (enemyHp <= 0) sb.append(promoteEnemy());
        for (int i = 0; i < companions.size(); i++) {
            if (enemiesAlive() == 0) break;
            String[] c = companions.get(i).split("\\|", -1);
            int hp = Integer.parseInt(c[2]);
            int down = Integer.parseInt(c[7]);
            if (!companionActive(companions.get(i))) {
                if (hp > 0 && hp < Integer.parseInt(c[3])) {
                    c[2] = String.valueOf(Math.min(Integer.parseInt(c[3]), hp + 2));
                    companions.set(i, String.join("|", c));
                }
                continue;
            }
            if (sb.length() > 0) sb.append(" ");
            if (hp <= 0 || down > 0) {
                sb.append(c[0]).append(" is fallen (still ").append(down)
                  .append(" rounds).");
                continue;
            }
            int mana = Integer.parseInt(c[4]);
            if ("Cleric".equals(c[1]) && mana >= 3
                    && playerHp > 0 && playerHp <= playerMaxHp / 2) {
                c[4] = String.valueOf(mana - 3);
                companions.set(i, String.join("|", c));
                int heal = rng.nextInt(6) + 6;
                playerHp = Math.min(playerMaxHp, playerHp + heal);
                sb.append("Sella casts Holy Light on you (+").append(heal)
                  .append(" HP).");
                continue;
            }
            if ("Bard".equals(c[1]) && partyBuffTurns == 0 && mana >= 2) {
                c[4] = String.valueOf(mana - 2);
                companions.set(i, String.join("|", c));
                partyBuffTurns = 2;
                sb.append(c[0]).append(" plays a battle song. The party hits harder!");
                continue;
            }
            int acMod = ("Ranger".equals(c[1]) || "Shadow Mage".equals(c[1]))
                ? -2 : 0;
            int roll = rollD20();
            if (roll >= enemyAc() + acMod) {
                int lo = Integer.parseInt(c[5]) + buff;
                int hi = Integer.parseInt(c[6]) + buff;
                int dmg = lo + rng.nextInt(hi - lo + 1)
                    + Math.min(7,companionGearPower(c[0],"weapon"))
                    + Math.min(3,companionGearPower(c[0],"amulet")/2);
                if ("Ranger".equals(c[1]) && roll >= 18) {
                    dmg += 4;
                    sb.append(c[0]).append(" lands an aimed shot for ")
                      .append(dmg).append("!");
                } else {
                    String verb = "casts " + CampWorld.volleySpell(c[1],
                        companionGearPower(c[0], "weapon"),
                        companionGearPower(c[0], "amulet"));
                    sb.append(c[0]).append(" ").append(verb).append(" for ")
                      .append(dmg).append(".");
                }
                dmg=damagePrimary(dmg);
                if(companionSpecial(c[0],"Vampir"))healLivingCompanion(c[0],1);
                if (enemyHp <= 0) sb.append(promoteEnemy());
            } else {
                sb.append(c[0]).append(" misses.");
            }
        }
        return sb.length() > 0 ? sb.toString() : "The party keeps watch.";
    }

    public String enemyTurn() {
        if (finished) return "The adventure is over.";
        if (enemyNeutral || !"combat".equals(encounter)) return "The party keeps watch.";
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
            int ac = "player".equals(target) ? playerAc() : 11
                + Math.min(6,companionGearPower("brumo".equals(target)?"Brumo":target,"armor"));
            int roll = rollD20();
            if (sb.length() > 0) sb.append(" ");
            if (roll + atkBonus < ac) {
                sb.append(atk[0]).append(" rolls ").append(roll)
                  .append(" and misses.");
                continue;
            }
            int[] d = enemyDmgFor(atk[1]);
            boolean primary = "1".equals(atk[2]);
            int energyCost = primary ? 3 : 2;
            boolean weakAttack = false;
            if (primary) {
                if (enemyMana < energyCost) weakAttack = true;
                enemyMana = Math.max(0, enemyMana - energyCost);
            }
            int bonus = primary ? enemyDmgBonus : Math.min(5, depth - 1);
            int dmg = d[0] + bonus + rng.nextInt(d[1] - d[0] + 1);
            if (primary && enemyAngry) dmg += 2;
            if (primary && enemySlowed) {
                dmg = Math.max(1, dmg - 3); enemySlowed = false;
            }
            if (weakAttack) dmg = Math.max(1, dmg / 2);
            if ("player".equals(target) && guarding) {
                dmg = Math.max(1, dmg / 2 - Math.min(3,skillLevel("verteidigen")-1)); guarding = false;
            }
            // Gear resistances reduce elemental enemy damage.
            String atkElement = Mechanics.enemyElement(atk[1]);
            if (!atkElement.isEmpty()) {
                int pct = "player".equals(target)
                    ? resistance(atkElement)
                    : companionResistance(
                        "brumo".equals(target) ? "Brumo" : target,
                        atkElement);
                if (pct > 0) dmg = Mechanics.applyResistance(dmg, pct);
            }
            if (weakAttack) sb.append(atk[0])
                .append(" lacks energy, weaker attack. ");
            sb.append(hurtParty(target, dmg, atk[0]));
            if (("player".equals(target) ? hasSpecial("Dornen") : companionSpecial("brumo".equals(target)?"Brumo":target,"Dornen")) && primary
                    && enemyHp > 0) {
                int thorns=damagePrimary(2);
                sb.append(" Thorns reflect ").append(thorns).append(" damage"+bossHunterNote()+". Enemy HP: ")
                  .append(enemyHp).append(".");
            }
        }
        String msg = sb.toString() + statusTick();
        if (partyAllDown()) {
            finished = true;
            msg += " The entire party has fallen. Start again with "
                + "a new party and a new world.";
        }
        return msg;
    }

    private int[] enemyDmgFor(String name) {
        if ("Skeleton".equals(name)) return new int[]{1, 8};
        if ("Orc".equals(name)) return new int[]{2, 8};
        if ("Cultist".equals(name) || "Feral Beast".equals(name)) return new int[]{2, 7};
        if ("Wraith".equals(name)) return new int[]{2, 8};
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

    private int companionResistance(String name, String element) {
        List<String> specials = new ArrayList<>();
        List<Integer> powers = new ArrayList<>();
        for (String slot : SLOTS) {
            String item = partyGear.get(gearKey(name, slot));
            if (item != null && !item.isEmpty()) {
                specials.add(itemSpecial(item));
                powers.add(itemPower(item));
            }
        }
        return Mechanics.resistPercent(element, specials, powers);
    }

    /** Fallen heroes sit out 10 rounds; prayer shrine revives instantly. */
    private String hurtParty(String target, int dmg, String attacker) {
        dmg-=Math.round(dmg*statPercent("defense_pct")/100f);
        if ("player".equals(target)) {
            playerHp = Math.max(0, playerHp - dmg);
            irritation = Math.min(30, irritation + 3);
            String line = attacker + " hits you for " + dmg
                + ". Your HP: " + playerHp + ".";
            if (playerHp <= 0 && playerDown == 0) {
                playerDown = DOWN_ROUNDS;
                line += " You fall! " + DOWN_ROUNDS
                    + " rounds - or a prayer shrine revives you.";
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
                    + " rounds, or a prayer shrine.";
            }
            return line;
        }
        for (int i = 0; i < companions.size(); i++) {
            String[] c = companions.get(i).split("\\|", -1);
            if (c[0].equals(target)) {
                int hp = Math.max(0, Integer.parseInt(c[2]) - dmg);
                c[2] = String.valueOf(hp);
                String line = attacker + " hits " + target + " for " + dmg
                    + ". " + target + " HP: " + hp + ".";
                if (hp <= 0 && Integer.parseInt(c[7]) == 0) {
                    c[7] = String.valueOf(DOWN_ROUNDS);
                    line += " " + target + " falls! " + DOWN_ROUNDS
                        + " rounds, or a prayer shrine.";
                }
                companions.set(i, String.join("|", c));
                return line;
            }
        }
        return "";
    }

    private String statusTick() {
        String notes = "";
        if(burnTurns>0&&enemyHp>0){
            burnTurns--;
            int damage="fire".equals(Mechanics.enemyElement(enemyName))?1:2;
            damage=damagePrimary(damage);
            notes+=" Burn deals "+damage+bossHunterNote()+" damage. "+burnTurns+" ticks left.";
        }
        if (enemyPoisonTurns > 0 && enemyHp > 0) {
            enemyPoisonTurns--;
            int poison = 3 + depth;
            poison=damagePrimary(poison);
            notes += " Poison works: -" + poison+bossHunterNote() + " enemy HP (HP " + enemyHp + ").";
        }
        for (int i = 0; i < extraEnemies.size(); i++) {
            String[] e = extraEnemies.get(i).split("\\|", -1);
            int poisonTurns = Integer.parseInt(e[7]);
            int hp = Integer.parseInt(e[2]);
            if (poisonTurns > 0 && hp > 0) {
                int poison = 3 + depth;
                hp = damageMonster(e[0], hp, poison);
                e[2] = String.valueOf(hp);
                e[7] = String.valueOf(poisonTurns - 1);
                extraEnemies.set(i, String.join("|", e));
                notes += " Poison affects " + e[0] + ": -" + poison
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
        return rollItem(boss ? "boss" : "normal", -1);
    }
    static int rarityIndex(String source,int roll) {
        int[] weights;
        switch(source) {
            case "boss": weights=new int[]{50,200,400,270,80}; break;
            case "shop": weights=new int[]{350,350,220,70,10}; break;
            case "mystery": weights=new int[]{600,260,100,35,5}; break;
            default: weights=new int[]{550,280,120,40,10};
        }
        for(int i=0;i<weights.length;i++){if(roll<weights[i])return i;roll-=weights[i];}
        throw new IllegalArgumentException("Invalid loot roll");
    }
    public String rollItem(String source,int fixedSlot) {
        int rarity = rarityIndex(source,rng.nextInt(1000));
        int slot = fixedSlot < 0 ? rng.nextInt(3) : fixedSlot;
        int power = RARITY_POWER[rarity]
            + Mechanics.lootPowerBonus(depth, chapter,
                "shop".equals(source))
            + rng.nextInt(2);
        String special = rarity == 0 ? ""
            : SPECIALS[slot][rng.nextInt(SPECIALS[slot].length)];
        // Manifest element bias: resist gear for the gathering element.
        if (rarity > 0 && slot > 0 && !manifest.elementBias.isEmpty()
                && rng.nextInt(100) < 40)
            special = Mechanics.resistSpecial(manifest.elementBias);
        String prefix = (!chapterLootPrefix.isEmpty() && rng.nextInt(100) + 1 <= 60)
            ? chapterLootPrefix : ITEM_PREFIX[rarity][rng.nextInt(4)];
        String name = prefix + "-"
            + ITEM_BASES[slot][rng.nextInt(ITEM_BASES[slot].length)] + " "
            + ITEM_SUFFIX[rng.nextInt(ITEM_SUFFIX.length)];
        int value = RARITY_VALUE[rarity] + power * 3;
        String rolled = name + "|" + SLOTS[slot] + "|" + RARITIES[rarity] + "|"
            + power + "|" + special + "|" + value;
        return "boss".equals(source)||("normal".equals(source)&&rarity>=2)
            ? registry.relics.roll(registry,rolled,turn) : rolled;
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
        items.add(item);
        equipBest();
        String slot=itemSlot(item);
        if(item.equals(equippedInSlot(slot)))return itemText(item)+". Equipped by you.";
        for(String name:gearRecipients())if(item.equals(partyGear.get(gearKey(name,slot))))
            return itemText(item)+". Equipped by "+name+".";
        return itemText(item)+" (plunder, "+itemValue(item)+" Gold).";
    }

    /** source: "kill" | "negotiate" | "chest". */
    int statPercent(String type){
        List<String> gear=new ArrayList<>(java.util.Arrays.asList(weaponItem,armorItem,amuletItem));
        for(String member:gearRecipients()){
            boolean active=member.equals("Brumo");
            for(String c:companions)if(c.startsWith(member+"|")&&companionActive(c))active=true;
            if(active)for(String slot:SLOTS)gear.add(partyGear.get(gearKey(member,slot)));
        }
        return registry.relics.percent(type,gear);
    }

    int boosted(int value,String stat){
        return value+Math.round(value*statPercent(stat)/100f);
    }

    public int gearDropCount(boolean boss) { return (boss ? 2 : 1) + companions.size() + (boss ? companions.size() : 0); }

    public String rollLoot(String source, boolean boss) {
        int gained = "negotiate".equals(source)
            ? (rng.nextInt(13) + 8) * depth
            : (rng.nextInt(11) + 5) * depth + (boss ? 25 * depth : 0);
        gained=Math.max(1,gained+gained*(camp.variable("loot_richness")+camp.variable("wealth_bias")+(camp.skillNodes.contains("loot_sense")?15:0))/100);
        gold += gained;
        signal("on_stat_threshold",gold);
        StringBuilder sb = new StringBuilder("Loot: +" + gained + " Gold (now " + gold + ")");
        if ("kill".equals(source)) {
            // Enemies always drop supplies: 2-5 heal and 2-5 mana potions.
            int healPotions = 2 + rng.nextInt(4) + (boss ? 3 : 0);
            int manaPotions = 2 + rng.nextInt(4) + (boss ? 3 : 0);
            sb.append(" · ").append(addConsumable("Heal Potion", healPotions));
            sb.append(" · ").append(addConsumable("Mana Potion", manaPotions));
            if (rng.nextInt(100) < Mechanics.LOCKPICK_DROP_PERCENT
                    || "lockpick".equals(manifest.lootBias)
                        && rng.nextInt(100) < 50)
                sb.append(" · ").append(addConsumable("Lockpick", 1));
        } else {
            if (rng.nextInt(100) + 1 <= 20)
                sb.append(" · ").append(addConsumable("Heal Potion", 1));
            if (rng.nextInt(100) + 1 <= 15)
                sb.append(" · ").append(addConsumable("Mana Potion", 1));
            if (rng.nextInt(100) < Mechanics.LOCKPICK_DROP_PERCENT)
                sb.append(" · ").append(addConsumable("Lockpick", 1));
        }
        // Enemies always drop gear/plunder.
        int itemChance = (boss || "chest".equals(source)
            || "kill".equals(source)) ? 100 : 50;
        if (rng.nextInt(100) + 1 <= itemChance) {
            sb.append(" · ").append(addItem(rollItem(boss)));
            if ("kill".equals(source)) {
                int extra=gearDropCount(boss)-1;
                for(int i=0;i<extra;i++)sb.append(" · ").append(addItem(rollItem(boss)));
            }
        }
        int scrollChance = boss ? 100 : "chest".equals(source) ? 50
            : "kill".equals(source) ? 30 : 15;
        if (rng.nextInt(100) + 1 <= scrollChance) {
            String skillId = SKILL_IDS[7 + rng.nextInt(SKILL_IDS.length - 7)];
            if(boss){
                String kind=new String[]{"attack","defense","heal"}[rng.nextInt(3)];
                skillId=generateEffect(false,kind,true).id;
            }
            String scroll = "Skill Scroll: " + effect(skillId).name;
            inventory.add(scroll);
            sb.append(" · 📜 ").append(scroll)
                .append(skills.contains(skillId)
                    ? " (read to level up)" : " (new skill!)");
        }
        if (rng.nextInt(100) + 1 <= 25) {
            String scroll = generateEffect(true,new String[]{"attack","defense","heal"}[rng.nextInt(3)]).name;
            inventory.add("Combat Scroll: " + scroll);
            sb.append(" · 📜 Combat Scroll: ").append(scroll)
              .append(" (").append(scrollDescription(scroll)).append(")");
        }
        lastLoot = sb.toString();
        questEvent("loot",1);
        return lastLoot;
    }

    /** Cleared 10-room passage: rich guaranteed dungeon reward. */
    public String chapterReward() {
        int gained = 150 + rng.nextInt(151) + chapter * 50;
        gold += gained;
        int healPotions = 10 + rng.nextInt(6);
        int manaPotions = 10 + rng.nextInt(6);
        StringBuilder sb = new StringBuilder("Passage reward: +" + gained
            + " Gold (now " + gold + ") · "
            + addConsumable("Heal Potion", healPotions) + " · "
            + addConsumable("Mana Potion", manaPotions));
        for (int slot : new int[]{0,0,1,2}) {
            sb.append(" · ").append(addItem(rollItem("boss",slot)));
        }
        for (int i = 0; i < 3; i++) {
            String scroll = COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)];
            inventory.add("Combat Scroll: " + scroll);
            sb.append(" · 📜 Combat Scroll: ").append(scroll);
        }
        for (int i = 0; i < 2; i++) {
            String skillId = SKILL_IDS[7 + rng.nextInt(SKILL_IDS.length - 7)];
            String scroll = "Skill Scroll: " + SKILL_NAMES[skillIndex(skillId)];
            inventory.add(scroll);
            sb.append(" · 📜 ").append(scroll);
        }
        lastLoot = sb.toString();
        return lastLoot;
    }

    public String traderStockText() {
        if (traderStock.isEmpty()) return "empty";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < traderStock.size(); i++) {
            if (i > 0) sb.append("; ");
            sb.append(i + 1).append(". ").append(itemText(traderStock.get(i)))
              .append(" for ").append(shopPrice(traderStock.get(i)))
              .append(" Gold");
        }
        return sb.toString();
    }

    public String buyStock(int index) {
        if (index < 0 || index >= traderStock.size())
            return "Mira: \u201cThat piece is gone, hero.\u201d";
        String item = traderStock.get(index);
        int price = shopPrice(item);
        if (gold < price)
            return "Mira: \u201c" + price + " gold, you have " + gold
                + ". Try selling some loot.\u201c";
        gold -= price;
        traderStock.remove(index);
        return "Mira verkauft for " + price + " Gold: " + addItem(item);
    }

    private boolean isBossEncounter() {
        return !onRescue() && ("boss".equals(roomKind)
            || (dungeon == null && room >= ROOM_NAMES.length - 1));
    }

    private String bossCamp(boolean peace) {
        String msg = "";
        if (isBossEncounter()) {
            List<CampWorld.Visitor> waiting=new ArrayList<>(camp.visitors);
            for (String line : camp.openCamp(bossName, reputation)) {
                if (peace) line = line.replace("after defeating ", "after making peace with ");
                recordJournal(line, Journal.STORY);
                msg += " " + line;
            }
            camp.visitors.addAll(waiting);
            for(CampWorld.Person person:camp.roster){
                if(person.combatant)continue;
                Effect talent=effect(registry.talent(person,turn));
                String contribution=talent.kind.equals("defense")?"Mana Potion":"Heal Potion";
                msg+=" "+person.name+": "+(person.fate.isEmpty()?"We look after our own.":person.fate)
                    +" "+talent.name+" · "+addConsumable(contribution,1);
            }
        }
        return msg;
    }

    public String claimLoot() {
        if (lootClaimed) return "The enemy is defeated. Loot already collected.";
        if (enemiesAlive()>0 || enemyNeutral || !"combat".equals(encounter)) return "No victory loot available.";
        lootClaimed = true;
        kills++;
        boolean boss = isBossEncounter();
        camp.experience=Math.min(999,camp.experience+1);
        String msg = "Enemy Party defeated! " + rollLoot("kill", boss)
            + resetManaAfterBattle("victory")
            + grow(boss ? "boss" : "victory",
                boss ? "boss defeated" : "victory");
        msg += bossCamp(false);
        if(enemiesAlive()==0)msg+=finishHelp();
        lastLoot = msg;
        for(String name:gearRecipients())if(companionSpecial(name,"Honeysegen"))healLivingCompanion(name,4);
        if (hasSpecial("Honeysegen")) {
            int heal = Math.min(4, playerMaxHp - playerHp);
            if (heal > 0) {
                playerHp += heal;
                msg += " Honey Blessing heals you by " + heal + " HP.";
            }
        }
        return msg;
    }

    // --- rolling camp actions ---
    int lastFeast=-1,lastDiscussion=-1;
    String discuss(){
        if(!camp.campOpen||finished||fighting()||lastDiscussion==camp.feastCount)return "";
        lastDiscussion=camp.feastCount;
        camp.experience=Math.min(999,camp.experience+1);
        return "Shared tactics: +1 camp XP.";
    }
    public String campFeast() {
        if(finished||fighting()||lastFeast==camp.feastCount)return "Wait for the next quiet camp.";
        if(camp.campOpen)lastFeast=camp.feastCount;
        if (!camp.campOpen) return "No camp is set. Defeat an arch-enemy first.";
        int heal = 8 + camp.feastHealBonus();
        String target = healTarget();
        if (!target.isEmpty()) applyHeal(target, heal);
        camp.experience += 1;
        camp.setVariable("camp_morale", camp.variable("camp_morale") + 1);
        String msg = "🍖 Feast at the campfire: everyone eats together, "
            + "tactics, quests and loot are discussed."
            + (target.isEmpty() ? " Everyone is healthy."
               : " " + target + " recovers " + heal + " HP (least first).")
            + " Camp experience: " + camp.experience + ".";
        recordJournal(msg, Journal.STORY);
        return msg;
    }
    private JSONObject helpQuest;
    boolean canHelp(){
        return !finished&&!fighting()&&camp.campOpen&&!onRescue()&&helpQuest==null
            &&(!"combat".equals(encounter)||lootClaimed);
    }
    String questStatus(){
        String visitor=helpQuest==null?"No visitor quest active.":"Quest · "+helpQuest.optString("name")
            +": "+helpQuest.optString("need")+". Secure the road by winning or negotiating the next fight.";
        return visitor+"\n"+questBook.text();
    }
    public String questBookText(){return questBook.text();}
    /** Camp board: accept in a quiet moment, never mid-combat. */
    public String acceptQuest(String id){
        if(finished||fighting())return "Accept quests at the camp board in a quiet moment.";
        String error=questBook.accept(id);
        if(error!=null)return error;
        QuestBook.Quest q=questBook.find(id);
        String msg="📖 Quest accepted: "+q.line();
        recordJournal(msg,Journal.STORY);
        return msg;
    }
    public String pinQuest(String id){
        String error=questBook.togglePin(id);
        if(error!=null)return error;
        QuestBook.Quest q=questBook.find(id);
        return (q.pinned?"📌 Pinned: ":"Unpinned: ")+q.title;
    }
    /** Guaranteed money + gear, paid by the state machine exactly once. */
    public String claimQuest(String id){
        QuestBook.Quest q=questBook.claim(id);
        if(q==null){
            QuestBook.Quest known=questBook.find(id);
            return known==null?"No such quest on the board."
                :"Quest not ready: "+known.line();
        }
        gold+=q.rewardGold;
        int slot="weapon".equals(q.gearSlot)?0:"armor".equals(q.gearSlot)?1:2;
        String gear=addItem(rollItem("normal",slot));
        String msg="📖 Quest complete: "+q.title+" · +"+q.rewardGold
            +" gold (now "+gold+") · "+gear;
        recordJournal(msg,Journal.LOOT);
        return msg;
    }
    /** Dialogue/LLM claims never complete quests or grant rewards. */
    public String llmQuestClaim(String id){
        String msg=questBook.rejectLlmClaim(id);
        recordJournal(msg,Journal.STORY);
        return msg;
    }
    void questEvent(String event,int amount){
        for(QuestBook.Quest q:questBook.onEvent(event,amount))
            recordJournal("📖 Quest ready: "+q.title+" ("+q.progress+"/"+q.target
                +"). Claim "+q.rewardGold+" gold + "+q.gearSlot
                +" at the camp board.",Journal.STORY);
    }
    private String finishHelp(){
        if(helpQuest==null||finished)return "";
        JSONObject completed=helpQuest;
        helpQuest=null;
        return " Quest complete. "+rewardVisitor(completed);
    }
    // Keep the 0.9.0 side dungeon only for saves already inside one.
    private JSONObject rescue;
    boolean onRescue(){return rescue!=null;}

    public String helpVisitor(int index) {
        if(helpQuest!=null)return questStatus();
        if(!canHelp()||index<0||index>=camp.visitors.size())return "Accept a quest at a quiet campfire.";
        CampWorld.Visitor v=camp.visitors.remove(index);
        try{
            helpQuest=new JSONObject().put("name",v.name).put("need",v.need).put("reward",v.rewardGold);
        }catch(JSONException ex){throw new IllegalStateException(ex);}
        String gift;
        int roll = rng.nextInt(4);
        if (roll == 0) { gift = addConsumable("Heal Potion", 2); }
        else if (roll == 1) { gift = addConsumable("Mana Potion", 2); }
        else if (roll == 2) {
            inventory.add("Combat Scroll: " + COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)]);
            gift = "a combat scroll";
        } else {
            inventory.add("Skill Scroll: " + SKILL_NAMES[skillIndex(
                new String[]{"wirbelwind","feuerball","eislanze","donnerfaust",
                    "honigregen","schildwall"}[rng.nextInt(6)])]);
            gift = "a skill scroll for research";
        }
        return v.name+" arrived with loot: "+gift+". "+questStatus();
    }

    private String rescueRoom(){
        encounter="combat";roomKind="rescue";encounterResolved=false;
        currentRoomTitle=rescue.optInt("stage")==1?"Rescue 1/2 · Blocked road":"Rescue 2/2 · The hideout";
        spawnEnemy();
        return currentRoomTitle+" · "+rescue.optString("name")+" needs us. Fight or negotiate.";
    }

    private String advanceRescue(boolean abandoned){
        if(!abandoned&&rescue.optInt("stage")==1){
            try{rescue.put("stage",2);}catch(JSONException ex){throw new IllegalStateException(ex);}
            return rescueRoom();
        }
        encounter="combat";roomKind=rescue.optString("returnKind");
        currentRoomTitle=rescue.optString("returnTitle");enemyDisplayName=rescue.optString("returnEnemy");
        enemyHp=0;extraEnemies.clear();enemyNeutral=false;enemyAngry=false;
        lootClaimed=true;encounterResolved=true;camp.campOpen=true;
        JSONObject completed=rescue;rescue=null;
        if(abandoned)return "Rescue abandoned. Back at camp without a reward.";
        return rewardVisitor(completed)+" Back at the fire.";
    }
    private String rewardVisitor(JSONObject completed){
        String faction="faction_reputation:"+completed.optString("name");
        int reward=Math.max(0,Math.min(1000,completed.optInt("reward")*(camp.skillNodes.contains("alliance_voice")?5:4)/4+camp.variable(faction)));
        camp.setVariable(faction,camp.variable(faction)+1);
        gold+=reward;reputation++;camp.experience=Math.min(999,camp.experience+1);
        camp.setVariable("alliance_reputation",camp.variable("alliance_reputation")+1);
        signal("on_visitor_helped",1);
        return completed.optString("name")+" is safe. +"+reward+" gold, reputation +1.";
    }

    String retire(String name){
        if(fighting()||finished||!camp.campOpen)return "Wait for a quiet campfire.";
        CampWorld.Person p=camp.findPerson(name);
        if(p==null)return "Already gone.";
        camp.removePerson(name);camp.retired.add(name);
        return name+": My watch is over. Keep a place for me by the fire. "+p.fate;
    }

    private Effect generateEffect(boolean scroll,String branch){
        return generateEffect(scroll,branch,false);
    }

    private Effect generateEffect(boolean scroll,String branch,boolean loot) {
        String tool=scroll?"create_scroll":"create_skill";
        JSONObject plan=loot?null:registry.plans.get(tool);
        if(plan!=null){
            if(scroll||branch.equals(plan.optString("kind")))registry.plans.remove(tool);
            else plan=null;
        }
        String kind=plan==null?branch:plan.optString("kind");
        String element=plan==null?new String[]{"fire","ice","thunder","poison"}[rng.nextInt(4)]
            :plan.optString("element","fire");
        String parent="attack".equals(kind)?"angriff":"heal".equals(kind)?"brumo_heil":"verteidigen";
        int tier=Math.max(1,depth);
        if(!scroll&&!loot)for(String id:skills){
            Effect known=effect(id);
            if(known.kind.equals(kind)&&known.tier>=tier){parent=id;tier=known.tier+1;}
        }
        String[] motifs={"Cinder","Winter","Dawn","Hollow","Raven","Amber","Silent","Ember"};
        String motif=motifs[(registry.records.length()+depth)%motifs.length];
        String title=motif+" "+(kind.equals("attack")?element+" strike":kind.equals("heal")?"Hearthlight":"Iron shelter");
        String name=plan==null?title+" #"+(registry.records.length()+1):plan.optString("name");
        String desc=plan==null?"":plan.optString("description");
        return registry.forge(name,desc,kind,element,scroll?"scroll":loot?"loot":"research",turn,tier,parent);
    }

    int researchCost(){int base=80*(100-camp.researchDiscountPercent()-camp.variable("research_speed"))/100;
        return camp.campOpen?base:base*6/5;}
    int researchRooms(){return camp.campOpen?8:10;}
    String project="";
    String projectKind="skill";
    // Card values promised on the board; delivered exactly on completion.
    String projectBranch="", projectElement="", projectRarity="";
    int projectPower=0;
    int roomsLeft;
    String researchStatus(){
        return roomsLeft>0?"Research: "+("skill".equals(projectKind)&&effect(project)!=null?effect(project).name:project)
            +" ("+projectKind+") · "+roomsLeft+" rooms left"
            :"Research always available: choose 1 of 10 projects, "+researchRooms()
                +" cleared rooms"+(camp.campOpen?" (campfire bonus: cheaper, faster)":" (open campfire: cheaper, faster)")+".";
    }

    private void advanceResearch(){
        if(roomsLeft==0||--roomsLeft>0)return;
        if(!"skill".equals(projectKind)){
            String kind=projectKind;
            String reward;
            if("scroll".equals(kind)){
                Effect sc=forgeCardEffect(true);
                inventory.add("Combat Scroll: "+sc.name);
                reward="Combat Scroll: "+sc.name+" ("+projectElement+", "+projectRarity
                    +", power "+sc.low+"–"+sc.high+")";}
            else if("item".equals(kind))reward=addItem(cardItem());
            else if("camp".equals(kind)){camp.experience+=3;reward="+3 camp XP, morale rises";}
            else {gold+=60*depth;reward="+"+(60*depth)+" gold from the wild-card project";}
            recordJournal("Research complete ("+kind+"): "+reward,Journal.LOOT);
            projectKind="skill"; project=""; clearCard();
            return;
        }
        Effect e=effect(project);
        project=""; clearCard();
        skills.add(e.id);
        equipFreeSlot(e.id);
        String root=e.kind.equals("attack")?"angriff":e.kind.equals("heal")?"brumo_heil":"verteidigen";
        skillLevels.put(root,skillLevel(root)+1);
        recordJournal("Research complete: "+e.name+" T"+e.tier+" · "+e.rules()
            +" · "+effect(root).name+" improved. "+(equipped(e.id)?"Equipped by "+owner(e.id):"In reserve. Equip at camp."),Journal.LOOT);
    }

    private void clearCard(){projectBranch="";projectElement="";projectRarity="";projectPower=0;}
    private static int rarityIdx(String r){
        return Math.max(0,java.util.Arrays.asList(RARITIES).indexOf(r));}
    /** Forge the exact card skill/scroll: element, rarity tier and base
        power on the card are the values delivered. */
    private Effect forgeCardEffect(boolean scroll){
        String kind=projectBranch;
        int base="attack".equals(kind)?5:"heal".equals(kind)?7:3;
        int tier=Math.max(1,projectPower-base
            +("attack".equals(kind)&&"fire".equals(projectElement)?2:0));
        String name=project;
        if(registry.taken(name))name=name+" "+(registry.records.length()+1);
        return registry.forge(name,"Researched "+projectRarity+" "+projectElement
            +" "+kind+" (card power "+projectPower+")",kind,projectElement,
            scroll?"scroll":"research",turn,tier,
            "attack".equals(kind)?"angriff":"heal".equals(kind)?"brumo_heil":"verteidigen");
    }
    /** Item with the card rarity, power and element special. */
    private String cardItem(){
        int rarity=rarityIdx(projectRarity);
        int slot="attack".equals(projectBranch)?0:1;
        String special=Mechanics.resistSpecial(projectElement);
        String name=ITEM_PREFIX[rarity][0]+"-"+ITEM_BASES[slot][0]+" of the "
            +projectElement.substring(0,1).toUpperCase()+projectElement.substring(1);
        int value=RARITY_VALUE[rarity]+projectPower*3;
        return name+"|"+SLOTS[slot]+"|"+projectRarity+"|"+projectPower
            +"|"+special+"|"+value;
    }

    /** 10 generated projects: 3 skill, 3 scroll, 2 item, 1 camp, 1 wild.
        Card element/rarity/power are delivered exactly on completion. */
    public List<String[]> researchBoard(){
        List<String[]> board=new ArrayList<>();
        String[] elements={"fire","ice","thunder","poison"};
        String[] kinds={"skill","skill","skill","scroll","scroll","scroll","item","item","camp","wild"};
        String[] branches={"attack","defense","heal","attack","defense","heal","attack","defense","camp","wild"};
        String[] rarities={"common","uncommon","rare","uncommon","rare","epic","rare","epic","uncommon","legendary"};
        for(int i=0;i<10;i++){
            String element=!camp.elementPolicy.equals("any")&&i%2==0?camp.elementPolicy
                :elements[(depth+i)%elements.length];
            int ri=rarityIdx(rarities[i]);
            int base="attack".equals(branches[i])?6:"heal".equals(branches[i])?8:4;
            int power=kinds[i].equals("item")?RARITY_POWER[ri]+depth
                :base+ri+Math.max(0,depth-1);
            int high=power+("attack".equals(branches[i])?6:"heal".equals(branches[i])?4:0);
            String name=element+" "+kinds[i]+" project "+(i+1);
            String effect=kinds[i].equals("skill")?branches[i]+" skill, "+element
                    +", "+rarities[i]+", power "+power+"–"+high
                :kinds[i].equals("scroll")?branches[i]+" combat scroll, "+element
                    +", "+rarities[i]+", power "+power+"–"+high+", no mana cost"
                :kinds[i].equals("item")?branches[i]+" gear, "+element+", "+rarities[i]
                    +", power "+power+", resist "+element
                :kinds[i].equals("camp")?"+3 camp XP, morale":"gold "+(60*depth)+", surprise";
            board.add(new String[]{kinds[i],branches[i],name,effect,rarities[i],
                String.valueOf(researchCost()),String.valueOf(researchRooms()),element,
                String.valueOf(power)});
        }
        return board;
    }
    public String startResearchProject(int index){
        List<String[]> board=researchBoard();
        if(index<0||index>=board.size())return "Unknown project.";
        String[] card=board.get(index);
        if(finished||fighting())return "Research needs a quiet moment outside combat.";
        if(roomsLeft>0)return researchStatus();
        int cost=researchCost();
        if(gold<cost||camp.experience<2)return "Research costs "+cost+" gold and 2 camp XP.";
        gold-=cost;camp.experience-=2;
        projectKind=card[0];projectBranch=card[1];projectElement=card[7];
        projectRarity=card[4];projectPower=Integer.parseInt(card[8]);
        roomsLeft=researchRooms();
        if("skill".equals(card[0])){
            project=card[2];
            Effect e=forgeCardEffect(false);
            project=e.id;
        } else project=card[2];
        return "Research started: "+card[2]+" ("+card[0]+", "+card[4]+") · "+card[3]
            +" · "+roomsLeft+" rooms · spent "+cost+" gold and 2 XP.";
    }
    boolean researchReady(){return roomsLeft==0&&!finished&&!fighting()&&gold>=researchCost()&&camp.experience>=2;}

    String researchReply(String reply,String branch){
        try{
            JSONObject o=new JSONObject(reply);
            if(!o.optString("tool").equals("create_skill")||!branch.equals(o.optString("kind")))
                return "Rejected: expected a skill for the selected branch";
            return applyTools(new JSONArray().put(o)).get(0);
        }catch(JSONException bad){return "Rejected: expected one JSON design";}
    }

    public String researchScroll(){return researchScroll("attack");}
    String researchScroll(String branch) {
        if(finished||fighting())return "Research needs a quiet moment outside combat.";
        if(!java.util.Arrays.asList("attack","defense","heal").contains(branch))return "Unknown branch.";
        if(roomsLeft>0)return researchStatus();
        int cost=researchCost();
        if(gold<cost||camp.experience<2)return "Research costs "+cost+" gold and 2 camp XP.";
        Effect e=generateEffect(false,branch);
        gold-=cost;
        camp.experience-=2;
        project=e.id;
        roomsLeft=researchRooms();
        return researchStatus()+". Spent "+cost+" gold and 2 XP.";
    }

    // Six shared slots. The hero supplies energy, each assigned member must be present and conscious.
    static final String[] BRANCHES={"attack","defense","heal"};
    final String[] slots=new String[6];
    final String[] bearers=new String[6];

    String branchOf(String id){
        Effect e=effect(id);
        if(e==null||e.kind.equals("action"))return "";
        return e.kind.equals("buff")?"attack":e.kind;
    }
    List<String> members(){
        List<String> names=new ArrayList<>(java.util.Arrays.asList("You","Brumo"));
        for(String c:companions)if(companionActive(c))names.add(c.substring(0,c.indexOf('|')));
        return names;
    }
    private int slotOf(String id){return java.util.Arrays.asList(slots).indexOf(id);}
    boolean equipped(String id){return branchOf(id).isEmpty()||slotOf(id)>=0;}
    String owner(String id){
        int i=slotOf(id);
        return i<0?"":bearers[i];
    }
    private boolean readyMember(String name){
        if(name.equals("You"))return playerHp>0&&playerDown==0;
        if(name.equals("Brumo"))return companionHp>0&&brumoDown==0;
        for(String actor:companions)if(actor.startsWith(name+"|")&&companionActive(actor)){
            String[] c=actor.split("\\|",-1);
            return Integer.parseInt(c[2])>0&&Integer.parseInt(c[7])==0;
        }
        return false;
    }
    void equipFreeSlot(String id){
        if(equipped(id)||!skills.contains(id))return;
        List<String> team=members();
        for(int i=0;i<6;i++)if(slots[i]==null&&BRANCHES[i/2].equals(branchOf(id))){
            slots[i]=id;
            String best=team.get(0);
            List<String> assigned=java.util.Arrays.asList(bearers);
            for(String member:team)
                if(java.util.Collections.frequency(assigned,member)<java.util.Collections.frequency(assigned,best))best=member;
            bearers[i]=best;
            return;
        }
    }
    String assignSkill(int index,String id,String name){
        if(finished||fighting())return "Change skills between fights.";
        if(index<0||index>=6||!skills.contains(id)||!BRANCHES[index/2].equals(branchOf(id))
                ||!members().contains(name))return "Invalid skill assignment.";
        int old=slotOf(id);
        if(old>=0&&old!=index){slots[old]=slots[index];bearers[old]=bearers[index];}
        slots[index]=id;bearers[index]=name;
        return name+" equipped "+effect(id).name+".";
    }
    private void reassign(String member){
        for(int i=0;i<6;i++)if(member.equals(bearers[i]))bearers[i]="You";
    }
    private JSONArray saveSlots() throws JSONException{
        JSONArray a=new JSONArray();
        for(int i=0;i<6;i++)a.put(new JSONObject().put("id",slots[i]).put("owner",bearers[i]));
        return a;
    }
    private void loadSlots(JSONArray a){
        if(a!=null)for(int i=0;i<6;i++){
            JSONObject row=a.optJSONObject(i);
            if(row==null)continue;
            String id=row.optString("id"),name=row.optString("owner");
            if(skills.contains(id)&&BRANCHES[i/2].equals(branchOf(id))&&slotOf(id)<0){
                slots[i]=id;bearers[i]=members().contains(name)?name:"You";
            }
        }
        // Old saves retain every skill. Give the most recent ones the open slots.
        for(int i=skills.size()-1;i>=0;i--)equipFreeSlot(skills.get(i));
    }

    private void addGenerated(List<String[]> pool,String kind){
        for(Effect e:registry.effects.values()){
            if(!e.id.startsWith("gen_")||!kind.equals(e.kind))continue;
            boolean scroll=registry.scrolls.containsKey(e.name);
            if(scroll?!inventory.contains("Combat Scroll: "+e.name):
                skillRejection(e.id)!=null||playerMana*3<e.cost)continue;
            if(!fighting()||("heal".equals(kind)&&healTarget().isEmpty()))continue;
            pool.add(new String[]{String.valueOf(10+e.high),scroll?"scroll":"skill",scroll?e.name:e.id});
        }
    }

    String scrollDescription(String name){
        String id=registry.scrolls.get(name);
        return id==null?combatScrollDesc(name):effect(id).rules();
    }

    public String hireAlly(String role) {
        if (!CampWorld.oneOf(role, CampWorld.ALLY_ROLES))
            return "Unknown ally role.";
        int cost = 60;
        if (gold < cost) return "An ally costs " + cost + " gold, you have " + gold + ".";
        String[] names = {"Pell","Runa","Odo","Mirabel","Karg","Selin","Bodo"};
        for (String name : names) {
            if (camp.findPerson(name) == null&&!camp.retired.contains(name)) {
                if(camp.roster.size()>=CampWorld.MAX_ROSTER)return "The camp roster is full.";
                gold -= cost;
                String msg = camp.addPerson(name, role, false, 1,
                    "travels with the rolling camp");
                registry.talent(camp.findPerson(name),turn);
                return msg + " (-" + cost + " gold)";
            }
        }
        return "No ally available right now.";
    }
    public String campText() {
        StringBuilder sb = new StringBuilder();
        sb.append(researchStatus()).append("\n").append(questStatus());
        if (!camp.variables.isEmpty()) sb.append("\nWorld: ").append(camp.variables);
        sb.append("\nStyle: ").append(camp.stylePreset);
        if (!camp.styleText.isEmpty()) sb.append(" — ").append(camp.styleText);
        sb.append("\nFocus: ").append(camp.focus)
          .append(" · Feasts: ").append(camp.feastCount)
          .append(" · Camp experience: ").append(camp.experience)
          .append("\nAlliance reputation: ").append(camp.variable("alliance_reputation"))
          .append(" · Morale: ").append(camp.variable("camp_morale"))
          .append("\nSkill tree: ").append(camp.skillNodes.isEmpty()
              ? "none yet" : String.join(", ", camp.skillNodes));
        sb.append("\n\nActive party (").append(partySize()).append("/").append(MAX_PARTY).append("): You, Brumo");
        for (String c : companions) {
            String[] f = c.split("\\|", -1);
            sb.append("\n").append(companionActive(c) ? "⚔ " : "🏕 ")
              .append(f[0]).append(" (").append(f[1]).append(") HP ")
              .append(f[2]).append("/").append(f[3])
              .append(companionActive(c) ? "" : " — resting at camp").append(" · ").append(motivation(f[0]));
        }
        if (!camp.roster.isEmpty()) {
            sb.append("\n\nAlliances & roster:");
            for (CampWorld.Person person : camp.roster){
                sb.append("\n• ").append(person.label());
                Effect e=effect(registry.talents.get(person.name));
                if(e!=null)sb.append(" · ").append(e.name).append(e.kind.equals("defense")?" supplies mana":" supplies healing");
            }
        }
        if (!camp.visitors.isEmpty()) {
            sb.append("\n\nAt the campfire asking for help:");
            for (CampWorld.Visitor v : camp.visitors)
                sb.append("\n🧑 ").append(v.name).append(": ").append(v.need)
                  .append(" (").append(v.rewardGold).append(" gold)");
        }
        if (!camp.triggers.isEmpty()) {
            sb.append("\n\nArmed triggers:");
            for (CampWorld.Trigger t : camp.triggers)
                sb.append("\n⏰ ").append(t.label).append(" · ").append(t.condition)
                  .append(t.condition.equals("on_room")?" in "+t.roomsLeft+" rooms":
                      t.condition.equals("on_visitor_helped")?"":" "+t.threshold);
        }
        return sb.toString();
    }

    public String equipmentProfile = "Balanced";

    static int equipmentScore(String item,String profile) {
        if(item.isEmpty())return -1;
        String special=itemSpecial(item);
        int score=itemPower(item)*10;
        if("Offensive".equals(profile)) {
            if("Vampir".equals(special))score+=18;
            if("Manafluss".equals(special))score+=12;
        } else if("Defensive".equals(profile)) {
            if("Dornen".equals(special)||"Honeysegen".equals(special))score+=18;
            if("Vampir".equals(special))score+=12;
        } else if(!special.isEmpty())score+=6;
        return score;
    }

    public String equipBest() { return equipBest(equipmentProfile); }
    public String equipBest(String profile) {
        if(!java.util.Arrays.asList("Balanced","Offensive","Defensive").contains(profile))
            return "Unknown equipment profile.";
        equipmentProfile=profile;
        List<String> pool=new ArrayList<>(items);
        for(String slot:SLOTS){
            String item=equippedInSlot(slot);
            if(!item.isEmpty())pool.add(item);
        }
        pool.addAll(partyGear.values());
        items.clear();
        partyGear.clear();
        for(String slot:SLOTS){
            List<String> candidates=new ArrayList<>();
            for(String item:pool)if(slot.equals(itemSlot(item)))candidates.add(item);
            candidates.sort((a,b)->Integer.compare(equipmentScore(b,profile),equipmentScore(a,profile)));
            String best=candidates.isEmpty()?"":candidates.remove(0);
            setEquipped(slot,best);
            pool.remove(best);
            List<String> names=gearRecipients();
            if("Offensive".equals(profile)&&"weapon".equals(slot))java.util.Collections.reverse(names);
            int i=0;
            candidates.sort((a,b)->Integer.compare(equipmentScore(b,profile),equipmentScore(a,profile)));
            for(String name:names){
                if(i>=candidates.size())break;
                String item=candidates.get(i++);
                partyGear.put(gearKey(name,slot),item);
                pool.remove(item);
            }
        }
        items.addAll(pool);
        return "Equipment optimized: "+profile+". Party gear redistributed; "+items.size()+" spare items.";
    }

    private static final String[] PROFILES={"Balanced","Offensive","Defensive"};
    private String equipmentStamp(){
        return new org.json.JSONArray(java.util.Arrays.asList(
            new org.json.JSONArray(items),weaponItem,armorItem,amuletItem,
            new org.json.JSONObject(new java.util.TreeMap<>(partyGear)),
            new org.json.JSONArray(gearRecipients()),equipmentProfile,gold,
            playerMana,playerMaxMana)).toString();
    }
    private GameState equipmentCopy(){
        return fromJson(toJson());
    }
    private String equipmentStats(){
        return "Party power: "+partyPower()+" | Damage bonus: "+weaponPower()
            +" | Armor bonus: "+armorPower()+" | Max mana: "+playerMaxMana
            +"\n"+partyGearText()+"\nHero: "+itemText(weaponItem)+" | "+itemText(armorItem)+" | "+itemText(amuletItem);
    }
    public static final class EquipmentPreview {
        private final GameState owner;
        private final String stamp,profile;
        public final String text;
        private EquipmentPreview(GameState owner,String stamp,String profile,String text){
            this.owner=owner;this.stamp=stamp;this.profile=profile;this.text=text;
        }
    }
    public EquipmentPreview previewEquipment(String profile){
        if(!java.util.Arrays.asList(PROFILES).contains(profile))throw new IllegalArgumentException("Invalid profile");
        GameState copy=equipmentCopy();copy.equipBest(profile);
        return new EquipmentPreview(this,equipmentStamp(),profile,
            "BEFORE\n"+equipmentStats()+"\n\nAFTER — "+profile+"\n"+copy.equipmentStats());
    }
    public boolean confirmEquipment(EquipmentPreview p){
        if(p==null||p.owner!=this||!equipmentStamp().equals(p.stamp))return false;
        equipBest(p.profile);return true;
    }
    public static final class SalePreview {
        private final GameState owner;
        private final String stamp;
        private final List<String> candidates;
        public final int count,total;
        public final String text;
        private SalePreview(GameState owner,String stamp,List<String> candidates,int total,String text){
            this.owner=owner;this.stamp=stamp;this.candidates=new ArrayList<>(candidates);
            this.count=candidates.size();this.total=total;this.text=text;
        }
    }
    public SalePreview previewSale(){
        // Identical serialized items are indistinguishable: conservatively protect every copy.
        java.util.Set<String> protectedItems=new java.util.HashSet<>(partyGear.values());
        for(String slot:SLOTS)protectedItems.add(equippedInSlot(slot));
        for(String profile:PROFILES){
            GameState copy=equipmentCopy();copy.equipBest(profile);
            protectedItems.addAll(copy.partyGear.values());
            for(String slot:SLOTS)protectedItems.add(copy.equippedInSlot(slot));
        }
        List<String> candidates=new ArrayList<>();
        int total=0;StringBuilder detail=new StringBuilder();
        for(String item:items)if(!protectedItems.contains(item)){
            candidates.add(item);total=Math.addExact(total,itemValue(item));
            detail.append(itemText(item)).append(" — ").append(itemValue(item)).append(" Gold\n");
        }
        return new SalePreview(this,equipmentStamp(),candidates,total,
            candidates.size()+" surplus items — "+total+" Gold\n\n"+detail);
    }
    public boolean confirmSale(SalePreview p){
        if(p==null||p.owner!=this||!equipmentStamp().equals(p.stamp)||p.count==0)return false;
        SalePreview fresh=previewSale();
        if(!fresh.candidates.equals(p.candidates)||fresh.total!=p.total)return false;
        List<String> remaining=new ArrayList<>(items);
        for(String item:p.candidates)if(!remaining.remove(item))return false;
        int balance=Math.addExact(gold,p.total);
        items.clear();items.addAll(remaining);gold=balance;return true;
    }
    public String sellLoot() {
        return "Sale requires confirmation. Open Sell plunder to review protected equipment and gold.";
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
            + " | Amulet " + itemText(amuletItem) + ". Party: " + partyText() + "\nParty equipment:" + partyGearText()
            + ". Resistances: " + resistanceText()
            + ". Lockpicks: " + countInventory("Lockpick") + "/"
            + Mechanics.LOCKPICK_CAP
            + ". Inventory: " + inventory
            + ". plunder: " + (bag.length() == 0 ? "empty" : bag.toString()) + ".";
    }

    private void spawnRoom() {
        Dungeon.Room script = null;
        if (passageTrader) {
            // Guaranteed trader after a passage: extra room, does not
            // consume a script room of the new dungeon.
            passageTrader = false;
            encounter = "trader";
            roomKind = "trader";
            currentScriptIndex = -1;
            currentRoomTitle = "Passage Trader";
            currentTaunt = "";
            secretClaimed = true;
        } else if (dungeon != null && !dungeon.rooms.isEmpty()) {
            currentScriptIndex = scriptIndex % dungeon.rooms.size();
            script = dungeon.rooms.get(currentScriptIndex);
            scriptIndex = currentScriptIndex + 1;
            roomKind = script.type;
            currentRoomTitle = script.title;
            currentTaunt = script.taunt;
            secretClaimed = "none".equals(script.secretReward);
            encounter = script.isCombat() ? "combat" : script.type;
        } else {
            int roll = rng.nextInt(100) + 1;
            encounter = roll <= 50 ? "combat" : roll <= 65 ? "crossroads"
                : roll <= 80 ? "trader" : roll <= 90 ? "shrine" : "wanderer";
            roomKind = encounter;
            currentScriptIndex = -1;
            currentRoomTitle = ROOM_NAMES[Math.min(room, ROOM_NAMES.length - 1)];
            currentTaunt = "";
            secretClaimed = true;
        }
        encounterResolved = false;
        lockedChest = rng.nextInt(100) < 30;
        npcName = "trader".equals(encounter) ? "Mira"
            : "wanderer".equals(encounter) ? "Jorin"
            : "shrine".equals(encounter) ? "Shrine Keeper Luma"
            : script != null && !"Gamemaster".equals(script.speaker)
                ? script.speaker : "";
        if ("trader".equals(encounter)) {
            traderStock.clear();
            int biasSlot = "weapon".equals(manifest.traderBias) ? 0
                : "armor".equals(manifest.traderBias) ? 1
                : "amulet".equals(manifest.traderBias) ? 2 : -1;
            for (int i = 0; i < 8; i++)
                traderStock.add(rollItem("shop",
                    biasSlot >= 0 && i < 4 ? biasSlot : -1));
        }
        if ("combat".equals(encounter)) {
            spawnEnemy(script);
        } else {
            enemyHp = 0; enemyMaxHp = 0;
            extraEnemies.clear();
            enemyNeutral = false; enemyAngry = false; lootClaimed = true;
        }
    }

    public String encounterText() {
        if ("crossroads".equals(encounter))
            return "Crossroads: left smells of battle and loot, right is "
                + "quiet, straight ahead something glitters in the dark. Where to?";
        if ("trader".equals(encounter))
            return "Mira the trader unfolds her cart (tier "
                + Mechanics.traderTier(depth) + "). \u201cHeal Potion 15 (max "
                + Mechanics.HEAL_POTION_CAP + "), "
                + "Mana Potion 12 (max " + Mechanics.MANA_POTION_CAP
                + "), Lockpick " + Mechanics.LOCKPICK_PRICE + " (max "
                + Mechanics.LOCKPICK_CAP + "), Item 60, Combat Scroll 50, Skill Scroll 80, "
                + "Revive Scroll " + REVIVE_PRICE + " (max " + REVIVE_LIMIT + "), "
                + "hire a companion for " + hireCost() + " gold. Or sell me "
                + "your plunder, hero.\u201d";
        if ("shrine".equals(encounter))
            return "An old shrine. Shrine Keeper Luma nods at you. "
                + "\u201cPray at the shrine - the fallen return. "
                + "Or sacrifice 20 gold.\u201d";
        if ("wanderer".equals(encounter))
            return "Jorin the wanderer shares his fire. \u201cSit. I know "
                + "stories about this depth.\u201d";
        if ("event".equals(encounter))
            return "Something happened here. Brumo sniffs the air. "
                + "\u201cSearch it, or move on, friend?\u201d";
        if ("rest".equals(encounter))
            return "A quiet corner. Water, soft moss, no teeth. "
                + "Brumo is already sitting down.";
        return "";
    }

    private String buy(int price, String item) {
        int cap = "Heal Potion".equals(item) ? Mechanics.HEAL_POTION_CAP
            : "Mana Potion".equals(item) ? Mechanics.MANA_POTION_CAP
            : "Lockpick".equals(item) ? Mechanics.LOCKPICK_CAP
            : Integer.MAX_VALUE;
        if (countInventory(item) >= cap)
            return "Mira: \u201cYour pouch is full (" + cap + "/" + cap
                + " " + item + "). No gold spent.\u201d";
        if (gold < price) return "Mira: \u201c" + item + " costs " + price
            + " gold, you have " + gold + ".\u201d";
        gold -= price;
        inventory.add(item);
        return "Bought: " + item + " for " + price + " gold. Gold now: " + gold + ".";
    }

    public String encounterAction(String action) {
        String a = action.toLowerCase();
        if ("event".equals(encounter)) {
            if (a.contains("search") || a.contains("such")) {
                encounterResolved = true;
                int roll = rollD20() + luckBonus();
                if (roll >= 10)
                    return "Search (roll " + roll + "): Brumo digs up a cache. "
                        + rollLoot("chest", false);
                return "Search (roll " + roll + "): dust, bones, and a "
                    + "very disappointed bear. Nothing here.";
            }
            encounterResolved = true;
            return "You move on. The dark keeps its secret a little longer.";
        }
        if ("rest".equals(encounter)) {
            encounterResolved = true;
            if (a.contains("rest") || a.contains("rast")) {
                int heal = Math.max(4, playerMaxHp / 4);
                playerHp = Math.min(playerMaxHp, playerHp + heal);
                companionHp = Math.min(companionMaxHp, companionHp + heal);
                playerMana = playerMaxMana;
                companionMana = companionMaxMana;
                return "Rest: the party breathes. +" + heal
                    + " HP for you and Brumo, mana full.";
            }
            return "No rest. Brumo sighs like a small, furry martyr.";
        }
        if ("crossroads".equals(encounter)) {
            if (a.contains("left") || a.contains("links")) {
                encounter = "combat";
                spawnEnemy();
                enemyMaxHp += 4; enemyHp = enemyMaxHp;
                return "Left: " + enemyDisplayName + " (HP " + enemyHp
                    + ") blocks the way. Fight for better loot!";
            }
            if (a.contains("right") || a.contains("rechts")) {
                int heal = Math.min(6, playerMaxHp - playerHp);
                playerHp += heal;
                encounterResolved = true;
                return "Right: a quiet path, Brumo finds honey. You heal " + heal + " HP.";
            }
            if (a.contains("straight") || a.contains("geradeaus")) {
                int roll = rollD20();
                encounterResolved = true;
                if (roll >= 11)
                    return "Straight: dexterity " + roll + " - you disarm the trap. "
                        + rollLoot("chest", false);
                playerHp = Math.max(1, playerHp - 5);
                return "Straight: dexterity " + roll
                    + " - trap! 5 damage. Brumo pulls you out.";
            }
            return "Brumo: Left, right, or straight, friend?";
        }
        if ("trader".equals(encounter)) {
            if (a.contains("leave") || a.contains("gehen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Mira: \u201cSafe travels. Come back when your bag is heavy.\u201d Dialogue ended.";
            }
            if ("revive scroll".equals(a.trim())) return buyReviveScroll();
            if (a.contains("lockpick") || a.contains("dietrich"))
                return buy(Mechanics.LOCKPICK_PRICE, "Lockpick");
            if (a.contains("sell") || a.contains("verkauf")) return sellLoot();
            if (a.contains("heal") || a.contains("heiltrank")) return buy(15, "Heal Potion");
            if (a.contains("mana")) return buy(12, "Mana Potion");
            if (a.contains("stock") || a.contains("sortiment")) {
                int idx = 0;
                for (char c : a.toCharArray()) if (Character.isDigit(c)) idx = c - '1';
                return buyStock(idx);
            }
            if (a.contains("hire") || a.contains("anheuer")) return hireCompanion();
            if (a.contains("combat scroll") || a.contains("kampfrolle")) {
                if (gold < 50) return "Mira: \u201cA combat scroll costs 50 gold, you have "
                    + gold + ".\u201d";
                gold -= 50;
                String scroll = COMBAT_SCROLLS[rng.nextInt(COMBAT_SCROLLS.length)];
                inventory.add("Combat Scroll: " + scroll);
                return "Mira sells: 📜 Combat Scroll: " + scroll
                    + " (" + combatScrollDesc(scroll) + ")";
            }
            if (a.contains("skill") || a.contains("rolle")) {
                if (gold < 80) return "Mira: \u201cA skill scroll costs 80 gold, you have "
                    + gold + ".\u201d";
                gold -= 80;
                String skillId = SKILL_IDS[7 + rng.nextInt(SKILL_IDS.length - 7)];
                String scroll = "Skill Scroll: " + SKILL_NAMES[skillIndex(skillId)];
                inventory.add(scroll);
                return "Mira pulls out a scroll: 📜 " + scroll + ". Read it in your inventory.";
            }
            if (a.contains("item")) {
                if (gold < 60) return "Mira: \u201c60 gold for the item, you have " + gold
                    + ". Selling loot helps.\u201d";
                gold -= 60;
                return "Mira rolls an item from her cart: " + addItem(rollItem("mystery",-1));
            }
            return "Mira: \u201cHeal Potion, Mana Potion, item - or sell me your loot.\u201d";
        }
        if ("shrine".equals(encounter)) {
            if (a.contains("leave") || a.contains("gehen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Luma: \u201cThe shrine remains. You go.\u201d Dialogue ended.";
            }
            if (a.contains("sacrifice") || a.contains("opfer")) {
                if (gold < 20) return "Luma: \u201cA sacrifice is 20 gold, you have " + gold
                    + ". Praying is free.\u201d";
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
                return "Sacrifice accepted: party fully healed, reputation +1. Luma smiles."
                    + (revived.isEmpty() ? "" : " Revived: " + revived + ".");
            }
            if (a.contains("pray") || a.contains("bet")) {
                String revived = reviveFallen();
                int heal = Math.min(8, playerMaxHp - playerHp);
                playerHp += heal;
                playerMana = playerMaxMana;
                companionMana = companionMaxMana;
                encounterResolved = true;
                return "Prayer shrine: +" + heal + " HP, mana full."
                    + (revived.isEmpty() ? ""
                        : " Lost heroes revived: " + revived + "!");
            }
            return "Luma: \u201cPray, sacrifice, or leave.\u201d";
        }
        if ("wanderer".equals(encounter)) {
            if (a.contains("leave") || a.contains("gehen") || a.contains("beenden")) {
                encounterResolved = true;
                return "Jorin: \u201cTake care of yourself and the bear.\u201d Dialogue ended.";
            }
            if (a.contains("hire") || a.contains("anheuer")) return hireCompanion();
            if (a.contains("story") || a.contains("geschichte")) {
                if (!canHearStory()) return "Jorin: That is my tale for tonight.";
                lastJorinStoryRoom = roomsCompleted;
                String tale = JORIN_TALES[nextJorinTale];
                nextJorinTale = (nextJorinTale + 1) % JORIN_TALES.length;
                int roll = rollD20() + luckBonus() + charismaBonus();
                String lesson = "Camp XP full.";
                if (camp.experience < 999) {
                    camp.experience++;
                    lesson = "+1 Camp XP.";
                }
                String gift = roll >= 12 ? " Jorin shares his supplies. " + addConsumable("Heal Potion", 1)
                    : " No extra supplies.";
                return "Jorin: “" + tale + "” " + lesson + " Charisma " + roll + " vs 12." + gift;
            }
            return canHearStory() ? "Jorin: Sit for a story, or travel on."
                : "Jorin: The fire is still warm. What is on your mind?";
        }
        return "Brumo: Speak freely. I will cover you.";
    }

    private void spawnEnemy() { spawnEnemy(null); }

    /**
     * Enemy stats are state-machine truth. The script supplies the
     * archetype (stat block) and the display name; elite (room 5) and
     * boss (room 10) scale here, never in the asset.
     */
    private void spawnEnemy(Dungeon.Room script) {
        if (script != null) {
            enemyName = Dungeon.archetypeName(script.archetype);
            enemyDisplayName = "boss".equals(roomKind) && dungeon != null
                ? dungeon.boss : script.enemyName;
        } else {
            enemyName = ROOM_ENEMIES[room % ROOM_ENEMIES.length];
            if (depth > 1 && room == 0) enemyName = "Orc";
            enemyDisplayName = (chapter > 1 && !chapterEnemyAdj.isEmpty())
                ? chapterEnemyAdj + "-" + enemyName : enemyName;
        }
        int scriptRoom = Math.max(0, currentScriptIndex);
        enemyMaxHp = enemyBaseHp() + Integer.signum(camp.variable("danger")) + rng.nextInt(5) + (depth - 1) * 6
            + scriptRoom;
        enemyAcBonus = Math.min(4, (depth - 1) / 2);
        enemyDmgBonus = Math.min(5, depth - 1);
        if (chapter > 1) enemyMaxHp += (chapter - 1) * 3;
        boolean bossRoom = "boss".equals(roomKind);
        boolean eliteRoom = "elite".equals(roomKind);
        if (eliteRoom) {
            enemyMaxHp = enemyMaxHp * 8 / 5;
            enemyAcBonus += 1;
            enemyDmgBonus += 2;
        }
        if (bossRoom) {
            enemyMaxHp = enemyMaxHp * 11 / 5;
            enemyAcBonus += 2;
            enemyDmgBonus += 3 + Integer.signum(camp.variable("boss_aggression"));
        }
        enemyHp = enemyMaxHp;
        enemyMaxMana = bossRoom ? 14 : eliteRoom ? 11 : 8;
        enemyMana = enemyMaxMana;
        enemyStunned = false;
        enemySlowed = false;
        burnTurns=0;
        enemyPoisonTurns = 0;
        enemyNeutral = false;
        enemyAngry = false;
        lootClaimed = false;
        // Enemy group grows with depth/chapter, up to 5; boss gets minions.
        int count;
        if (bossRoom) {
            count = Math.min(MAX_ENEMIES, 2 + (chapter - 1));
            if ("gentle".equals(difficulty())) count = Math.max(1, count - 1);
        } else {
            count = 1 + rng.nextInt(Math.min(2, depth - 1 + chapter - 1) + 1);
            if (scriptRoom >= 6 && rng.nextInt(100) + 1 <= 35) count++;
            if (eliteRoom) count++;
            String diff = difficulty();
            if ("gentle".equals(diff)) count = Math.max(1, count - 1);
            else if ("elite".equals(diff) && scriptRoom >= 4) count++;
            count = Math.max(1,Math.min(MAX_ENEMIES,count+Integer.signum(camp.variable("enemy_density"))));
        }
        extraEnemies.clear();
        String[] minions = {"Goblin", "Skeleton", "Cave Spider", "Cultist"};
        for (int i = 0; i < count - 1; i++) {
            String mtype = minions[rng.nextInt(minions.length)];
            int baseHp = "Skeleton".equals(mtype) ? 18
                : "Cave Spider".equals(mtype) ? 12
                : "Cultist".equals(mtype) ? 16 : 14;
            int mhp = baseHp + (depth - 1) * 4 + (chapter - 1) * 3;
            String mname = (chapter > 1 && !chapterEnemyAdj.isEmpty())
                ? chapterEnemyAdj + "-" + mtype : mtype;
            extraEnemies.add(mname + " " + (i + 2) + "|" + mtype + "|" + mhp
                + "|" + mhp + "|0|0|0|0|6|6");
        }
    }

    /**
     * Secret reward from the room asset, granted once when leaving a
     * resolved room. The trigger is flavour with one hard rule: "pay"
     * costs gold, "kill" needs the fight actually won.
     */
    private String claimSecret() {
        Dungeon.Room script = currentScriptRoom();
        if (script == null || secretClaimed) return "";
        secretClaimed = true;
        if ("kill".equals(script.secretTrigger) && enemiesAlive() > 0
                && !enemyNeutral) return "";
        if ("pay".equals(script.secretTrigger)) {
            if (gold < 20) return " Secret: a slot for 20 gold, but your "
                + "purse is too light.";
            gold -= 20;
        }
        String reward;
        switch (script.secretReward) {
            case "gold": {
                int amount = 40 + chapter * 10 + rng.nextInt(21);
                gold += amount;
                reward = "+" + amount + " gold (now " + gold + ")";
                break;
            }
            case "potion":
                reward = addConsumable("Heal Potion", 1) + " and "
                    + addConsumable("Mana Potion", 1);
                break;
            case "scroll": {
                String skillId = SKILL_IDS[7 + rng.nextInt(SKILL_IDS.length - 7)];
                String scroll = "Skill Scroll: " + SKILL_NAMES[skillIndex(skillId)];
                inventory.add(scroll);
                reward = scroll;
                break;
            }
            case "reputation":
                reputation += 1;
                reward = "reputation +1 (now " + reputation + ")";
                break;
            case "chest":
                reward = rollLoot("chest", false);
                break;
            default:
                return "";
        }
        return " Secret found (" + script.secretTrigger + "): " + reward + "."
            + grow("secret", "secret found");
    }

    String backgroundStep(){
        if(!camp.autopilot)return "Autopilot off.";
        boolean bossResolved=encounterResolved||enemyNeutral||enemiesAlive()==0;
        String decision=camp.autopilotDecision(finished,fighting(),"boss".equals(roomKind),
            camp.campOpen,playerHp*100/Math.max(1,playerMaxHp),bossResolved,"trader".equals(encounter));
        if(decision.startsWith("stop")||onRescue()||(!fighting()&&!encounterResolved&&!"combat".equals(encounter))
                ||(!fighting()&&roomsCompleted%10==9&&!"boss".equals(roomKind))){
            camp.autopilot=false;
            if("stop:boss".equals(decision)){
                camp.autopilotStoppedAtBoss=true;
                String msg="\uD83E\uDD16 Autopilot stopped at boss: "+bossName
                    +" ("+currentRoomTitle+"). Your move, friend.";
                recordJournal(msg,Journal.STORY);
                return msg;
            }
            return "Autopilot stopped: "+(decision.startsWith("stop")?decision.substring(5):"your decision");
        }
        if(!camp.tryConsumeAutopilotAction(System.currentTimeMillis()))
            return "Autopilot waiting for next tick.";
        camp.autopilotActions++;
        String msg;
        switch(decision){
            case "attack":
                msg=playerDown>0?waitWhileDown():useSkill("angriff");
                if(enemyHp<=0)msg+=" "+promoteEnemy();
                if(enemiesAlive()>0)msg+=" "+companionTurn();
                msg+=" "+enemyTurn();
                if(!finished&&enemiesAlive()==0&&!lootClaimed)msg+=" "+claimLoot();
                break;
            case "flee":msg=flee();break;
            case "leave":msg=encounterAction("leave");break;
            default:msg=nextRoom();
        }
        if(finished||camp.autopilotActions>=camp.autopilotBudget||camp.campOpen
                ||("boss".equals(roomKind)&&fighting())){
            camp.autopilot=false;
            msg=(finished?"Party defeated. ":"Autopilot stopped. ")+msg;
        }
        return msg;
    }

    public String nextRoom() {
        if (finished) return "The adventure is over. Start a new run.";
        if ("combat".equals(encounter) && enemiesAlive() > 0 && !enemyNeutral)
            return "The enemy party still lives. Fight or negotiate first, then move on.";
        if (!"combat".equals(encounter) && !encounterResolved)
            return "Brumo: Decide here or end the dialogue first, then move on.";
        String prefix = "";
        if (enemiesAlive() == 0 && !lootClaimed && "combat".equals(encounter))
            prefix = claimLoot() + " ";
        if(onRescue())return prefix+advanceRescue(false);
        camp.campOpen=false;
        prefix += claimSecret().trim();
        if (!prefix.isEmpty() && !prefix.endsWith(" ")) prefix += " ";
        boolean extraTrader = "trader".equals(encounter) && currentScriptIndex == -1
            && roomsCompleted > 0 && roomsCompleted % 10 == 0;
        if (!extraTrader) {roomsCompleted++;advanceResearch();questEvent("room",1);}
        if (!extraTrader && roomsCompleted % 10 == 0) {
            // Keep the old chapter before the next generated asset replaces it.
            rememberChapter();
            // Passage cleared: boss down, next depth, reward, trader.
            chapter++;
            depth++;
            growthThisDungeon = 0;
            prefix += grow("dungeon", "dungeon cleared");
            int heal = playerMaxHp / 2;
            playerHp = Math.min(playerMaxHp, playerHp + heal);
            companionHp = companionMaxHp;
            playerMana = playerMaxMana;
            companionMana = companionMaxMana;
            prefix += generateChapter() + " ";
            prefix += chapterReward() + " ";
            passageTrader = true;
            prefix += "Passage cleared! Brumo finds a honey pot. You heal "
                + heal + " HP. Depth " + depth
                + " waits below - and a trader is already here. ";
        }
        room = roomsCompleted % 10;
        spawnRoom();
        // Manifest timers/hooks tick once per room, journal-visible.
        for (String line : Manifest.tick(manifest))
            recordJournal(line, Journal.STORY);
        String due = Manifest.dueEncounter(manifest);
        for (CampWorld.Trigger trigger : camp.tickTriggers()) {
            String type=trigger.type;
            if(type.equals("help_quest")||type.equals("camp_visitor")){welcome(trigger);continue;}
            if("boss".equals(roomKind)||!due.isEmpty()||"elite".equals(roomKind)){
                trigger.roomsLeft=1;camp.triggers.add(trigger);continue;
            }
            if(type.equals("ambush")){
                encounter=roomKind="combat";encounterResolved=false;
                spawnEnemy();enemyAngry=true;
                due="ambush";
            }else due=type.equals("stranger")?"wanderer":type;
            recordJournal("Trigger fired: "+trigger.label+" ("+type+").",Journal.STORY);
        }
        if("ambush".equals(due))due="";
        if (!due.isEmpty() && !"boss".equals(roomKind)) {
            encounter = due;
            roomKind = due;
            currentRoomTitle = "Gamemaster encounter";
            enemyHp = 0; enemyMaxHp = 0;
            extraEnemies.clear();
            enemyNeutral = false; enemyAngry = false; lootClaimed = true;
            encounterResolved = false;
            npcName = "trader".equals(encounter) ? "Mira"
                : "wanderer".equals(encounter) ? "Jorin"
                : "shrine".equals(encounter) ? "Shrine Keeper Luma" : "";
            if ("trader".equals(encounter)) {
                traderStock.clear();
                for (int i = 0; i < 8; i++)
                    traderStock.add(rollItem("shop", -1));
            }
            recordJournal("Gamemaster manifest: " + due
                + " encounter begins.", Journal.STORY);
        }
        String title = currentRoomTitle.isEmpty()
            ? ROOM_NAMES[Math.min(room, ROOM_NAMES.length - 1)]
            : currentRoomTitle;
        String msg = prefix + areaName + ", room "
            + (currentScriptIndex >= 0 ? (currentScriptIndex + 1) + "/10"
                                       : "passage")
            + ": " + title + ". "
            + ("combat".equals(encounter)
                ? "Enemy party: " + enemyGroupText() + "."
                : encounterText());
        if (currentScriptIndex == 3 && inventory.remove("Bone Key")) {
            msg += " The Bone Key fits! Secret chest: " + rollLoot("chest", true);
        }
        return msg;
    }

    // Speaking is never forbidden. Dialog coordinates the fight; the state
    // machine decides what a request actually does, the LLM only narrates.
    /** Resource principle: least HP left benefits first. "" = all full. */
    public String healTarget() {
        String best = "";
        int bestHp = Integer.MAX_VALUE;
        if (playerDown == 0 && playerHp > 0 && playerHp < playerMaxHp && playerHp < bestHp) {
            bestHp = playerHp; best = "du";
        }
        if (brumoDown == 0 && companionHp > 0 && companionHp < companionMaxHp && companionHp < bestHp) {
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
        if (companionHp <= 0 || brumoDown > 0) return "Brumo is down and cannot heal.";
        if (target.isEmpty())
            return "Brumo: Everyone is healthy. I will save my mana.";
        if (healCooldown > 0)
            return "Brumo: Heal charging still (" + healCooldown + " turns). Hold on!";
        if (companionMana < 3)
            return "Brumo: No mana left for the heal spell (" + companionMana
                + "/3). A Heal Potion would be now the Alternative.";
        companionMana -= 3;
        healCooldown = 3;
        int heal = rng.nextInt(5) + 6 + Math.min(5,skillLevel("brumo_heil")-1) + Math.min(3,companionGearPower("Brumo","amulet")/2);
        String hp = applyHeal(target, heal);
        return "Brumo: I heal you, " + target + "! Brumo casts his heal on "
            + target + " (+" + heal + " HP, Mana " + companionMana + "/"
            + companionMaxMana + "). " + target + " HP: " + hp
            + ". No potion used.";
    }

    /** Returns null for free speech: provider/LLM narrates, no state change. */
    public String parseCommand(String text) {
        String t = text.toLowerCase();
        // Damage numbers from dialogue are ignored: only skills hurt mobs.
        if (t.matches(".*\\d+\\s*(schaden|hp|treffer|punkte).*")
                || t.matches(".*(schaden|hp|treffer)\\D{0,12}\\d+.*"))
            return "Brumo: Damage numbers from dialogue do not count, friend. "
                + "Use a skill to deal damage.";
        if (t.contains("kampfrolle")) {
            for (String name : COMBAT_SCROLLS)
                if (t.contains(name.toLowerCase())) return useCombatScroll(name);
            List<String> scrolls = combatScrolls();
            return scrolls.isEmpty()
                ? "Brumo: No combat scrolls. Try Mira or enemy loot."
                : "Brumo: Combat scrolls in the bag: " + scrolls;
        }
        if (t.contains("all") && t.contains("rolle")) return learnAllScrolls();
        if (t.contains("rolle") && (t.contains("lern") || t.contains("les")
                || t.contains("öffne") || t.contains("benutz")))
            return learnScroll();
        if (t.contains("fertigkeiten") || t.contains("skills") || t.contains("fähigkeiten"))
            return "Brumo: " + skillsText();
        for (String id : new ArrayList<>(skills)) {
            if (t.contains(effect(id).name.toLowerCase())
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
        if (t.contains("lockpick") || t.contains("dietrich")
                || t.contains("schloss knacken")) return lockpick();
        if (t.contains("flee") || t.contains("flieh")
                || t.contains("flucht")) return flee();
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
        if (t.contains("verhandel") || t.contains("frieden") || t.contains("negotiate")
                || t.contains("aufgeben") || t.contains("gnade"))
            return negotiate();
        if (t.contains("greif an") || t.contains("angriff") || t.contains("attack")
                || t.contains("hau drauf"))
            return companionTurn();
        if (t.contains("trank") || t.contains("potion")) {
            if (inventory.contains("Heal Potion") && playerHp > playerMaxHp * 0.6)
                return "Brumo: Only lightly wounded. Ask me for a heal spell "
                    + "instead of wasting the potion.";
            return "Brumo: If it must be, take the potion. I will keep watch.";
        }
        if (t.contains("status") || t.contains("wie geht"))
            return "Brumo: Depth " + depth + ", you " + playerHp + "/" + playerMaxHp
                + " HP, me " + companionHp + "/" + companionMaxHp + " HP and "
                + companionMana + " Mana, " + enemyName + " " + enemyHp + "/"
                + enemyMaxHp + " HP (" + condition(enemyHp, enemyMaxHp)
                + "), Gold " + gold + ".";
        return null;
    }

    /** Talking has consequences: a real Charisma roll in the state machine. */
    public String negotiate() {
        if (enemyHp <= 0) return "Brumo: Already defeated, friend. Negotiating is over.";
        if (enemyNeutral) return "The enemy nods peacefully. The path is clear.";
        int roll = rollD20() + 2 + luckBonus() + charismaBonus();
        int dc = (enemyHp > enemyMaxHp / 2 ? 13 : 10)-Integer.signum(camp.variable("dialogue_weight"));
        if (roll >= dc) {
            enemyNeutral = true;
            lootClaimed = true;
            reputation += 1;
            String key = ("Skeleton".equals(enemyName) || "Stone Golem".equals(enemyName))
                ? "Bone Key" : "Goblin-Gold Pouch";
            if (!inventory.contains(key)) inventory.add(key);
            return "Negotiation: you roll " + roll + " vs DC " + dc + ". " + enemyDisplayName
                + " lowers its weapon, leaves you " + key
                + " and lets you go. Reputation +1 (now " + reputation + "). "
                + rollLoot("negotiate", false)
                + resetManaAfterBattle("agreement")
                + grow("negotiate", "agreement reached")+bossCamp(true)+finishHelp();
        }
        enemyAngry = true;
        return "Negotiation: you roll " + roll + " vs DC " + dc + ". " + enemyDisplayName
            + " only laughs and turns angry (+2 damage). Talking has consequences, friend.";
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

    private static int namePosition(String text, String name) {
        if (name == null || name.trim().isEmpty()) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(
            "(?<![\\p{L}\\p{N}])" + java.util.regex.Pattern.quote(name)
            + "(?![\\p{L}\\p{N}])",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE).matcher(text);
        return m.find() ? m.start() : -1;
    }

    public String dialogueAddressee(String text) {
        java.util.LinkedHashMap<String, String> candidates = new java.util.LinkedHashMap<>();
        candidates.put("Brumo", "Brumo");
        for (String c : companions) {
            String name = c.split("\\|", -1)[0];
            candidates.put(name, name);
        }
        if (!npcName.isEmpty() && !"Gamemaster".equals(npcName)) {
            candidates.put(npcName, npcName);
            if ("Shrine Keeper Luma".equals(npcName)) candidates.put("Luma", npcName);
        }
        if ("combat".equals(encounter) && enemyHp > 0) candidates.put(enemyDisplayName, enemyDisplayName);
        String best = "";
        int at = Integer.MAX_VALUE;
        for (Map.Entry<String, String> candidate : candidates.entrySet()) {
            int position = namePosition(text, candidate.getKey());
            if (position >= 0 && position < at) {
                at = position;
                best = candidate.getValue();
            }
        }
        return best;
    }

    public String useReviveScroll() {
        if (!inventory.contains("Revive Scroll"))
            return "No revive scroll in the bag.";
        String name = ""; int hp = 0;
        if (playerHp <= 0 || playerDown > 0) {
            playerHp = playerMaxHp / 2; playerDown = 0; name = "du"; hp = playerHp;
        } else if (companionHp <= 0 || brumoDown > 0) {
            companionHp = companionMaxHp / 2; brumoDown = 0; name = "Brumo"; hp = companionHp;
        } else {
            for (int i = 0; i < companions.size(); i++) {
                String[] f = companions.get(i).split("\\|", -1);
                int chp = Integer.parseInt(f[2]);
                int down = Integer.parseInt(f[7]);
                if (chp <= 0 || down > 0) {
                    int max = Integer.parseInt(f[3]);
                    f[2] = String.valueOf(max / 2);
                    f[7] = "0";
                    companions.set(i, String.join("|", f));
                    name = f[0]; hp = max / 2; break;
                }
            }
        }
        if (name.isEmpty())
            return "Brumo: Nobody has fallen. Keep the scroll.";
        inventory.remove("Revive Scroll");
        finished = false;
        return "✨ Revive Scroll: " + name + " is back up with " + hp + " HP!";
    }

    public int targetMaxHp(String target) {
        if ("du".equals(target)) return playerMaxHp;
        if ("Brumo".equals(target)) return companionMaxHp;
        for (String c : companions) {
            String[] f = c.split("\\|", -1);
            if (f[0].equals(target)) return Integer.parseInt(f[3]);
        }
        return playerMaxHp;
    }
    private int worstHpPercent() {
        int worst = percent(playerHp, playerMaxHp);
        worst = Math.min(worst, percent(companionHp, companionMaxHp));
        for (String c : companions) {
            if (!companionActive(c)) continue;
            String[] f = c.split("\\|", -1);
            if (Integer.parseInt(f[2]) > 0)
                worst = Math.min(worst, percent(Integer.parseInt(f[2]),
                    Integer.parseInt(f[3])));
        }
        return worst;
    }
    private String smartResearch() {
        if (++smartUses % 5 == 0) {
            camp.experience += 1;
            return " 🔬 Skill research progresses (camp XP "
                + camp.experience + ").";
        }
        return "";
    }
    private String pickSmart(List<String[]> pool) {
        // pool entries: score|kind|id ; random among the most useful.
        pool.sort((a, b) -> Integer.compare(
            Integer.parseInt(b[0]), Integer.parseInt(a[0])));
        int top = Math.min(3, pool.size());
        String[] chosen = pool.get(rng.nextInt(top));
        return chosen[1] + ":" + chosen[2];
    }
    /** Smart Attack: most useful available skill/scroll, cooldown-aware. */
    public String smartAttack() {
        if (!fighting()) return "No fight here, friend.";
        List<String[]> pool = new ArrayList<>();
        addGenerated(pool,"attack");
        String[][] offensive = {
            {"feuerball","16"},{"wirbelwind","14"},{"schattenschritt","15"},
            {"donnerfaust","13"},{"eislanze","11"},{"giftpfeil","11"},
            {"blutrausch","12"},{"flammenklinge","9"}};
        for (String[] o : offensive) {
            if(skillRejection(o[0])!=null||playerMana*3<effect(o[0]).cost)continue;
            if ("blutrausch".equals(o[0]) && playerHp < playerMaxHp / 3) continue;
            if ("flammenklinge".equals(o[0]) && flameBladeTurns > 0) continue;
            int score = Integer.parseInt(o[1]) + skillLevel(o[0]) * 2;
            if (enemiesAlive() > 1 && "wirbelwind".equals(o[0])) score += 4;
            pool.add(new String[]{String.valueOf(score), "skill", o[0]});
        }
        for (String scroll : combatScrolls()) {
            int score = "Firestorm".equals(scroll) ? 18
                : "Lightning Strike".equals(scroll) ? 16
                : "Poison Cloud".equals(scroll) ? 13 : 0;
            if (score > 0) {
                if (enemiesAlive() > 1 && "Firestorm".equals(scroll)) score += 5;
                pool.add(new String[]{String.valueOf(score), "scroll", scroll});
            }
        }
        // Demon Form is a boss/critical reserve: Smart Attack must never
        // spend it on ordinary enemies. Manual use stays unrestricted.
        if (demonCharge >= 50 && demonFormTurns == 0
                && ("boss".equals(roomKind)
                    || worstHpPercent() <= DEMON_SMART_CRITICAL_HP_PERCENT))
            pool.add(new String[]{"20", "skill", "daemonenform"});
        String research = smartResearch();
        if (pool.isEmpty()) return "⚔ Smart Attack: " + playerAttack() + research;
        String pick = pickSmart(pool);
        String msg = pick.startsWith("scroll:")
            ? useCombatScroll(pick.substring(7))
            : useSkill(pick.substring(6));
        return "⚔ Smart Attack → " + msg + research;
    }
    /** Smart Defense: protection skills/scrolls by cooldown and situation. */
    public String smartDefense() {
        if (!fighting()) return "No fight here, friend.";
        List<String[]> pool = new ArrayList<>();
        addGenerated(pool,"defense");
        String[][] defensive = {
            {"schildwall","15"},{"steinhaut","14"},{"verteidigen","10"},
            {"baerensegen","12"}};
        for (String[] d : defensive) {
            if (skillRejection(d[0])!=null) continue;
            if ("steinhaut".equals(d[0]) && stoneSkinTurns > 0) continue;
            if ("verteidigen".equals(d[0]) && guarding) continue;
            pool.add(new String[]{d[1], "skill", d[0]});
        }
        for (String scroll : combatScrolls())
            if ("Bear Courage".equals(scroll) && partyBuffTurns == 0)
                pool.add(new String[]{"13", "scroll", scroll});
        String research = smartResearch();
        if (pool.isEmpty())
            return "🛡 Smart Defense: " + useSkill("verteidigen") + research;
        String pick = pickSmart(pool);
        String msg = pick.startsWith("scroll:")
            ? useCombatScroll(pick.substring(7))
            : useSkill(pick.substring(6));
        return "🛡 Smart Defense → " + msg + research;
    }
    /** Smart Heal: spells + potions, most wounded first, by situation. */
    public String smartHeal() {
        String target = healTarget();
        int worst = worstHpPercent();
        String research = "";
        if (target.isEmpty() || worst >= 95) {
            if (!manaTarget().isEmpty() && inventory.contains("Mana Potion")
                    && playerMana < playerMaxMana / 3)
                return "💚 Smart Heal → " + useManaPotion() + smartResearch();
            return "💚 Smart Heal: everyone is healthy. Energy saved." + research;
        }
        // Critical: potion first (35-45%), then group spells.
        if (worst < 35 && inventory.contains("Heal Potion"))
            return "💚 Smart Heal → " + usePotion() + smartResearch();
        List<String[]> pool = new ArrayList<>();
        addGenerated(pool,"heal");
        if(skillRejection("honigregen")==null&&playerMana*3>=effect("honigregen").cost)
            pool.add(new String[]{"15", "skill", "honigregen"});
        if(skillRejection("baerensegen")==null&&playerMana*3>=effect("baerensegen").cost)
            pool.add(new String[]{"14", "skill", "baerensegen"});
        if(skillRejection("brumo_heil")==null)
            pool.add(new String[]{"13", "skill", "brumo_heil"});
        for (String scroll : combatScrolls())
            if (fighting()&&"Holy Blessing".equals(scroll))
                pool.add(new String[]{"16", "scroll", scroll});
        if (inventory.contains("Heal Potion"))
            pool.add(new String[]{worst < 60 ? "14" : "8", "potion", "heal"});
        if (pool.isEmpty()) return "💚 Smart Heal: no heal available." + research;
        String pick = pickSmart(pool);
        String msg = pick.startsWith("scroll:")
            ? useCombatScroll(pick.substring(7))
            : pick.startsWith("potion:") ? usePotion()
            : useSkill(pick.substring(6));
        return "💚 Smart Heal → " + msg + smartResearch();
    }

    static int potionAmount(int maximum,int percent){
        int lo=(maximum*35+99)/100,hi=maximum*45/100;
        int rounded=Math.round(maximum*percent/100f);
        return Math.max(1,hi<lo?rounded:Math.max(lo,Math.min(hi,rounded)));
    }

    public String usePotion() {
        if (finished) return "The adventure is over.";
        if (!inventory.contains("Heal Potion")) return "No healing potions left in the bag.";
        String target = healTarget();
        if (target.isEmpty())
            return "Brumo: Everyone is healthy, friend. Potion stays in the Inventory.";
        inventory.remove("Heal Potion");
        int pct = 35 + rng.nextInt(11);
        int heal = potionAmount(targetMaxHp(target),pct);
        String hp = applyHeal(target, heal);
        return "Heal Potion for " + target + " (+" + heal + " HP, " + pct
            + "% of max, most wounded first). " + target + " HP: " + hp + ".";
    }

    public String useManaPotion() {
        if(finished)return "The adventure is over.";
        if (!inventory.contains("Mana Potion")) return "No mana potions in the bag.";
        String target = manaTarget();
        if (target.isEmpty())
            return "Brumo: Mana full everywhere, friend. Potion stays in the Inventory.";
        inventory.remove("Mana Potion");
        int pct = 35 + rng.nextInt(11);
        String mana;
        if (target.equals("du")) {
            playerMana = Math.min(playerMaxMana,
                playerMana + potionAmount(playerMaxMana,pct));
            mana = playerMana + "/" + playerMaxMana;
        } else if (target.equals("Brumo")) {
            companionMana = Math.min(companionMaxMana,
                companionMana + potionAmount(companionMaxMana,pct));
            mana = companionMana + "/" + companionMaxMana;
        } else {
            mana = "";
            for (int i = 0; i < companions.size(); i++) {
                String[] f = companions.get(i).split("\\|", -1);
                if (f[0].equals(target)) {
                    int max = Integer.parseInt(f[4]);
                    for (String[] cand : COMPANION_POOL)
                        if (cand[0].equals(f[0])) max = Integer.parseInt(cand[3]);
                    int now = Math.min(max, Integer.parseInt(f[4])
                        + potionAmount(max,pct));
                    f[4] = String.valueOf(now);
                    companions.set(i, String.join("|", f));
                    mana = now + "/" + max;
                }
            }
        }
        return "Mana Potion for " + target + " (" + pct
            + "% of max, least mana first). " + target + " Mana: " + mana + ".";
    }

    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("seed", seed);
            o.put("rngState", rng.snapshot());
            o.put("room", room);
            o.put("depth", depth);
            o.put("turn", turn);
            o.put("playerHp", playerHp);
            o.put("playerMaxHp", playerMaxHp);
            o.put("playerMana", playerMana);
            o.put("playerMaxMana", playerMaxMana);
            o.put("companionHp", companionHp);
            o.put("companionMaxHp", companionMaxHp);
            o.put("companionMana", companionMana);
            o.put("companionMaxMana", companionMaxMana);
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
            o.put("monstersDefeated", monstersDefeated);
            o.put("chapterChronicle", new JSONArray(chapterChronicle));
            o.put("lootClaimed", lootClaimed);
            o.put("enemyName", enemyName);
            o.put("encounter", encounter);
            o.put("npcName", npcName);
            o.put("encounterResolved", encounterResolved);
            o.put("lastJorinStoryRoom", lastJorinStoryRoom);
            o.put("nextJorinTale", nextJorinTale);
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
            o.put("areaName", areaName);
            o.put("bossName", bossName);
            o.put("questText", questText);
            o.put("partyQuest", partyQuest);
            o.put("dungeonIntrigue", dungeonIntrigue);
            o.put("dungeonPalette", dungeonPalette);
            o.put("imagePrompt", imagePrompt);
            o.put("monsterNames", monsterNames);
            o.put("dungeon", dungeon == null ? JSONObject.NULL
                                             : dungeon.toJson());
            o.put("enemyDisplayName", enemyDisplayName);
            o.put("enemyMana", enemyMana);
            o.put("enemyMaxMana", enemyMaxMana);
            o.put("irritation", irritation);
            o.put("smartUses", smartUses);
            o.put("enemyPoisonTurns", enemyPoisonTurns);
            o.put("burnTurns",burnTurns);
            o.put("enemyStunned", enemyStunned);
            o.put("enemySlowed", enemySlowed);
            o.put("stoneSkinTurns", stoneSkinTurns);
            o.put("flameBladeTurns", flameBladeTurns);
            o.put("companions", new JSONArray(companions));
            o.put("partyGear",new JSONObject(partyGear));
            o.put("equipmentProfile",equipmentProfile);
            o.put("extraEnemies", new JSONArray(extraEnemies));
            o.put("playerDown", playerDown);
            o.put("brumoDown", brumoDown);
            o.put("partyBuffTurns", partyBuffTurns);
            o.put("demonCharge", demonCharge);
            o.put("demonFormTurns", demonFormTurns);
            o.put("recentBattleLines", new JSONArray(recentBattleLines));
            o.put("lastLoot", lastLoot);
            o.put("traderStock", new JSONArray(traderStock));
            o.put("passageTrader", passageTrader);
            o.put("scriptIndex", scriptIndex);
            o.put("currentScriptIndex", currentScriptIndex);
            o.put("roomKind", roomKind);
            o.put("currentRoomTitle", currentRoomTitle);
            o.put("currentTaunt", currentTaunt);
            o.put("secretClaimed", secretClaimed);
            o.put("inventory", new JSONArray(inventory));
            o.put("items", new JSONArray(items));
            o.put("log", new JSONArray(log));
            JSONObject tags = new JSONObject();
            for (Map.Entry<Integer, Integer> tag : journalTags.entrySet())
                tags.put(String.valueOf(tag.getKey()), tag.getValue());
            o.put("journalTags", tags);
            o.put("manifest", manifest.toJson());
            o.put("camp", camp.toJson());
            o.put("registry",registry.json());
            o.put("rescue",rescue).put("helpQuest",helpQuest);
            o.put("questBook",questBook.toJson());
            o.put("project",project).put("projectKind",projectKind).put("researchRooms",roomsLeft).put("projectBranch",projectBranch).put("projectElement",projectElement).put("projectRarity",projectRarity).put("projectPower",projectPower).put("slots",saveSlots());
            o.put("lastFeast",lastFeast);o.put("lastDiscussion",lastDiscussion);
            o.put("growthThisDungeon", growthThisDungeon);
            o.put("lockedChest", lockedChest);
            return o.toString();
        } catch (JSONException e) {
            return "{}";
        }
    }

    public static GameState fromJson(String text) {
        try { return fromJsonStrict(text); }
        catch (JSONException e) { return new GameState(System.currentTimeMillis()); }
    }

    public static GameState fromJsonStrict(String text) throws JSONException {
            JSONObject o = new JSONObject(text);
            if (!o.has("seed") || !o.has("playerHp") || !o.has("inventory") || !o.has("log"))
                throw new JSONException("Incomplete adventure save");

            GameState g = new GameState(o.optLong("seed", System.currentTimeMillis()));
            g.room = o.optInt("room", 0);
            g.depth = o.optInt("depth", 1);
            g.turn = o.optInt("turn", 0);
            g.playerHp = o.optInt("playerHp", 30);
            g.playerMaxHp = o.optInt("playerMaxHp", 30);
            g.playerMana = o.optInt("playerMana", 10);
            g.playerMaxMana = o.optInt("playerMaxMana", 10);
            g.companionHp = o.optInt("companionHp", 24);
            g.companionMaxHp = o.optInt("companionMaxHp", 24);
            g.companionMana = o.optInt("companionMana", 6);
            g.companionMaxMana = o.optInt("companionMaxMana", 6);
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
            g.monstersDefeated = Math.max(0, o.optInt("monstersDefeated", 0));
            JSONArray chronicle = o.optJSONArray("chapterChronicle");
            if (chronicle != null) {
                for (int i = Math.max(0, chronicle.length() - CHRONICLE_LIMIT); i < chronicle.length(); i++) {
                    String entry = Journal.clip(chronicle.optString(i, ""), 600);
                    if (!entry.isEmpty()) g.chapterChronicle.add(entry);
                }
            }
            g.lootClaimed = o.optBoolean("lootClaimed", false);
            g.enemyName = o.optString("enemyName", "Goblin");
            g.encounter = o.optString("encounter", "combat");
            g.npcName = o.optString("npcName", "");
            g.encounterResolved = o.optBoolean("encounterResolved", false);
            g.lastJorinStoryRoom = o.optInt("lastJorinStoryRoom", -1);
            g.nextJorinTale = Math.floorMod(o.optInt("nextJorinTale", 0), JORIN_TALES.length);
            g.weaponItem = o.optString("weaponItem", g.weaponItem);
            g.armorItem = o.optString("armorItem", g.armorItem);
            g.amuletItem = o.optString("amuletItem", "");
            g.finished = o.optBoolean("finished", false);
            JSONArray sk = o.optJSONArray("skills");
            if (sk != null && sk.length() > 0) {
                g.skills.clear();
                for (int i = 0; i < sk.length(); i++) g.skills.add(sk.optString(i));
                if (!g.skills.contains("daemonenform")) g.skills.add(Math.min(4,g.skills.size()), "daemonenform");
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
            g.areaName = o.optString("areaName", g.areaName);
            g.bossName = o.optString("bossName", g.bossName);
            g.questText = o.optString("questText", g.questText);
            g.partyQuest = o.optString("partyQuest", g.partyQuest);
            g.dungeonIntrigue = o.optString("dungeonIntrigue", "");
            g.dungeonPalette = o.optString("dungeonPalette", "crypt");
            g.imagePrompt = o.optString("imagePrompt", g.imagePrompt);
            g.monsterNames = o.optString("monsterNames", g.monsterNames);
            org.json.JSONObject dungeonJson = o.optJSONObject("dungeon");
            if (dungeonJson != null)
                g.dungeon = Dungeon.validate(dungeonJson, g.seed, g.chapter);
            g.enemyDisplayName = o.optString("enemyDisplayName", g.enemyName);
            g.burnTurns=CampWorld.clamp(o.optInt("burnTurns",0),0,2);
            g.enemyPoisonTurns = o.optInt("enemyPoisonTurns", 0);
            g.enemyStunned = o.optBoolean("enemyStunned", false);
            g.enemySlowed = o.optBoolean("enemySlowed", false);
            g.stoneSkinTurns = o.optInt("stoneSkinTurns", 0);
            g.flameBladeTurns = o.optInt("flameBladeTurns", 0);
            JSONArray comp = o.optJSONArray("companions");
            if (comp != null) for (int i = 0; i < comp.length(); i++)
                g.companions.add(comp.optString(i));
            g.equipmentProfile=o.optString("equipmentProfile","Balanced");
            if(!java.util.Arrays.asList("Balanced","Offensive","Defensive").contains(g.equipmentProfile))g.equipmentProfile="Balanced";
            JSONObject gear=o.optJSONObject("partyGear");
            if(gear!=null)for(String name:g.gearRecipients())for(String slot:SLOTS){
                String key=g.gearKey(name,slot), item=gear.optString(key,"");
                if(!item.isEmpty()&&parts(item).length==6&&slot.equals(itemSlot(item)))g.partyGear.put(key,item);
            }
            JSONArray extra = o.optJSONArray("extraEnemies");
            if (extra != null) for (int i = 0; i < extra.length(); i++)
                g.extraEnemies.add(extra.optString(i));
            g.playerDown = o.optInt("playerDown", 0);
            g.brumoDown = o.optInt("brumoDown", 0);
            g.partyBuffTurns = o.optInt("partyBuffTurns", 0);
            g.demonCharge = o.optInt("demonCharge", 40);
            g.demonFormTurns = o.optInt("demonFormTurns", 0);
            JSONArray lines = o.optJSONArray("recentBattleLines");
            if (lines != null) for (int i = Math.max(0, lines.length() - 8); i < lines.length(); i++)
                g.recentBattleLines.add(lines.optString(i));
            g.lastLoot = o.optString("lastLoot", "");
            JSONArray stock = o.optJSONArray("traderStock");
            if (stock != null) for (int i = 0; i < stock.length(); i++)
                g.traderStock.add(stock.optString(i));
            g.passageTrader = o.optBoolean("passageTrader", false);
            g.scriptIndex = o.optInt("scriptIndex", g.roomsCompleted % 10);
            g.currentScriptIndex = o.optInt("currentScriptIndex", -1);
            g.roomKind = o.optString("roomKind", g.encounter);
            g.currentRoomTitle = o.optString("currentRoomTitle", "");
            g.currentTaunt = o.optString("currentTaunt", "");
            g.secretClaimed = o.optBoolean("secretClaimed", true);
            g.inventory.clear();
            JSONArray inv = o.optJSONArray("inventory");
            if (inv != null) for (int i = 0; i < inv.length(); i++) g.inventory.add(inv.optString(i));
            g.items.clear();
            JSONArray it = o.optJSONArray("items");
            if (it != null) for (int i = 0; i < it.length(); i++) g.items.add(it.optString(i));
            g.log.clear();
            JSONArray lg = o.optJSONArray("log");
            if (lg != null) for (int i = 0; i < lg.length(); i++) g.log.add(lg.optString(i));
            JSONObject tags = o.optJSONObject("journalTags");
            if (tags != null) {
                java.util.Iterator<String> keys = tags.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    try {
                        int index = Integer.parseInt(key);
                        int mask = Journal.validMask(tags.optInt(key, 0));
                        if (index >= 0 && index < g.log.size() && mask != 0)
                            g.journalTags.put(index, mask);
                    } catch (NumberFormatException ignored) {
                        // Malformed optional metadata must not destroy a saved run.
                    }
                }
            }
            g.enemyMana = Math.max(0, o.optInt("enemyMana", 8));
            g.enemyMaxMana = Math.max(1, o.optInt("enemyMaxMana", 8));
            g.irritation = Math.max(0, Math.min(30, o.optInt("irritation", 0)));
            g.smartUses = Math.max(0, o.optInt("smartUses", 0));
            g.manifest = Manifest.State.fromJson(o.optJSONObject("manifest"));
            g.lastFeast=o.optInt("lastFeast",-1);g.lastDiscussion=o.optInt("lastDiscussion",-1);
            g.rescue=o.optJSONObject("rescue");g.helpQuest=g.onRescue()?null:o.optJSONObject("helpQuest");
            boolean hadQuestBook=o.optJSONObject("questBook")!=null;
            g.questBook=QuestBook.fromJson(o.optJSONObject("questBook"));
            if(!hadQuestBook)
                g.recordJournal("📖 Quest book added to your save: 3 starter quests "
                    +"wait at the camp board (10 slots, 3 pins, no expiry).",Journal.STORY);
            for(String note:g.questBook.recovered)
                g.recordJournal("Save recovery: "+note+". Your progress is intact.",Journal.STORY);
            g.registry=Registry.read(o.optJSONObject("registry"));
            if(!g.registry.recovered.isEmpty())
                g.recordJournal("Save recovery: "+g.registry.recovered.size()
                    +" generated effect(s) repaired to engine caps ("
                    +String.join(", ",g.registry.recovered)
                    +"). Your progress is intact.",Journal.STORY);
            g.skills.removeIf(id -> !g.registry.usable(id));
            g.project=o.optString("project","");
            g.projectKind=o.optString("projectKind","skill");
            g.projectBranch=o.optString("projectBranch","");
            g.projectElement=o.optString("projectElement","");
            g.projectRarity=o.optString("projectRarity","");
            g.projectPower=o.optInt("projectPower",0);
            g.roomsLeft=o.optInt("researchRooms",0);
            if(!QuestBook.validResearch(g.projectKind,g.projectBranch,g.roomsLeft)
                ||g.roomsLeft>0&&"skill".equals(g.projectKind)
                &&(!g.registry.usable(g.project)||!g.project.startsWith("gen_")
                ||g.skills.contains(g.project)))throw new JSONException("Invalid research");
            g.loadSlots(o.optJSONArray("slots"));
            g.camp = CampWorld.fromJson(o.optJSONObject("camp"));
            for(CampWorld.Person person:g.camp.roster)g.registry.talent(person,g.turn);
            g.growthThisDungeon = Math.max(0, o.optInt("growthThisDungeon", 0));
            g.lockedChest = o.optBoolean("lockedChest", false);
            // Old saves may hoard potions past the new caps: sell the
            // overflow visibly instead of silently destroying it.
            for (String name : new String[]{"Heal Potion", "Mana Potion",
                    "Lockpick"}) {
                int cap = "Heal Potion".equals(name)
                    ? Mechanics.HEAL_POTION_CAP
                    : "Mana Potion".equals(name)
                    ? Mechanics.MANA_POTION_CAP : Mechanics.LOCKPICK_CAP;
                int excess = Math.max(0, g.countInventory(name) - cap);
                for (int i = 0; i < excess; i++) g.inventory.remove(name);
                if (excess > 0) {
                    int gain = excess * Mechanics.POTION_OVERFLOW_GOLD;
                    g.gold += gain;
                    g.recordJournal(name + " cap " + cap + ": " + excess
                        + " excess sold for +" + gain + " Gold.",
                        Journal.LOOT);
                }
            }
            int overflow = Math.max(0, g.reviveCount() - REVIVE_LIMIT);
            for (int i = 0; i < overflow; i++) g.inventory.remove("Revive Scroll");
            if (overflow > 0) g.recordJournal("Revive pouch limit: " + overflow
                + " excess scrolls removed from an old save.", Journal.LOOT);
            g.rng = new RunRandom(g.seed + g.turn + g.depth * 7919L);
            if (o.has("rngState")) {
                long state = o.getLong("rngState");
                if (state < 0 || state > RunRandom.MASK) throw new JSONException("Invalid random state");
                g.rng.restore(state);
            }
            return g;
    }
}
