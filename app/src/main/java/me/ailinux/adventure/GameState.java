package me.ailinux.adventure;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** State machine is truth. Dice and damage come from code, not from the model. */
public class GameState {
    public static final String[] ROOM_NAMES = {
        "Eingangshalle", "Bibliothek", "Krypta", "Schatzkammer", "Thronsaal"
    };
    public static final String[] ROOM_TEXTS = {
        "Fackeln flackern. Brumo schnuppert Honig in der Luft.",
        "Staubige Regale, ein Flüstern zwischen den Seiten.",
        "Kalte Luft. Knochen klappern in der Dunkelheit.",
        "Gold glänzt, aber etwas bewacht es.",
        "Der letzte Gegner wartet. Brumo stellt sich neben dich."
    };

    public final long seed;
    private Random rng;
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
    public int room = 0;
    public int turn = 0;
    public boolean finished = false;
    public int healCooldown = 0;
    public boolean guarding = false;
    public boolean enemyNeutral = false;
    public boolean enemyAngry = false;
    public int reputation = 0;
    public String enemyName = "Goblin";
    public final List<String> inventory = new ArrayList<>();
    public final List<String> log = new ArrayList<>();

    public GameState(long seed) {
        this.seed = seed;
        this.rng = new Random(seed);
        inventory.add("Heiltrank");
        log.add(ROOM_TEXTS[0] + " Ein Goblin tritt aus dem Schatten. HP: " + enemyHp);
    }

    public int rollD20() { return rng.nextInt(20) + 1; }

    public int enemyAc() { return "Skelett".equals(enemyName) ? 12 : 11; }

    public String enemyDamageRange() { return "Skelett".equals(enemyName) ? "1-8" : "1-6"; }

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

    /** Deterministic per seed+room, so the displayed order never lies. */
    public String initiativeText() {
        Random r = new Random(seed + room * 97L);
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

    public String playerAttack() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (enemyNeutral) {
            enemyNeutral = false;
            enemyAngry = true;
            reputation -= 1;
            log.add("Du brichst den Frieden. Der Gegner ist wütend! Ruf -1.");
        }
        if (enemyHp <= 0) return "Der Gegner ist schon besiegt. Weiter geht es mit dem nächsten Raum.";
        turn++;
        healCooldown = Math.max(0, healCooldown - 1);
        playerMana = Math.min(playerMaxMana, playerMana + 1);
        companionMana = Math.min(companionMaxMana, companionMana + 1);
        int roll = rollD20();
        if (roll >= enemyAc()) {
            int dmg = rng.nextInt(8) + 3;
            enemyHp = Math.max(0, enemyHp - dmg);
            return "Du würfelst " + roll + " (gegen RK " + enemyAc() + ") und triffst für "
                + dmg + ". Gegner HP: " + enemyHp;
        }
        return "Du würfelst " + roll + " (gegen RK " + enemyAc() + ") und verfehlst.";
    }

    /** Companion fights autonomously within the rules after the player's action. */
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
        if (enemyHp <= 0) {
            if (!inventory.contains("Goldmünzen")) inventory.add("Goldmünzen");
            return "Der Gegner ist besiegt. Beute glänzt im Dunkeln: Goldmünzen.";
        }
        int roll = rollD20();
        if (roll >= 11) {
            int dmg = rng.nextInt("Skelett".equals(enemyName) ? 8 : 6) + 1;
            if (enemyAngry) dmg += 2;
            if (guarding) { dmg = Math.max(1, dmg / 2); guarding = false; }
            playerHp = Math.max(0, playerHp - dmg);
            if (playerHp <= 0) {
                finished = true;
                return enemyName + " würfelt " + roll + " und trifft dich für " + dmg
                    + ". Du fällst. Brumo zieht dich aus dem Dungeon. Abenteuer beendet.";
            }
            return enemyName + " würfelt " + roll + " und trifft dich für " + dmg
                + ". Deine HP: " + playerHp;
        }
        return enemyName + " würfelt " + roll + " und verfehlt dich.";
    }

    public String nextRoom() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (enemyHp > 0 && !enemyNeutral)
            return "Der Gegner lebt noch. Erst kämpfen oder verhandeln, dann weiter.";
        if (room >= ROOM_NAMES.length - 1) {
            finished = true;
            return "Du hast den Dungeon gemeistert. Brumo findet einen Honigtopf. Sieg!";
        }
        room++;
        enemyNeutral = false;
        enemyAngry = false;
        enemyName = (room % 2 == 1) ? "Skelett" : "Goblin";
        enemyMaxHp = ("Skelett".equals(enemyName) ? 18 : 14) + rng.nextInt(5);
        enemyHp = enemyMaxHp;
        return "Raum " + (room + 1) + ": " + ROOM_NAMES[room] + ". " + ROOM_TEXTS[room]
            + " Gegner: " + enemyName + " HP " + enemyHp;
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
            return "Brumo: Du " + playerHp + "/" + playerMaxHp + " HP, ich "
                + companionHp + "/" + companionMaxHp + " HP und " + companionMana
                + " Mana, " + enemyName + " " + enemyHp + "/" + enemyMaxHp
                + " HP (" + condition(enemyHp, enemyMaxHp) + ").";
        return null;
    }

    /** Talking has consequences: a real Charisma roll in the state machine. */
    public String negotiate() {
        if (enemyHp <= 0) return "Brumo: Der ist schon besiegt, Spetzl. Verhandeln ist vorbei.";
        if (enemyNeutral) return "Der Gegner nickt friedlich. Der Weg ist frei.";
        int roll = rollD20() + 2;
        int dc = enemyHp > enemyMaxHp / 2 ? 13 : 10;
        if (roll >= dc) {
            enemyNeutral = true;
            reputation += 1;
            String loot = "Skelett".equals(enemyName) ? "Knochenschlüssel" : "Goblin-Goldbeutel";
            if (!inventory.contains(loot)) inventory.add(loot);
            return "Verhandlung: Du würfelst " + roll + " gegen SG " + dc + ". " + enemyName
                + " senkt die Waffe, überlässt dir " + loot
                + " und lässt euch ziehen. Ruf +1 (jetzt " + reputation + ").";
        }
        enemyAngry = true;
        return "Verhandlung: Du würfelst " + roll + " gegen SG " + dc + ". " + enemyName
            + " lacht nur und wird wütend (+2 Schaden). Reden hat Folgen, Spetzl.";
    }

    public static String addressee(String text, String enemyName) {
        String t = text.toLowerCase().trim();
        if (t.startsWith("brumo")) return "Brumo";
        if (t.contains(enemyName.toLowerCase()) || t.contains("feind") || t.contains("gegner"))
            return enemyName;
        return "Brumo";
    }

    public String usePotion() {
        if (finished) return "Das Abenteuer ist beendet.";
        if (!inventory.remove("Heiltrank")) return "Kein Heiltrank mehr im Inventar.";
        playerHp = Math.min(playerMaxHp, playerHp + 10);
        return "Du trinkst den Heiltrank. Deine HP: " + playerHp;
    }

    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("seed", seed);
            o.put("room", room);
            o.put("turn", turn);
            o.put("playerHp", playerHp);
            o.put("playerMana", playerMana);
            o.put("companionHp", companionHp);
            o.put("enemyHp", enemyHp);
            o.put("enemyMaxHp", enemyMaxHp);
            o.put("companionMana", companionMana);
            o.put("healCooldown", healCooldown);
            o.put("guarding", guarding);
            o.put("enemyNeutral", enemyNeutral);
            o.put("enemyAngry", enemyAngry);
            o.put("reputation", reputation);
            o.put("enemyName", enemyName);
            o.put("finished", finished);
            o.put("inventory", new JSONArray(inventory));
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
            g.turn = o.optInt("turn", 0);
            g.playerHp = o.optInt("playerHp", 30);
            g.playerMana = o.optInt("playerMana", 10);
            g.companionHp = o.optInt("companionHp", 24);
            g.enemyHp = o.optInt("enemyHp", 14);
            g.enemyMaxHp = o.optInt("enemyMaxHp", Math.max(14, g.enemyHp));
            g.companionMana = o.optInt("companionMana", 6);
            g.healCooldown = o.optInt("healCooldown", 0);
            g.guarding = o.optBoolean("guarding", false);
            g.enemyNeutral = o.optBoolean("enemyNeutral", false);
            g.enemyAngry = o.optBoolean("enemyAngry", false);
            g.reputation = o.optInt("reputation", 0);
            g.enemyName = o.optString("enemyName", "Goblin");
            g.finished = o.optBoolean("finished", false);
            g.inventory.clear();
            JSONArray inv = o.optJSONArray("inventory");
            if (inv != null) for (int i = 0; i < inv.length(); i++) g.inventory.add(inv.optString(i));
            g.log.clear();
            JSONArray lg = o.optJSONArray("log");
            if (lg != null) for (int i = 0; i < lg.length(); i++) g.log.add(lg.optString(i));
            // RNG state is not persisted in Slice 1; reseeding keeps load deterministic per seed+turn.
            g.rng = new Random(g.seed + g.turn);
            return g;
        } catch (JSONException e) {
            return new GameState(System.currentTimeMillis());
        }
    }
}
