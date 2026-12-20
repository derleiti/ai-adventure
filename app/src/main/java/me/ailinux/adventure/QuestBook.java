package me.ailinux.adventure;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Quest book Slice 0+1 (Entry 250/316).
 *
 * The state machine owns quests: progress only moves on state-machine
 * events (kill / room / loot), never on LLM claims. Rewards are
 * guaranteed money + gear, decided and paid by GameState. Quests never
 * expire (Markus default 2026-12-20). At most 10 active quests and
 * 3 pins. Old saves without a quest book migrate to the starter board;
 * malformed entries are dropped/clamped, never destroy the run.
 */
public final class QuestBook {
    public static final int SCHEMA = 1;
    public static final int MAX_ACTIVE = 10;
    public static final int MAX_PINS = 3;
    private static final Set<String> TYPES = new HashSet<>(Arrays.asList(
        "kill", "collect", "protect", "talk", "reach", "choice", "survive", "deliver"));
    private static final Set<String> STATES = new HashSet<>(Arrays.asList(
        "offered", "active", "ready", "done"));
    private static final Set<String> GEAR_SLOTS = new HashSet<>(Arrays.asList(
        "weapon", "armor", "amulet"));
    private static final Set<String> RESEARCH_KINDS = new HashSet<>(Arrays.asList(
        "skill", "scroll", "item", "camp", "wild"));
    private static final Set<String> RESEARCH_BRANCHES = new HashSet<>(Arrays.asList(
        "attack", "heal", "defense", "camp", "wild"));

    public static final class Quest {
        public String id, type, title, giver, state, gearSlot;
        public int progress, target, rewardGold;
        public boolean pinned;

        Quest(String id, String type, String title, String giver,
              int target, int rewardGold, String gearSlot) {
            this.id = id; this.type = type; this.title = title;
            this.giver = giver; this.state = "offered";
            this.target = target; this.rewardGold = rewardGold;
            this.gearSlot = gearSlot;
        }

        public String line() {
            return (pinned ? "📌 " : "") + title + " [" + type + "] "
                + progress + "/" + target + " · " + state
                + " · reward " + rewardGold + " gold + " + gearSlot
                + " (guaranteed, no expiry)";
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject()
                .put("id", id).put("type", type).put("title", title)
                .put("giver", giver).put("state", state)
                .put("progress", progress).put("target", target)
                .put("pinned", pinned).put("rewardGold", rewardGold)
                .put("gearSlot", gearSlot);
        }
    }

    public final List<Quest> quests = new ArrayList<>();
    /** Entries dropped/repaired during load, for honest journal notes. */
    public final List<String> recovered = new ArrayList<>();

    public static QuestBook starter() {
        QuestBook b = new QuestBook();
        b.quests.add(new Quest("starter_kills", "kill",
            "Thin the dark: defeat 5 monsters", "Camp board", 5, 80, "weapon"));
        b.quests.add(new Quest("starter_rooms", "reach",
            "Road of rooms: clear 10 rooms", "Camp board", 10, 120, "armor"));
        b.quests.add(new Quest("starter_loot", "collect",
            "Plunder for the fire: claim loot 3 times", "Camp board", 3, 60, "amulet"));
        return b;
    }

    public Quest find(String id) {
        for (Quest q : quests) if (q.id.equals(id)) return q;
        return null;
    }

    public int activeCount() {
        int n = 0;
        for (Quest q : quests)
            if ("active".equals(q.state) || "ready".equals(q.state)) n++;
        return n;
    }

    public int pinCount() {
        int n = 0;
        for (Quest q : quests) if (q.pinned) n++;
        return n;
    }

    /** Accept an offered quest. Returns null on success, else the reason. */
    public String accept(String id) {
        Quest q = find(id);
        if (q == null) return "No such quest on the board.";
        if (!"offered".equals(q.state)) return "Quest is already " + q.state + ".";
        if (activeCount() >= MAX_ACTIVE)
            return "Quest book full (" + MAX_ACTIVE + " active). Finish one first.";
        q.state = "active";
        return null;
    }

    /** Toggle a pin. Returns null on success, else the reason. */
    public String togglePin(String id) {
        Quest q = find(id);
        if (q == null) return "No such quest on the board.";
        if ("done".equals(q.state)) return "Done quests cannot be pinned.";
        if (!q.pinned && pinCount() >= MAX_PINS)
            return "Only " + MAX_PINS + " pins. Unpin one first.";
        q.pinned = !q.pinned;
        return null;
    }

    /**
     * State-machine progress event. type is kill|room|loot, mapped to
     * quest types kill|reach|collect. Returns quests that became ready.
     * This is the ONLY way progress moves.
     */
    public List<Quest> onEvent(String event, int amount) {
        String type = "kill".equals(event) ? "kill"
            : "room".equals(event) ? "reach"
            : "loot".equals(event) ? "collect" : null;
        List<Quest> ready = new ArrayList<>();
        if (type == null || amount <= 0) return ready;
        for (Quest q : quests) {
            if (!"active".equals(q.state) || !type.equals(q.type)) continue;
            q.progress = Math.min(q.target, q.progress + amount);
            if (q.progress >= q.target) {
                q.state = "ready";
                ready.add(q);
            }
        }
        return ready;
    }

    /**
     * Claim a ready quest. Returns the quest exactly once (state -> done),
     * or null. GameState pays the guaranteed reward.
     */
    public Quest claim(String id) {
        Quest q = find(id);
        if (q == null || !"ready".equals(q.state)) return null;
        q.state = "done";
        q.pinned = false;
        return q;
    }

    /** LLM dialogue can never complete a quest or grant its reward. */
    public String rejectLlmClaim(String id) {
        Quest q = find(id);
        if (q == null) return "Quest claim rejected: no such quest. "
            + "Only state-machine events count.";
        return "Quest claim rejected: '" + q.title + "' is " + q.state
            + " (" + q.progress + "/" + q.target
            + "). Only state-machine events count, dialogue grants nothing.";
    }

    public String text() {
        StringBuilder sb = new StringBuilder("📖 Quest book ("
            + activeCount() + "/" + MAX_ACTIVE + " active, "
            + pinCount() + "/" + MAX_PINS + " pinned, no expiry)");
        for (Quest q : quests) sb.append("\n· ").append(q.line());
        if (quests.isEmpty()) sb.append("\n· Board is empty.");
        return sb.toString();
    }

    public JSONObject toJson() throws JSONException {
        JSONArray a = new JSONArray();
        for (Quest q : quests) a.put(q.toJson());
        return new JSONObject().put("schema", SCHEMA).put("quests", a);
    }

    /** Strict single-quest schema check (Slice 0 validator). */
    public static boolean validQuest(JSONObject o) {
        if (o == null) return false;
        String id = o.optString("id", "");
        return id.matches("[a-z0-9_]{1,48}")
            && TYPES.contains(o.optString("type", ""))
            && STATES.contains(o.optString("state", ""))
            && GEAR_SLOTS.contains(o.optString("gearSlot", ""))
            && o.optInt("target", 0) >= 1 && o.optInt("target", 0) <= 999
            && o.optInt("progress", -1) >= 0
            && o.optInt("rewardGold", -1) >= 0
            && o.optInt("rewardGold", 0) <= 100000
            && !o.optString("title", "").trim().isEmpty()
            && o.optString("title", "").length() <= 120;
    }

    /** Strict research schema check (Slice 0 validator). */
    public static boolean validResearch(String kind, String branch, int roomsLeft) {
        if (roomsLeft < 0 || roomsLeft > 12) return false;
        if (roomsLeft == 0) return true;
        return RESEARCH_KINDS.contains(kind)
            && (branch == null || branch.isEmpty()
                || RESEARCH_BRANCHES.contains(branch));
    }

    /**
     * Load + migrate. Null (old save) -> starter board. Malformed
     * entries are dropped, values clamped, caps enforced; every repair
     * is named in recovered. Expiry fields are ignored by design.
     */
    public static QuestBook fromJson(JSONObject o) {
        if (o == null) return starter();
        QuestBook b = new QuestBook();
        JSONArray a = o.optJSONArray("quests");
        if (a == null) {
            b.recovered.add("quest book unreadable, starter board restored");
            b.quests.addAll(starter().quests);
            return b;
        }
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject q = a.optJSONObject(i);
            if (!validQuest(q) || !seen.add(q.optString("id"))) {
                b.recovered.add("dropped invalid quest entry " + i);
                continue;
            }
            Quest quest = new Quest(q.optString("id"), q.optString("type"),
                q.optString("title"), q.optString("giver", "Camp board"),
                q.optInt("target"), q.optInt("rewardGold"),
                q.optString("gearSlot"));
            quest.state = q.optString("state");
            quest.progress = Math.min(quest.target,
                Math.max(0, q.optInt("progress")));
            if ("active".equals(quest.state) && quest.progress >= quest.target)
                quest.state = "ready";
            quest.pinned = q.optBoolean("pinned", false)
                && !"done".equals(quest.state);
            b.quests.add(quest);
        }
        // Enforce caps honestly: extra active -> back to offered,
        // extra pins -> unpinned, both named in recovered.
        int active = 0, pins = 0;
        for (Quest q : b.quests) {
            if (("active".equals(q.state) || "ready".equals(q.state))
                    && ++active > MAX_ACTIVE) {
                q.state = "offered"; q.progress = 0;
                b.recovered.add("quest " + q.id + " over active cap, back to offered");
            }
            if (q.pinned && ++pins > MAX_PINS) {
                q.pinned = false;
                b.recovered.add("quest " + q.id + " over pin cap, unpinned");
            }
        }
        if (b.quests.isEmpty()) b.quests.addAll(starter().quests);
        return b;
    }
}
