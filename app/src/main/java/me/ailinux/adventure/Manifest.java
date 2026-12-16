package me.ailinux.adventure;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Autopilot Gamemaster Inference Guideline Manifest v1.
 *
 * The gamemaster LLM proposes a declarative JSON manifest; this
 * validator accepts only known fields with capped values and the
 * state machine executes. No arbitrary code, no mechanic numbers as
 * truth, no secrets. Unknown fields are dropped, never executed.
 * Every accepted entry is journal-visible.
 */
public final class Manifest {
    private Manifest() {}

    public static final int VERSION = 1;
    public static final int MAX_TIMERS = 3;
    public static final int MAX_HOOKS = 3;
    public static final int MAX_FLAGS = 5;
    public static final int MAX_TEXT = 80;

    public static final String[] HOOK_TYPES = {
        "wanderer", "trader", "shrine", "rest", "event", "crossroads"
    };
    public static final String[] WORLD_FLAGS = {
        "faction_remembers", "door_sealed", "rival_near", "shrine_blessed",
        "trader_friendly", "secret_hinted"
    };
    public static final String[] BIAS_CATEGORIES = {
        "weapon", "armor", "amulet", "scroll", "potion", "lockpick"
    };

    public static final class Timer {
        public String label;
        public int roomsLeft;
        public String hookType; // encounter to trigger, "" = journal only
        Timer(String label, int roomsLeft, String hookType) {
            this.label = label;
            this.roomsLeft = roomsLeft;
            this.hookType = hookType;
        }
    }

    public static final class Hook {
        public String type;
        public int inRooms;
        public String person;
        public String goal;
        Hook(String type, int inRooms, String person, String goal) {
            this.type = type;
            this.inRooms = inRooms;
            this.person = person;
            this.goal = goal;
        }
    }

    /** Mutable manifest state owned by GameState. */
    public static final class State {
        public final List<Timer> timers = new ArrayList<>();
        public final List<Hook> hooks = new ArrayList<>();
        public final List<String> flags = new ArrayList<>();
        public String lootBias = "";
        public String traderBias = "";
        public String elementBias = "";

        public boolean hasFlag(String flag) { return flags.contains(flag); }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                JSONArray t = new JSONArray();
                for (Timer timer : timers) {
                    JSONObject e = new JSONObject();
                    e.put("label", timer.label);
                    e.put("rooms_left", timer.roomsLeft);
                    e.put("hook", timer.hookType);
                    t.put(e);
                }
                o.put("timers", t);
                JSONArray h = new JSONArray();
                for (Hook hook : hooks) {
                    JSONObject e = new JSONObject();
                    e.put("type", hook.type);
                    e.put("in_rooms", hook.inRooms);
                    e.put("person", hook.person);
                    e.put("goal", hook.goal);
                    h.put(e);
                }
                o.put("hooks", h);
                o.put("flags", new JSONArray(flags));
                o.put("loot_bias", lootBias);
                o.put("trader_bias", traderBias);
                o.put("element_bias", elementBias);
            } catch (Exception ignored) {
                // Save must never crash on manifest state.
            }
            return o;
        }

        public static State fromJson(JSONObject o) {
            State s = new State();
            if (o == null) return s;
            JSONArray t = o.optJSONArray("timers");
            if (t != null) {
                for (int i = 0; i < Math.min(MAX_TIMERS, t.length()); i++) {
                    JSONObject e = t.optJSONObject(i);
                    if (e == null) continue;
                    String label = clean(e.optString("label", ""));
                    int rooms = clamp(e.optInt("rooms_left", 0), 0, 10);
                    String hook = oneOf(e.optString("hook", ""), HOOK_TYPES);
                    if (!label.isEmpty() && rooms > 0)
                        s.timers.add(new Timer(label, rooms, hook));
                }
            }
            JSONArray h = o.optJSONArray("hooks");
            if (h != null) {
                for (int i = 0; i < Math.min(MAX_HOOKS, h.length()); i++) {
                    JSONObject e = h.optJSONObject(i);
                    if (e == null) continue;
                    String type = oneOf(e.optString("type", ""), HOOK_TYPES);
                    int inRooms = clamp(e.optInt("in_rooms", 0), 0, 10);
                    if (!type.isEmpty())
                        s.hooks.add(new Hook(type, inRooms,
                            clean(e.optString("person", "")),
                            clean(e.optString("goal", ""))));
                }
            }
            JSONArray f = o.optJSONArray("flags");
            if (f != null) {
                for (int i = 0; i < f.length() && s.flags.size() < MAX_FLAGS; i++) {
                    String flag = oneOf(f.optString(i, ""), WORLD_FLAGS);
                    if (!flag.isEmpty() && !s.flags.contains(flag))
                        s.flags.add(flag);
                }
            }
            s.lootBias = oneOf(o.optString("loot_bias", ""), BIAS_CATEGORIES);
            s.traderBias = oneOf(o.optString("trader_bias", ""), BIAS_CATEGORIES);
            String element = o.optString("element_bias", "");
            s.elementBias = Mechanics.isElement(element) ? element : "";
            return s;
        }
    }

    static String clean(String text) {
        if (text == null) return "";
        String t = text.replaceAll("[\\r\\n\\t]+", " ").trim();
        // Mechanic numbers from the LLM are never truth: strip digits
        // from free text so a manifest cannot smuggle damage/HP claims.
        t = t.replaceAll("\\d+", "").replaceAll("\\s+", " ").trim();
        if (t.length() > MAX_TEXT) t = t.substring(0, MAX_TEXT).trim();
        return t;
    }

    static int clamp(int value, int lo, int hi) {
        return Math.max(lo, Math.min(hi, value));
    }

    static String oneOf(String value, String[] allowed) {
        if (value == null) return "";
        for (String a : allowed) if (a.equals(value)) return a;
        return "";
    }

    /**
     * Validate and merge a gamemaster manifest proposal into state.
     * Returns journal lines for accepted entries; invalid input yields
     * an empty list and leaves state untouched (deterministic fallback).
     */
    public static List<String> apply(State state, JSONObject proposal) {
        List<String> journal = new ArrayList<>();
        if (state == null || proposal == null) return journal;
        if (proposal.optInt("manifest_version", VERSION) != VERSION)
            return journal;

        JSONArray timers = proposal.optJSONArray("timers");
        if (timers != null) {
            for (int i = 0; i < timers.length()
                    && state.timers.size() < MAX_TIMERS; i++) {
                JSONObject e = timers.optJSONObject(i);
                if (e == null) continue;
                String label = clean(e.optString("label", ""));
                int rooms = clamp(e.optInt("rooms", 0), 1, 10);
                String hook = oneOf(e.optString("hook", ""), HOOK_TYPES);
                if (label.isEmpty()) continue;
                state.timers.add(new Timer(label, rooms, hook));
                journal.add("Gamemaster manifest: timer \"" + label
                    + "\" fires in " + rooms
                    + (rooms == 1 ? " room." : " rooms."));
            }
        }

        JSONArray hooks = proposal.optJSONArray("encounter_hooks");
        if (hooks != null) {
            for (int i = 0; i < hooks.length()
                    && state.hooks.size() < MAX_HOOKS; i++) {
                JSONObject e = hooks.optJSONObject(i);
                if (e == null) continue;
                String type = oneOf(e.optString("type", ""), HOOK_TYPES);
                if (type.isEmpty()) continue;
                int inRooms = clamp(e.optInt("in_rooms", 1), 0, 10);
                String person = clean(e.optString("person", ""));
                String goal = clean(e.optString("goal", ""));
                state.hooks.add(new Hook(type, inRooms, person, goal));
                journal.add("Gamemaster manifest: " + type + " encounter"
                    + (person.isEmpty() ? "" : " with " + person)
                    + (goal.isEmpty() ? "" : " (" + goal + ")")
                    + " in " + inRooms
                    + (inRooms == 1 ? " room." : " rooms."));
            }
        }

        JSONArray flags = proposal.optJSONArray("world_flags");
        if (flags != null) {
            for (int i = 0; i < flags.length()
                    && state.flags.size() < MAX_FLAGS; i++) {
                String flag = oneOf(flags.optString(i, ""), WORLD_FLAGS);
                if (!flag.isEmpty() && !state.flags.contains(flag)) {
                    state.flags.add(flag);
                    journal.add("Gamemaster manifest: world flag " + flag + ".");
                }
            }
        }

        String lootBias = oneOf(proposal.optString("loot_bias", ""),
            BIAS_CATEGORIES);
        if (!lootBias.isEmpty()) {
            state.lootBias = lootBias;
            journal.add("Gamemaster manifest: loot leans toward "
                + lootBias + ".");
        }
        String traderBias = oneOf(proposal.optString("trader_bias", ""),
            BIAS_CATEGORIES);
        if (!traderBias.isEmpty()) {
            state.traderBias = traderBias;
            journal.add("Gamemaster manifest: traders lean toward "
                + traderBias + ".");
        }
        String element = proposal.optString("element_bias", "");
        if (Mechanics.isElement(element)) {
            state.elementBias = element;
            journal.add("Gamemaster manifest: " + element
                + " energy gathers in this dungeon.");
        }
        return journal;
    }

    /**
     * Advance timers/hooks by one room. Returns journal lines plus,
     * via the returned list's last element convention, nothing else:
     * use {@link #dueEncounter(State)} after ticking.
     */
    public static List<String> tick(State state) {
        List<String> journal = new ArrayList<>();
        if (state == null) return journal;
        List<Timer> fired = new ArrayList<>();
        for (Timer timer : state.timers) {
            timer.roomsLeft--;
            if (timer.roomsLeft <= 0) fired.add(timer);
        }
        for (Timer timer : fired) {
            state.timers.remove(timer);
            journal.add("Gamemaster timer fired: " + timer.label + ".");
            if (!timer.hookType.isEmpty()
                    && state.hooks.size() < MAX_HOOKS) {
                state.hooks.add(new Hook(timer.hookType, 0, "", timer.label));
            }
        }
        for (Hook hook : state.hooks) {
            if (hook.inRooms > 0) hook.inRooms--;
        }
        return journal;
    }

    /** Encounter type due now (inRooms == 0), consumed once, or "". */
    public static String dueEncounter(State state) {
        if (state == null) return "";
        for (int i = 0; i < state.hooks.size(); i++) {
            Hook hook = state.hooks.get(i);
            if (hook.inRooms <= 0) {
                state.hooks.remove(i);
                return hook.type;
            }
        }
        return "";
    }

    /** Curated read-only snapshot for the gamemaster. No secrets. */
    public static JSONObject snapshot(GameState g) {
        JSONObject o = new JSONObject();
        try {
            o.put("manifest_version", VERSION);
            o.put("depth", g.depth);
            o.put("chapter", g.chapter);
            o.put("rooms_completed", g.roomsCompleted);
            o.put("encounter", g.encounter);
            o.put("reputation", g.reputation);
            o.put("gold", g.gold);
            o.put("party", g.partyText());
            o.put("player_hp", g.playerHp + "/" + g.playerMaxHp);
            o.put("player_mana", g.playerMana + "/" + g.playerMaxMana);
            o.put("quest", g.questText);
            o.put("chapter_goal", g.chapterGoal);
            o.put("lockpicks", g.countInventory("Lockpick"));
            o.put("heal_potions", g.countInventory("Heal Potion"));
            o.put("mana_potions", g.countInventory("Mana Potion"));
            o.put("resistances", g.resistanceText());
            o.put("active_flags", new JSONArray(g.manifest.flags));
            o.put("loot_bias", g.manifest.lootBias);
            o.put("element_bias", g.manifest.elementBias);
        } catch (Exception ignored) {
            // Snapshot failure must never break the game loop.
        }
        return o;
    }

    /** Instruction block telling the gamemaster the manifest rules. */
    public static String guideline() {
        return "You may attach a declarative manifest JSON with fields: "
            + "manifest_version=1, timers[{label,rooms,hook}], "
            + "encounter_hooks[{type,in_rooms,person,goal}], "
            + "world_flags[], loot_bias, trader_bias, element_bias. "
            + "Allowed hook types: wanderer,trader,shrine,rest,event,"
            + "crossroads. Allowed flags: faction_remembers,door_sealed,"
            + "rival_near,shrine_blessed,trader_friendly,secret_hinted. "
            + "Bias categories: weapon,armor,amulet,scroll,potion,"
            + "lockpick. Elements: fire,ice,arcane,water,air,shadow,"
            + "poison,thunder. Never put damage, HP or loot numbers in "
            + "the manifest; the state machine decides all mechanics.";
    }
}
