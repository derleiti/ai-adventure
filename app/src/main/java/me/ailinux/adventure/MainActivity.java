package me.ailinux.adventure;

import android.app.Activity;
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
        root.addView(row2);

        EditText input = new EditText(this);
        input.setHint("Sprich frei, auch im Kampf. Z. B.: Brumo, Heilzauber?");
        root.addView(input);
        root.addView(button("Senden", v -> {
            String text = input.getText().toString().trim();
            if (!text.isEmpty()) {
                append("Du: " + text);
                String command = game.parseCommand(text);
                append(command != null ? command : provider.fastReply("Brumo", text));
                input.setText("");
                afterTurn();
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

    private void updateStatus() {
        statusView.setText("Raum " + (game.room + 1) + "/5 " + GameState.ROOM_NAMES[game.room]
            + " · Zug " + game.turn + "\n" + game.initiativeText()
            + "\nInventar: " + game.inventory
            + (game.finished ? "  [Abenteuer beendet]" : ""));

        int pPct = GameState.percent(game.playerHp, game.playerMaxHp);
        playerLabel.setText("Du · " + GameState.condition(game.playerHp, game.playerMaxHp)
            + " · HP " + game.playerHp + "/" + game.playerMaxHp
            + " · Mana " + game.playerMana + "/" + game.playerMaxMana);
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
            + " · Schaden " + game.enemyDamageRange());
        enemyHpBar.setProgress(ePct);
        enemyHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(ePct)));
    }
}
