package me.ailinux.adventure;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic mechanics for the Autopilot Gamemaster Manifest slices:
 * consumable caps, lockpicks, elements/resistances, progression,
 * item-stat bonuses, loot scaling and the segmented party-bar model.
 * The state machine owns every number here; the LLM only narrates.
 */
public final class Mechanics {
    private Mechanics() {}

    public static final int HEAL_POTION_CAP = 50;
    public static final int MANA_POTION_CAP = 50;
    public static final int LOCKPICK_CAP = 7;
    public static final int LOCKPICK_PRICE = 25;
    public static final int LOCKPICK_DROP_PERCENT = 18;
    /** Overflow potions are sold visibly instead of silently destroyed. */
    public static final int POTION_OVERFLOW_GOLD = 5;
    public static final int RESIST_CAP_PERCENT = 60;
    /** Progression corridor: 30 HP at start, ~100 HP after ~1 hour. */
    public static final int MAX_PLAYER_HP = 160;
    public static final int MAX_PLAYER_MANA = 60;

    public static final String[] ELEMENTS = {
        "fire", "ice", "arcane", "water", "air", "shadow", "poison", "thunder"
    };

    public static boolean isElement(String element) {
        if (element == null) return false;
        for (String e : ELEMENTS) if (e.equals(element)) return true;
        return false;
    }

    /** Element of a learnable skill, "" for physical/utility skills. */
    public static String skillElement(String id) {
        switch (id == null ? "" : id) {
            case "feuerball": case "flammenklinge": return "fire";
            case "eislanze": return "ice";
            case "schattenschritt": return "shadow";
            case "donnerfaust": return "thunder";
            case "giftpfeil": return "poison";
            case "wirbelwind": return "air";
            case "honigregen": case "baerensegen": return "arcane";
            default: return "";
        }
    }

    public static String scrollElement(String name) {
        switch (name == null ? "" : name) {
            case "Firestorm": return "fire";
            case "Lightning Strike": return "thunder";
            case "Poison Cloud": return "poison";
            case "Holy Blessing": return "arcane";
            default: return "";
        }
    }

    /** Element an enemy archetype attacks with; visible before the fight. */
    public static String enemyElement(String archetype) {
        switch (archetype == null ? "" : archetype) {
            case "Cave Spider": return "poison";
            case "Cultist": return "arcane";
            case "Wraith": return "shadow";
            case "Stone Golem": return "thunder";
            case "Feral Beast": return "air";
            case "Skeleton": return "ice";
            default: return "";
        }
    }

    /** Resistance special id for an element, e.g. ResistFire. */
    public static String resistSpecial(String element) {
        if (!isElement(element)) return "";
        return "Resist" + Character.toUpperCase(element.charAt(0))
            + element.substring(1);
    }

    public static String elementOfResistSpecial(String special) {
        if (special == null || !special.startsWith("Resist")) return "";
        String element = special.substring("Resist".length()).toLowerCase();
        return isElement(element) ? element : "";
    }

    /**
     * Resistance percent from equipped specials. Each resist item adds
     * 10 + item power percent, hard-capped so nobody becomes immune.
     */
    public static int resistPercent(String element, List<String> specials,
                                    List<Integer> powers) {
        if (!isElement(element)) return 0;
        String wanted = resistSpecial(element);
        int total = 0;
        for (int i = 0; i < specials.size(); i++) {
            if (wanted.equals(specials.get(i))) {
                int power = i < powers.size() ? powers.get(i) : 0;
                total += 10 + Math.max(0, power);
            }
        }
        return Math.min(RESIST_CAP_PERCENT, total);
    }

    /** Damage after resistance; at least 1 gets through. */
    public static int applyResistance(int damage, int resistPercent) {
        if (damage <= 0) return 0;
        int pct = Math.max(0, Math.min(RESIST_CAP_PERCENT, resistPercent));
        return Math.max(1, damage * (100 - pct) / 100);
    }

    /** Charisma bonus from gear: amulet power plus Charisma specials. */
    public static int charismaBonus(int amuletPower, List<String> specials) {
        int bonus = Math.min(4, Math.max(0, amuletPower) / 2);
        for (String s : specials) if ("Charisma".equals(s)) bonus += 2;
        return Math.min(8, bonus);
    }

    /** Lockpick bonus from gear: dagger-ish weapon power plus specials. */
    public static int lockpickBonus(int weaponPower, List<String> specials) {
        int bonus = Math.min(3, Math.max(0, weaponPower) / 3);
        for (String s : specials) if ("Lockpick".equals(s)) bonus += 3;
        return Math.min(8, bonus);
    }

    /** Lock difficulty grows with dungeon depth. */
    public static int lockDc(int depth) {
        return 11 + Math.min(6, Math.max(0, depth - 1));
    }

    /**
     * Loot item-level scaling: deeper dungeons and later traders roll
     * stronger gear. Returns extra power added on top of rarity power.
     */
    public static int lootPowerBonus(int depth, int chapter, boolean shop) {
        int bonus = Math.max(0, depth - 1) + Math.max(0, chapter - 1) / 2;
        if (shop) bonus += Math.max(0, depth - 1) / 2; // trader tiers improve
        return Math.min(12, bonus);
    }

    /** Trader tier label for display, 1-based. */
    public static int traderTier(int depth) {
        return 1 + Math.min(5, Math.max(0, depth - 1));
    }

    /**
     * Progression growth for a milestone. Small visible steps, capped
     * per dungeon by the caller. Returns {hpGrowth, manaGrowth}.
     */
    public static int[] milestoneGrowth(String milestone) {
        switch (milestone == null ? "" : milestone) {
            case "boss": return new int[]{8, 3};
            case "dungeon": return new int[]{6, 2};
            case "negotiate": return new int[]{2, 1};
            case "lockpick": return new int[]{1, 1};
            case "secret": return new int[]{2, 1};
            case "manifest": return new int[]{3, 1};
            case "victory": return new int[]{1, 0};
            default: return new int[]{0, 0};
        }
    }

    /** Max HP growth allowed inside one dungeon, anti-inflation cap. */
    public static int dungeonGrowthCap(int depth) {
        return 14 + Math.min(10, Math.max(0, depth - 1) * 2);
    }

    /** Special-attack synergy: +1 damage per living active companion. */
    public static int synergyBonus(int livingCompanions) {
        return Math.max(0, Math.min(4, livingCompanions));
    }

    /** One segment of the shared party HP/mana bar. */
    public static final class Segment {
        public final String name;
        public final int value;
        public final int maximum;
        public final int downRounds;
        Segment(String name, int value, int maximum, int downRounds) {
            this.name = name;
            this.value = Math.max(0, value);
            this.maximum = Math.max(1, maximum);
            this.downRounds = Math.max(0, downRounds);
        }
        public int percent() {
            return Math.max(0, Math.min(100, value * 100 / maximum));
        }
        /** Relative width weight, proportional to the maximum. */
        public int weight() { return maximum; }
    }

    public static List<Segment> segments(List<String> names,
                                         List<Integer> values,
                                         List<Integer> maxima,
                                         List<Integer> downRounds) {
        List<Segment> out = new ArrayList<>();
        int n = Math.min(names.size(),
            Math.min(values.size(), maxima.size()));
        for (int i = 0; i < n; i++) {
            int down = i < downRounds.size() ? downRounds.get(i) : 0;
            out.add(new Segment(names.get(i), values.get(i),
                maxima.get(i), down));
        }
        return out;
    }
}
