package me.ailinux.adventure;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Campfire world layer: style setting, roster/alliances, rolling camp,
 * internal Game-MCP tools, engine-enforced triggers, autopilot policy,
 * set bonuses and campfire skill tree.
 *
 * The LLM proposes through allowlisted, schema-validated tool calls;
 * this class validates caps and the state machine executes. No dialogue
 * number is ever truth. Everything artificial, everything real.
 */
public final class CampWorld {
    public static final String[] STYLE_PRESETS = {
        "Dark Fantasy", "Cyberpunk", "Knight Age", "A-Team", "Custom"
    };
    public static final String[] FOCUS = {
        "hunt", "loot", "boss", "wealth", "cohesion", "dialogue"
    };
    public static final String[] ALLY_ROLES = {
        "Cook", "Smith", "Scout", "Healer", "Merchant", "Scholar", "Driver"
    };
    public static final String[] TRIGGER_TYPES = {
        "stranger", "camp_visitor", "ambush", "trader", "shrine", "help_quest"
    };
    public static final String[] VARIABLE_KEYS = {
        "alliance_reputation", "camp_morale", "danger", "wealth_bias", "cohesion",
        "enemy_density","loot_richness","camp_visitor_rate","dialogue_weight",
        "boss_aggression","research_speed","weather"
    };
    public static final String[] SKILL_NODES = {
        "camp_cooking", "battle_cohesion", "loot_sense", "boss_hunter",
        "scroll_scholar", "alliance_voice", "iron_feast", "demon_pact"
    };
    public static final int MAX_ROSTER = 12;
    public static final int MAX_TRIGGERS = 6;
    public static final int MAX_TEXT = 120;

    public String stylePreset = "Dark Fantasy";
    public String styleText = "";
    public String focus = "hunt";
    public boolean campOpen = false;
    public int feastCount = 0;
    public int experience = 0;
    int lastGrantChapter=-1;
    final Set<String> retired=new LinkedHashSet<>();
    public final List<Person> roster = new ArrayList<>(); // bench + allies
    public final List<Visitor> visitors = new ArrayList<>();
    public final List<Trigger> triggers = new ArrayList<>();
    public final Map<String, Integer> variables = new LinkedHashMap<>();
    public final Set<String> skillNodes = new LinkedHashSet<>();
    public boolean autopilot = false;
    public String forgePolicy = "balanced"; // attack|defense|balanced
    public String elementPolicy = "any"; // any|fire|ice|thunder|poison
    public String armorPolicy = "balanced"; // ac|resistance|hp|mana|balanced
    public String autopilotPolicy = "balanced"; // cautious|balanced|reckless
    public int autopilotTickSeconds = 30;
    public int autopilotBudget = 60;
    public int autopilotActions = 0;
    public boolean autopilotStoppedAtBoss = false;
    public long autopilotLastActionMs = 0;

    public static final class Person {
        public String name, role, fate;
        public boolean combatant;
        public int level;
        Person(String name, String role, boolean combatant, int level, String fate) {
            this.name = name; this.role = role; this.combatant = combatant;
            this.level = level; this.fate = fate;
        }
        public String label() {
            return name + " (" + role + (combatant ? ", fighter" : ", ally")
                + " Lv" + level + (fate.isEmpty() ? "" : ", " + fate) + ")";
        }
    }

    public static final class Visitor {
        public String name, need;
        public int rewardGold;
        Visitor(String name, String need, int rewardGold) {
            this.name = name; this.need = need; this.rewardGold = rewardGold;
        }
    }

    public static final class Trigger {
        public String label, type;
        public int roomsLeft;
        String condition="on_room";
        int threshold=50;
        Trigger(String label, int roomsLeft, String type) {
            this.label = label; this.roomsLeft = roomsLeft; this.type = type;
        }
    }

    static String clean(String text, int max) {
        if (text == null) return "";
        String t = text.replaceAll("[\\r\\n\\t|]+", " ").trim();
        if (t.length() > max) t = t.substring(0, max).trim();
        return t;
    }
    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    static boolean oneOf(String v, String[] allowed) {
        for (String a : allowed) if (a.equals(v)) return true;
        return false;
    }

    public void setStyle(String preset, String text) {
        stylePreset = oneOf(preset, STYLE_PRESETS) ? preset : "Custom";
        styleText = clean(text, 240);
        if ("A-Team".equals(stylePreset) && styleText.isEmpty())
            styleText = "A rolling camp of helpers for hire: people in trouble "
                + "find us, we build, improvise and protect humanity. No one "
                + "fights alone, every problem gets a plan and a feast after.";
    }

    /** System-prompt fragment for the gamemaster; mechanics never change. */
    public String stylePrompt() {
        String base = "World style: " + stylePreset + ".";
        if (!styleText.isEmpty()) base += " Player setting: " + styleText;
        return base + " The world is threatening and not inviting, but not "
            + "hopeless for intelligent life; times are hard because everyone "
            + "needs someone. The group and its rolling camp are the warm place. "
            + "Current focus: " + focus + ". Mechanics, caps and scoring are "
            + "fixed by the engine; style only reskins names, people, skills, "
            + "sets and dialogue.";
    }

    public boolean setFocus(String value) {
        if (!oneOf(value, FOCUS)) return false;
        focus = value;
        return true;
    }

    public int variable(String key) { return variables.getOrDefault(key, 0); }

    public boolean setVariable(String key, int value) {
        if(!oneOf(key,VARIABLE_KEYS)){
            if(!key.matches("faction_reputation:[A-Za-z][A-Za-z _-]{1,28}"))return false;
            if(!variables.containsKey(key)&&variables.size()>=VARIABLE_KEYS.length+12)return false;
        }
        variables.put(key, clamp(value, -5, 10));
        return true;
    }

    public Person findPerson(String name) {
        for (Person p : roster) if (p.name.equalsIgnoreCase(name)) return p;
        return null;
    }

    public String addPerson(String name, String role, boolean combatant,
                            int level, String fate) {
        name = clean(name, 32);
        role = clean(role, 32);
        if (name.isEmpty() || role.isEmpty()) return "Invalid person.";
        if(retired.contains(name))return name+" has retired.";
        if (findPerson(name) != null) return name + " is already with the camp.";
        if (roster.size() >= MAX_ROSTER) return "Camp roster is full (" + MAX_ROSTER + ").";
        roster.add(new Person(name, role, combatant, clamp(level, 1, 20),
            clean(fate, 80)));
        return name + " (" + role + ") joins the "
            + (combatant ? "roster." : "alliance and travels with the camp.");
    }

    public boolean removePerson(String name) {
        Person p = findPerson(name);
        return p != null && roster.remove(p);
    }

    public boolean hasAllyRole(String role) {
        for (Person p : roster) if (!p.combatant && role.equals(p.role)) return true;
        return false;
    }

    /** Real camp bonuses from non-combat allies. */
    public int feastHealBonus() {
        int bonus = 0;
        if (hasAllyRole("Cook")) bonus += 6;
        if (hasAllyRole("Healer")) bonus += 6;
        if (skillNodes.contains("camp_cooking")) bonus += 4;
        if (skillNodes.contains("iron_feast")) bonus += 4;
        return bonus;
    }
    public int researchDiscountPercent() {
        int d = 0;
        if (hasAllyRole("Scholar")) d += 25;
        if (skillNodes.contains("scroll_scholar")) d += 15;
        return Math.min(50, d);
    }
    public int tradeDiscountPercent() {
        return hasAllyRole("Merchant") ? 10 : 0;
    }

    private static final String[][] VISITOR_POOL = {
        {"Marta the Miller", "raiders took our grain cart", "90"},
        {"Old Fenwick", "my daughter vanished near the old road", "110"},
        {"Sister Anselma", "the shrine bell was stolen by cultists", "100"},
        {"Tomas the Smith", "a beast nests in my forge", "120"},
        {"Little Pip", "bandits demand toll from our village", "80"},
        {"Captain Yara", "our caravan needs guards for one night", "140"},
    };

    /** After an arch-enemy falls: feast, camp, and people seek the fire. */
    public List<String> openCamp(String bossName, int reputation) {
        List<String> lines = new ArrayList<>();
        campOpen = true;
        feastCount++;
        experience += 2;
        lines.add("🔥 Campfire feast after defeating " + clean(bossName, 60)
            + "! The rolling camp is set, food is shared, nobody eats alone.");
        visitors.clear();
        int count = clamp(1 + Math.max(0,reputation)/3 + feastCount/3 + Integer.signum(variable("camp_visitor_rate")),1,3);
        for (int i = 0; i < count; i++) {
            String[] v = VISITOR_POOL[(feastCount + i) % VISITOR_POOL.length];
            if("A-Team".equals(stylePreset)){
                String[] jobs={"the clinic needs a supply convoy","our mechanic disappeared at the checkpoint",
                    "the last bus is trapped on the mountain road"};
                v=new String[]{new String[]{"Casey","Jules","Kit"}[i],jobs[(feastCount+i)%3],v[2]};
            }
            visitors.add(new Visitor(v[0], v[1], Integer.parseInt(v[2])));
            lines.add("🧑 " + v[0] + " heard of your heroic deed and found "
                + "your campfire: \"" + v[1] + ". Please help us.\" (reward "
                + v[2] + " gold)");
        }
        return lines;
    }

    public void closeCamp() { campOpen = false; visitors.clear(); }

    boolean scheduleTrigger(String label,int rooms,String type){
        return scheduleTrigger(label,rooms,type,"on_room",50);
    }

    boolean scheduleTrigger(String label,int rooms,String type,String condition,int threshold) {
        if(!oneOf(condition,new String[]{"on_room","on_boss_hp_below","on_visitor_helped","on_stat_threshold"}))return false;
        if(!condition.equals("on_room")&&!type.equals("camp_visitor")&&!type.equals("help_quest"))return false;
        label = clean(label, 80);
        if (label.isEmpty() || !oneOf(type, TRIGGER_TYPES)) return false;
        if (triggers.size() >= MAX_TRIGGERS) return false;
        Trigger tr=new Trigger(label,clamp(rooms,1,10),type);
        tr.condition=condition;
        tr.threshold=clamp(threshold,1,condition.equals("on_stat_threshold")?1000:95);
        triggers.add(tr);
        return true;
    }

    /** Engine-enforced: called on every room advance. */
    public List<Trigger> tickTriggers() {
        List<Trigger> fired = new ArrayList<>();
        for (Trigger t : new ArrayList<>(triggers)) {
            if (t.condition.equals("on_room") && --t.roomsLeft <= 0) { fired.add(t); triggers.remove(t); }
        }
        return fired;
    }

    public static String nodeText(String node) {
        switch (node) {
            case "camp_cooking": return "Camp Cooking — feast heals +4 more";
            case "battle_cohesion": return "Battle Cohesion — party volley +2 damage";
            case "loot_sense": return "Loot Sense — +15% gold from loot";
            case "boss_hunter": return "Boss Hunter — +3 damage vs bosses";
            case "scroll_scholar": return "Scroll Scholar — research 15% cheaper";
            case "alliance_voice": return "Alliance Voice — visitor rewards +25%";
            case "iron_feast": return "Iron Feast — feast heals +4 more";
            case "demon_pact": return "Demon Pact — demon charge gains +50%";
            default: return node;
        }
    }
    public boolean setPolicy(String kind, String value) {
        if ("forge".equals(kind) && oneOf(value,
                new String[]{"attack","defense","balanced"})) forgePolicy = value;
        else if ("element".equals(kind) && oneOf(value,
                new String[]{"any","fire","ice","thunder","poison"})) elementPolicy = value;
        else if ("armor".equals(kind) && oneOf(value,
                new String[]{"ac","resistance","hp","mana","balanced"})) armorPolicy = value;
        else return false;
        return true;
    }
    public String policyText() {
        return "Policy: forge " + forgePolicy + " · element " + elementPolicy
            + " · armor " + armorPolicy;
    }
    public boolean learnNode(String node) {
        if (!oneOf(node, SKILL_NODES) || skillNodes.contains(node)) return false;
        if (experience < 2) return false;
        experience -= 2;
        skillNodes.add(node);
        return true;
    }

    /** Set bonus from equipped item names sharing a set prefix. */
    public static int setBonus(List<String> equippedNames) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String name : equippedNames) {
            if (name == null) continue;
            String[] words = name.trim().split("\\s+");
            if (words.length == 0) continue;
            counts.merge(words[0], 1, Integer::sum);
        }
        int bonus = 0;
        for (int c : counts.values()) {
            if (c >= 3) bonus += 4;
            else if (c == 2) bonus += 2;
        }
        return Math.min(8, bonus);
    }

    /**
     * Internal Game-MCP: the LLM proposes tool calls as a JSON array,
     * e.g. [{"tool":"create_stranger","name":"...","role":"Cook",
     * "combatant":false}]. Allowlisted tools only, capped values,
     * unknown tools dropped. Returns journal lines for accepted calls.
     */
    public List<String> applyToolCalls(JSONArray calls) {
        List<String> lines = new ArrayList<>();
        if (calls == null) return lines;
        for (int i = 0; i < Math.min(8, calls.length()); i++) {
            JSONObject c = calls.optJSONObject(i);
            if (c == null) continue;
            String tool = c.optString("tool", "");
            switch (tool) {
                case "create_stranger":
                case "create_ally": {
                    boolean combatant = "create_stranger".equals(tool)
                        && c.optBoolean("combatant", true);
                    String role = clean(c.optString("role", ""), 32);
                    if (!combatant && !oneOf(role, ALLY_ROLES)) role = "Cook";
                    lines.add("Game-MCP: " + addPerson(c.optString("name", ""),
                        role, combatant, c.optInt("level", 1),
                        c.optString("fate", "")));
                    break;
                }
                case "set_world_variable": {
                    String key = c.optString("key", "");
                    if (c.opt("value") instanceof Integer && setVariable(key, c.optInt("value", 0)))
                        lines.add("Game-MCP: " + key + " = " + variable(key) + ".");
                    break;
                }
                case "schedule_trigger": {
                    String label = c.optString("label", "");
                    if (scheduleTrigger(label, c.optInt("in_rooms", 2),
                            c.optString("type", "stranger"),c.optString("condition","on_room"),c.optInt("threshold",50)))
                        lines.add("Game-MCP trigger set: " + clean(label, 80) + ".");
                    break;
                }
                case "set_focus": {
                    if (setFocus(c.optString("focus", "")))
                        lines.add("Game-MCP: focus is now " + focus + ".");
                    break;
                }
                case "camp_event": {
                    String text = clean(c.optString("text", ""), MAX_TEXT);
                    if (!text.isEmpty())
                        lines.add("🔥 Camp: " + text);
                    break;
                }
                case "grant_experience": {
                    int amount = clamp(c.optInt("amount", 1), 1, 3);
                    experience += amount;
                    lines.add("Game-MCP: camp experience +" + amount
                        + " (total " + experience + ").");
                    break;
                }
                default:
                    // Unknown tool: dropped, never executed.
                    break;
            }
        }
        return lines;
    }

    /** Autopilot decision: pure policy, hard stop conditions first. */
    public String autopilotDecision(boolean finished, boolean fighting,
            boolean bossRoom, boolean campOpenNow, int partyHpPercent,
            boolean encounterResolved, boolean trader) {
        if (!autopilot) return "off";
        if (finished) return "stop:finished";
        if (autopilotActions >= autopilotBudget) return "stop:budget";
        if (campOpenNow) return "stop:camp";
        // Hard stop before ANY boss resolution: fight, negotiate, pay or
        // leaving past the boss all need the player's own decision. Only a
        // boss the player already resolved may be passed.
        if (bossRoom && !encounterResolved) return "stop:boss";
        int fleeAt = "cautious".equals(autopilotPolicy) ? 45
            : "reckless".equals(autopilotPolicy) ? 12 : 25;
        if (fighting && partyHpPercent <= fleeAt) return "flee";
        if (fighting) return "attack";
        if (trader) return "leave";
        if (encounterResolved) return "next";
        return "next";
    }

    /**
     * One autopilot action per tick interval, measured from the last action
     * actually taken. A policy change must not reset this clock, so missed
     * time is never caught up in a burst. Returns true and stamps the clock
     * when the caller may act now.
     */
    public boolean tryConsumeAutopilotAction(long nowMs) {
        long intervalMs = Math.max(1, autopilotTickSeconds) * 1000L;
        if (autopilotLastActionMs > 0 && nowMs - autopilotLastActionMs < intervalMs)
            return false;
        autopilotLastActionMs = nowMs;
        return true;
    }

    /** Attack volley weighting: gear power picks each member's spell. */
    public static String volleySpell(String role, int weaponPower, int amuletPower) {
        int weight = weaponPower * 2 + amuletPower;
        if ("Cleric".equals(role)) return "Holy Light";
        if ("Bard".equals(role)) return "War Song";
        if ("Shadow Mage".equals(role)) return weight >= 8 ? "Void Nova" : "Shadow Bolt";
        if ("Ranger".equals(role)) return weight >= 8 ? "Piercing Volley" : "Aimed Shot";
        if ("Warrior".equals(role)) return weight >= 8 ? "Cleave" : "Heavy Strike";
        return weight >= 8 ? "Power Strike" : "Strike";
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("style_preset", stylePreset);
            o.put("style_text", styleText);
            o.put("focus", focus);
            o.put("camp_open", campOpen);
            o.put("feast_count", feastCount);
            o.put("experience", experience);o.put("retired",new JSONArray(retired));o.put("lastGrantChapter",lastGrantChapter);
            JSONArray r = new JSONArray();
            for (Person p : roster) {
                JSONObject e = new JSONObject();
                e.put("name", p.name); e.put("role", p.role);
                e.put("combatant", p.combatant); e.put("level", p.level);
                e.put("fate", p.fate);
                r.put(e);
            }
            o.put("roster", r);
            JSONArray v = new JSONArray();
            for (Visitor vis : visitors) {
                JSONObject e = new JSONObject();
                e.put("name", vis.name); e.put("need", vis.need);
                e.put("reward", vis.rewardGold);
                v.put(e);
            }
            o.put("visitors", v);
            JSONArray t = new JSONArray();
            for (Trigger tr : triggers) {
                JSONObject e = new JSONObject();
                e.put("label", tr.label); e.put("rooms", tr.roomsLeft);
                e.put("type", tr.type);e.put("condition",tr.condition);e.put("threshold",tr.threshold);
                t.put(e);
            }
            o.put("triggers", t);
            JSONObject vars = new JSONObject();
            for (Map.Entry<String, Integer> e : variables.entrySet())
                vars.put(e.getKey(), e.getValue());
            o.put("variables", vars);
            o.put("skill_nodes", new JSONArray(skillNodes));
            o.put("autopilot", autopilot);
            o.put("autopilot_policy", autopilotPolicy);
            o.put("forge_policy", forgePolicy);
            o.put("element_policy", elementPolicy);
            o.put("armor_policy", armorPolicy);
            o.put("autopilot_tick", autopilotTickSeconds);
            o.put("autopilot_budget", autopilotBudget);
            o.put("autopilot_actions", autopilotActions);
            o.put("autopilot_stopped_at_boss", autopilotStoppedAtBoss);
            o.put("autopilot_last_action_ms", autopilotLastActionMs);
        } catch (Exception ignored) {
            // Save must never crash on camp state.
        }
        return o;
    }

    public static CampWorld fromJson(JSONObject o) {
        CampWorld w = new CampWorld();
        if (o == null) return w;
        w.setStyle(o.optString("style_preset", "Dark Fantasy"),
            o.optString("style_text", ""));
        w.setFocus(o.optString("focus", "hunt"));
        w.campOpen = o.optBoolean("camp_open", false);
        w.feastCount = clamp(o.optInt("feast_count", 0), 0, 999);
        JSONArray retired=o.optJSONArray("retired");
        if(retired!=null)for(int i=0;i<retired.length();i++)w.retired.add(clean(retired.optString(i),32));
        w.lastGrantChapter=o.optInt("lastGrantChapter",-1);
        w.experience = clamp(o.optInt("experience", 0), 0, 999);
        JSONArray r = o.optJSONArray("roster");
        if (r != null) for (int i = 0; i < Math.min(MAX_ROSTER, r.length()); i++) {
            JSONObject e = r.optJSONObject(i);
            if (e != null) w.addPerson(e.optString("name", ""),
                e.optString("role", ""), e.optBoolean("combatant", true),
                e.optInt("level", 1), e.optString("fate", ""));
        }
        JSONArray v = o.optJSONArray("visitors");
        if (v != null) for (int i = 0; i < v.length(); i++) {
            JSONObject e = v.optJSONObject(i);
            if (e != null) w.visitors.add(new Visitor(
                clean(e.optString("name", ""), 48),
                clean(e.optString("need", ""), 120),
                clamp(e.optInt("reward", 0), 0, 1000)));
        }
        JSONArray t = o.optJSONArray("triggers");
        if (t != null) for (int i = 0; i < Math.min(MAX_TRIGGERS, t.length()); i++) {
            JSONObject e = t.optJSONObject(i);
            if (e != null) w.scheduleTrigger(e.optString("label", ""),
                e.optInt("rooms", 1), e.optString("type", "stranger"),e.optString("condition","on_room"),e.optInt("threshold",50));
        }
        JSONObject vars = o.optJSONObject("variables");
        if(vars!=null)for(java.util.Iterator<String> it=vars.keys();it.hasNext();){
            String key=it.next();w.setVariable(key,vars.optInt(key,0));
        }
        JSONArray nodes = o.optJSONArray("skill_nodes");
        if (nodes != null) for (int i = 0; i < nodes.length(); i++) {
            String node = nodes.optString(i, "");
            if (oneOf(node, SKILL_NODES)) w.skillNodes.add(node);
        }
        w.autopilot = o.optBoolean("autopilot", false);
        String policy = o.optString("autopilot_policy", "balanced");
        String fp = o.optString("forge_policy", "balanced");
        w.forgePolicy = oneOf(fp, new String[]{"attack","defense","balanced"}) ? fp : "balanced";
        String ep = o.optString("element_policy", "any");
        w.elementPolicy = oneOf(ep, new String[]{"any","fire","ice","thunder","poison"}) ? ep : "any";
        String ap = o.optString("armor_policy", "balanced");
        w.armorPolicy = oneOf(ap, new String[]{"ac","resistance","hp","mana","balanced"}) ? ap : "balanced";
        w.autopilotPolicy = oneOf(policy,
            new String[]{"cautious", "balanced", "reckless"}) ? policy : "balanced";
        w.autopilotTickSeconds = clamp(o.optInt("autopilot_tick", 30), 5, 300);
        w.autopilotBudget = clamp(o.optInt("autopilot_budget", 60), 1, 500);
        w.autopilotActions = clamp(o.optInt("autopilot_actions", 0), 0, 500);
        w.autopilotStoppedAtBoss = o.optBoolean("autopilot_stopped_at_boss", false);
        w.autopilotLastActionMs = Math.max(0, o.optLong("autopilot_last_action_ms", 0));
        return w;
    }
}
