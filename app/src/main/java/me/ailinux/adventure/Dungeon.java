package me.ailinux.adventure;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Dungeon asset schema v1: one structure, two producers.
 *
 * The LLM gamemaster and the procedural fallback generator both produce
 * exactly this shape. The state machine validates and repairs it here
 * and derives every number itself; assets carry names, lines and enum
 * types, never stats. Python mirror: core/dungeon.py (same enums,
 * same rules, tested there).
 */
public class Dungeon {
    public static final int SCHEMA = 1;
    public static final String[] ROOM_TYPES = {
        "combat", "elite", "boss", "trader", "shrine", "wanderer",
        "crossroads", "event", "rest"};
    public static final String[] ARCHETYPES = {
        "goblin", "skeleton", "spider", "cultist", "orc", "golem",
        "beast", "wraith"};
    public static final String[] PALETTES = {
        "crypt", "ember", "frost", "swamp", "void", "honey"};
    public static final String[] SECRET_TRIGGERS = {
        "search", "negotiate", "kill", "pray", "pay"};
    public static final String[] SECRET_REWARDS = {
        "chest", "scroll", "potion", "gold", "reputation", "none"};
    public static final String[] SKILL_SCROLL_NAMES = {
        "Whirlwind", "Fireball", "Ice Lance", "Shadow Step", "Blood Rage",
        "Thunder Fist", "Poison Arrow", "Honey Rain", "Shield Wall",
        "Stone Skin", "Flame Blade", "Bear Blessing"};

    public static class Room {
        public String title = "Dark Room";
        public String type = "combat";
        public String speaker = "Gamemaster";
        public String line = "";
        public String archetype = "goblin";
        public String enemyName = "Goblin";
        public String taunt = "";
        public String secretHint = "";
        public String secretTrigger = "search";
        public String secretReward = "none";
        public String lootTheme = "";
        public String imagePrompt = "";

        public boolean isCombat() {
            return "combat".equals(type) || "elite".equals(type)
                || "boss".equals(type);
        }

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("title", title);
            o.put("type", type);
            o.put("speaker", speaker);
            o.put("line", line);
            JSONObject enemy = new JSONObject();
            enemy.put("archetype", archetype);
            enemy.put("name", enemyName);
            enemy.put("taunt", taunt);
            o.put("enemy", enemy);
            JSONObject secret = new JSONObject();
            secret.put("hint", secretHint);
            secret.put("trigger", secretTrigger);
            secret.put("reward", secretReward);
            o.put("secret", secret);
            o.put("loot_theme", lootTheme);
            o.put("image_prompt", imagePrompt);
            return o;
        }
    }

    public String title = "";
    public String area = "";
    public String boss = "";
    public String quest = "";
    public String partyQuest = "";
    public String intrigue = "";
    public String palette = "crypt";
    public String imagePrompt = "";
    public String skillScroll = "";
    public final List<Room> rooms = new ArrayList<>();

    public JSONObject toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("schema", SCHEMA);
            o.put("title", title);
            o.put("area", area);
            o.put("boss", boss);
            o.put("quest", quest);
            o.put("party_quest", partyQuest);
            o.put("intrigue", intrigue);
            o.put("palette", palette);
            o.put("image_prompt", imagePrompt);
            o.put("skill_scroll", skillScroll);
            JSONArray arr = new JSONArray();
            for (Room r : rooms) arr.put(r.toJson());
            o.put("rooms", arr);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** Subtitle line for the current room. Hint only, never the reward. */
    public String roomLine(int roomsCompleted) {
        if (rooms.isEmpty()) return "";
        Room r = rooms.get(Math.min(rooms.size() - 1, roomsCompleted % 10));
        StringBuilder sb = new StringBuilder(r.title);
        if (!r.line.isEmpty()) sb.append(" · ").append(r.speaker)
            .append(": ").append(r.line);
        if (r.isCombat() && !r.enemyName.isEmpty())
            sb.append(" · Enemy: ").append(r.enemyName)
              .append(" - ").append(r.taunt);
        if (!r.secretHint.isEmpty())
            sb.append(" · Secret hint: ").append(r.secretHint);
        return sb.toString();
    }

    // --- validation / repair (mirror of core/dungeon.py) ---

    private static boolean in(String[] set, String value) {
        for (String s : set) if (s.equals(value)) return true;
        return false;
    }

    static String clean(String value, int limit, boolean stripDigits) {
        String text = value == null ? "" : value.trim();
        if (stripDigits) text = text.replaceAll("\\d+", "");
        text = text.replaceAll("\\s+", " ").trim();
        return text.length() > limit ? text.substring(0, limit).trim() : text;
    }

    private static String pick(JSONObject o, String key, int limit,
                               boolean stripDigits, String fallback) {
        String v = o == null ? "" : clean(o.optString(key, ""), limit, stripDigits);
        return v.isEmpty() ? fallback : v;
    }

    private static Room cleanRoom(JSONObject raw, int index, Room fb) {
        Room r = new Room();
        String type = raw == null ? ""
            : raw.optString("type", "").trim().toLowerCase();
        r.type = in(ROOM_TYPES, type) ? type : fb.type;
        r.title = pick(raw, "title", 64, true, fb.title);
        r.speaker = pick(raw, "speaker", 48, true, fb.speaker);
        r.line = pick(raw, "line", 200, true, fb.line);
        JSONObject enemy = raw == null ? null : raw.optJSONObject("enemy");
        String arch = enemy == null ? ""
            : enemy.optString("archetype", "").trim().toLowerCase();
        r.archetype = in(ARCHETYPES, arch) ? arch : fb.archetype;
        r.enemyName = pick(enemy, "name", 48, true, fb.enemyName);
        r.taunt = pick(enemy, "taunt", 140, true, fb.taunt);
        JSONObject secret = raw == null ? null : raw.optJSONObject("secret");
        r.secretHint = pick(secret, "hint", 140, true, fb.secretHint);
        String trigger = secret == null ? ""
            : secret.optString("trigger", "").trim().toLowerCase();
        r.secretTrigger = in(SECRET_TRIGGERS, trigger) ? trigger : fb.secretTrigger;
        String reward = secret == null ? ""
            : secret.optString("reward", "").trim().toLowerCase();
        r.secretReward = in(SECRET_REWARDS, reward) ? reward : fb.secretReward;
        r.lootTheme = pick(raw, "loot_theme", 48, true, fb.lootTheme);
        r.imagePrompt = pick(raw, "image_prompt", 200, false, fb.imagePrompt);
        return r;
    }

    /**
     * Normalize any producer output into a valid schema-v1 dungeon.
     * Field-level repair instead of rejection; structural rules are
     * enforced: exactly 10 rooms, room 5 elite, room 10 boss, at most
     * one trader/shrine/wanderer, at least 5 combat rooms.
     */
    public static Dungeon validate(JSONObject data, long seed, int chapter) {
        Dungeon fallback = procedural(seed, chapter);
        if (data == null) return fallback;
        Dungeon d = new Dungeon();
        JSONArray rawRooms = data.optJSONArray("rooms");
        for (int i = 0; i < 10; i++) {
            JSONObject raw = rawRooms != null && i < rawRooms.length()
                ? rawRooms.optJSONObject(i) : null;
            d.rooms.add(cleanRoom(raw, i, fallback.rooms.get(i)));
        }
        d.rooms.get(4).type = "elite";
        d.rooms.get(9).type = "boss";
        for (String capped : new String[]{"trader", "shrine", "wanderer"}) {
            boolean seen = false;
            for (Room r : d.rooms) {
                if (capped.equals(r.type)) {
                    if (seen) r.type = "event";
                    seen = true;
                }
            }
        }
        int combat = 0;
        for (Room r : d.rooms) if (r.isCombat()) combat++;
        for (Room r : d.rooms) {
            if (combat >= 5) break;
            if ("event".equals(r.type) || "crossroads".equals(r.type)
                    || "rest".equals(r.type)) {
                r.type = "combat";
                combat++;
            }
        }
        d.title = pick(data, "title", 80, false, fallback.title);
        d.area = pick(data, "area", 64, true, fallback.area);
        d.boss = pick(data, "boss", 64, true, fallback.boss);
        d.quest = pick(data, "quest", 160, true, fallback.quest);
        d.partyQuest = pick(data, "party_quest", 160, true, fallback.partyQuest);
        d.intrigue = pick(data, "intrigue", 200, true, fallback.intrigue);
        String palette = data.optString("palette", "").trim().toLowerCase();
        d.palette = in(PALETTES, palette) ? palette : fallback.palette;
        d.imagePrompt = pick(data, "image_prompt", 240, false, fallback.imagePrompt);
        String skill = clean(data.optString("skill_scroll", ""), 40, true);
        d.skillScroll = in(SKILL_SCROLL_NAMES, skill) ? skill : "";
        return d;
    }

    // --- procedural fallback producer (same schema, seeded, offline) ---

    private static final String[][] THEMES = {
        {"crypt", "The Forgotten Crypt", "The Hollow Warden",
         "Recover the Honey Crown from the warden's vault.",
         "Someone in the party owes the dead a name."},
        {"ember", "The Ember Depths", "Ashmother Vex",
         "Steal the Ember Heart before it hatches.",
         "The cult is not hunting you. It is herding you."},
        {"frost", "The Frost Vault", "King of the Ninth Winter",
         "Melt the frozen oath that binds the party.",
         "A companion's revenge sleeps under the ice."},
        {"swamp", "The Drowned Roots", "Mother of Leeches",
         "Cut the root that drinks the village dry.",
         "The trader's map was drawn by the swamp itself."},
        {"void", "The Starless Shaft", "The Listener Below",
         "Silence the bell that calls things upward.",
         "Every secret here was spoken by a future corpse."},
        {"honey", "The Honeydark Hive", "Queen of the Bitter Comb",
         "Take the royal comb and outrun the swarm.",
         "Brumo knows this place. He will not say why."},
    };
    private static final String[] ROOM_TITLES = {
        "Broken Stair", "Torchlit Hall", "Flooded Cellar", "Whispering Gallery",
        "Old Shrine", "Collapsed Bridge", "Bone Pantry", "Mirror Room",
        "Guard Post", "Deep Door", "Ash Kitchen", "Silent Chapel",
        "Trap Corridor", "Sunken Library", "Iron Gate"};
    private static final String[] SPEAKERS = {
        "Brumo", "A voice in the dark", "The walls", "An old carving",
        "Brumo", "Something unseen"};
    private static final String[] LINES = {
        "Honey in the air. And trouble. Both close.",
        "This place remembers being robbed. It is ready this time.",
        "Stay behind me, Spetzl. Quality control goes first.",
        "The dark here has teeth and a schedule.",
        "Something scratched a warning here. Then scratched it out.",
        "I smell gold, fear, and old soup."};
    private static final String[] SECRET_HINTS = {
        "A loose stone breathes cold air.", "Scratches point behind the altar.",
        "One torch burns against the draft.",
        "The floor sounds hollow near the wall.",
        "A carved eye watches one corner only.", ""};
    private static final String[][] TYPE_PATTERNS = {
        {"combat", "crossroads", "combat", "wanderer", "elite",
         "combat", "shrine", "combat", "event", "boss"},
        {"combat", "combat", "trader", "combat", "elite",
         "crossroads", "combat", "event", "combat", "boss"},
        {"event", "combat", "combat", "shrine", "elite",
         "combat", "wanderer", "combat", "rest", "boss"},
        {"combat", "wanderer", "combat", "crossroads", "elite",
         "combat", "combat", "trader", "event", "boss"},
    };
    private static final String[] NAME_PARTS = {
        "Ash", "Bone", "Gloom", "Thorn", "Rust", "Night", "Grave",
        "Ember", "Frost", "Mire"};

    static String archetypeName(String archetype) {
        switch (archetype) {
            case "skeleton": return "Skeleton";
            case "spider": return "Cave Spider";
            case "cultist": return "Cultist";
            case "orc": return "Orc";
            case "golem": return "Stone Golem";
            case "beast": return "Feral Beast";
            case "wraith": return "Wraith";
            default: return "Goblin";
        }
    }

    static String defaultTaunt(String archetype) {
        switch (archetype) {
            case "skeleton": return "Your bones will join mine soon.";
            case "spider": return "Hiss... fresh food in my web.";
            case "cultist": return "The abyss has already seen you.";
            case "orc": return "Small hero. Big mistake.";
            case "golem": return "STONE. STAYS. STONE.";
            case "beast": return "It circles, hungry and patient.";
            case "wraith": return "Your warmth... give it to me.";
            default: return "Something shiny in your pocket? Hand it over!";
        }
    }

    public static Dungeon procedural(long seed, int chapter) {
        Random rng = new Random(seed * 1000003L + chapter * 10007L);
        String[] theme = THEMES[rng.nextInt(THEMES.length)];
        String[] pattern = TYPE_PATTERNS[rng.nextInt(TYPE_PATTERNS.length)];
        List<String> titles = new ArrayList<>();
        for (String t : ROOM_TITLES) titles.add(t);
        java.util.Collections.shuffle(titles, rng);
        Dungeon d = new Dungeon();
        d.palette = theme[0];
        d.area = theme[1];
        d.boss = theme[2];
        d.quest = theme[3];
        d.intrigue = theme[4];
        d.title = "Chapter " + chapter + ": " + theme[1];
        d.partyQuest = "Survive together. Settle old debts on the way.";
        d.imagePrompt = "dark fantasy dungeon, " + theme[1].toLowerCase()
            + ", " + theme[0] + " palette, bear companion, painterly, no text";
        d.skillScroll = SKILL_SCROLL_NAMES[rng.nextInt(SKILL_SCROLL_NAMES.length)];
        for (int i = 0; i < 10; i++) {
            Room r = new Room();
            r.title = titles.get(i);
            r.type = pattern[i];
            r.speaker = SPEAKERS[rng.nextInt(SPEAKERS.length)];
            r.line = LINES[rng.nextInt(LINES.length)];
            r.archetype = ARCHETYPES[rng.nextInt(ARCHETYPES.length)];
            if ("boss".equals(r.type)) {
                String[] bossArch = {"golem", "wraith", "cultist", "orc"};
                r.archetype = bossArch[rng.nextInt(bossArch.length)];
                r.enemyName = d.boss;
            } else if (r.isCombat()) {
                r.enemyName = NAME_PARTS[rng.nextInt(NAME_PARTS.length)]
                    + "-" + archetypeName(r.archetype);
            } else {
                r.enemyName = archetypeName(r.archetype);
            }
            r.taunt = defaultTaunt(r.archetype);
            r.secretHint = SECRET_HINTS[rng.nextInt(SECRET_HINTS.length)];
            r.secretTrigger = SECRET_TRIGGERS[rng.nextInt(SECRET_TRIGGERS.length)];
            r.secretReward = SECRET_REWARDS[rng.nextInt(SECRET_REWARDS.length)];
            r.lootTheme = NAME_PARTS[rng.nextInt(NAME_PARTS.length)].toLowerCase();
            r.imagePrompt = "dark fantasy " + theme[1].toLowerCase() + ", "
                + r.title.toLowerCase() + ", " + theme[0]
                + " palette, painterly, no text";
            d.rooms.add(r);
        }
        return d;
    }
}
