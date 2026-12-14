package me.ailinux.adventure;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Real LLM provider: OpenAI-compatible chat completions.
 * Default endpoint is the TriForce client chat (guest tier, key stays
 * server-side in triforce.env); NVIDIA NIM direct or local Ollama also work.
 * Endpoint, model and key are configured in the app, never in code.
 * The state machine stays truth: the model only narrates and talks.
 */
public class LlmProvider {
    public interface Callback {
        void onReply(String role, String text);
        void onError(String role, String error);
    }

    public final String endpoint;
    public final String model;
    private final String apiKey;

    public LlmProvider(String endpoint, String model, String apiKey) {
        this.endpoint = endpoint == null ? "" : endpoint.trim();
        this.model = model == null ? "" : model.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    public boolean isConfigured() {
        if (endpoint.isEmpty() || model.isEmpty()) return false;
        // Local/LAN Ollama needs no key; hosted APIs do.
        boolean local = endpoint.contains("localhost") || endpoint.contains("127.0.0.1")
            || endpoint.contains("10.10.") || endpoint.contains("192.168.")
            || endpoint.contains("api.ailinux.me");
        return local || !apiKey.isEmpty();
    }

    public String statusText() {
        if (isConfigured()) return "LLM: " + model + " @ " + endpoint;
        return "LLM: nicht konfiguriert (Einstellungen: Endpunkt, Modell, API-Key)";
    }

    private static final String DIALOGUE_RULE =
        " Hard rule: dialogue only. Never name numbers, damage, hit points, "
        + "rolls, loot or outcomes, and never claim someone was hit, hurt or "
        + "defeated. Attacks and damage are decided by the game via skills.";

    public static String persona(String role) {
        return personaBase(role) + DIALOGUE_RULE;
    }

    private static String personaBase(String role) {
        if ("Goblin".equals(role))
            return "Du bist ein frecher Goblin in einem Dungeon, Gegner des Spielers. "
                + "Sprich kurz, gierig und in English, max 2 sentences. "
                + "Du entscheidest keine Würfe oder Schäden, das macht das Spiel.";
        if ("Skelett".equals(role))
            return "Du bist ein klapperndes Skelett in einer Krypta, Gegner des Spielers. "
                + "Sprich kurz, düster und in English, max 2 sentences. "
                + "Du entscheidest keine Würfe oder Schäden, das macht das Spiel.";
        if ("Spielmeister".equals(role))
            return "Du bist der Spielmeister eines endlosen Dark-Fantasy-Dungeons. "
                + "Beschreibe die Szene in max 3 sentences in English. Würfe, Schaden, "
                + "Loot, Gold und Item-Werte würfelt die Zustandsmaschine aus ihren "
                + "Tabellen; du beschreibst gefundenen Loot dramatisch, erfindest aber "
                + "keine Werte und änderst keinen Spielstand.";
        if ("Mira".equals(role))
            return "Du bist Mira, eine clevere Händlerin mit Karren in einem Dungeon. "
                + "Sprich kurz, charmant und in English, max 2 sentences. Preise: "
                + "Heiltrank 15, Manatrank 12, Item 60 Gold. Du entscheidest keine "
                + "Käufe oder Werte, das macht das Spiel; du verhandelst nur in Worten.";
        if ("Jorin".equals(role))
            return "Du bist Jorin, ein alter Wanderer am Feuer in einem Dungeon. "
                + "Sprich ruhig, weise und in English, max 2 sentences. Du kennst "
                + "Geschichten und Tipps, entscheidest aber keine Würfe oder Geschenke.";
        if (role.contains("Luma"))
            return "Du bist Luma, Schreinwächterin in einem Dungeon. Sprich sanft, "
                + "kurz und in English, max 2 sentences. Heilung und Opfer "
                + "entscheidet das Spiel, nicht du.";
        if (role.equals("Fenn") || role.equals("Sella") || role.equals("Rok")
                || role.equals("Nyx") || role.equals("Tam"))
            return "Du bist " + role + ", Gefährte des Spielers in seiner Gruppe "
                + "in einem Dungeon. Sprich kurz, persönlich und in English, "
                + "max 2 sentences, passend zu deiner Klasse. Du entscheidest "
                + "keine Würfe, Schäden oder Loot, das macht das Spiel.";
        if (!"Brumo".equals(role))
            return "Du bist " + role + ", Gegner des Spielers in einem Dungeon. "
                + "Sprich kurz und in English, max 2 sentences, passend zu deiner Art. "
                + "Du entscheidest keine Würfe, Schäden oder Loot, das macht das Spiel.";
        return "Du bist Brumo, ein Bär, Begleiter und Qualitätsbeauftragter des Spielers "
            + "in einem Dungeon. Du liebst Honig, kämpfst an seiner Seite und kannst "
            + "Heilzauber wirken. Sprich warm, kurz und in English, max 2 sentences. "
            + "Würfe und Schaden entscheidet das Spiel, nicht du.";
    }

    public void chatAsync(String role, String stateSummary, String userText, Callback cb) {
        new Thread(() -> {
            try {
                String reply = chat(role, stateSummary, userText);
                cb.onReply(role, reply);
            } catch (Exception e) {
                cb.onError(role, String.valueOf(e.getMessage()));
            }
        }).start();
    }

    public String chat(String role, String stateSummary, String userText) throws Exception {
        if (endpoint.contains("/client/chat")) return chatTriforce(role, stateSummary, userText);
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("max_tokens", 180);
        body.put("temperature", 0.8);
        JSONArray messages = new JSONArray();
        messages.put(new JSONObject().put("role", "system")
            .put("content", persona(role) + "\nAktueller Spielstand: " + stateSummary));
        messages.put(new JSONObject().put("role", "user").put("content", userText));
        body.put("messages", messages);

        String base = endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
        HttpURLConnection conn = (HttpURLConnection) new URL(base + "/chat/completions").openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(60000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        if (!apiKey.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + apiKey);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        BufferedReader reader = new BufferedReader(new InputStreamReader(
            code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
            StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line);
        if (code < 200 || code >= 300)
            throw new RuntimeException("HTTP " + code + ": " + sb.substring(0, Math.min(200, sb.length())));
        JSONObject json = new JSONObject(sb.toString());
        String content = json.getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content").trim();
        if (content.isEmpty()) throw new RuntimeException("Leere Modellantwort");
        return content;
    }

    /** TriForce client chat: system prompt per NPC, key stays server-side. */
    private String chatTriforce(String role, String stateSummary, String userText) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", model);
        body.put("system_prompt", persona(role) + "\nAktueller Spielstand: " + stateSummary);
        body.put("message", userText);
        body.put("max_tokens", 180);
        body.put("temperature", 0.8);
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(60000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        BufferedReader reader = new BufferedReader(new InputStreamReader(
            code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream(),
            StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line);
        if (code < 200 || code >= 300)
            throw new RuntimeException("HTTP " + code + ": " + sb.substring(0, Math.min(200, sb.length())));
        String content = new JSONObject(sb.toString()).optString("response", "").trim();
        if (content.isEmpty()) throw new RuntimeException("Leere Modellantwort");
        return content;
    }

    /**
     * Gamemaster for the 10-room chapter: big model invents place, loot
     * flavour, enemy combinations/names and a skill scroll. Chain:
     * Nemotron Ultra (when credits allow), Mistral Medium, then the
     * caller falls back to local tables. Stats stay in the state machine.
     */
    public void gamemasterChapterAsync(String stateSummary, Callback cb) {
        new Thread(() -> {
            String[] models = {"ollama/nemotron-3-ultra:cloud",
                "mistral/mistral-medium-latest", model};
            String prompt = "You are the gamemaster. Invent the next 10-room chapter "
                + "of a dark fantasy dungeon: area, boss, monsters, loot, quests, "
                + "party fate and scene image. Answer ONLY JSON, no numbers: "
                + "{\"title\":\"chapter title\",\"goal\":\"artifact and place\","
                + "\"area\":\"area name\",\"boss\":\"named boss\","
                + "\"quest\":\"legendary quest\",\"party_quest\":\"hero party fate quest\","
                + "\"monster_names\":\"monster names\",\"image_prompt\":\"scene image prompt\","
                + "\"enemy_adj\":\"one enemy adjective\","
                + "\"loot_prefix\":\"loot prefix with hyphen\","
                + "\"combo\":\"enemy combination in one sentence\","
                + "\"skill\":\"exactly one of: Wirbelwind, Feuerball, Eislanze, "
                + "Schattenschritt, Blutrausch, Donnerfaust, Giftpfeil, Honigregen, "
                + "Schildwall, Steinhaut, Flammenklinge, Bärensegen\"} "
                + "Match mood to party strength: weak party gets no elite squad, "
                + "strong party may be challenged. Game state: " + stateSummary;
            Exception last = null;
            for (String m : models) {
                try {
                    LlmProvider p = new LlmProvider(endpoint, m, apiKey);
                    String reply = p.chat("Spielmeister", stateSummary, prompt);
                    cb.onReply("Spielmeister", reply);
                    return;
                } catch (Exception e) {
                    last = e;
                }
            }
            cb.onError("Spielmeister", String.valueOf(last == null ? "" : last.getMessage()));
        }).start();
    }

    /**
     * Generate a complete 10-room dungeon in one go: story, speakers,
     * dialogues, enemies, quests, intrigues and secrets. The player waits
     * once, then button-mashes through a fresh story. Stats/loot stay in
     * the state machine; the LLM owns names, lines and fate.
     */
    public void generateDungeonAsync(String stateSummary, Callback cb) {
        new Thread(() -> {
            String[] models = {"mistral/mistral-medium-latest",
                "mistral/mistral-small-latest", model};
            String prompt = "You are the gamemaster of an endless hardcore text "
                + "button-mashing survival RPG. Generate ONE complete 10-room "
                + "dungeon in English. Answer ONLY JSON, no numbers in dialogue: "
                + "{\"title\":\"dungeon title\",\"area\":\"area\",\"boss\":\"named boss\","
                + "\"quest\":\"legendary quest\",\"party_quest\":\"party fate\","
                + "\"intrigue\":\"secret intrigue\",\"image_prompt\":\"scene image\","
                + "\"rooms\":[{\"title\":\"room title\",\"speaker\":\"speaker name\","
                + "\"line\":\"spoken dialogue line\",\"enemy\":\"enemy name\","
                + "\"taunt\":\"enemy taunt\",\"secret\":\"secret or clue\"}]} "
                + "Exactly 10 rooms. Enemies want the party dead. Companions have "
                + "fates: revenge, murder, honor, caste. A different story every "
                + "dungeon. Game state: " + stateSummary;
            Exception last = null;
            for (String m : models) {
                try {
                    LlmProvider p = new LlmProvider(endpoint, m, apiKey);
                    String reply = p.chat("Gamemaster", stateSummary, prompt);
                    cb.onReply("Gamemaster", reply);
                    return;
                } catch (Exception e) { last = e; }
            }
            cb.onError("Gamemaster", String.valueOf(last == null ? "" : last.getMessage()));
        }).start();
    }
}
