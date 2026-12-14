package me.ailinux.adventure;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/** Fullscreen interface: group status bars, enemy card, story/combat log, dialog. */
public class MainActivity extends Activity {
    private GameState game;
    private final Provider provider = new FallbackProvider();
    private LlmProvider llm;
    private TextView llmStatusView;
    private TextView logView;
    private TextView statusView;
    private TextView playerLabel;
    private TextView companionLabel;
    private TextView enemyLabel;
    private ProgressBar playerHpBar;
    private ProgressBar playerManaBar;
    private ProgressBar companionHpBar;
    private ProgressBar companionManaBar;
    private ProgressBar enemyHpBar;
    private ScrollView scroll;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        String saved = prefs.getString("save", null);
        game = (saved == null)
            ? new GameState(System.currentTimeMillis())
            : GameState.fromJson(saved);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 40, 32, 32);

        TextView title = new TextView(this);
        title.setText("AI Adventure");
        title.setTextSize(26);
        root.addView(title);

        statusView = new TextView(this);
        root.addView(statusView);
        llmStatusView = new TextView(this);
        llmStatusView.setTextSize(13);
        root.addView(llmStatusView);
        loadLlmConfig();

        // Group status: player + companion, actively calculated bars.
        playerLabel = label(root);
        playerHpBar = bar(root, Color.rgb(46, 160, 67));
        playerManaBar = bar(root, Color.rgb(56, 120, 246));
        companionLabel = label(root);
        companionHpBar = bar(root, Color.rgb(46, 160, 67));
        companionManaBar = bar(root, Color.rgb(56, 120, 246));

        // Enemy card: visible while fighting.
        enemyLabel = label(root);
        enemyLabel.setTextSize(18);
        enemyHpBar = bar(root, Color.rgb(200, 50, 50));

        scroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextSize(17);
        scroll.addView(logView);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout row = new LinearLayout(this);
        row.addView(button("Angriff", v -> combatTurn()));
        row.addView(button("Heiltrank", v -> { append(game.usePotion()); afterTurn(); }));
        row.addView(button("Weiter", v -> { append(game.nextRoom()); afterTurn(); }));
        row.addView(button("Neu", v -> newGame()));
        root.addView(row);

        LinearLayout row2 = new LinearLayout(this);
        row2.addView(button("Brumo: Heilzauber", v -> { append(game.companionHealSpell()); afterTurn(); }));
        row2.addView(button("Verteidigen", v -> { append(game.parseCommand("verteidige mich")); afterTurn(); }));
        row2.addView(button("Verhandeln", v -> { append(game.negotiate()); afterTurn(); }));
        row2.addView(button("LLM ⚙", v -> showLlmSettings()));
        root.addView(row2);

        LinearLayout row3 = new LinearLayout(this);
        row3.addView(button("Inventar/Loot", v -> { append("Brumo: " + game.inventoryText()); afterTurn(); }));
        row3.addView(button("Ausrüsten", v -> { append(game.equipBest()); afterTurn(); }));
        row3.addView(button("Loot verkaufen", v -> { append(game.sellLoot()); afterTurn(); }));
        row3.addView(button("Manatrank", v -> { append(game.useManaPotion()); afterTurn(); }));
        root.addView(row3);

        EditText input = new EditText(this);
        input.setHint("Sprich frei, auch im Kampf. Z. B.: Brumo, Heilzauber?");
        root.addView(input);
        root.addView(button("Senden", v -> {
            String text = input.getText().toString().trim();
            if (!text.isEmpty()) {
                append("Du: " + text);
                input.setText("");
                String command = game.parseCommand(text);
                if (command != null) {
                    append(command);
                    afterTurn();
                } else {
                    talkToNpc(text);
                }
            }
        }));

        setContentView(root);
        for (String line : game.log) show(line);
        if (game.log.isEmpty()) append("Du erwachst in einem dunklen Dungeon.");
        updateStatus();
    }

    @Override protected void onPause() {
        super.onPause();
        getSharedPreferences("ai-adventure", MODE_PRIVATE)
            .edit().putString("save", game.toJson()).apply();
    }

    private TextView label(LinearLayout root) {
        TextView t = new TextView(this);
        t.setTextSize(15);
        root.addView(t);
        return t;
    }

    private ProgressBar bar(LinearLayout root, int color) {
        ProgressBar b = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        b.setMax(100);
        b.setProgressTintList(ColorStateList.valueOf(color));
        b.setLayoutParams(new LinearLayout.LayoutParams(-1, 28));
        root.addView(b);
        return b;
    }

    private void newGame() {
        game = new GameState(System.currentTimeMillis());
        logView.setText("");
        for (String line : game.log) show(line);
        afterTurn();
    }

    /** Player acts, companion fights autonomously, then the enemy answers. */
    private void combatTurn() {
        append(game.playerAttack());
        append(game.companionTurn());
        append(game.enemyTurn());
        afterTurn();
    }

    private void afterTurn() {
        updateStatus();
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private Button button(String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(listener);
        return b;
    }

    private void append(String line) {
        game.log.add(line);
        show(line);
    }

    private void show(String line) {
        logView.append(line + "\n\n");
    }

    private static int hpColor(int pct) {
        if (pct > 60) return Color.rgb(46, 160, 67);
        if (pct > 30) return Color.rgb(230, 160, 30);
        return Color.rgb(200, 50, 50);
    }

    private void loadLlmConfig() {
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        String endpoint = prefs.getString("llm_endpoint", "https://api.ailinux.me/v1/client/chat");
        String model = prefs.getString("llm_model", "mistral/ministral-3b-latest");
        String key = prefs.getString("llm_key", "");
        // Migrate the old NIM default without key to the TriForce default.
        if (endpoint.contains("integrate.api.nvidia.com") && key.isEmpty()) {
            endpoint = "https://api.ailinux.me/v1/client/chat";
            model = "mistral/ministral-3b-latest";
        }
        llm = new LlmProvider(endpoint, model, key);
        if (llmStatusView != null) llmStatusView.setText(llm.statusText());
    }

    private void showLlmSettings() {
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(48, 24, 48, 0);
        EditText endpoint = settingField(form, "Endpunkt (OpenAI-kompatibel)",
            prefs.getString("llm_endpoint", "https://api.ailinux.me/v1/client/chat"));
        EditText model = settingField(form, "Modell (schnell für Dialog)",
            prefs.getString("llm_model", "mistral/ministral-3b-latest"));
        EditText key = settingField(form, "API-Key (bleibt nur auf dem Handy)",
            prefs.getString("llm_key", ""));
        new AlertDialog.Builder(this)
            .setTitle("LLM für Brumo & NPCs")
            .setMessage("Standard: TriForce-Client-Chat, Guest-Tier, Key bleibt auf dem Server. "
                + "Alternativ NVIDIA NIM direkt mit eigenem Key oder lokales Ollama.")
            .setView(form)
            .setPositiveButton("Speichern", (d, w) -> {
                prefs.edit()
                    .putString("llm_endpoint", endpoint.getText().toString().trim())
                    .putString("llm_model", model.getText().toString().trim())
                    .putString("llm_key", key.getText().toString().trim())
                    .apply();
                loadLlmConfig();
                append(llm.isConfigured()
                    ? "Brumo: LLM verbunden. Jetzt kann ich richtig sprechen, Spetzl!"
                    : "Brumo: Noch kein LLM konfiguriert. Trag Endpunkt, Modell und Key ein.");
                afterTurn();
            })
            .setNegativeButton("Abbrechen", null)
            .show();
    }

    private EditText settingField(LinearLayout form, String hint, String value) {
        TextView label = new TextView(this);
        label.setText(hint);
        form.addView(label);
        EditText field = new EditText(this);
        field.setText(value);
        field.setSingleLine(true);
        form.addView(field);
        return field;
    }

    private String stateSummary() {
        return "Ebene " + game.depth + " (" + game.theme() + "), Raum " + (game.room + 1)
            + "/5 " + GameState.ROOM_NAMES[game.room]
            + ", Spieler HP " + game.playerHp + "/" + game.playerMaxHp
            + ", Brumo HP " + game.companionHp + "/" + game.companionMaxHp
            + " Mana " + game.companionMana
            + ", Gegner " + game.enemyName + " HP " + game.enemyHp + "/" + game.enemyMaxHp
            + " (" + GameState.condition(game.enemyHp, game.enemyMaxHp) + ")"
            + ", Gold " + game.gold + ", Ruf " + game.reputation
            + ", Ausrüstung Waffe " + GameState.itemText(game.weaponItem)
            + ", Rüstung " + GameState.itemText(game.armorItem)
            + ", Amulett " + GameState.itemText(game.amuletItem)
            + ", Inventar " + game.inventory + ", Loot-Beutel " + game.items.size()
            + " Item(s), Zug " + game.turn
            + ". Loot, Gold und Item-Werte entscheidet die Zustandsmaschine; "
            + "beschreibe gefundenen Loot dramatisch, erfinde aber keine Werte.";
    }

    /** Free speech goes to the NPC the player addresses; commands stay in code. */
    private void talkToNpc(String text) {
        String role = GameState.addressee(text, game.enemyName);
        if (!llm.isConfigured()) {
            append(provider.fastReply(role, text));
            append("Tipp: LLM ⚙ oben rechts einrichten, dann spricht " + role + " wirklich.");
            afterTurn();
            return;
        }
        append(role + " denkt nach …");
        afterTurn();
        llm.chatAsync(role, stateSummary(), text, new LlmProvider.Callback() {
            @Override public void onReply(String r, String reply) {
                runOnUiThread(() -> { append(r + ": " + reply); afterTurn(); });
            }
            @Override public void onError(String r, String error) {
                runOnUiThread(() -> {
                    append(r + ": (LLM-Fehler: " + error + ") Ich bleibe trotzdem an deiner Seite.");
                    afterTurn();
                });
            }
        });
    }

    private void updateStatus() {
        statusView.setText("Ebene " + game.depth + " " + game.theme()
            + " · Raum " + (game.room + 1) + "/5 " + GameState.ROOM_NAMES[game.room]
            + " · Zug " + game.turn + "\n" + game.initiativeText()
            + " · Ruf " + game.reputation + " · Gold " + game.gold
            + " · Siege " + game.kills
            + "\n⚔ " + GameState.itemText(game.weaponItem)
            + "\n🛡 " + GameState.itemText(game.armorItem)
            + " · 🔮 " + GameState.itemText(game.amuletItem)
            + "\nInventar: " + game.inventory
            + " · Loot-Beutel: " + game.items.size() + " Item(s)"
            + (game.finished ? "  [Abenteuer beendet]" : ""));

        int pPct = GameState.percent(game.playerHp, game.playerMaxHp);
        playerLabel.setText("Du · " + GameState.condition(game.playerHp, game.playerMaxHp)
            + " · HP " + game.playerHp + "/" + game.playerMaxHp
            + " · Mana " + game.playerMana + "/" + game.playerMaxMana
            + " · RK " + game.playerAc());
        playerHpBar.setProgress(pPct);
        playerHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(pPct)));
        playerManaBar.setProgress(GameState.percent(game.playerMana, game.playerMaxMana));

        int cPct = GameState.percent(game.companionHp, game.companionMaxHp);
        companionLabel.setText("Brumo · " + GameState.condition(game.companionHp, game.companionMaxHp)
            + " · HP " + game.companionHp + "/" + game.companionMaxHp
            + " · Mana " + game.companionMana + "/" + game.companionMaxMana
            + " · Skill: Heilzauber (3 Mana"
            + (game.healCooldown > 0 ? ", lädt " + game.healCooldown : ", bereit") + ")");
        companionHpBar.setProgress(cPct);
        companionHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(cPct)));
        companionManaBar.setProgress(GameState.percent(game.companionMana, game.companionMaxMana));

        int ePct = GameState.percent(game.enemyHp, game.enemyMaxHp);
        enemyLabel.setText("⚔ " + game.enemyName + " · "
            + GameState.condition(game.enemyHp, game.enemyMaxHp)
            + " · HP " + game.enemyHp + "/" + game.enemyMaxHp
            + " · RK " + game.enemyAc()
            + " · Schaden " + game.enemyDamageRange()
            + (game.enemyNeutral ? " · FRIEDLICH" : game.enemyAngry ? " · WÜTEND +2" : ""));
        enemyHpBar.setProgress(ePct);
        enemyHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(ePct)));
    }
}
