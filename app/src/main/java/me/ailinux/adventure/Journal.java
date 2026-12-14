package me.ailinux.adventure;

import java.util.Locale;

/** Presentation-only journal tags. Old saves keep their original, complete text. */
public final class Journal {
    public static final int ALL = 0, DIALOGUE = 1, COMBAT = 2, LOOT = 4, STORY = 8;
    private static final int MASK = DIALOGUE | COMBAT | LOOT | STORY;

    private Journal() {}

    public static int validMask(int mask) { return mask & MASK; }

    public static boolean matches(int mask, int filter) {
        return filter == ALL || (mask & filter) != 0;
    }

    /** Legacy entries have no event metadata; infer conservatively from known log markers. */
    public static int classify(String line) {
        String s = line.toLowerCase(Locale.ROOT);
        int mask = 0;
        if (s.startsWith("you:") || s.startsWith("you (line ready):")
                || s.startsWith("party:") || s.startsWith("brumo:")
                || s.startsWith("mira:") || s.startsWith("jorin:")
                || s.startsWith("luma:") || s.startsWith("shrine keeper"))
            mask |= DIALOGUE;
        if (s.contains("enemy hp:") || s.contains(" hits ") || s.contains(" rolls ")
                || s.contains(" damage") || s.contains(" fallen") || s.contains(" rounds")
                || s.contains("mana") && s.contains("hp") || s.contains("misses")
                || s.contains("verfehlt") || s.contains("defeated") || s.contains("combo +")
                || s.contains("demon form!") || s.contains("revive scroll:"))
            mask |= COMBAT;
        if (s.contains("loot:") || s.contains("secret found (")
                || s.contains("passage cleared!") || s.contains("passage reward")
                || s.contains("plunder") || s.contains("scroll read:")
                || s.contains("new skill learned:") || s.contains("sells:"))
            mask |= LOOT;
        return mask == 0 ? STORY : mask;
    }

    /** Mechanical events can contain a loot award as well as a combat/room result. */
    public static int withRewards(int mask, String line) {
        String s = line.toLowerCase(Locale.ROOT);
        if (s.contains("loot:") || s.contains("secret found (")
                || s.contains("passage cleared!") || s.contains("passage reward"))
            mask |= LOOT;
        return mask;
    }

    public static String label(int mask) {
        if ((mask & LOOT) != 0) return "Loot";
        if ((mask & COMBAT) != 0) return "Combat";
        if ((mask & DIALOGUE) != 0) return "Dialogue";
        return "Story";
    }

    static String clip(String value, int limit) {
        if (value == null) return "";
        String s = value.trim();
        if (s.length() <= limit) return s;
        // Don't cut a Unicode surrogate pair.
        int end = limit - 1;
        if (end > 0 && Character.isHighSurrogate(s.charAt(end - 1))) end--;
        return s.substring(0, end) + "\u2026";
    }

    private static org.json.JSONArray recent(GameState g, int mask, int count, int limit) {
        java.util.ArrayList<String> entries = new java.util.ArrayList<>();
        for (int i = g.log.size() - 1; i >= 0 && entries.size() < count; i--) {
            if ((g.journalKind(i) & mask) == 0) continue;
            String line = g.log.get(i).trim();
            if (line.isEmpty() || line.endsWith(": \u2026")) continue;
            entries.add(clip(line, limit));
        }
        java.util.Collections.reverse(entries);
        return new org.json.JSONArray(entries);
    }

    /**
     * Separate narrative and mechanical windows so rapid clicks cannot
     * evict all dialogue. Serialize as data, not free-form instructions.
     */
    public static String storyContext(GameState g) {
        try {
            org.json.JSONObject context = new org.json.JSONObject();
            context.put("chapter", g.chapter);
            context.put("dungeon", clip(g.chapterTitle, 150));
            context.put("location", clip(g.areaName + " / " + g.currentRoomTitle, 200));
            context.put("quest", clip(g.questText, 320));
            context.put("party_goal", clip(g.partyQuest, 250));
            context.put("intrigue", clip(g.dungeonIntrigue, 250));
            context.put("boss", clip(g.bossName, 100));
            context.put("reputation", g.reputation);
            context.put("enemy_neutral", g.enemyNeutral);
            context.put("encounter_resolved", g.encounterResolved || ("combat".equals(g.encounter) && (g.enemyNeutral || g.enemiesAlive() == 0)));
            Dungeon.Room room = g.currentScriptRoom();
            if (room != null && !g.secretClaimed)
                context.put("visible_hint", clip(room.secretHint, 180));
            org.json.JSONArray history = new org.json.JSONArray();
            for (int i = Math.max(0, g.chapterChronicle.size() - 6); i < g.chapterChronicle.size(); i++)
                history.put(clip(g.chapterChronicle.get(i), 600));
            context.put("past_chapters", history);
            context.put("recent_dialogue", recent(g, DIALOGUE, 10, 220));
            context.put("recent_story", recent(g, STORY, 4, 180));
            context.put("recent_events", recent(g, COMBAT | LOOT, 4, 200));
            return context.toString();
        } catch (org.json.JSONException e) {
            return "{}";
        }
    }
}
