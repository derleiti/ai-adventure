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
}
