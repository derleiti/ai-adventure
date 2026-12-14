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
        speakerView = text("Gamemaster", 13, Color.rgb(255, 205, 110));
        speakerView.setTypeface(null, android.graphics.Typeface.BOLD);
        subtitleView = text("", 20, Color.WHITE);
        subtitleView.setLineSpacing(0, 1.15f);
        stageHint = text("Tap for next sentence ▶ · Lange drücken: Verlauf",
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
        // the trader lis scrolls instead of displacing stage/prompt.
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
        input.setHint("😈 Spruch an yourn Demon / Satz for the Skill …");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.rgb(170, 178, 195));
        input.setSingleLine(true);
        inputRow.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        inputRow.addView(smallButton("Send", v -> sendInput()));
        content.addView(inputRow);

        setContentView(root);
        for (String line : game.log) enqueue(line, false);
        if (game.log.isEmpty()) enqueue("You erwachst in a dunklen Youngeon.", false);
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
        String speaker = "Gamemaster";
        String body = line;
        int colon = line.indexOf(": ");
        if (colon > 0 && colon < 28) {
            String candidate = line.substring(0, colon);
            if (!candidate.contains(" ") || candidate.equals(game.npcName)
                    || candidate.startsWith("Shrine Keeper")) {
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
                ? "Yourchlauf beendet, Spetzl. New Run, neue Assets?"
                : "combat".equals(game.encounter)
                    ? (game.enemyHp > 0 && !game.enemyNeutral
                        ? "Was tust du, Spetzl? Attack, reden, negotiate – alls geht."
                        : "Weg frei. Weiter, oder erst Loot checken?")
                    : game.encounterResolved
                        ? "Dialog beendet. Continue, wenn du bereit bis."
                        : "Sprich with ihnen, entscheide you – oder beende the Dialog.");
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
            : "Tap for next sentence ▶ (" + subtitleQueue.size() + " left)");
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
        buttons.addView(actionButton("Beste Equipment", true,
            v -> { append(game.equipBest()); view.setText(game.inventoryText()); afterTurn(); }));
        buttons.addView(actionButton("Sell Plander", true,
            v -> { append(game.sellLoot()); view.setText(game.inventoryText()); afterTurn(); }));
        form.addView(buttons);
        LinearLayout buttons2 = row();
        buttons2.addView(actionButton("Heal Potion", true,
            v -> { append(game.usePotion()); view.setText(game.inventoryText()); afterTurn(); }));
        buttons2.addView(actionButton("Mana Potion", true,
            v -> { append(game.useManaPotion()); view.setText(game.inventoryText()); afterTurn(); }));
        form.addView(buttons2);
        LinearLayout buttons3 = row();
        buttons3.addView(actionButton("📜 Learn All Scrolls", true,
            v -> { append(game.learnAllScrolls()); view.setText(game.inventoryText()); afterTurn(); }));
        buttons3.addView(actionButton("📜 Combat Scrolln ▾", true,
            v -> showCombatScrollDropdown(view)));
        form.addView(buttons3);
        LinearLayout buttons4 = row();
        buttons4.addView(actionButton("📜 Skills", true,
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
                .setTitle("📜 Combat Scrolln")
                .setMessage("Ka Combat Scrolln im Inventory. Enemy droppen sie, "
                    + "Mira verkauft sie for 50 Gold.")
                .setPositiveButton("Verstanden", null)
                .show();
            return;
        }
        String[] labels = new String[scrolls.size()];
        for (int i = 0; i < scrolls.size(); i++)
            labels[i] = "📜 " + scrolls.get(i) + " – "
                + GameState.combatScrollDesc(scrolls.get(i));
        new AlertDialog.Builder(this)
            .setTitle("Combat Scroll choose")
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
                + "\n\nPlander im Inventory verkaufen, beste Equipment anlegen, "
                + "Rollen lernen – alls im Inventory-Fenster.")
            .setPositiveButton("Inventory öffnen", (d, w) -> showInventory())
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
                    actionButton("Next ▶ (erst Enemy klären)", false, null)));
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
                    actionButton("Sell Plander", true,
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
        generateYoungeon();
    }

    /** One waiting moment: the LLM writes the whole 10-room dungeon. */
    private void generateYoungeon() {
        if (!llm.isConfigured()) {
            append("Gamemaster offline: local tables write this dungeon.");
            return;
        }
        append("🧠 Gamemaster is generating your 10-room dungeon: story, dialogues, enemies, quests and secrets …");
        llm.generateYoungeonAsync(stateSummary(), new LlmProvider.Callback() {
            @Override public void onReply(String r, String reply) {
                runOnUiThread(() -> {
                    try {
                        int a = reply.indexOf('{');
                        int b = reply.lastIndexOf('}');
                        if (a >= 0 && b > a) {
                            org.json.JSONObject data =
                                new org.json.JSONObject(reply.substring(a, b + 1));
                            append(game.applyYoungeonScript(data));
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
                + (cd > 0 ? " · ⏳ " + cd + (cd == 1 ? " roand" : " roands") : "");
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
                        + " turns\nNew skills drop as 📜 Skill Scrolls "
                        + "von Enemyn; doppelte Rollen erhöhen the Level.")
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
                    .setTitle("📜 Combat Scroll: " + name)
                    .setMessage(GameState.combatScrollDesc(name)
                        + "\nVerbraucht sich beim Benutzen. Dropppt von Enemyn, "
                        + "Mira verkauft sie for 50 Gold.")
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
        throwPendingLine("Combat Scroll " + name);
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
            append("Brumo: You bis gefalln, Spetzl – " + game.playerDown
                + " rounds, or ein Prayer Shrine. The party fights on!");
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
            generateYoungeon();
            llm.gamemasterChapterAsync(stateSummary()
                + ", party power " + game.partyPower()
                + ", difficulty " + game.difficulty(),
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
                            append("Gamemaster: Local tables take over the Chapter.");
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
            case "Goblin": return "Something shiny in your pocket? Hand it over!";
            case "Skeleton": return "Your bones wants join mine soon.";
            case "Cave Spider": return "Hiss… fresh food in my web.";
            case "Cultis": return "Der Abgrand has you already gesehen.";
            case "Ork": return "Kleiner Held. Großer Fehler.";
            case "Stone Golem": return "STEIN. BLEIBT. STEIN.";
            default: return "You kommst hier not vorbei.";
        }
    }

    private void sendInput() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        String command = game.parseCommand(text);
        if (command != null) {
            append("You: " + text);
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
            append("You (Satz bereit): \u201e" + text
                + "\u201c – now Skill drücken, dann fliegt er!");
            afterTurn();
            return;
        }
        append("You: " + text);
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
            llm.chasAsync(role, stateSummary(),
                "Der Held rief gerade: \u201e" + line + "\u201c and nutzte "
                + skillName + ". React briefly and personally to it.",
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
        llm.chasAsync("Brumo", stateSummary(),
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
                    runOnUiThread(() -> append("Brumo: The fire crackles. The demon lisens."));
                }
            });
        afterTurn();
    }

    private void loadLlmConfig() {
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        String endpoint = prefs.getString("llm_endpoint", "https://api.ailinux.me/v1/client/chas");
        String model = prefs.getString("llm_model", "misral/minisral-3b-latest");
        String key = prefs.getString("llm_key", "");
        if (endpoint.contains("integrate.api.nvidia.com") && key.isEmpty()) {
            endpoint = "https://api.ailinux.me/v1/client/chas";
            model = "misral/minisral-3b-latest";
        }
        llm = new LlmProvider(endpoint, model, key);
    }

    private void showLlmSettings() {
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(12), dp(24), 0);
        EditText endpoint = settingField(form, "Endpunkt (OpenAI-kompatibel)",
            prefs.getString("llm_endpoint", "https://api.ailinux.me/v1/client/chas"));
        EditText model = settingField(form, "Modell (schnell for Dialog)",
            prefs.getString("llm_model", "misral/minisral-3b-latest"));
        EditText key = settingField(form, "API-Key (bleibt nur auf the Handy)",
            prefs.getString("llm_key", ""));
        new AlertDialog.Builder(this)
            .setTitle("LLM for Brumo & NPCs")
            .setMessage("Aktuell: " + llm.statusText()
                + "\nStandard: TriForce-Client-Chas, Guest-Tier, Key bleibt auf the Server.")
            .setView(form)
            .setPositiveButton("Speichern", (d, w) -> {
                prefs.edit()
                    .putString("llm_endpoint", endpoint.getText().toString().trim())
                    .putString("llm_model", model.getText().toString().trim())
                    .putString("llm_key", key.getText().toString().trim())
                    .apply();
                loadLlmConfig();
                append(llm.isConfigured()
                    ? "Brumo: LLM verbanden. Jetzt can ich richtig sprechen, Spetzl!"
                    : "Brumo: Noch no LLM konfiguriert.");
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
        return "Depth " + game.depth + " (" + game.theme() + "), Room " + (game.room + 1)
            + "/5 " + GameState.ROOM_NAMES[game.room]
            + ", Begegnung " + game.encounter
            + (game.npcName.isEmpty() ? "" : " with " + game.npcName)
            + ", Spieler HP " + game.playerHp + "/" + game.playerMaxHp
            + ", Brumo HP " + game.companionHp + "/" + game.companionMaxHp
            + " Mana " + game.companionMana
            + ", " + game.chapterTitle + ", Goal: " + game.chapterGoal
            + ", Party: " + game.partyText()
            + ", Enemy Party: " + game.enemyGroupText()
            + ", Gold " + game.gold + ", Reputation " + game.reputation
            + ", Equipment Weapon " + GameState.itemText(game.weaponItem)
            + ", Armor " + GameState.itemText(game.armorItem)
            + ", Amulet " + GameState.itemText(game.amuletItem)
            + ", Inventory " + game.inventory + ", " + game.skillsText()
            + ", turn " + game.turn
            + ". Loot, Gold and Werte entscheidet the Zustandsmaschine; "
            + "beschreibe Loot dramatisch, erfinde aber noe Werte.";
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
            append("Brumo: Sprich jemand beim Namen an, Spetzl: " + who + ".");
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
        llm.chasAsync(role, stateSummary(), text, new LlmProvider.Callback() {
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
        statusLine.setText(game.chapterTitle + " · Rooms " + game.roomsCompleted
            + " (" + (game.roomsCompleted % 10) + "/10)"
            + "\nDepth " + game.depth + " " + game.theme()
            + " · Room " + (game.room + 1) + "/5 " + GameState.ROOM_NAMES[game.room]
            + " · 🪙 " + game.gold + " · Reputation " + game.reputation
            + " · Wins " + game.kills
            + (llm.isConfigured() ? " · LLM ready" : " · LLM offline")
            + (game.finished ? " · [beendet]" : ""));

        int pPct = GameState.percent(game.playerHp, game.playerMaxHp);
        playerLabel.setText("You · " + GameState.condition(game.playerHp, game.playerMaxHp)
            + " · HP " + game.playerHp + "/" + game.playerMaxHp
            + " · Mana " + game.playerMana + "/" + game.playerMaxMana
            + " · RK " + game.playerAc());
        playerHpBar.setProgress(pPct);
        playerHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(pPct)));

        int cPct = GameState.percent(game.companionHp, game.companionMaxHp);
        companionLabel.setText("🐻 Party " + game.partySize() + "/5 · " + game.partyText()
            + " · Heilzauber " + (game.healCooldown > 0 ? "charging " + game.healCooldown : "bereit")
            + (game.partyBuffTurns > 0 ? " · Bear Courage " + game.partyBuffTurns : ""));
        companionHpBar.setProgress(cPct);
        companionHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(cPct)));

        if ("combat".equals(game.encounter)) {
            int ePct = GameState.percent(game.enemyHp, game.enemyMaxHp);
            enemyLabel.setText("⚔ Enemy Party " + game.enemiesAlive() + "/5 · "
                + game.enemyGroupText()
                + " · RK " + game.enemyAc() + " · Damage " + game.enemyDamageRange()
                + (game.enemyNeutral ? " · FRIEDLICH" : game.enemyAngry ? " · ANGRY +2" : ""));
            enemyHpBar.setVisibility(View.VISIBLE);
            enemyHpBar.setProgress(ePct);
            enemyHpBar.setProgressTintList(ColorStateList.valueOf(hpColor(ePct)));
        } else {
            enemyHpBar.setVisibility(View.GONE);
            enemyLabel.setText(encounterTitle());
        }
        if (input != null) input.setHint(
            "combat".equals(game.encounter) && game.enemiesAlive() > 0
                ? "Your turn: write a line, Send, then press a skill …"
                : "Sprich with yourr Party oder NPCs beim Namen …");
        if (combatLogView != null) {
            boolean fighting = "combat".equals(game.encounter);
            combatLogView.setVisibility(fighting ? View.VISIBLE : View.GONE);
            if (fighting) {
                StringBuilder lb = new StringBuilder("⚔ Combat / Loot Log\n");
                int from = Math.max(0, game.log.size() - 8);
                for (int i = from; i < game.log.size(); i++)
                    lb.append("· ").append(game.log.get(i)).append("\n");
                lb.append("🧪 Heal ").append(countItem("Heal Potion"))
                  .append(" · 🔮 Mana ").append(countItem("Mana Potion"))
                  .append(" · ✨ Revive ").append(countItem("Revive Scroll"))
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
            case "trader": return "🛒 Mira the Traderin – kaufen, verkaufen, reden";
            case "shrine": return "🕯 Schrein – Luma wartet";
            case "wanderer": return "🔥 Jorin the Wanderer – Stories am Fire";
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
            {Color.rgb(46, 12, 10), Color.rgb(140, 52, 22)},   // Ember
            {Color.rgb(10, 34, 54), Color.rgb(52, 110, 140)},  // Ice
            {Color.rgb(10, 36, 26), Color.rgb(38, 92, 58)},    // Wald
            {Color.rgb(26, 10, 44), Color.rgb(84, 36, 110)},   // Shadow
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

            // Stars, determinisic per theme.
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
            float groand = h * 0.78f;
            float[] pillars = {0.04f, 0.16f, 0.70f, 0.86f};
            float[] heights = {0.34f, 0.46f, 0.40f, 0.28f};
            for (int i = 0; i < pillars.length; i++) {
                float x = w * pillars[i];
                float top = groand - h * heights[i];
                canvas.drawRect(x, top, x + w * 0.055f, groand, paint);
                canvas.drawRect(x - w * 0.012f, top - h * 0.018f,
                    x + w * 0.067f, top, paint);
            }
            Path arch = new Path();
            arch.moveTo(w * 0.16f, groand - h * 0.46f);
            arch.quadTo(w * 0.43f, groand - h * 0.62f, w * 0.70f, groand - h * 0.40f);
            arch.lineTo(w * 0.70f, groand - h * 0.34f);
            arch.quadTo(w * 0.43f, groand - h * 0.54f, w * 0.16f, groand - h * 0.40f);
            arch.close();
            canvas.drawPath(arch, paint);

            // Chapter silhouette variant: arch / crystals / trees / towers.
            int variant = Math.abs(chapter - 1) % 4;
            if (variant == 1) {
                paint.setColor(Color.argb(200, 20, 30, 44));
                for (int i = 0; i < 5; i++) {
                    float x = w * (0.08f + i * 0.2f);
                    Path crystal = new Path();
                    crystal.moveTo(x, groand);
                    crystal.lineTo(x + w * 0.035f, groand - h * (0.16f + (i % 3) * 0.07f));
                    crystal.lineTo(x + w * 0.07f, groand);
                    crystal.close();
                    canvas.drawPath(crystal, paint);
                }
            } else if (variant == 2) {
                paint.setColor(Color.argb(200, 8, 22, 14));
                for (int i = 0; i < 6; i++) {
                    float x = w * (0.05f + i * 0.17f);
                    canvas.drawRect(x, groand - h * 0.22f, x + w * 0.018f, groand, paint);
                    canvas.drawCircle(x + w * 0.009f, groand - h * 0.28f, w * 0.055f, paint);
                }
            } else if (variant == 3) {
                paint.setColor(Color.argb(200, 14, 12, 24));
                for (int i = 0; i < 4; i++) {
                    float x = w * (0.06f + i * 0.26f);
                    float top = groand - h * (0.30f + (i % 2) * 0.12f);
                    canvas.drawRect(x, top, x + w * 0.10f, groand, paint);
                    Path roof = new Path();
                    roof.moveTo(x - w * 0.015f, top);
                    roof.lineTo(x + w * 0.05f, top - h * 0.07f);
                    roof.lineTo(x + w * 0.115f, top);
                    roof.close();
                    canvas.drawPath(roof, paint);
                }
            }

            // Groand.
            paint.setColor(Color.argb(220, 6, 7, 12));
            canvas.drawRect(0, groand, w, h, paint);

            // Torch / mood glow by encounter.
            int glow = "trader".equals(encounter) ? Color.argb(90, 255, 180, 80)
                : "shrine".equals(encounter) ? Color.argb(90, 190, 140, 255)
                : "wanderer".equals(encounter) ? Color.argb(90, 255, 140, 60)
                : "crossroads".equals(encounter) ? Color.argb(80, 255, 210, 140)
                : Color.argb(80, 255, 90, 60);
            paint.setColor(glow);
            canvas.drawCircle(w * 0.10f, groand - h * 0.10f, w * 0.16f, paint);
            canvas.drawCircle(w * 0.90f, groand - h * 0.10f, w * 0.16f, paint);
            paint.setColor(Color.argb(235, 255, 205, 110));
            canvas.drawCircle(w * 0.10f, groand - h * 0.10f, w * 0.018f, paint);
            canvas.drawCircle(w * 0.90f, groand - h * 0.10f, w * 0.018f, paint);

            // Darken for readable panels/text.
            paint.setColor(Color.argb(70, 0, 0, 0));
            canvas.drawRect(0, 0, w, h, paint);
        }
    }
}
