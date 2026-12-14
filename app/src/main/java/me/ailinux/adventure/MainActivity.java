package me.ailinux.adventure;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Fullscreen interface: story/combat overlay, actions, dialog input. */
public class MainActivity extends Activity {
    private GameState game;
    private final Provider provider = new FallbackProvider();
    private TextView logView;
    private TextView statusView;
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
        root.setPadding(32, 48, 32, 32);

        TextView title = new TextView(this);
        title.setText("AI Adventure");
        title.setTextSize(28);
        root.addView(title);

        statusView = new TextView(this);
        root.addView(statusView);

        scroll = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextSize(18);
        scroll.addView(logView);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout row = new LinearLayout(this);
        row.addView(button("Angriff", v -> combatTurn()));
        row.addView(button("Heiltrank", v -> { append(game.usePotion()); afterTurn(); }));
        row.addView(button("Weiter", v -> { append(game.nextRoom()); afterTurn(); }));
        row.addView(button("Neu", v -> newGame()));
        root.addView(row);

        EditText input = new EditText(this);
        input.setHint("Sprich mit Brumo oder dem Gegner...");
        root.addView(input);
        root.addView(button("Senden", v -> {
            String text = input.getText().toString().trim();
            if (!text.isEmpty()) {
                append("Du: " + text);
                append(provider.fastReply("Brumo", text));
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

    private void updateStatus() {
        statusView.setText("Raum " + (game.room + 1) + "/5 " + GameState.ROOM_NAMES[game.room]
            + "  HP " + game.playerHp + "  Mana " + game.playerMana
            + "  Brumo HP " + game.companionHp
            + "  " + game.enemyName + " HP " + game.enemyHp
            + "\nInventar: " + game.inventory
            + (game.finished ? "  [Abenteuer beendet]" : ""));
    }
}
