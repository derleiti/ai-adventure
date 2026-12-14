package me.ailinux.adventure;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Random;

/**
 * Clean interface (Slice 1.7): scene underlay matching theme/encounter mood,
 * compact status cards, subtitle stage (speaker name, sentence by sentence,
 * tap to advance), contextual action buttons, prompt always visible, and a
 * real inventory window. Debug finding from probe play on the Pixel: the old
 * layout squeezed the story log to 14px, so inventory output was invisible
 * and buttons were pushed off-screen.
 */
public class MainActivity extends Activity {
    private GameState game;
    private final Provider provider = new FallbackProvider();
    private LlmProvider llm;
    private SceneView sceneView;
    private TextView statusLine;
    private TextView playerLabel;
    private TextView companionLabel;
    private TextView enemyLabel;
    private ProgressBar playerHpBar;
    private ProgressBar companionHpBar;
    private ProgressBar enemyHpBar;
    private TextView speakerView;
    private TextView subtitleView;
    private TextView combatLogView;
    private TextView stageHint;
    private LinearLayout actionArea;
    private LinearLayout skillBar;
    private EditText input;
    private String pendingLine = ""; // battle cry, thrown with the skill

    private final Queue<String[]> subtitleQueue = new ArrayDeque<>();
    private boolean stageBusy = false;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        String saved = prefs.getString("save", null);
        game = (saved == null)
            ? new GameState(System.currentTimeMillis())
            : GameState.fromJson(saved);
        loadLlmConfig();

        FrameLayout root = new FrameLayout(this);
        sceneView = new SceneView(this);
        root.addView(sceneView, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(12));
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        // Top bar: title + inventory + settings. Nothing else.
        LinearLayout top = row();
        TextView title = text("AI Adventure", 20, Color.WHITE);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(smallButton("🎒 Inventory", v -> showInventory()));
        top.addView(smallButton("⚙", v -> showLlmSettings()));
        content.addView(top);

        statusLine = text("", 13, Color.rgb(220, 225, 235));
        content.addView(statusLine);

        // Party + enemy/encounter cards, compact.
        LinearLayout party = panel();
        playerLabel = text("", 14, Color.WHITE);
        playerHpBar = bar(Color.rgb(46, 190, 90));
        companionLabel = text("", 14, Color.WHITE);
        companionHpBar = bar(Color.rgb(46, 190, 90));
        party.addView(playerLabel);
        party.addView(playerHpBar);
        party.addView(companionLabel);
        party.addView(companionHpBar);
        content.addView(party, spaced());

        LinearLayout enemyCard = panel();
        enemyLabel = text("", 15, Color.WHITE);
        enemyHpBar = bar(Color.rgb(220, 60, 60));
        enemyCard.addView(enemyLabel);
        enemyCard.addView(enemyHpBar);
        content.addView(enemyCard, spaced());

        // Subtitle stage: speaker + one sentence, tap for the next.
        LinearLayout stage = panel();
        stage.setGravity(Gravity.BOTTOM);
        speakerView = text("Spielmeister", 13, Color.rgb(255, 205, 110));
        speakerView.setTypeface(null, android.graphics.Typeface.BOLD);
        subtitleView = text("", 20, Color.WHITE);
        subtitleView.setLineSpacing(0, 1.15f);
        stageHint = text("Tippen für nächsten Satz ▶ · Lange drücken: Verlauf",
            12, Color.rgb(180, 188, 205));
        stage.addView(speakerView);
        stage.addView(subtitleView);
        stage.addView(stageHint);
        combatLogView = text("", 13, Color.rgb(190, 220, 190));
        ScrollView logScroll = new ScrollView(this);
        logScroll.addView(combatLogView);
        stage.addView(logScroll, new LinearLayout.LayoutParams(-1, dp(110)));
        stage.setMinimumHeight(dp(170));
        stage.setOnClickListener(v -> advanceSubtitle());
        stage.setOnLongClickListener(v -> { showHistory(); return true; });
        content.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        // Scrollable unified skill bar: attack is one skill among many.
        TextView skillLabel = text("Skills, then combat scrolls · swipe · long-press: description",
            12, Color.rgb(220, 225, 235));
        content.addView(skillLabel);
        HorizontalScrollView skillScroll = new HorizontalScrollView(this);
        skillScroll.setHorizontalScrollBarEnabled(false);
        skillBar = row();
        skillScroll.addView(skillBar);
        content.addView(skillScroll);

        // Contextual actions, rebuilt per state, always equal width.
        // Vertically scrollable: trader stock can grow without pushing
        // "End Dialogue" off-screen.
        actionArea = new LinearLayout(this);
        actionArea.setOrientation(LinearLayout.VERTICAL);
        // Adaptive height: only as tall as the buttons need, capped so
        // the trader list scrolls instead of displacing stage/prompt.
        ScrollView actionScroll = new ScrollView(this) {
            @Override protected void onMeasure(int w, int h) {
                int cap = MeasureSpec.makeMeasureSpec(dp(300),
                    MeasureSpec.AT_MOST);
                super.onMeasure(w, cap);
            }
        };
        actionScroll.setFillViewport(true);
        actionScroll.addView(actionArea);
        content.addView(actionScroll,
            new LinearLayout.LayoutParams(-1, -2));

        // Prompt: always visible, speaking is never forbidden.
        LinearLayout inputRow = row();
        input = new EditText(this);
        input.setHint("😈 Spruch an deinen Dämon / Satz für den Skill …");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.rgb(170, 178, 195));
        input.setSingleLine(true);
        inputRow.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        inputRow.addView(smallButton("Send", v -> sendInput()));
        content.addView(inputRow);

        setContentView(root);
        for (String line : game.log) enqueue(line, false);
        if (game.log.isEmpty()) enqueue("Du erwachst in einem dunklen Dungeon.", false);
        advanceSubtitle();
        updateStatus();
    }

    @Override protected void onPause() {
        super.onPause();
        getSharedPreferences("ai-adventure", MODE_PRIVATE)
            .edit().putString("save", game.toJson()).apply();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(8);
        p.bottomMargin = dp(8);
        return p;
    }

    private LinearLayout panel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.argb(165, 10, 12, 20));
        bg.setCornerRadius(dp(14));
        p.setBackground(bg);
        return p;
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private ProgressBar bar(int color) {
        ProgressBar b = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        b.setMax(100);
        b.setProgressTintList(ColorStateList.valueOf(color));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(8));
        p.topMargin = dp(2);
        p.bottomMargin = dp(6);
        b.setLayoutParams(p);
        return b;
    }

    private Button smallButton(String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setOnClickListener(listener);
        return b;
    }

    private Button actionButton(String label, boolean enabled, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setEnabled(enabled);
        b.setAlpha(enabled ? 1f : 0.45f);
        b.setMinHeight(dp(52));
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(4), dp(4), dp(4), dp(4));
        b.setLayoutParams(p);
        return b;
    }

    // --- subtitle dialog: speaker name, sentence by sentence ---
    private void append(String line) {
        game.log.add(line);
        enqueue(line, true);
    }

    private void enqueue(String line, boolean showNow) {
        String speaker = "Spielmeister";
        String body = line;
        int colon = line.indexOf(": ");
        if (colon > 0 && colon < 28) {
            String candidate = line.substring(0, colon);
            if (!candidate.contains(" ") || candidate.equals(game.npcName)
                    || candidate.startsWith("Schreinwächterin")) {
                speaker = candidate;
                body = line.substring(colon + 2);
            }
        }
        for (String sentence : splitSentences(body)) {
            subtitleQueue.add(new String[]{speaker, sentence});
        }
        // Never bury fresh feedback: keep only the latest sentences.
        while (subtitleQueue.size() > 6) subtitleQueue.poll();
        if (showNow && !stageBusy) advanceSubtitle();
        updateStageHint();
    }

    private List<String> splitSentences(String body) {
        List<String> out = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            current.append(c);
            if ((c == '.' || c == '!' || c == '?' || c == '…')
                    && i + 1 < body.length() && body.charAt(i + 1) == ' ') {
                out.add(current.toString().trim());
                current.setLength(0);
                i++; // skip the space
            }
        }
        if (current.toString().trim().length() > 0) out.add(current.toString().trim());
        if (out.isEmpty()) out.add(body);
        return out;
    }

    private void advanceSubtitle() {
        String[] next = subtitleQueue.poll();
        if (next == null) {
            stageBusy = false;
            speakerView.setText(game.npcName.isEmpty() ? "Brumo" : game.npcName);
            subtitleView.setText(game.finished
                ? "Durchlauf beendet, Spetzl. New Run, neue Assets?"
                : "combat".equals(game.encounter)
                    ? (game.enemyHp > 0 && !game.enemyNeutral
                        ? "Was tust du, Spetzl? Angriff, reden, verhandeln – alles geht."
                        : "Weg frei. Weiter, oder erst Loot checken?")
                    : game.encounterResolved
                        ? "Dialog beendet. Weiter geht es, wenn du bereit bist."
                        : "Sprich mit ihnen, entscheide dich – oder beende den Dialog.");
        } else {
            stageBusy = true;
            speakerView.setText(next[0]);
            subtitleView.setText(next[1]);
        }
        updateStageHint();
    }

    private void updateStageHint() {
        if (stageHint == null) return;
        stageHint.setText(subtitleQueue.isEmpty()
            ? "Lange drücken: Verlauf"
            : "Tippen für nächsten Satz ▶ (" + subtitleQueue.size() + " übrig)");
    }

    private void showHistory() {
        TextView view = text(String.join("\n\n", game.log), 15, Color.WHITE);
        view.setPadding(dp(20), dp(16), dp(20), dp(16));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(view);
        new AlertDialog.Builder(this)
            .setTitle("Verlauf")
            .setView(scroll)
            .setPositiveButton("Schließen", null)
            .show();
    }

    // --- inventory window: really opens ---
    private void showInventory() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(4));
        TextView view = text(game.inventoryText(), 15, Color.WHITE);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(view);
        form.addView(scroll, new LinearLayout.LayoutParams(-1, dp(260)));
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("🎒 Inventory & Loot")
            .setView(form)
            .setPositiveButton("Schließen", null)
            .create();
        LinearLayout buttons = row();
        buttons.addView(actionButton("Beste Ausrüstung", true,
            v -> { append(game.equipBest()); view.setText(game.inventoryText()); afterTurn(); }));
        buttons.addView(actionButton("Sell Plunder", true,
            v -> { append(game.sellLoot()); view.setText(game.inventoryText()); afterTurn(); }));
        form.addView(buttons);
        LinearLayout buttons2 = row();
        buttons2.addView(actionButton("Heiltrank", true,
            v -> { append(game.usePotion()); view.setText(game.inventoryText()); afterTurn(); }));
        buttons2.addView(actionButton("Manatrank", true,
            v -> { append(game.useManaPotion()); view.setText(game.inventoryText()); afterTurn(); }));
        form.addView(buttons2);
        LinearLayout buttons3 = row();
        buttons3.addView(actionButton("📜 Learn All Scrolls", true,
            v -> { append(game.learnAllScrolls()); view.setText(game.inventoryText()); afterTurn(); }));
        buttons3.addView(actionButton("📜 Kampfrollen ▾", true,
            v -> showCombatScrollDropdown(view)));
        form.addView(buttons3);
        LinearLayout buttons4 = row();
        buttons4.addView(actionButton("📜 Fertigkeiten", true,
            v -> view.setText(game.skillsText())));
        buttons4.addView(actionButton("🎒 Inventory-Text", true,
            v -> view.setText(game.inventoryText())));
        form.addView(buttons4);
        LinearLayout buttons5 = row();
        buttons5.addView(actionButton("✨ Revive Scroll", true,
            v -> { append(game.useReviveScroll()); view.setText(game.inventoryText()); afterTurn(); }));
        form.addView(buttons5);
        dialog.show();
    }

    /** Dropdown of bought/looted combat scrolls from the inventory. */
    private void showCombatScrollDropdown(TextView inventoryView) {
        java.util.List<String> scrolls = game.combatScrolls();
        if (scrolls.isEmpty()) {
            new AlertDialog.Builder(this)
                .setTitle("📜 Kampfrollen")
                .setMessage("Keine Kampfrollen im Inventar. Gegner droppen sie, "
                    + "Mira verkauft sie für 50 Gold.")
                .setPositiveButton("Verstanden", null)
                .show();
            return;
        }
        String[] labels = new String[scrolls.size()];
        for (int i = 0; i < scrolls.size(); i++)
            labels[i] = "📜 " + scrolls.get(i) + " – "
                + GameState.combatScrollDesc(scrolls.get(i));
        new AlertDialog.Builder(this)
            .setTitle("Kampfrolle wählen")
            .setItems(labels, (d, which) -> {
                append(game.useCombatScroll(scrolls.get(which)));
                if ("combat".equals(game.encounter) && game.enemiesAlive() == 0
                        && !game.lootClaimed) {
                    append(game.enemyTurn());
                    showLootOverview();
                }
                if (inventoryView != null)
                    inventoryView.setText(game.inventoryText());
                afterTurn();
            })
            .setNegativeButton("Abbrechen", null)
            .show();
    }

    /** After every fight: overview of the looted items. */
    private void showLootOverview() {
        if (game.lastLoot == null || game.lastLoot.isEmpty()) return;
        new AlertDialog.Builder(this)
            .setTitle("🎒 Loot-Übersicht")
            .setMessage(game.lastLoot
                + "\n\nPlunder im Inventar verkaufen, beste Ausrüstung anlegen, "
                + "Rollen lernen – alles im Inventar-Fenster.")
            .setPositiveButton("Inventar öffnen", (d, w) -> showInventory())
            .setNegativeButton("Weiter", null)
            .show();
    }

    // --- contextual actions ---
    private void rebuildActions() {
        actionArea.removeAllViews();
        if (game.finished) {
            actionArea.addView(actionRow(
                actionButton("New Run", true, v -> newGame()),
                actionButton("🎒 Inventory", true, v -> showInventory())));
            return;
        }
        if ("combat".equals(game.encounter)) {
            boolean fighting = game.enemiesAlive() > 0 && !game.enemyNeutral;
            if (fighting) {
                actionArea.addView(actionRow(
                    actionButton("🎒 Inventory", true, v -> showInventory()),
                    actionButton("Next ▶ (erst Gegner klären)", false, null)));
            } else {
                actionArea.addView(actionRow(
                    actionButton("Next ▶", true,
                        v -> goNextRoom()),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                actionArea.addView(actionRow(
                    actionButton("🎒 Potions in Inventory", true, v -> showInventory()),
                    actionButton("New Run", true, v -> newGame())));
            }
            return;
        }
        if (game.encounterResolved) {
            actionArea.addView(actionRow(
                actionButton("Next ▶", true,
                    v -> goNextRoom()),
                actionButton("🎒 Inventory", true, v -> showInventory())));
            actionArea.addView(actionRow(
                actionButton("🔥 Group Dialogue", true, v -> groupDialogue()),
                actionButton("🗺 Quest: " + game.questText, true,
                    v -> append("Quest: " + game.questText + " · Boss: "
                        + game.bossName + " · Area: " + game.areaName
                        + " · Party fate: " + game.partyQuest))));
            return;
        }
        switch (game.encounter) {
            case "crossroads":
                actionArea.addView(actionRow(
                    actionButton("← Left: Fight", true,
                        v -> { append(game.encounterAction("links")); afterTurn(); }),
                    actionButton("Right: Rest →", true,
                        v -> { append(game.encounterAction("rechts")); afterTurn(); })));
                actionArea.addView(actionRow(
                    actionButton("↑ Straight: Secret", true,
                        v -> { append(game.encounterAction("geradeaus")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                break;
            case "trader":
                actionArea.addView(actionRow(
                    actionButton("🧪 Heal Potion · 15 Gold", true,
                        v -> { append(game.encounterAction("heiltrank")); afterTurn(); }),
                    actionButton("🔮 Mana Potion · 12 Gold", true,
                        v -> { append(game.encounterAction("manatrank")); afterTurn(); })));
                actionArea.addView(actionRow(
                    actionButton("📜 Skill Scroll · 80 Gold", true,
                        v -> { append(game.encounterAction("rolle")); afterTurn(); }),
                    actionButton("🎲 Item · 60 Gold", true,
                        v -> { append(game.encounterAction("item")); afterTurn(); })));
                actionArea.addView(actionRow(
                    actionButton("Sell Plunder", true,
                        v -> { append(game.encounterAction("verkaufen")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                for (int i = 0; i < game.traderStock.size(); i++) {
                    final int idx = i;
                    String item = game.traderStock.get(i);
                    int price = 40 + GameState.itemPower(item) * 15;
                    actionArea.addView(actionRow(
                        actionButton("🛒 Stock " + (idx + 1) + ": "
                            + GameState.itemText(item) + " · " + price + " Gold", true,
                            v -> { append(game.encounterAction("sortiment" + (idx + 1))); afterTurn(); }),
                        actionButton("🎒 Inventory", true, v -> showInventory())));
                }
                actionArea.addView(actionRow(
                    actionButton("🤝 Hire Companion · " + game.hireCost() + " Gold", true,
                        v -> { append(game.encounterAction("anheuern")); afterTurn(); }),
                    actionButton("📜 Combat Scroll · 50 Gold", true,
                        v -> { append(game.encounterAction("kampfrolle")); afterTurn(); })));
                actionArea.addView(actionRow(
                    actionButton("End Dialogue", true,
                        v -> { append(game.encounterAction("gehen")); afterTurn(); }),
                    actionButton("📜 Learn All Scrolls", true,
                        v -> { append(game.learnAllScrolls()); afterTurn(); })));
                break;
            case "shrine":
                actionArea.addView(actionRow(
                    actionButton("🙏 Shrine: Pray", true,
                        v -> { append(game.encounterAction("beten")); afterTurn(); }),
                    actionButton("Sacrifice · 20 Gold", true,
                        v -> { append(game.encounterAction("opfern")); afterTurn(); })));
                actionArea.addView(actionRow(
                    actionButton("End Dialogue", true,
                        v -> { append(game.encounterAction("gehen")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                break;
            default: // wanderer
                actionArea.addView(actionRow(
                    actionButton("🔥 Hear Story", true,
                        v -> { append(game.encounterAction("geschichte")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                for (int i = 0; i < game.traderStock.size(); i++) {
                    final int idx = i;
                    String item = game.traderStock.get(i);
                    int price = 40 + GameState.itemPower(item) * 15;
                    actionArea.addView(actionRow(
                        actionButton("🛒 Stock " + (idx + 1) + ": "
                            + GameState.itemText(item) + " · " + price + " Gold", true,
                            v -> { append(game.encounterAction("sortiment" + (idx + 1))); afterTurn(); }),
                        actionButton("🎒 Inventory", true, v -> showInventory())));
                }
                actionArea.addView(actionRow(
                    actionButton("🤝 Hire Companion · " + game.hireCost() + " Gold", true,
                        v -> { append(game.encounterAction("anheuern")); afterTurn(); }),
                    actionButton("End Dialogue", true,
                        v -> { append(game.encounterAction("gehen")); afterTurn(); })));
                break;
        }
    }

    private LinearLayout actionRow(Button a, Button b) {
        LinearLayout r = row();
        r.addView(a);
        r.addView(b);
        return r;
    }

    private void newGame() {
        game = new GameState(System.currentTimeMillis());
        subtitleQueue.clear();
        stageBusy = false;
        for (String line : game.log) enqueue(line, false);
        advanceSubtitle();
        afterTurn();
        generateDungeon();
    }

    /** One waiting moment: the LLM writes the whole 10-room dungeon. */
    private void generateDungeon() {
        if (!llm.isConfigured()) {
            append("Gamemaster offline: local tables write this dungeon.");
            return;
        }
        append("🧠 Gamemaster is generating your 10-room dungeon: story, dialogues, enemies, quests and secrets …");
        llm.generateDungeonAsync(stateSummary(), new LlmProvider.Callback() {
            @Override public void onReply(String r, String reply) {
                runOnUiThread(() -> {
                    try {
                        int a = reply.indexOf('{');
                        int b = reply.lastIndexOf('}');
                        if (a >= 0 && b > a) {
                            org.json.JSONObject data =
                                new org.json.JSONObject(reply.substring(a, b + 1));
                            append(game.applyDungeonScript(data));
                            String line = game.scriptLineForRoom();
                            if (!line.isEmpty()) append(line);
                        }
                    } catch (Exception ignored) { }
                    afterTurn();
                });
            }
            @Override public void onError(String r, String error) {
                runOnUiThread(() -> {
                    append("Gamemaster: local tables write this dungeon.");
                    afterTurn();
                });
            }
        });
    }

    private void rebuildSkills() {
        if (skillBar == null) return;
        skillBar.removeAllViews();
        for (String id : game.skills) {
            // Potions live in the inventory only, not in the skill bar.
            if (id.equals("heiltrank") || id.equals("manatrank")) continue;
            int idx = GameState.skillIndex(id);
            int cd = game.skillCooldown(id);
            int mana = GameState.SKILL_MANA[idx];
            boolean combatOnly = !id.equals("heiltrank") && !id.equals("manatrank")
                && !id.equals("brumo_heil") && !id.equals("honigregen")
                && !id.equals("baerensegen") && !id.equals("verteidigen");
            boolean enabled = !game.finished && cd == 0 && mana <= game.playerMana
                && (!combatOnly || "combat".equals(game.encounter));
            String label = GameState.SKILL_ICONS[idx] + " " + GameState.SKILL_NAMES[idx]
                + " Lv" + game.skillLevel(id)
                + (mana > 0 ? " · " + mana + " Mana" : "")
                + (cd > 0 ? " · ⏳ " + cd + (cd == 1 ? " round" : " rounds") : "");
            Button chip = smallButton(label, v -> useSkillFlow(id));
            chip.setEnabled(enabled);
            chip.setAlpha(enabled ? 1f : 0.45f);
            chip.setMinHeight(dp(52));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMargins(dp(4), dp(4), dp(4), dp(4));
            chip.setLayoutParams(p);
            chip.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this)
                    .setTitle(GameState.SKILL_ICONS[idx] + " " + GameState.SKILL_NAMES[idx]
                        + " Lv" + game.skillLevel(id))
                    .setMessage(GameState.SKILL_DESC[idx]
                        + "\nMana: " + mana + " · Cooldown: " + GameState.SKILL_CD[idx]
                        + " Züge\nNeue Fertigkeiten droppen als 📜 Fertigkeitsrollen "
                        + "von Gegnern; doppelte Rollen erhöhen das Level.")
                    .setPositiveButton("Verstanden", null)
                    .show();
                return true;
            });
            skillBar.addView(chip);
        }
        // After the skills: combat scrolls as consumable chips.
        java.util.Map<String, Integer> scrollCounts = new java.util.LinkedHashMap<>();
        for (String name : game.combatScrolls())
            scrollCounts.put(name, scrollCounts.getOrDefault(name, 0) + 1);
        for (java.util.Map.Entry<String, Integer> e : scrollCounts.entrySet()) {
            String name = e.getKey();
            Button chip = smallButton("📜 " + name + " ×" + e.getValue(),
                v -> useCombatScrollFlow(name));
            chip.setMinHeight(dp(52));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMargins(dp(4), dp(4), dp(4), dp(4));
            chip.setLayoutParams(p);
            chip.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this)
                    .setTitle("📜 Kampfrolle: " + name)
                    .setMessage(GameState.combatScrollDesc(name)
                        + "\nVerbraucht sich beim Benutzen. Dropppt von Gegnern, "
                        + "Mira verkauft sie für 50 Gold.")
                    .setPositiveButton("Verstanden", null)
                    .show();
                return true;
            });
            skillBar.addView(chip);
        }
    }

    private void useCombatScrollFlow(String name) {
        boolean wasFighting = "combat".equals(game.encounter)
            && game.enemiesAlive() > 0 && !game.enemyNeutral;
        throwPendingLine("Kampfrolle " + name);
        append(game.useCombatScroll(name));
        if (wasFighting && !game.finished) {
            if (game.enemiesAlive() > 0) {
                append(game.companionTurn());
                append(game.enemyTurn());
            } else {
                append(game.enemyTurn());
                showLootOverview();
            }
        }
        afterTurn();
    }

    /** Skill consumes the turn; Brumo and the enemy answer in combat. */
    private void useSkillFlow(String id) {
        if (game.playerDown > 0) {
            append("Brumo: Du bist gefallen, Spetzl – " + game.playerDown
                + " rounds, oder ein Betschrein. Die Gruppe kämpft weiter!");
            append(game.companionTurn());
            if (game.enemiesAlive() > 0) append(game.enemyTurn());
            else { append(game.enemyTurn()); showLootOverview(); }
            afterTurn();
            return;
        }
        boolean wasFighting = "combat".equals(game.encounter)
            && game.enemiesAlive() > 0 && !game.enemyNeutral;
        throwPendingLine(GameState.SKILL_NAMES[GameState.skillIndex(id)]);
        append(game.useSkill(id));
        if (game.enemyHp <= 0) append(game.promoteEnemy());
        boolean freeAction = id.equals("brumo_heil");
        if (wasFighting && !freeAction && !game.finished) {
            if (game.enemiesAlive() > 0 && !game.enemyNeutral) {
                append(game.companionTurn());
                append(game.enemyTurn());
            } else if (game.enemiesAlive() == 0) {
                append(game.enemyTurn()); // claims loot incl. scrolls
                showLootOverview();
            }
        }
        afterTurn();
    }

    private void combatTurn() {
        append(game.playerAttack());
        append(game.companionTurn());
        append(game.enemyTurn());
        afterTurn();
    }

    /** Dialogue never carries numbers: damage/HP come from skills only. */
    private static String sanitizeDialogue(String reply) {
        return reply.replaceAll("\\d+", "…").trim();
    }

    private void afterTurn() {
        updateStatus();
    }

    private void goNextRoom() {
        int chapterBefore = game.chapter;
        append(game.nextRoom());
        if (game.chapter > chapterBefore) showLootOverview();
        if (game.chapter > chapterBefore && llm.isConfigured()) {
            append("Gamemaster: generating the next 10-room dungeon …");
            generateDungeon();
            llm.gamemasterChapterAsync(stateSummary()
                + ", Gruppenstärke " + game.partyPower()
                + ", Schwierigkeit " + game.difficulty(),
                new LlmProvider.Callback() {
                    @Override public void onReply(String r, String reply) {
                        runOnUiThread(() -> {
                            try {
                                int a = reply.indexOf('{');
                                int b = reply.lastIndexOf('}');
                                if (a >= 0 && b > a) {
                                    org.json.JSONObject data =
                                        new org.json.JSONObject(reply.substring(a, b + 1));
                                    append(game.applyGamemasterChapter(data));
                                }
                            } catch (Exception ignored) { }
                            afterTurn();
                        });
                    }
                    @Override public void onError(String r, String error) {
                        runOnUiThread(() -> {
                            append("Spielmeister: Lokale Tabellen übernehmen das Kapitel.");
                            afterTurn();
                        });
                    }
                });
        }
        // An NPC may start the dialogue: the enemy taunts first.
        String script = game.scriptLineForRoom();
        if (!script.isEmpty()) append(script);
        if ("combat".equals(game.encounter) && game.enemiesAlive() > 0 && !game.enemyNeutral) {
            append(game.enemyDisplayName + ": " + enemyTaunt());
        }
        afterTurn();
    }

    private String enemyTaunt() {
        switch (game.enemyName) {
            case "Goblin": return "Glänzt da was in deiner Tasche? Her damit!";
            case "Skelett": return "Deine Knochen gehören bald zu meinen.";
            case "Höhlenspinne": return "Zisch… frisches Futter im Netz.";
            case "Kultist": return "Der Abgrund hat dich schon gesehen.";
            case "Ork": return "Kleiner Held. Großer Fehler.";
            case "Steingolem": return "STEIN. BLEIBT. STEIN.";
            default: return "Du kommst hier nicht vorbei.";
        }
    }

    private void sendInput() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        String command = game.parseCommand(text);
        if (command != null) {
            append("Du: " + text);
            append(command);
            afterTurn();
            return;
        }
        boolean fighting = "combat".equals(game.encounter)
            && game.enemiesAlive() > 0 && !game.enemyNeutral;
        if (fighting) {
            // Prompt works on the hero's turn: write the line, then throw
            // it with the skill. The dialogue AI realigns to it.
            pendingLine = text;
            append("Du (Satz bereit): \u201e" + text
                + "\u201c – jetzt Skill drücken, dann fliegt er!");
            afterTurn();
            return;
        }
        append("Du: " + text);
        talkToNpc(text);
    }

    /** Throw the pending battle line with the skill, enemy reacts. */
    private void throwPendingLine(String skillName) {
        if (pendingLine.isEmpty()) return;
        String line = pendingLine;
        pendingLine = "";
        int combo = game.promptComboScore(line);
        game.chargeDemon(combo);
        append("😈 " + GameState.comboTier(combo) + " COMBO +" + combo
            + " demon power (" + game.demonCharge + "/100) – You shout: \u201e" + line + "\u201c");
        if (game.enemiesAlive() > 0 && llm.isConfigured()) {
            String role = game.enemyName;
            llm.chatAsync(role, stateSummary(),
                "Der Held rief gerade: \u201e" + line + "\u201c und nutzte "
                + skillName + ". Reagiere kurz und persönlich darauf.",
                new LlmProvider.Callback() {
                    @Override public void onReply(String r, String reply) {
                        runOnUiThread(() -> {
                            append(game.enemyDisplayName + ": "
                                + sanitizeDialogue(reply));
                            afterTurn();
                        });
                    }
                    @Override public void onError(String r, String error) { }
                });
        }
    }

    /** Campfire dialogue between fights: the party talks, fates collide. */
    private void groupDialogue() {
        append("🔥 Campfire: the hero party talks between fights.");
        if (!llm.isConfigured()) {
            append("Brumo: No LLM, Spetzl. But I still guard your honey.");
            afterTurn(); return;
        }
        llm.chatAsync("Brumo", stateSummary(),
            "Campfire dialogue between fights. Speak as Brumo and let the "
            + "companions argue about their fates: revenge, murder, honor, "
            + "caste and the legendary quest. English, short, no numbers.",
            new LlmProvider.Callback() {
                @Override public void onReply(String r, String reply) {
                    runOnUiThread(() -> {
                        append("Party: " + sanitizeDialogue(reply));
                        afterTurn();
                    });
                }
                @Override public void onError(String r, String error) {
                    runOnUiThread(() -> append("Brumo: The fire crackles. The demon listens."));
                }
            });
        afterTurn();
    }

    private void loadLlmConfig() {
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        String endpoint = prefs.getString("llm_endpoint", "https://api.ailinux.me/v1/client/chat");
        String model = prefs.getString("llm_model", "mistral/ministral-3b-latest");
        String key = prefs.getString("llm_key", "");
        if (endpoint.contains("integrate.api.nvidia.com") && key.isEmpty()) {
            endpoint = "https://api.ailinux.me/v1/client/chat";
            model = "mistral/ministral-3b-latest";
        }
        llm = new LlmProvider(endpoint, model, key);
    }

    private void showLlmSettings() {
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(12), dp(24), 0);
        EditText endpoint = settingField(form, "Endpunkt (OpenAI-kompatibel)",
            prefs.getString("llm_endpoint", "https://api.ailinux.me/v1/client/chat"));
        EditText model = settingField(form, "Modell (schnell für Dialog)",
            prefs.getString("llm_model", "mistral/ministral-3b-latest"));
        EditText key = settingField(form, "API-Key (bleibt nur auf dem Handy)",
            prefs.getString("llm_key", ""));
        new AlertDialog.Builder(this)
            .setTitle("LLM für Brumo & NPCs")
            .setMessage("Aktuell: " + llm.statusText()
                + "\nStandard: TriForce-Client-Chat, Guest-Tier, Key bleibt auf dem Server.")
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
                    : "Brumo: Noch kein LLM konfiguriert.");
                afterTurn();
            })
            .setNegativeButton("Abbrechen", null)
            .show();
    }

    private EditText settingField(LinearLayout form, String hint, String value) {
        form.addView(text(hint, 13, Color.WHITE));
        EditText field = new EditText(this);
        field.setText(value);
        field.setSingleLine(true);
        form.addView(field);
        return field;
    }

    private String stateSummary() {
        return "Ebene " + game.depth + " (" + game.theme() + "), Raum " + (game.room + 1)
            + "/5 " + GameState.ROOM_NAMES[game.room]
            + ", Begegnung " + game.encounter
            + (game.npcName.isEmpty() ? "" : " mit " + game.npcName)
            + ", Spieler HP " + game.playerHp + "/" + game.playerMaxHp
            + ", Brumo HP " + game.companionHp + "/" + game.companionMaxHp
            + " Mana " + game.companionMana
            + ", " + game.chapterTitle + ", Ziel: " + game.chapterGoal
            + ", Gruppe: " + game.partyText()
            + ", Gegnergruppe: " + game.enemyGroupText()
            + ", Gold " + game.gold + ", Ruf " + game.reputation
            + ", Ausrüstung Waffe " + GameState.itemText(game.weaponItem)
            + ", Rüstung " + GameState.itemText(game.armorItem)
            + ", Amulett " + GameState.itemText(game.amuletItem)
            + ", Inventar " + game.inventory + ", " + game.skillsText()
            + ", Zug " + game.turn
            + ". Loot, Gold und Werte entscheidet die Zustandsmaschine; "
            + "beschreibe Loot dramatisch, erfinde aber keine Werte.";
    }

    /** Free speech goes to the NPC addressed; commands stay in code. */
    private void talkToNpc(String text) {
        String role = GameState.addressee(text, game.enemyDisplayName, game.npcName);
        if (role.isEmpty()) {
            for (String c : game.companions) {
                String name = c.split("\\|", -1)[0];
                if (text.toLowerCase().contains(name.toLowerCase())) role = name;
            }
        }
        if (role.isEmpty() && !"combat".equals(game.encounter)) {
            role = "Brumo"; // outside combat: group dialogue anytime
        }
        if (role.isEmpty()) {
            // Dialogue only by name or when an NPC starts it.
            String who = "Brumo" + (game.npcName.isEmpty() ? "" : ", " + game.npcName)
                + ("combat".equals(game.encounter) ? " oder " + game.enemyDisplayName : "");
            append("Brumo: Sprich jemanden beim Namen an, Spetzl: " + who + ".");
            afterTurn();
            return;
        }
        if (!llm.isConfigured()) {
            append(provider.fastReply(role, text));
            afterTurn();
            return;
        }
        append(role + ": …");
        afterTurn();
        llm.chatAsync(role, stateSummary(), text, new LlmProvider.Callback() {
            @Override public void onReply(String r, String reply) {
                runOnUiThread(() -> { append(r + ": " + sanitizeDialogue(reply)); afterTurn(); });
            }
            @Override public void onError(String r, String error) {
                runOnUiThread(() -> {
                    append(r + ": (LLM-Fehler: " + error + ") Ich bleibe trotzdem da.");
                    afterTurn();
                });
            }
        });
    }

    private static int hpColor(int pct) {
        if (pct > 60) return Color.rgb(46, 190, 90);
        if (pct > 30) return Color.rgb(230, 160, 30);
        return Color.rgb(220, 60, 60);
    }

    private int countItem(String name) {
        int n = 0;
        for (String item : game.inventory) if (item.equals(name)) n++;
        return n;
    }

    private void updateStatus() {
        sceneView.setScene((game.depth - 1) % GameState.THEMES.length, game.encounter, game.chapter);
        statusLine.setText(game.chapterTitle + " · Räume " + game.roomsCompleted
            + " (" + (game.roomsCompleted % 10) + "/10)"
            + "\nEbene " + game.depth + " " + game.theme()
            + " · Raum " + (game.room + 1) + "/5 " + GameState.ROOM_NAMES[game.room]
            + " · 🪙 " + game.gold + " · Ruf " + game.reputation
            + " · Siege " + game.kills
            + (llm.isConfigured() ? " · LLM bereit" : " · LLM offline")
            + (game.finished ? " · [beendet]" : ""));

        int pPct = GameState.percent(game.playerHp, game.playerMaxHp);
        playerLabel.setText("Du · " + GameState.condition(game.playerHp, game.playerMaxHp)
            + " · HP " + game.playerHp + "/" + game.playerMaxHp
            + " · Mana " + game.playerMana + "/" + game.playerMaxMana
            + " · RK " + game.playerAc());
        playerHpBar.setProgress(pPct);
        playerHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(pPct)));

        int cPct = GameState.percent(game.companionHp, game.companionMaxHp);
        companionLabel.setText("🐻 Gruppe " + game.partySize() + "/5 · " + game.partyText()
            + " · Heilzauber " + (game.healCooldown > 0 ? "lädt " + game.healCooldown : "bereit")
            + (game.partyBuffTurns > 0 ? " · Bärenmut " + game.partyBuffTurns : ""));
        companionHpBar.setProgress(cPct);
        companionHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(cPct)));

        if ("combat".equals(game.encounter)) {
            int ePct = GameState.percent(game.enemyHp, game.enemyMaxHp);
            enemyLabel.setText("⚔ Gegnergruppe " + game.enemiesAlive() + "/5 · "
                + game.enemyGroupText()
                + " · RK " + game.enemyAc() + " · Schaden " + game.enemyDamageRange()
                + (game.enemyNeutral ? " · FRIEDLICH" : game.enemyAngry ? " · WÜTEND +2" : ""));
            enemyHpBar.setVisibility(View.VISIBLE);
            enemyHpBar.setProgress(ePct);
            enemyHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(ePct)));
        } else {
            enemyHpBar.setVisibility(View.GONE);
            enemyLabel.setText(encounterTitle());
        }
        if (input != null) input.setHint(
            "combat".equals(game.encounter) && game.enemiesAlive() > 0
                ? "Dein Zug: Satz schreiben, Senden, dann Skill drücken …"
                : "Sprich mit deiner Gruppe oder NPCs beim Namen …");
        if (combatLogView != null) {
            boolean fighting = "combat".equals(game.encounter);
            combatLogView.setVisibility(fighting ? View.VISIBLE : View.GONE);
            if (fighting) {
                StringBuilder lb = new StringBuilder("⚔ Combat / Loot Log\n");
                int from = Math.max(0, game.log.size() - 8);
                for (int i = from; i < game.log.size(); i++)
                    lb.append("· ").append(game.log.get(i)).append("\n");
                lb.append("🧪 Heal ").append(countItem("Heiltrank"))
                  .append(" · 🔮 Mana ").append(countItem("Manatrank"))
                  .append(" · ✨ Revive ").append(countItem("Wiederbelebungsrolle"))
                  .append(" · 😈 Demon ").append(game.demonCharge).append("/100")
                  .append(game.demonFormTurns > 0 ? " FORM " + game.demonFormTurns : "");
                combatLogView.setText(lb.toString());
            }
        }
        rebuildSkills();
        rebuildActions();
        updateStageHint();
    }

    private String encounterTitle() {
        switch (game.encounter) {
            case "crossroads": return "🧭 Wegkreuzung – links Kampf, rechts Ruhe, geradeaus Geheimnis";
            case "trader": return "🛒 Mira die Händlerin – kaufen, verkaufen, reden";
            case "shrine": return "🕯 Schrein – Luma wartet";
            case "wanderer": return "🔥 Jorin der Wanderer – Geschichten am Feuer";
            default: return "";
        }
    }

    /**
     * Scene underlay drawn in code: gradient sky by theme, mood tint by
     * encounter, moon, stars, ruin silhouettes and torch glow. Placeholder
     * until generated scene images land; layout never depends on it.
     */
    static class SceneView extends View {
        private int theme = 0;
        private int chapter = 1;
        private String encounter = "combat";
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private static final int[][] SKIES = {
            {Color.rgb(24, 22, 54), Color.rgb(72, 52, 96)},    // Krypta
            {Color.rgb(46, 12, 10), Color.rgb(140, 52, 22)},   // Glut
            {Color.rgb(10, 34, 54), Color.rgb(52, 110, 140)},  // Eis
            {Color.rgb(10, 36, 26), Color.rgb(38, 92, 58)},    // Wald
            {Color.rgb(26, 10, 44), Color.rgb(84, 36, 110)},   // Schatten
        };

        SceneView(Context context) { super(context); }

        void setScene(int theme, String encounter, int chapter) {
            if (this.theme != theme || !this.encounter.equals(encounter)
                    || this.chapter != chapter) {
                this.theme = theme;
                this.encounter = encounter;
                this.chapter = chapter;
                invalidate();
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            // Every chapter repaints the environment: palette rotates.
            int[] sky = SKIES[Math.abs(theme + chapter - 1) % SKIES.length];
            paint.setShader(new LinearGradient(0, 0, 0, h, sky[0], sky[1], Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, paint);
            paint.setShader(null);

            // Stars, deterministic per theme.
            Random rng = new Random(1000 + theme + chapter * 131L);
            paint.setColor(Color.argb(160, 255, 255, 255));
            for (int i = 0; i < 70; i++) {
                canvas.drawCircle(rng.nextFloat() * w, rng.nextFloat() * h * 0.45f,
                    1.5f + rng.nextFloat() * 2f, paint);
            }
            // Moon.
            paint.setColor(Color.argb(230, 245, 240, 214));
            canvas.drawCircle(w * 0.82f, h * 0.12f, w * 0.055f, paint);
            paint.setColor(Color.argb(70, 245, 240, 214));
            canvas.drawCircle(w * 0.82f, h * 0.12f, w * 0.09f, paint);

            // Ruin silhouettes: pillars and a broken arch.
            paint.setColor(Color.argb(190, 8, 9, 16));
            float ground = h * 0.78f;
            float[] pillars = {0.04f, 0.16f, 0.70f, 0.86f};
            float[] heights = {0.34f, 0.46f, 0.40f, 0.28f};
            for (int i = 0; i < pillars.length; i++) {
                float x = w * pillars[i];
                float top = ground - h * heights[i];
                canvas.drawRect(x, top, x + w * 0.055f, ground, paint);
                canvas.drawRect(x - w * 0.012f, top - h * 0.018f,
                    x + w * 0.067f, top, paint);
            }
            Path arch = new Path();
            arch.moveTo(w * 0.16f, ground - h * 0.46f);
            arch.quadTo(w * 0.43f, ground - h * 0.62f, w * 0.70f, ground - h * 0.40f);
            arch.lineTo(w * 0.70f, ground - h * 0.34f);
            arch.quadTo(w * 0.43f, ground - h * 0.54f, w * 0.16f, ground - h * 0.40f);
            arch.close();
            canvas.drawPath(arch, paint);

            // Chapter silhouette variant: arch / crystals / trees / towers.
            int variant = Math.abs(chapter - 1) % 4;
            if (variant == 1) {
                paint.setColor(Color.argb(200, 20, 30, 44));
                for (int i = 0; i < 5; i++) {
                    float x = w * (0.08f + i * 0.2f);
                    Path crystal = new Path();
                    crystal.moveTo(x, ground);
                    crystal.lineTo(x + w * 0.035f, ground - h * (0.16f + (i % 3) * 0.07f));
                    crystal.lineTo(x + w * 0.07f, ground);
                    crystal.close();
                    canvas.drawPath(crystal, paint);
                }
            } else if (variant == 2) {
                paint.setColor(Color.argb(200, 8, 22, 14));
                for (int i = 0; i < 6; i++) {
                    float x = w * (0.05f + i * 0.17f);
                    canvas.drawRect(x, ground - h * 0.22f, x + w * 0.018f, ground, paint);
                    canvas.drawCircle(x + w * 0.009f, ground - h * 0.28f, w * 0.055f, paint);
                }
            } else if (variant == 3) {
                paint.setColor(Color.argb(200, 14, 12, 24));
                for (int i = 0; i < 4; i++) {
                    float x = w * (0.06f + i * 0.26f);
                    float top = ground - h * (0.30f + (i % 2) * 0.12f);
                    canvas.drawRect(x, top, x + w * 0.10f, ground, paint);
                    Path roof = new Path();
                    roof.moveTo(x - w * 0.015f, top);
                    roof.lineTo(x + w * 0.05f, top - h * 0.07f);
                    roof.lineTo(x + w * 0.115f, top);
                    roof.close();
                    canvas.drawPath(roof, paint);
                }
            }

            // Ground.
            paint.setColor(Color.argb(220, 6, 7, 12));
            canvas.drawRect(0, ground, w, h, paint);

            // Torch / mood glow by encounter.
            int glow = "trader".equals(encounter) ? Color.argb(90, 255, 180, 80)
                : "shrine".equals(encounter) ? Color.argb(90, 190, 140, 255)
                : "wanderer".equals(encounter) ? Color.argb(90, 255, 140, 60)
                : "crossroads".equals(encounter) ? Color.argb(80, 255, 210, 140)
                : Color.argb(80, 255, 90, 60);
            paint.setColor(glow);
            canvas.drawCircle(w * 0.10f, ground - h * 0.10f, w * 0.16f, paint);
            canvas.drawCircle(w * 0.90f, ground - h * 0.10f, w * 0.16f, paint);
            paint.setColor(Color.argb(235, 255, 205, 110));
            canvas.drawCircle(w * 0.10f, ground - h * 0.10f, w * 0.018f, paint);
            canvas.drawCircle(w * 0.90f, ground - h * 0.10f, w * 0.018f, paint);

            // Darken for readable panels/text.
            paint.setColor(Color.argb(70, 0, 0, 0));
            canvas.drawRect(0, 0, w, h, paint);
        }
    }
}
