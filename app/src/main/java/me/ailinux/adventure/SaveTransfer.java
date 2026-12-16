package me.ailinux.adventure;

import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

final class SaveTransfer {
    static final int LIMIT = 16 * 1024 * 1024;
    static String read(InputStream in) throws IOException {
        if (in == null) throw new IOException("No file");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (out.size() + n > LIMIT) throw new IOException("Save exceeds 16 MiB");
            out.write(buffer,0,n);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }
    static String export(GameState game) throws Exception {
        return new JSONObject().put("format","ai-adventure-save")
            .put("schema",1).put("game",new JSONObject(game.toJson())).toString();
    }
    static JSONObject envelope(String text) throws Exception {
        JSONObject root = new JSONObject(text);
        if (!root.has("format")) return new JSONObject().put("format","ai-adventure-save")
            .put("schema",1).put("game",root);
        return root;
    }

    static GameState parse(String text) throws Exception {
        JSONObject root = new JSONObject(text);
        JSONObject data = root;
        if (root.has("format")) {
            if (!"ai-adventure-save".equals(root.getString("format")) || root.getInt("schema") != 1)
                throw new IOException("Unsupported save format");
            data = root.getJSONObject("game");
        }
        if (!(data.get("seed") instanceof Number) || !(data.get("playerHp") instanceof Number)
                || data.getInt("playerHp") < 0 || data.getInt("playerMaxHp") < 1
                || data.getInt("playerHp") > data.getInt("playerMaxHp"))
            throw new IOException("Invalid hero state");
        data.getJSONArray("inventory");
        data.getJSONArray("log");
        GameState g = GameState.fromJsonStrict(data.toString());
        if (g.chapter < 1 || g.depth < 1 || g.roomsCompleted < 0 || g.turn < 0
                || g.playerMaxMana < 1 || g.playerMana < 0 || g.playerMana > g.playerMaxMana
                || g.companionMaxHp < 1 || g.companionHp < 0 || g.companionHp > g.companionMaxHp
                || g.companionMaxMana < 1 || g.companionMana < 0 || g.companionMana > g.companionMaxMana
                || g.enemyHp < 0 || g.enemyMaxHp < g.enemyHp || g.gold < 0
                || g.companions.size() > CampWorld.MAX_ROSTER || g.extraEnemies.size() > GameState.MAX_ENEMIES-1)
            throw new IOException("Invalid game state");
        // Validate the encoded actors before the UI or combat engine reads them.
        for (String actor : g.companions) validateActor(actor);
        for (String actor : g.extraEnemies) validateActor(actor);
        g.partyText();
        g.enemyGroupText();
        g.inventoryText();
        return g;
    }

    private static void validateActor(String actor) throws IOException {
        String[] parts = actor.split("\\|",-1);
        if (parts.length < 8 || parts.length > 10) throw new IOException("Invalid actor record");
        if (parts.length == 9 && !"0".equals(parts[8]) && !"1".equals(parts[8])) throw new IOException("Invalid actor active flag");
        for (int i=2;i<parts.length;i++) {
            try { if (Integer.parseInt(parts[i]) < 0) throw new IOException("Negative actor attribute"); }
            catch (NumberFormatException e) { throw new IOException("Invalid actor attribute"); }
        }
        if (Integer.parseInt(parts[2]) > Integer.parseInt(parts[3])) throw new IOException("Invalid actor health");
    }
}
