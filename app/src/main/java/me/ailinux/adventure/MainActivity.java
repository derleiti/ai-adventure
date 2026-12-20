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
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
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
    private SnapshotStore snapshots;
    private GithubUpdater updater;
    private LeaderboardClient leaderboard;
    private String snapshotRun;
    private boolean generatingDungeon;
    private boolean checkpointError;

    private org.json.JSONObject checkpointData() throws Exception {
        org.json.JSONObject data = new org.json.JSONObject(SaveTransfer.export(game));
        data.put("pendingLine",pendingLine);
        data.put("prefetch",prefetchedDungeon == null ? org.json.JSONObject.NULL : prefetchedDungeon);
        data.put("generatingDungeon",generatingDungeon);
        org.json.JSONArray requests = new org.json.JSONArray();
        if (activeDialogue != null && activeDialogue.current()) requests.put(dialogueData(activeDialogue));
        for (DialogueRequest req : dialogueQueue) if (req.current()) requests.put(dialogueData(req));
        data.put("dialogue",requests);
        return data;
    }

    private org.json.JSONObject dialogueData(DialogueRequest req) throws Exception {
        return new org.json.JSONObject().put("role",req.role).put("speaker",req.speaker)
            .put("message",req.message).put("fallback",req.fallback);
    }

    private void checkpoint() {
        try {
            org.json.JSONObject data = checkpointData();
            if (snapshots == null) throw new java.io.IOException("No snapshot store");
            snapshots.save(data);
            checkpointError = false;
        } catch (Exception e) {
            if (!checkpointError) android.widget.Toast.makeText(this,"Snapshot write failed; export your adventure.",android.widget.Toast.LENGTH_LONG).show();
            checkpointError = true;
        }
    }

    private void restoreCheckpoint(org.json.JSONObject data) throws Exception {
        GameState restored = SaveTransfer.parse(data.toString());
        game = restored;
        dialogueQueue.clear(); activeDialogue = null;
        pendingLine = data.optString("pendingLine","");
        prefetchedDungeon = data.optJSONObject("prefetch");
        generatingDungeon = data.optBoolean("generatingDungeon",false);
        prefetching = false;
        org.json.JSONArray requests = data.optJSONArray("dialogue");
        if (requests != null) for (int i=0;i<Math.min(7,requests.length());i++) {
            org.json.JSONObject req = requests.optJSONObject(i);
            if (req != null) dialogueQueue.add(new DialogueRequest(req.optString("role"),req.optString("speaker"),
                req.optString("message"),req.optString("fallback")));
        }
    }

    private void resumeCheckpointWork() {
        if (game.finished) return;
        if (generatingDungeon || game.dungeon == null) {
            generatingDungeon = false;
            generateDungeon();
        }
        drainDialogue();
        maybePrefetchDungeon();
    }

    private void showSnapshots() {
        if (snapshots == null) return;
        final java.util.List<java.io.File> entries = snapshots.list();
        android.app.Dialog dialog = new android.app.Dialog(this,android.R.style.Theme_Material_NoActionBar);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.addView(smallButton("Close snapshots (" + entries.size() + ")",v -> dialog.dismiss()));
        ListView list = new ListView(this);
        list.setAdapter(new BaseAdapter() {
            public int getCount() { return entries.size(); }
            public Object getItem(int i) { return entries.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i,View recycled,ViewGroup parent) {
                TextView label = recycled instanceof TextView ? (TextView)recycled : text("",16,Color.WHITE);
                label.setPadding(dp(16),dp(12),dp(16),dp(12));
                try {
                    org.json.JSONObject g = snapshots.read(entries.get(i)).getJSONObject("game");
                    label.setText("#" + (entries.size()-i) + " · Chapter " + g.optInt("chapter")
                        + " · Room " + g.optInt("roomsCompleted") + " · Turn " + g.optInt("turn")
                        + "\nHP " + g.optInt("playerHp") + " · Gold " + g.optInt("gold")
                        + (g.optBoolean("finished") ? " · Defeated" : "") + "\n"
                        + java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(entries.get(i).lastModified())));
                } catch(Exception e) { label.setText("Unreadable snapshot"); }
                return label;
            }
        });
        list.setOnItemClickListener((parent,view,index,id) -> new AlertDialog.Builder(this)
            .setTitle("Resume this snapshot?").setMessage("Later snapshots will remain available.")
            .setNegativeButton("Cancel",null).setPositiveButton("Resume",(d,w) -> {
                try {
                    checkpoint();
                    restoreCheckpoint(snapshots.read(entries.get(index)));
                    followJournal = true;
                    dialog.dismiss();
                    afterTurn();
                    resumeCheckpointWork();
                } catch(Exception e) {
                    android.widget.Toast.makeText(this,"Cannot restore snapshot",android.widget.Toast.LENGTH_LONG).show();
                }
            }).show());
        layout.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(layout); dialog.show();
        if(dialog.getWindow()!=null) dialog.getWindow().setLayout(-1,-1);
    }

    private static final int EXPORT_SAVE = 710, IMPORT_SAVE = 711;

    private void chooseSaveFile(boolean export) {
        android.content.Intent intent = new android.content.Intent(export
            ? android.content.Intent.ACTION_CREATE_DOCUMENT : android.content.Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
        intent.setType(export ? "application/json" : "*/*");
        if (export) intent.putExtra(android.content.Intent.EXTRA_TITLE, "ai-adventure-save.json");
        startActivityForResult(intent, export ? EXPORT_SAVE : IMPORT_SAVE);
    }

    @Override protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request,result,data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (request == EXPORT_SAVE) {
                try (java.io.OutputStream out = getContentResolver().openOutputStream(data.getData(),"wt")) {
                    if (out == null) throw new java.io.IOException("No output file");
                    out.write(checkpointData().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                new AlertDialog.Builder(this).setMessage("Adventure saved. Keep this file before changing APK signatures.")
                    .setPositiveButton("OK",null).show();
            } else if (request == IMPORT_SAVE) {
                final GameState restored;
                final org.json.JSONObject imported;
                try (java.io.InputStream in = getContentResolver().openInputStream(data.getData())) {
                    imported = SaveTransfer.envelope(SaveTransfer.read(in));
                    restored = SaveTransfer.parse(imported.toString());
                }
                new AlertDialog.Builder(this).setTitle("Restore adventure?")
                    .setMessage("Replace the current run with chapter " + restored.chapter + ", rooms " + restored.roomsCompleted + "?")
                    .setNegativeButton("Cancel",null).setPositiveButton("Restore",(d,w) -> {
                        SharedPreferences prefs = getSharedPreferences("ai-adventure",MODE_PRIVATE);
                        if (!prefs.edit().putString("previous_save",game.toJson()).putString("save",restored.toJson()).commit()) return;
                        try {
                            checkpoint();
                            restoreCheckpoint(imported);
                            followJournal = true;
                            afterTurn();
                            resumeCheckpointWork();
                        } catch(Exception e) {
                            android.widget.Toast.makeText(this,"Cannot restore adventure",android.widget.Toast.LENGTH_LONG).show();
                        }
                    }).show();
            }
        } catch (Exception e) {
            new AlertDialog.Builder(this).setTitle("Save transfer failed")
                .setMessage("The current adventure was not replaced.").setPositiveButton("OK",null).show();
        }
    }
    private final Provider provider = new FallbackProvider();
    private LlmProvider llm;
    private SceneView sceneView;
    private TextView statusLine;
    private TextView playerLabel;
    private TextView companionLabel;
    private TextView enemyLabel;
    private LinearLayout partyHpBar;
    private LinearLayout partyManaBar;
    private LinearLayout enemyHpBar;
    private LinearLayout enemyManaBar;
    private ListView journalView;
    private JournalAdapter journalAdapter;
    private int journalFilter = Journal.ALL;
    private Button mainFilterButton;
    private boolean followJournal = true;
    private Button mainLatestButton, fullLatestButton;
    private ListView fullJournalView;
    private JournalAdapter fullJournalAdapter;
    private boolean followFullJournal = true;
    private TextView supplies;
    private GameAudio audio;
    private LinearLayout actionArea;
    private ShopWindow shopWindow;
    private GameState openedShopRun;
    private int openedShopChapter = -1, openedShopRoom = -1;
    private LinearLayout skillBar;
    private EditText input;
    private String pendingLine = ""; // battle cry, thrown with the skill
    private final java.util.ArrayDeque<DialogueRequest> dialogueQueue = new java.util.ArrayDeque<>();
    private DialogueRequest activeDialogue;

    private final class DialogueRequest {
        final GameState run = game;
        final int chapter = game.chapter, room = game.roomsCompleted, script = game.currentScriptIndex;
        final String role, speaker, message, fallback;
        DialogueRequest(String role, String speaker, String message, String fallback) {
            this.role = role; this.speaker = speaker; this.message = message; this.fallback = fallback;
        }
        boolean current() {
            return game == run && game.chapter == chapter && game.roomsCompleted == room
                && game.currentScriptIndex == script && !game.finished;
        }
    }

    private void requestDialogue(String role, String speaker, String message, String fallback) {
        if (!llm.isConfigured()) {
            append(speaker + ": " + fallback + " (Offline dialogue)", Journal.DIALOGUE);
            return;
        }
        if (dialogueQueue.size() >= 6) {
            append(speaker + ": " + fallback + " (Dialogue queue busy)", Journal.DIALOGUE);
            return;
        }
        dialogueQueue.addLast(new DialogueRequest(role, speaker, Journal.clip(message, 1600), fallback));
        drainDialogue();
    }

    private void drainDialogue() {
        if (activeDialogue != null || isFinishing() || isDestroyed()) return;
        while (!dialogueQueue.isEmpty() && !dialogueQueue.peekFirst().current()) dialogueQueue.removeFirst();
        if (dialogueQueue.isEmpty()) return;
        final DialogueRequest req = dialogueQueue.removeFirst();
        activeDialogue = req;
        llm.chatAsync(req.role, stateSummary(), req.message, new LlmProvider.Callback() {
            @Override public void onReply(String r, String reply) {
                runOnUiThread(() -> completeDialogue(req, sanitizeDialogue(reply), null));
            }
            @Override public void onError(String r, String error) {
                runOnUiThread(() -> completeDialogue(req, req.fallback, error));
            }
        });
    }

    private void completeDialogue(DialogueRequest req, String line, String error) {
        if (activeDialogue != req) return;
        activeDialogue = null;
        if (!isFinishing() && !isDestroyed() && req.current()) {
            append(req.speaker + ": " + (line.isEmpty() ? req.fallback : line)
                + (error != null ? " (Offline dialogue · " + error + ")" : ""), Journal.DIALOGUE);
            afterTurn();
        }
        drainDialogue();
        checkpoint();
    }

    // Prefetch: next dungeon generated from room 8, applied at passage.
    private org.json.JSONObject prefetchedDungeon = null;
    private boolean prefetching = false;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CampWorker.attach();
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        String saved = prefs.getString("save", null);
        game = (saved == null)
            ? new GameState(System.currentTimeMillis())
            : GameState.fromJson(saved);
        audio = new GameAudio(this, prefs);
        leaderboard = new LeaderboardClient(this);
        updater = new GithubUpdater(this, () -> {
            checkpoint();
            if (checkpointError) throw new IllegalStateException("Checkpoint failed");
        });
        loadLlmConfig();
        snapshotRun = prefs.getString("snapshot_run","legacy");
        try {
            snapshots = new SnapshotStore(new java.io.File(getFilesDir(),"snapshots/"+snapshotRun));
            org.json.JSONObject latest = snapshots.latest();
            if (latest != null) restoreCheckpoint(latest);
        } catch(Exception e) { android.widget.Toast.makeText(this,"Snapshot recovery unavailable",android.widget.Toast.LENGTH_LONG).show(); }
        journalFilter = prefs.getInt("journal_filter", Journal.ALL);
        if (journalFilter < 0 || journalFilter > 16) journalFilter = Journal.ALL;

        FrameLayout root = new FrameLayout(this);
        sceneView = new SceneView(this);
        root.addView(sceneView, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(10), dp(6), dp(10), dp(6));
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout top = row();
        for (Button b : new Button[]{
                smallButton("🔥 Camp", v -> showCamp()),
                smallButton("🤖 Auto", v -> showAutopilot()),
                smallButton("Bag", v -> showInventory()),
                smallButton("⚙", v -> showLlmSettings())}) {
            b.setTextSize(12);
            b.setMinWidth(0);
            b.setMinHeight(dp(40));
            b.setPadding(dp(6), 0, dp(6), 0);
            top.addView(b);
        }
        content.addView(top);

        // Only compact status stays pinned; full party and enemy details are scrollable.
        statusLine = text("", 12, Color.rgb(220, 225, 235));
        content.addView(statusLine);
        playerLabel = text("", 12, Color.WHITE);
        partyHpBar = new LinearLayout(this);
        partyHpBar.setOrientation(LinearLayout.HORIZONTAL);
        partyManaBar = new LinearLayout(this);
        partyManaBar.setOrientation(LinearLayout.HORIZONTAL);
        companionLabel = text("", 12, Color.WHITE);
        enemyLabel = text("", 12, Color.WHITE);
        enemyLabel.setMaxLines(2);
        enemyLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        enemyLabel.setOnClickListener(v -> showParty());
        enemyHpBar = new LinearLayout(this);
        enemyHpBar.setOrientation(LinearLayout.HORIZONTAL);
        enemyManaBar = new LinearLayout(this);
        enemyManaBar.setOrientation(LinearLayout.HORIZONTAL);
        content.addView(playerLabel);
        content.addView(partyHpBar);
        content.addView(partyManaBar);
        content.addView(companionLabel);
        content.addView(enemyLabel);
        content.addView(enemyHpBar);
        content.addView(enemyManaBar);

        LinearLayout stage = panel();
        LinearLayout filters = row();
        mainFilterButton = smallButton(journalFilter == Journal.ALL ? "All" : journalFilter == 16 ? "None" : "Filters (" + Integer.bitCount(journalFilter) + ")", v -> chooseJournalFilter((Button) v, false));
        filters.addView(mainFilterButton, new LinearLayout.LayoutParams(0, -2, 1));
        mainLatestButton=smallButton("Latest", v -> jumpJournal(false));
        filters.addView(mainLatestButton);
        filters.addView(smallButton("Full screen", v -> showHistory()));
        stage.addView(filters);
        journalView = new ListView(this);
        journalView.setDividerHeight(dp(1));
        journalView.setTranscriptMode(ListView.TRANSCRIPT_MODE_DISABLED);
        journalAdapter = new JournalAdapter();
        journalView.setAdapter(journalAdapter);
        watchJournalScroll(journalView, false);
        stage.addView(journalView, new LinearLayout.LayoutParams(-1, 0, 1));
        supplies = text("", 12, Color.rgb(190, 220, 190));
        stage.addView(supplies);
        stage.setMinimumHeight(dp(170));
        content.addView(stage, new LinearLayout.LayoutParams(-1, 0, 1));

        // Scrollable unified skill bar: attack is one skill among many.
        TextView skillLabel = text("Smart actions · swipe for skills and scrolls",
            11, Color.rgb(220, 225, 235));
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
                int cap = MeasureSpec.makeMeasureSpec(dp(104),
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
        input.setHint("😈 Line for your demon / throw it with a skill …");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.rgb(170, 178, 195));
        input.setSingleLine(true);
        inputRow.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        inputRow.addView(smallButton("Send", v -> sendInput()));
        content.addView(inputRow);

        setContentView(root);
        if (game.log.isEmpty()) game.recordJournal("You wake in a dark dungeon.", Journal.STORY);
        updateStatus();
        checkpoint();
        resumeCheckpointWork();
        syncCuratedModelOnStartup();
    }

    @Override protected void onResume() {
        super.onResume();
        if (updater != null) updater.checkOnResume(getSharedPreferences("ai-adventure", MODE_PRIVATE));
        if (audio != null) audio.resume(game);
        autopilotHandler.removeCallbacks(autopilotTick);
        if(game.camp.autopilot){
            CampWorker.schedule(this,true);
            autopilotHandler.postDelayed(autopilotTick,game.camp.autopilotTickSeconds*1000L);
        }
    }
    @Override protected void onDestroy() {
        autopilotHandler.removeCallbacks(autopilotTick);
        if (updater != null) updater.close();
        if (leaderboard != null) leaderboard.close();
        if (audio != null) { audio.close(); audio = null; }
        CampWorker.detach();
        super.onDestroy();
    }
    @Override protected void onPause() {
        checkpoint();
        if (audio != null) audio.pause();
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

    /**
     * Segmented bar: fixed 5 equal slots, black dividers, name and
     * HP/MP values inside each clearly separated segment.
     */
    private void rebuildSegmentBar(LinearLayout container,
                                   List<Mechanics.Segment> segments,
                                   boolean mana) {
        container.removeAllViews();
        for (int i = 0; i < 5; i++) {
            Mechanics.Segment seg = i < segments.size() ? segments.get(i) : null;
            if (i > 0) {
                View divider = new View(this);
                divider.setBackgroundColor(Color.BLACK);
                container.addView(divider,
                    new LinearLayout.LayoutParams(dp(2), -1));
            }
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            if (!mana) {
                TextView name = text(seg == null ? "—"
                    : seg.name + (seg.downRounds > 0 ? " (" + seg.downRounds + ")" : ""),
                    10, seg == null ? Color.rgb(110, 115, 130) : Color.WHITE);
                name.setMaxLines(1);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                name.setGravity(Gravity.CENTER);
                column.addView(name);
            }
            LinearLayout track = new LinearLayout(this);
            track.setOrientation(LinearLayout.HORIZONTAL);
            track.setBackgroundColor(Color.rgb(40, 40, 48));
            int pct = seg == null ? 0 : seg.percent();
            View fill = new View(this);
            fill.setBackgroundColor(mana ? Color.rgb(70, 130, 240)
                : hpColor(pct));
            track.addView(fill, new LinearLayout.LayoutParams(
                0, dp(mana ? 6 : 9), Math.max(0, pct)));
            View rest = new View(this);
            track.addView(rest, new LinearLayout.LayoutParams(
                0, dp(mana ? 6 : 9), Math.max(0, 100 - pct)));
            column.addView(track);
            TextView value = text(seg == null ? "empty"
                : (mana ? "MP " : "HP ") + seg.value + "/" + seg.maximum, 9,
                Color.rgb(220, 225, 235));
            value.setGravity(Gravity.CENTER);
            value.setMaxLines(1);
            column.addView(value);
            // Fixed allocation: exactly 5 equal slots, clearly separated.
            container.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private Button smallButton(String label, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setOnClickListener(v -> { if (audio != null) audio.play("click"); if (listener != null) listener.onClick(v); });
        return b;
    }

    private Button actionButton(String label, boolean enabled, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setEnabled(enabled);
        b.setAlpha(enabled ? 1f : 0.45f);
        b.setMinHeight(dp(46));
        b.setOnClickListener(v -> { if (audio != null) audio.play("click"); if (listener != null) listener.onClick(v); });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        p.setMargins(dp(4), dp(4), dp(4), dp(4));
        b.setLayoutParams(p);
        return b;
    }

    // One lossless journal. Rows are recycled, never split or truncated.
    private void append(String line) {
        append(line, Journal.classify(line == null ? "" : line));
    }

    private void appendCombat(String line) { append(line, Journal.withRewards(Journal.COMBAT, line)); }

    private void chooseJournalFilter(Button button, boolean full) {
        String[] names = {"Dialogue", "Combat", "Loot", "Story"};
        int[] kinds = {Journal.DIALOGUE, Journal.COMBAT, Journal.LOOT, Journal.STORY};
        int selected = full && fullJournalAdapter != null ? fullJournalAdapter.requestedFilter : journalFilter;
        boolean[] checked = new boolean[4];
        for (int i = 0; i < 4; i++) checked[i] = selected == Journal.ALL || (selected & kinds[i]) != 0;
        new AlertDialog.Builder(this).setTitle("Journal filters")
            .setMultiChoiceItems(names, checked, (dialog, which, enabled) -> checked[which] = enabled)
            .setNeutralButton("All", (d, w) -> applyJournalFilter(button, full, Journal.ALL))
            .setPositiveButton("Apply", (d, w) -> {
                int mask = 0;
                for (int i = 0; i < 4; i++) if (checked[i]) mask |= kinds[i];
                applyJournalFilter(button, full, mask == 15 ? Journal.ALL : mask == 0 ? 16 : mask);
            }).setNegativeButton("Cancel", null).show();
    }

    private void applyJournalFilter(Button button, boolean full, int mask) {
        button.setText(mask == Journal.ALL ? "All" : mask == 16 ? "None" : "Filters (" + Integer.bitCount(mask) + ")");
        if (full && fullJournalAdapter != null) {
            fullJournalAdapter.requestedFilter = mask;
            followFullJournal = true;
        } else {
            journalFilter = mask;
            followJournal = true;
            getSharedPreferences("ai-adventure", MODE_PRIVATE).edit().putInt("journal_filter", mask).apply();
        }
        refreshJournal();
    }

    private void append(String line, int kind) {
        game.recordJournal(line, kind);
        refreshJournal();
    }

    private final class JournalAdapter extends BaseAdapter {
        private final List<Integer> positions = new ArrayList<>();
        private int indexed = 0;
        private int unread = 0;
        private int filter = -1;
        private int requestedFilter = Journal.ALL;
        private GameState source;

        boolean sync(boolean follow) {
            boolean changed = source != game || filter != requestedFilter || indexed > game.log.size();
            if (changed) {
                positions.clear();
                unread=0;
                indexed = 0;
                source = game;
                filter = requestedFilter;
            }
            while (indexed < game.log.size()) {
                if (Journal.matches(game.journalKind(indexed), filter)) {
                    positions.add(indexed);
                    if(!follow)unread++;
                    changed = true;
                }
                indexed++;
            }
            if(follow)unread=0;
            if (changed) notifyDataSetChanged();
            return changed;
        }

        @Override public int getCount() { return positions.size(); }
        @Override public Object getItem(int position) { return game.log.get(positions.get(position)); }
        @Override public long getItemId(int position) { return positions.get(position); }
        @Override public boolean hasStableIds() { return true; }
        @Override public View getView(int position, View recycled, ViewGroup parent) {
            TextView item = recycled instanceof TextView ? (TextView) recycled : text("", 16, Color.WHITE);
            int index = positions.get(position);
            int kind = game.journalKind(index);
            item.setSingleLine(false);
            item.setMaxLines(Integer.MAX_VALUE);
            item.setEllipsize(null);
            item.setPadding(dp(6), dp(9), dp(6), dp(9));
            item.setText(coloredItems(Journal.label(kind) + "\n" + game.log.get(index)));
            item.setTextColor((kind & Journal.LOOT) != 0 ? Color.rgb(255, 215, 135)
                : (kind & Journal.COMBAT) != 0 ? Color.rgb(200, 230, 200) : Color.WHITE);
            return item;
        }
    }

    private void jumpJournal(boolean full){
        if(full)followFullJournal=true;else followJournal=true;
        JournalAdapter adapter=full?fullJournalAdapter:journalAdapter;
        ListView list=full?fullJournalView:journalView;
        if(adapter!=null&&list!=null){
            adapter.sync(true);
            if(adapter.getCount()>0)list.setSelection(adapter.getCount()-1);
        }
        refreshJournal();
    }
    private void watchJournalScroll(ListView list, boolean full) {
        list.setOnScrollListener(new android.widget.AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(android.widget.AbsListView view, int state) {
                if(state==SCROLL_STATE_TOUCH_SCROLL){
                    if(full)followFullJournal=false;else followJournal=false;
                }
                if(state==SCROLL_STATE_IDLE&&!list.canScrollVertically(1)){
                    if(full)followFullJournal=true;else followJournal=true;
                    JournalAdapter adapter=full?fullJournalAdapter:journalAdapter;
                    if(adapter!=null)adapter.unread=0;
                    Button button=full?fullLatestButton:mainLatestButton;
                    if(button!=null)button.setText("Latest");
                }
            }
            @Override public void onScroll(android.widget.AbsListView view,int first,int visible,int total){}
        });
    }

    private void syncJournal(ListView list, JournalAdapter adapter, boolean follow) {
        int first=list.getFirstVisiblePosition();
        View firstView=list.getChildAt(0);
        int offset=firstView==null?0:firstView.getTop();
        boolean changed=adapter.sync(follow);
        Button button=list==journalView?mainLatestButton:fullLatestButton;
        if(button!=null)button.setText(adapter.unread>0?adapter.unread+" new events":"Latest");
        if(!changed||adapter.getCount()==0)return;
        if(follow){
            list.setSelection(adapter.getCount()-1);
            list.post(()->{
                if(list.getAdapter()==adapter&&(list==journalView?followJournal:followFullJournal)&&adapter.getCount()>0)
                    list.setSelection(adapter.getCount()-1);
            });
        }else list.setSelectionFromTop(Math.min(first,adapter.getCount()-1),offset);
    }

    private void refreshJournal() {
        if (journalAdapter == null) return;
        journalAdapter.requestedFilter = journalFilter;
        syncJournal(journalView, journalAdapter, followJournal);
        if (fullJournalView != null && fullJournalAdapter != null)
            syncJournal(fullJournalView, fullJournalAdapter, followFullJournal);
    }

    private void showHistory() {
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout controls = row();
        controls.addView(smallButton("Close", v -> dialog.dismiss()));
        Button filter = smallButton("All", v -> chooseJournalFilter((Button) v, true));
        controls.addView(filter, new LinearLayout.LayoutParams(0, -2, 1));
        fullLatestButton=smallButton("Latest", v -> jumpJournal(true));
        controls.addView(fullLatestButton);
        fullJournalView = new ListView(this);
        fullJournalAdapter = new JournalAdapter();
        fullJournalView.setAdapter(fullJournalAdapter);
        watchJournalScroll(fullJournalView, true);
        followFullJournal = true;
        form.addView(controls);
        form.addView(fullJournalView, new LinearLayout.LayoutParams(-1, 0, 1));
        dialog.setContentView(form);
        dialog.setOnDismissListener(d -> {
            fullJournalView = null;
            fullJournalAdapter = null;
        });
        dialog.show();
        if (dialog.getWindow() != null) dialog.getWindow().setLayout(-1, -1);
        refreshJournal();
    }

    private void showParty() {
        TextView view = text(game.chapterTitle + "\n" + game.areaName + " · " + game.currentRoomTitle + "\n\n" + game.partyText() + "\n\n" + game.enemyGroupText()
            + "\n\n"+game.questStatus()+"\nQuest: " + game.questText + "\nParty quest: " + game.partyQuest
            + "\n\n" + game.campText()
            + "\n\nChapter chronicle:\n" + android.text.TextUtils.join("\n\n", game.chapterChronicle), 16, Color.WHITE);
        view.setPadding(dp(16), dp(16), dp(16), dp(16));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(view);
        new AlertDialog.Builder(this).setTitle("Party, enemies & quests").setView(scroll)
            .setPositiveButton("Close", null).show();
    }

    private boolean researching;
    private void research(String branch){
        if(researching){append("Research is already under way.");return;}
        if(!game.researchReady()||game.registry.plans.containsKey("create_skill")||!llm.isConfigured()){
            append(game.researchScroll(branch),Journal.LOOT);afterTurn();return;
        }
        GameState run=game;
        int chapter=run.chapter,feast=run.camp.feastCount;
        researching=true;
        append("The camp is discussing a new "+branch+" technique.");
        llm.researchAsync(game.registry.summary(game)+" "+game.camp.stylePrompt(),branch,
            reply->runOnUiThread(()->{
                researching=false;
                if(game!=run||chapter!=game.chapter||feast!=game.camp.feastCount
                        ||isFinishing()||isDestroyed())return;
                if(!game.researchReady()){
                    append("Research did not start. Return to a quiet camp with enough gold and XP. No charge.",Journal.STORY);
                    afterTurn();return;
                }
                if(!reply.isEmpty())append(game.researchReply(reply,branch),Journal.STORY);
                else append("The party designs a local technique.",Journal.STORY);
                append(game.researchScroll(branch),Journal.LOOT);afterTurn();
            }));
    }

    private Button campButton(String label, boolean enabled, View.OnClickListener listener){
        Button b=actionButton(label,enabled,listener);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.setMargins(0,dp(4),0,dp(4));
        b.setLayoutParams(params);
        return b;
    }

    private void chooseSlot(int slot,Runnable refresh){
        java.util.List<String> ids=new java.util.ArrayList<>();
        java.util.List<String> labels=new java.util.ArrayList<>();
        for(String id:game.skills){
            if(!game.branchOf(id).equals(GameState.BRANCHES[slot/2]))continue;
            Effect e=game.effect(id);
            ids.add(id);
            labels.add(e.name+" · T"+e.tier+" · "+e.cost+" MP · "+e.cooldown+" CD"
                +(game.equipped(id)?" · "+game.owner(id):" · reserve"));
        }
        if(ids.isEmpty()){
            new AlertDialog.Builder(this).setMessage("Learn a scroll or finish research to fill this slot.")
                .setPositiveButton("OK",null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Choose "+GameState.BRANCHES[slot/2])
            .setItems(labels.toArray(new String[0]),(d,i)->{
                String id=ids.get(i);
                String[] team=game.members().toArray(new String[0]);
                new AlertDialog.Builder(this).setTitle("Assign "+game.effect(id).name)
                    .setItems(team,(a,j)->{
                        append(game.assignSkill(slot,id,team[j]),Journal.STORY);
                        afterTurn();refresh.run();
                    }).setNegativeButton("Cancel",null).show();
            }).setNegativeButton("Cancel",null).show();
    }

    private void showLoadout(Runnable refresh){
        String[] rows=new String[6];
        for(int i=0;i<6;i++){
            String id=game.slots[i];
            rows[i]=GameState.BRANCHES[i/2]+" "+(i%2+1)+" · "+
                (id==null?"Empty":game.effect(id).name+" → "+game.owner(id));
        }
        new AlertDialog.Builder(this).setTitle("Party skills · two per category")
            .setItems(rows,(d,i)->chooseSlot(i,()->{refresh.run();showLoadout(refresh);}))
            .setNegativeButton("Done",null).show();
    }

    private void showCamp() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(4));
        TextView view = text(game.campText(), 15, Color.WHITE);
        form.addView(view);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("🔥 Rolling Camp & Alliances").setView(scroll)
            .setPositiveButton("Close", null).create();
        Runnable refresh = () -> { view.setText(game.campText()); afterTurn(); };
        form.addView(campButton("Party, enemies & quests",true,v->showParty()));
        form.addView(text(game.questBookText(),13,Color.LTGRAY));
        for(QuestBook.Quest q:game.questBook.quests){
            final String qid=q.id;
            if("offered".equals(q.state))
                form.addView(campButton("📖 Accept: "+q.line(),!game.fighting()&&!game.finished,
                    v->{append(game.acceptQuest(qid),Journal.STORY);afterTurn();dialog.dismiss();showCamp();}));
            else if("ready".equals(q.state))
                form.addView(campButton("🎁 Claim: "+q.line(),true,
                    v->{append(game.claimQuest(qid),Journal.LOOT);
                        if(audio!=null)audio.play("coins");
                        afterTurn();dialog.dismiss();showCamp();}));
            else if("active".equals(q.state))
                form.addView(campButton((q.pinned?"📌 Unpin: ":"Pin: ")+q.line(),true,
                    v->{append(game.pinQuest(qid),Journal.STORY);afterTurn();dialog.dismiss();showCamp();}));
        }
        int filled=0; for(String id:game.slots) if(id!=null) filled++;
        form.addView(campButton("Party skills "+filled+"/6 slots filled",!game.fighting()&&!game.finished,
            v->showLoadout(refresh)));
        form.addView(campButton("🍖 Feast together", game.camp.campOpen&&!game.fighting()&&game.lastFeast!=game.camp.feastCount,
            v -> { append(game.campFeast(), Journal.STORY);
                   if (audio != null) audio.play("embers"); afterTurn();dialog.dismiss();showCamp(); }));
        for (int i = 0; i < game.camp.visitors.size(); i++) {
            final int idx = i;
            CampWorld.Visitor vis = game.camp.visitors.get(i);
            form.addView(campButton("🤝 Help " + vis.name + " ("
                + vis.rewardGold + " gold)", game.canHelp(),
                v -> { append(game.helpVisitor(idx), Journal.STORY);
                       if (audio != null) audio.play("coins"); refresh.run(); dialog.dismiss(); }));
        }
        for(CampWorld.Person person:game.camp.roster){
            form.addView(campButton("Retire "+person.name,game.camp.campOpen&&!game.fighting(),
                v->new AlertDialog.Builder(this).setTitle("Say farewell to "+person.name+"?")
                .setMessage(person.fate).setPositiveButton("Retire",(d,i)->{
                    append(game.retire(person.name),Journal.STORY);refresh.run();dialog.dismiss();
                }).setNegativeButton("Stay",null).show()));
        }
        form.addView(text("Switch assignments between fights. Assigned members must be conscious. Skills use hero energy. Base actions and scrolls do not occupy slots.",13,Color.LTGRAY));
        form.addView(text(game.researchStatus()+"\n"+game.camp.policyText(),13,Color.LTGRAY));
        if(game.roomsLeft==0){
            java.util.List<String[]> board=game.researchBoard();
            for(int i=0;i<board.size();i++){
                final int idx=i; String[] card=board.get(i);
                form.addView(campButton("Research "+(i+1)+". "+card[2]+" ["+card[0]+"/"+card[7]+"/"+card[4]+"] - "
                    +card[3]+" - 2 XP + "+card[5]+" gold - "+card[6]+" rooms",
                    game.researchReady()&&!researching,
                    v->{dialog.dismiss();
                        append(game.startResearchProject(idx),Journal.LOOT);afterTurn();}));
            }
        }
        form.addView(campButton("Camp policy: "+game.camp.forgePolicy+"/"+game.camp.elementPolicy,true,v->
            new AlertDialog.Builder(this).setTitle("Forge policy")
                .setItems(new String[]{"attack","defense","balanced"},(d,i)->{
                    game.camp.setPolicy("forge",new String[]{"attack","defense","balanced"}[i]);
                    new AlertDialog.Builder(this).setTitle("Element doctrine")
                        .setItems(new String[]{"any","fire","ice","thunder","poison"},(d2,j)->{
                            game.camp.setPolicy("element",new String[]{"any","fire","ice","thunder","poison"}[j]);
                            append(game.camp.policyText()+" - biases research board and forged gear.",Journal.STORY);
                            afterTurn();dialog.dismiss();showCamp();
                        }).setNegativeButton("Cancel",null).show();
                }).setNegativeButton("Cancel",null).show()));
        form.addView(campButton("Hire ally (60 gold)", true, v ->
            new AlertDialog.Builder(this).setTitle("Ally role (non-combat)")
                .setItems(CampWorld.ALLY_ROLES, (d, i) -> {
                    append(game.hireAlly(CampWorld.ALLY_ROLES[i]), Journal.STORY);
                    afterTurn();dialog.dismiss();showCamp();
                }).setNegativeButton("Cancel", null).show()));
        form.addView(campButton("🌳 Campfire skill tree (2 XP) ▾", true, v ->
            new AlertDialog.Builder(this)
                .setTitle("Skill tree — XP " + game.camp.experience)
                .setItems(java.util.Arrays.stream(CampWorld.SKILL_NODES).map(n->CampWorld.nodeText(n)+(game.camp.skillNodes.contains(n)?" (learned)":" - 2 XP")).toArray(String[]::new), (d, i) -> {
                    String node = CampWorld.SKILL_NODES[i];
                    append(game.camp.learnNode(node)
                        ? "Skill tree grows: " + CampWorld.nodeText(node)
                        : "Not enough camp experience or already learned.",
                        Journal.STORY);
                    refresh.run();
                }).setNegativeButton("Cancel", null).show()));
        form.addView(campButton("🎯 Focus: " + game.camp.focus + " ▾", true, v ->
            new AlertDialog.Builder(this).setTitle("Prompt focus")
                .setItems(CampWorld.FOCUS, (d, i) -> {
                    game.camp.setFocus(CampWorld.FOCUS[i]);
                    append("🎯 Focus set: " + game.camp.focus, Journal.STORY);
                    refresh.run();
                }).setNegativeButton("Cancel", null).show()));
        for (String c : game.companions) {
            String name = c.split("\\|", -1)[0];
            if(game.camp.campOpen&&!game.fighting())form.addView(campButton("Retire "+name,true,
                v->new AlertDialog.Builder(this).setTitle("Say farewell to "+name+"?")
                    .setMessage(game.motivation(name)).setPositiveButton("Retire",(d,i)->{
                        append(game.retireCompanion(name),Journal.STORY);refresh.run();dialog.dismiss();
                    }).setNegativeButton("Stay",null).show()));
            boolean active = GameState.companionActive(c);
            form.addView(campButton((active ? "🏕 Bench " : "⚔ Activate ")
                + name, !game.fighting(), v -> {
                    append(game.toggleCompanion(name), Journal.STORY);
                    afterTurn();dialog.dismiss();showCamp();
                }));
        }
        form.addView(campButton("Talk around the fire",true,v->{dialog.dismiss();groupDialogue();}));
        dialog.show();
    }

    private final android.os.Handler autopilotHandler =
        new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable autopilotTick = new Runnable() {
        @Override public void run() {
            if (!game.camp.autopilot || isFinishing() || isDestroyed()) return;
            int hpPct = game.playerMaxHp == 0 ? 100
                : game.playerHp * 100 / game.playerMaxHp;
            String decision = game.camp.autopilotDecision(game.finished,
                game.fighting(), "boss".equals(game.roomKind),
                game.camp.campOpen, hpPct, game.encounterResolved || game.enemyNeutral || game.enemiesAlive() == 0,
                "trader".equals(game.encounter));
            if (decision.startsWith("stop")) {
                game.camp.autopilot = false;
                CampWorker.schedule(MainActivity.this,false);
                boolean bossStop = "stop:boss".equals(decision);
                if (bossStop) game.camp.autopilotStoppedAtBoss = true;
                String msg = bossStop
                    ? "🤖 Autopilot stopped at boss: " + game.bossName
                        + " (" + game.currentRoomTitle + "). Your move, friend."
                    : "🤖 Autopilot stopped: " + decision.substring(5)
                        + ". Your move, friend.";
                // Journal + checkpoint first: stop state secured before notify.
                append(msg, Journal.STORY);
                afterTurn();
                CampWorker.notifyPlayer(MainActivity.this,msg);
                android.widget.Toast.makeText(MainActivity.this, msg,
                    android.widget.Toast.LENGTH_LONG).show();
                return;
            }
            if (!game.camp.tryConsumeAutopilotAction(System.currentTimeMillis())) {
                autopilotHandler.postDelayed(this,
                    game.camp.autopilotTickSeconds * 1000L);
                return;
            }
            game.camp.autopilotActions++;
            switch (decision) {
                case "attack": useSkillFlow("angriff"); break;
                case "flee": append(game.flee(), Journal.COMBAT); afterTurn(); break;
                case "leave":
                    append(game.encounterAction("leave"), Journal.STORY);
                    afterTurn(); break;
                default: goNextRoom(); break;
            }
            autopilotHandler.postDelayed(this,
                game.camp.autopilotTickSeconds * 1000L);
        }
    };

    private void showAutopilot() {
        String[] policies = {"cautious", "balanced", "reckless"};
        new AlertDialog.Builder(this)
            .setTitle("Autopilot")
            .setMessage("Policy: " + game.camp.autopilotPolicy
                + "\nTick: every " + game.camp.autopilotTickSeconds + "s"
                + "\nBudget: " + game.camp.autopilotActions + "/"
                + game.camp.autopilotBudget + " actions"
                + "\nHard stops: boss, camp, budget, finished. "
                + "After process exit Android may advance one action every 15 minutes or later. The party can die.")
            .setPositiveButton("Choose policy",(dialog,which)->new AlertDialog.Builder(this)
            .setTitle("Start autopilot").setItems(policies, (d, i) -> {
                game.camp.autopilotPolicy = policies[i];
                game.camp.autopilot = true;
                game.camp.autopilotStoppedAtBoss = false;
                if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},45);
                CampWorker.schedule(MainActivity.this,true);
                game.camp.autopilotActions = 0;
                append("🤖 Autopilot on (" + policies[i] + ", every "
                    + game.camp.autopilotTickSeconds + "s).", Journal.STORY);
                autopilotHandler.removeCallbacks(autopilotTick);
                // Full tick delay after a policy change: no catch-up burst.
                autopilotHandler.postDelayed(autopilotTick,
                    game.camp.autopilotTickSeconds * 1000L);
                afterTurn();
            }).setNegativeButton("Cancel",null).show())
            .setNegativeButton("Stop autopilot", (d, w) -> {
                game.camp.autopilot = false;
                CampWorker.schedule(MainActivity.this,false);
                autopilotHandler.removeCallbacks(autopilotTick);
                append("🤖 Autopilot off.", Journal.STORY);
                afterTurn();
            })
            .setNeutralButton("Close", null).show();
    }

    // --- inventory window: really opens ---
    private static int rarityColor(String text) {
        if(text.contains("[legendary,"))return Color.rgb(255,157,48);
        if(text.contains("[epic,"))return Color.rgb(198,125,255);
        if(text.contains("[rare,"))return Color.rgb(100,175,255);
        if(text.contains("[uncommon,"))return Color.rgb(100,225,120);
        return Color.WHITE;
    }
    private static CharSequence coloredItems(String text) {
        android.text.SpannableString result=new android.text.SpannableString(text);
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("\\[(common|uncommon|rare|epic|legendary),[^\\]]*\\]").matcher(text);
        while(m.find()) result.setSpan(new android.text.style.ForegroundColorSpan(rarityColor(m.group())),m.start(),m.end(),33);
        return result;
    }

    private void chooseEquipmentProfile(Runnable refresh){
        new AlertDialog.Builder(this).setTitle("Equip Best — profile")
            .setItems(new String[]{"Balanced","Offensive","Defensive"},(d,i)->{
                String profile=new String[]{"Balanced","Offensive","Defensive"}[i];
                GameState.EquipmentPreview plan=game.previewEquipment(profile);
                new AlertDialog.Builder(this).setTitle("Equipment preview").setMessage(plan.text)
                    .setNegativeButton("Cancel",null).setPositiveButton("Apply",(x,w)->{
                        boolean ok=game.confirmEquipment(plan);
                        String message=ok?"Equipment applied: "+profile:"Equipment changed. Preview again.";
                        append(message,Journal.LOOT);
                        android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();
                        if(ok&&audio!=null)audio.play("loot");
                        refresh.run();afterTurn();
                    }).show();
            }).setNegativeButton("Cancel",null).show();
    }

    private void showSalePreview(Runnable refresh){
        GameState.SalePreview plan=game.previewSale();
        AlertDialog.Builder b=new AlertDialog.Builder(this).setTitle("Sell surplus plunder")
            .setMessage(plan.text+"\nAll three profiles and equipped items are protected.")
            .setNegativeButton("Cancel",null);
        if(plan.count>0)b.setPositiveButton("Confirm sale",(d,w)->{
            boolean ok=game.confirmSale(plan);
            String message=ok?"Sold "+plan.count+" items for "+plan.total+" Gold.":"Inventory changed. Preview again.";
            append(message,Journal.LOOT);
            android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();
            if(ok&&audio!=null)audio.play("loot");
            refresh.run();afterTurn();
        });
        b.show();
    }

    private void showInventory() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(12), dp(20), dp(4));
        TextView view = text("", 15, Color.WHITE);
        view.setText(coloredItems(game.inventoryText()));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this)
            .setTitle("🎒 Inventory & Loot")
            .setView(scroll)
            .setPositiveButton("Close", null)
            .create();
        LinearLayout buttons = row();
        buttons.addView(actionButton("Equip Best",true,v->chooseEquipmentProfile(()->view.setText(coloredItems(game.inventoryText())))));
        buttons.addView(actionButton("Sell plunder",true,v->showSalePreview(()->view.setText(coloredItems(game.inventoryText())))));
        form.addView(buttons);
        LinearLayout buttons2 = row();
        buttons2.addView(actionButton("Heal Potion", true,
            v -> { append(game.usePotion()); view.setText(coloredItems(game.inventoryText())); afterTurn(); }));
        buttons2.addView(actionButton("Mana Potion", true,
            v -> { append(game.useManaPotion()); view.setText(coloredItems(game.inventoryText())); afterTurn(); }));
        form.addView(buttons2);
        LinearLayout buttons3 = row();
        buttons3.addView(actionButton("📜 Learn All Scrolls", true,
            v -> { append(game.learnAllScrolls()); view.setText(coloredItems(game.inventoryText())); afterTurn(); }));
        buttons3.addView(actionButton("📜 Combat Scrolls ▾", true,
            v -> showCombatScrollDropdown(view)));
        form.addView(buttons3);
        LinearLayout buttons4 = row();
        buttons4.addView(actionButton("📜 Skills", true,
            v -> view.setText(game.skillsText())));
        buttons4.addView(actionButton("🎒 Inventory Text", true,
            v -> view.setText(coloredItems(game.inventoryText()))));
        form.addView(buttons4);
        LinearLayout buttons5 = row();
        buttons5.addView(actionButton("✨ Revive Scroll", true,
            v -> { append(game.useReviveScroll()); view.setText(coloredItems(game.inventoryText())); afterTurn(); }));
        form.addView(buttons5);
        form.addView(view, new LinearLayout.LayoutParams(-1, -2));
        dialog.show();
    }

    /** Dropdown of bought/looted combat scrolls from the inventory. */
    private void showCombatScrollDropdown(TextView inventoryView) {
        java.util.List<String> scrolls = game.combatScrolls();
        if (scrolls.isEmpty()) {
            new AlertDialog.Builder(this)
                .setTitle("📜 Combat Scrolls")
                .setMessage("No combat scrolls in your inventory. Enemies drop them, "
                    + "Mira sells them for 50 gold.")
                .setPositiveButton("Got it", null)
                .show();
            return;
        }
        String[] labels = new String[scrolls.size()];
        for (int i = 0; i < scrolls.size(); i++)
            labels[i] = "📜 " + scrolls.get(i) + " – "
                + game.scrollDescription(scrolls.get(i));
        new AlertDialog.Builder(this)
            .setTitle("Combat Scroll choose")
            .setItems(labels, (d, which) -> {
                useCombatScrollFlow(scrolls.get(which));
                if (inventoryView != null)
                    inventoryView.setText(game.inventoryText());
                afterTurn();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    /** After every fight: overview of the looted items. */
    private void showLootOverview() {
        if (game.lastLoot == null || game.lastLoot.isEmpty()) return;
        refreshJournal(); // Loot is already recorded; no modal interrupts clicking.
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
                    actionButton("Bag", true, v -> showInventory()),
                    actionButton("Heal ×" + countItem("Heal Potion")
                        + " · Mana ×" + countItem("Mana Potion"), false, v -> {})));
                actionArea.addView(actionRow(
                    actionButton("🏃 Flee (no mana refill)", true,
                        v -> { append(game.flee(), Journal.COMBAT); afterTurn(); }),
                    actionButton("🔓 Lockpick ×" + countItem("Lockpick"),
                        game.lockedChest && countItem("Lockpick") > 0,
                        v -> { append(game.lockpick(), Journal.LOOT); afterTurn(); })));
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
                actionButton("🗺 Quest", true,
                    v -> append(game.questStatus()+"\nQuest: " + game.questText + " · Boss: "
                        + game.bossName + " · Area: " + game.areaName
                        + " · Party fate: " + game.partyQuest))));
            return;
        }
        switch (game.encounter) {
            case "crossroads":
                actionArea.addView(actionRow(
                    actionButton("← Left: Fight", true,
                        v -> { append(game.encounterAction("left")); afterTurn(); }),
                    actionButton("Right: Rest →", true,
                        v -> { append(game.encounterAction("right")); afterTurn(); })));
                actionArea.addView(actionRow(
                    actionButton("↑ Straight: Secret", true,
                        v -> { append(game.encounterAction("straight")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                break;
            case "trader":
                actionArea.addView(actionRow(
                    actionButton("Open Mira's shop", true, v -> showShop()),
                    actionButton("End Dialogue", true, v -> {
                        append(game.encounterAction("leave"), Journal.STORY);
                        afterTurn();
                    })));
                break;
            case "shrine":
                actionArea.addView(actionRow(
                    actionButton("🙏 Shrine: Pray", true,
                        v -> { append(game.encounterAction("pray")); afterTurn(); }),
                    actionButton("Sacrifice · 20 Gold", true,
                        v -> { append(game.encounterAction("sacrifice")); afterTurn(); })));
                actionArea.addView(actionRow(
                    actionButton("End Dialogue", true,
                        v -> { append(game.encounterAction("leave")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                break;
            case "event":
                actionArea.addView(actionRow(
                    actionButton("🔎 Search the Room", true,
                        v -> { append(game.encounterAction("search")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                actionArea.addView(actionRow(
                    actionButton("Move On", true,
                        v -> { append(game.encounterAction("leave")); afterTurn(); })));
                break;
            case "rest":
                actionArea.addView(actionRow(
                    actionButton("🌙 Rest", true,
                        v -> { append(game.encounterAction("rest")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                actionArea.addView(actionRow(
                    actionButton("Move On", true,
                        v -> { append(game.encounterAction("leave")); afterTurn(); })));
                break;
            default: // wanderer
                actionArea.addView(actionRow(
                    actionButton(game.canHearStory() ? "🔥 Hear Story" : "✓ Story Heard", game.canHearStory(),
                        v -> { append(game.encounterAction("story")); afterTurn(); }),
                    actionButton("🎒 Inventory", true, v -> showInventory())));
                for (int i = 0; i < game.traderStock.size(); i++) {
                    final int idx = i;
                    String item = game.traderStock.get(i);
                    int price = GameState.shopPrice(item);
                    actionArea.addView(actionRow(
                        actionButton("🛒 Stock " + (idx + 1) + ": "
                            + GameState.itemText(item) + " · " + price + " Gold", true,
                            v -> { append(game.encounterAction("stock" + (idx + 1))); afterTurn(); }),
                        actionButton("🎒 Inventory", true, v -> showInventory())));
                }
                actionArea.addView(actionRow(
                    actionButton("🤝 Hire Companion · " + game.hireCost() + " Gold", game.canHireCompanion(),
                        v -> { append(game.encounterAction("hire")); afterTurn(); }),
                    actionButton("End Dialogue", true,
                        v -> { append(game.encounterAction("leave")); afterTurn(); })));
                break;
        }
    }

    private boolean trading() {
        return !game.finished && "trader".equals(game.encounter) && !game.encounterResolved;
    }

    /** Auto-open once per visit, including restored saves. Closing for dialogue
     * is not a departure and subsequent UI refreshes cannot reopen it. */
    private void maybeShowShop() {
        if (!trading()) {
            if (shopWindow != null) shopWindow.dialog.dismiss();
            return;
        }
        if (shopWindow != null) {
            shopWindow.refresh();
            return;
        }
        if (openedShopRun == game && openedShopChapter == game.chapter
                && openedShopRoom == game.roomsCompleted) return;
        openedShopRun = game;
        openedShopChapter = game.chapter;
        openedShopRoom = game.roomsCompleted;
        final GameState run = game;
        final int chapter = game.chapter, room = game.roomsCompleted;
        actionArea.post(() -> {
            if (game == run && game.chapter == chapter && game.roomsCompleted == room
                    && trading() && !isFinishing() && !isDestroyed()) showShop();
        });
    }

    private void showShop() {
        if (!trading() || isFinishing() || isDestroyed()) return;
        if (shopWindow != null) return;
        openedShopRun = game;
        openedShopChapter = game.chapter;
        openedShopRoom = game.roomsCompleted;
        ShopWindow window = new ShopWindow();
        shopWindow = window;
        window.show();
    }

    /** The shop is presentation only. All transactions use GameState. */
    private final class ShopWindow {
        final GameState run = game;
        final int chapter = game.chapter, room = game.roomsCompleted;
        final android.app.Dialog dialog = new android.app.Dialog(MainActivity.this,
            android.R.style.Theme_Material_NoActionBar_Fullscreen);
        final LinearLayout root = new LinearLayout(MainActivity.this);
        final LinearLayout offers = new LinearLayout(MainActivity.this);
        final ScrollView scroll = new ScrollView(MainActivity.this);
        final TextView balance = text("", 15, Color.rgb(255, 220, 150));
        final TextView feedback = text("Mira: Welcome, hero. Stock up before you descend.",
            14, Color.WHITE);
        final ScrollView feedbackScroll = new ScrollView(MainActivity.this);
        String snapshot = "";

        boolean current() {
            return game == run && game.chapter == chapter && game.roomsCompleted == room
                && trading();
        }

        void show() {
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(16), dp(12), dp(16), dp(10));
            root.setBackgroundColor(Color.rgb(15, 19, 30));
            TextView title = text("Mira's Shop", 24, Color.WHITE);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            root.addView(title);
            root.addView(balance);
            feedback.setPadding(dp(8), dp(4), dp(8), dp(4));
            feedbackScroll.addView(feedback);
            root.addView(feedbackScroll, new LinearLayout.LayoutParams(-1, dp(64)));
            offers.setOrientation(LinearLayout.VERTICAL);
            scroll.setFillViewport(true);
            scroll.addView(offers);
            root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
            // Fixed controls: no need to scroll to the end of the inventory.
            root.addView(actionRow(
                actionButton("Bag", true, v -> { if (current()) showInventory(); }),
                actionButton("Talk / Journal", true, v -> dialog.dismiss())));
            Button leave = smallButton("Leave shop", v -> {
                if (!current()) { dialog.dismiss(); return; }
                append(game.encounterAction("leave"), Journal.STORY);
                dialog.dismiss();
                afterTurn();
            });
            leave.setMinHeight(dp(52));
            root.addView(leave, new LinearLayout.LayoutParams(-1, -2));
            dialog.setContentView(root);
            dialog.setOnDismissListener(d -> {
                if (shopWindow == this) shopWindow = null;
            });
            refresh();
            dialog.show();
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(-1, -1);
                dialog.getWindow().setSoftInputMode(
                    android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            }
        }

        void transact(java.util.function.Supplier<String> action) {
            if (!current()) { dialog.dismiss(); return; }
            String result = action.get();
            append(result, Journal.LOOT);
            feedback.setText(result);
            feedbackScroll.scrollTo(0, 0);
            afterTurn();
        }

        void section(String label) {
            TextView heading = text(label, 18, Color.rgb(255, 220, 150));
            heading.setTypeface(null, android.graphics.Typeface.BOLD);
            heading.setPadding(dp(4), dp(12), dp(4), dp(3));
            offers.addView(heading);
        }

        void offer(String title, String detail, String label, boolean enabled,
                   java.util.function.Supplier<String> action) {
            LinearLayout line = row();
            line.setPadding(dp(4), dp(5), dp(4), dp(5));
            LinearLayout description = new LinearLayout(MainActivity.this);
            description.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(title, 16, rarityColor(detail));
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            description.addView(name);
            if (!detail.isEmpty()) description.addView(text(detail, 14, Color.rgb(195, 205, 220)));
            line.addView(description, new LinearLayout.LayoutParams(0, -2, 1));
            Button button = smallButton(label, v -> transact(action));
            button.setMinHeight(dp(52));
            button.setEnabled(enabled);
            button.setAlpha(enabled ? 1f : .45f);
            line.addView(button, new LinearLayout.LayoutParams(dp(108), -2));
            offers.addView(line, new LinearLayout.LayoutParams(-1, -2));
            View divider = new View(MainActivity.this);
            divider.setBackgroundColor(Color.rgb(45, 50, 66));
            offers.addView(divider, new LinearLayout.LayoutParams(-1, dp(1)));
        }

        void refresh() {
            if (!current()) { dialog.dismiss(); return; }
            int heal = countItem("Heal Potion"), mana = countItem("Mana Potion"), revive = game.reviveCount();
            balance.setText("Gold " + game.gold + "   ·   Revive " + revive + "/" + GameState.REVIVE_LIMIT
                + "   ·   Party " + game.partySize() + "/" + GameState.MAX_PARTY);
            String next = game.gold + ":" + heal + ":" + mana + ":" + revive + ":"
                + game.partySize() + ":" + game.traderStock + ":" + game.items + ":" + game.inventory;
            if (snapshot.equals(next)) return;
            snapshot = next;
            final int y = scroll.getScrollY();
            offers.removeAllViews();
            section("Supplies");
            offer("Heal Potion", "In bag: " + heal, "15 Gold", game.gold >= 15,
                () -> game.encounterAction("heal potion"));
            offer("Mana Potion", "In bag: " + mana, "12 Gold", game.gold >= 12,
                () -> game.encounterAction("mana potion"));
            offer("Revive Scroll", revive + "/" + GameState.REVIVE_LIMIT
                + (revive >= GameState.REVIVE_LIMIT ? " · Pouch full" : " · Revives a fallen hero"),
                GameState.REVIVE_PRICE + " Gold",
                game.gold >= GameState.REVIVE_PRICE && revive < GameState.REVIVE_LIMIT,
                () -> game.buyReviveScroll());
            section("Scrolls & equipment");
            offer("Skill Scroll", "Learn or upgrade a skill", "80 Gold", game.gold >= 80,
                () -> game.encounterAction("skill scroll"));
            offer("Combat Scroll", "Random combat effect", "50 Gold", game.gold >= 50,
                () -> game.encounterAction("combat scroll"));
            offer("Mystery Item", "Common 60% · Uncommon 26% · Rare 10% · Epic 3.5% · Legendary 0.5%", "60 Gold", game.gold >= 60,
                () -> game.encounterAction("item"));
            section("Mira's stock");
            if (game.traderStock.isEmpty())
                offers.addView(text("Sold out. Come back at another trader.", 14, Color.LTGRAY));
            for (int i = 0; i < game.traderStock.size(); i++) {
                final int index = i;
                final String item = game.traderStock.get(i);
                int price = GameState.shopPrice(item);
                offer(GameState.itemName(item), GameState.itemText(item), price + " Gold",
                    game.gold >= price, () -> {
                        if (index >= game.traderStock.size() || !item.equals(game.traderStock.get(index)))
                            return "Mira: That item is no longer available.";
                        return game.buyStock(index);
                    });
            }
            section("Party & services");
            offer("Hire Companion", game.partySize() + "/" + GameState.MAX_PARTY + " party members",
                game.hireCost() + " Gold", game.canHireCompanion(),
                () -> game.encounterAction("hire"));
            offers.addView(actionButton("Review surplus sale", !game.items.isEmpty(), v -> showSalePreview(() -> refresh())));
            offer("Learn all skill scrolls", "Read the scrolls in your bag", "Learn",
                game.inventory.stream().anyMatch(x -> x.startsWith("Skill Scroll: ")), () -> game.learnAllScrolls());
            scroll.post(() -> scroll.scrollTo(0, y));
        }
    }

    private LinearLayout actionRow(Button... buttons) {
        LinearLayout r = row();
        for (Button button : buttons) r.addView(button);
        return r;
    }

    private void newGame() {
        new AlertDialog.Builder(this).setTitle("Start a new adventure? Choose your world style")
            .setItems(CampWorld.STYLE_PRESETS, (d, i) -> {
                String preset = CampWorld.STYLE_PRESETS[i];
                EditText styleText = new EditText(this);
                styleText.setHint("Optional setting prompt, e.g. play the A-Team, "
                    + "cyberpunk knights, hunt only bosses …");
                new AlertDialog.Builder(this)
                    .setTitle(preset + " — setting prompt")
                    .setView(styleText)
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("New Run", (x, w) ->
                        resetRun(preset, styleText.getText().toString()))
                    .show();
            }).setNegativeButton("Cancel", null).show();
    }

    private void resetRun() { resetRun("Dark Fantasy", ""); }
    private void resetRun(String stylePreset, String styleText) {
        String next = java.util.UUID.randomUUID().toString();
        try {
            SnapshotStore fresh = new SnapshotStore(new java.io.File(getFilesDir(),"snapshots/"+next));
            GameState newState = new GameState(System.currentTimeMillis());
            newState.camp.setStyle(stylePreset, styleText);
            fresh.save(new org.json.JSONObject(SaveTransfer.export(newState)).put("generatingDungeon",true));
            SharedPreferences prefs = getSharedPreferences("ai-adventure",MODE_PRIVATE);
            if (!prefs.edit().putString("snapshot_run",next).putString("save",newState.toJson()).commit()) return;
            // Delete only the prior run, after the new checkpoint and pointer are durable.
            java.io.File old = new java.io.File(getFilesDir(),"snapshots/"+snapshotRun);
            java.io.File[] files = old.listFiles();
            if (files != null) for (java.io.File f : files) if (f.isFile()) f.delete();
            old.delete();
            snapshots = fresh; snapshotRun = next; game = newState;
        } catch(Exception e) { android.widget.Toast.makeText(this,"New run could not be saved",android.widget.Toast.LENGTH_LONG).show(); return; }
        generatingDungeon = false;
        prefetchedDungeon = null;
        prefetching = false;
        pendingLine = "";
        dialogueQueue.clear();
        activeDialogue = null;
        followJournal = true;
        afterTurn();
        generateDungeon();
    }

    /** One waiting moment: the LLM writes the whole 10-room dungeon. */
    private void generateDungeon() {
        if (generatingDungeon) return;
        if (!llm.isConfigured()) {
            append("Gamemaster offline: local tables write this dungeon.");
            append(game.applyProceduralDungeon());
            append(game.scriptLineForRoom());
            afterTurn();
            return;
        }
        append("🧠 Gamemaster is generating your 10-room dungeon: story, dialogues, enemies, quests and secrets …");
        generatingDungeon = true;
        checkpoint();
        final GameState generationRun = game;
        final int generationChapter = game.chapter;
        llm.generateDungeonAsync(game.registry.summary(game)+"\n"+stateSummary(), new LlmProvider.Callback() {
            @Override public void onReply(String r, String reply) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || game != generationRun
                            || game.chapter != generationChapter || game.finished) return;
                    generatingDungeon = false;
                    boolean applied = false;
                    try {
                        int a = reply.indexOf('{');
                        int b = reply.lastIndexOf('}');
                        if (a >= 0 && b > a) {
                            org.json.JSONObject data =
                                new org.json.JSONObject(reply.substring(a, b + 1));
                            append(game.applyDungeon(data));
                            for (String line : game.applyTools(
                                    data.optJSONArray("tool_calls")))
                                append(line, Journal.STORY);
                            applied = true;
                        }
                    } catch (Exception e) {
                        append("Gamemaster reply was not valid JSON ("
                            + e.getMessage() + "). Local tables take over.");
                    }
                    if (!applied) {
                        if (reply.indexOf('{') < 0)
                            append("Gamemaster sent no dungeon JSON. "
                                + "Local tables take over.");
                        append(game.applyProceduralDungeon());
                    }
                    String line = game.scriptLineForRoom();
                    if (!line.isEmpty()) append(line);
                    afterTurn();
                });
            }
            @Override public void onError(String r, String error) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || game != generationRun
                            || game.chapter != generationChapter || game.finished) return;
                    generatingDungeon = false;
                    append("Gamemaster unreachable (" + error
                        + "). Local tables write this dungeon.");
                    append(game.applyProceduralDungeon());
                    String line = game.scriptLineForRoom();
                    if (!line.isEmpty()) append(line);
                    afterTurn();
                });
            }
        });
    }

    private void smartFlow(String kind) {
        boolean wasFighting = game.fighting();
        if (wasFighting) throwPendingLine("Smart " + kind);
        int turnBefore=game.turn;
        String msg = "attack".equals(kind) ? game.smartAttack()
            : "defense".equals(kind) ? game.smartDefense()
            : game.smartHeal();
        append(msg, Journal.COMBAT);
        if (audio != null) audio.play("heal".equals(kind) ? "heal" : "hit");
        if (wasFighting && game.turn!=turnBefore) resolveCombatRound();
        afterTurn();
    }

    private void smartChip(String title,String kind){
        boolean down=game.playerDown>0&&game.fighting();
        boolean wait=down&&kind.equals("attack");
        Button chip=smallButton(wait?"Wait":title,v->{
            if(wait)useSkillFlow("angriff");
            else smartFlow(kind);
        });
        chip.setEnabled(wait||(!down&&!game.finished&&(game.fighting()||kind.equals("heal"))));
        chip.setTextSize(14);
        chip.setSingleLine(true);
        chip.setMinHeight(dp(44));
        chip.setMinWidth(dp(98));
        chip.setPadding(dp(8),0,dp(8),0);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);
        params.setMargins(dp(2),dp(4),dp(2),dp(4));
        skillBar.addView(chip,params);
    }

    private void rebuildSkills() {
        if (skillBar == null) return;
        skillBar.removeAllViews();
        smartChip("⚔ Attack","attack");
        smartChip("🛡 Defense","defense");
        smartChip("💚 Heal","heal");
        for (String id : game.skills) {
            // Potions live in the inventory only, not in the skill bar.
            if(id.equals("heiltrank")||id.equals("manatrank")||id.equals("angriff")
                    ||id.equals("verteidigen")||!game.equipped(id))continue;
            Effect spec=game.effect(id);
            int cd = game.skillCooldown(id);
            int mana = spec.cost;
            boolean enabled=game.skillRejection(id)==null;
            String label=spec.icon + " " + spec.name
                + " Lv" + game.skillLevel(id)
                + (mana > 0 ? " · " + mana + " Mana" : "")
                + (cd > 0 ? " · ⏳ " + cd + (cd == 1 ? " round" : " rounds") : "");
            Button chip = smallButton(label, v -> useSkillFlow(id));
            chip.setEnabled(enabled);
            chip.setAlpha(enabled ? 1f : 0.45f);
            chip.setMinHeight(dp(44));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMargins(dp(4), dp(4), dp(4), dp(4));
            chip.setLayoutParams(p);
            chip.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this)
                    .setTitle(spec.icon + " " + spec.name
                        + " Lv" + game.skillLevel(id))
                    .setMessage((game.owner(id).isEmpty()?"":game.owner(id)+" · shared hero energy\\n")+spec.rules()
                        + "\nMana: " + mana + " · Cooldown: " + spec.cooldown
                        + " turns\nNew skills drop as 📜 Skill Scrolls "
                        + "from enemies. Duplicates raise the skill level.")
                    .setPositiveButton("Got it", null)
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
            chip.setMinHeight(dp(44));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMargins(dp(4), dp(4), dp(4), dp(4));
            chip.setLayoutParams(p);
            chip.setOnLongClickListener(v -> {
                new AlertDialog.Builder(this)
                    .setTitle("📜 Combat Scroll: " + name)
                    .setMessage(game.scrollDescription(name)
                        + "\nSingle use. Find scrolls after combat "
                        + "or buy one from Mira for 50 gold.")
                    .setPositiveButton("Got it", null)
                    .show();
                return true;
            });
            skillBar.addView(chip);
        }
    }

    private void useCombatScrollFlow(String name) {
        if (!game.fighting() || game.playerDown > 0
                || !game.inventory.contains("Combat Scroll: " + name)
                || (("Holy Blessing".equals(name)||game.registry.scrolls.containsKey(name)&&game.effect(game.registry.scrolls.get(name)).kind.equals("heal")) && game.healTarget().isEmpty())) {
            append("Combat scroll cannot be used right now.");
            afterTurn();
            return;
        }
        throwPendingLine("Combat Scroll " + name);
        append(game.useCombatScroll(name), Journal.COMBAT);
        resolveCombatRound();
        afterTurn();
    }

    private void resolveCombatRound() {
        if (game.finished || game.enemyNeutral) return;
        if (game.enemyHp <= 0) append(game.promoteEnemy());
        if (game.enemiesAlive() > 0) append(game.companionTurn(), Journal.COMBAT);
        appendCombat(game.enemyTurn());
        if (game.enemiesAlive() == 0) {
            if (!game.lootClaimed) append(game.claimLoot(), Journal.COMBAT | Journal.LOOT);
            showLootOverview();
        }
    }

    private void useSkillFlow(String id) {
        if (game.playerDown > 0 && game.fighting()) {
            append(game.waitWhileDown());
            resolveCombatRound();
            afterTurn();
            return;
        }
        String rejection = game.skillRejection(id);
        if (rejection != null) {
            append(rejection);
            afterTurn();
            return;
        }
        boolean wasFighting = game.fighting();
        boolean freeAction = id.equals("brumo_heil");
        if (wasFighting && !freeAction)
            throwPendingLine(game.effect(id).name);
        int before = game.monstersDefeated;
        int hp = game.enemyHp;
        appendCombat(game.useSkill(id));
        if (audio != null) audio.play(freeAction||game.effect(id).kind.equals("heal") ? "mend"
            : game.effect(id).element.equals("fire")?"fire":game.effect(id).element.equals("ice")?"ice":game.enemyHp < hp
            ? ("schattenschritt".equals(id) ? "critical" : "hit") : "miss");
        if (wasFighting && !freeAction) resolveCombatRound();
        if (audio != null && game.monstersDefeated > before) audio.play("loot");
        afterTurn();
    }

    private void combatTurn() {
        append(game.playerAttack());
        append(game.companionTurn(), Journal.COMBAT);
        appendCombat(game.enemyTurn());
        afterTurn();
    }

    /** Dialogue never carries numbers: damage/HP come from skills only. */
    private static String sanitizeDialogue(String reply) {
        return reply.trim();
    }

    private void afterTurn() {
        maybePrefetchDungeon();
        updateStatus();
        checkpoint();
        if (leaderboard != null) leaderboard.submit(game);
    }

    /**
     * From room 8 of a dungeon, quietly generate the next one so the
     * passage has no waiting moment. One call, stored, applied once.
     */
    private void maybePrefetchDungeon() {
        if (generatingDungeon || prefetching || prefetchedDungeon != null || game.finished
                || !llm.isConfigured()) return;
        if (game.currentScriptIndex < 7) return;
        prefetching = true;
        final GameState sourceRun = game;
        final int sourceChapter = game.chapter;
        llm.generateDungeonAsync(game.registry.summary(game)+"\n"+stateSummary() + "\nPrepare the NEXT chapter. "
            + "The current chapter is unfinished; never assume its boss was defeated or a promise fulfilled.",
            new LlmProvider.Callback() {
            @Override public void onReply(String r, String reply) {
                runOnUiThread(() -> {
                    if (game != sourceRun || game.chapter != sourceChapter
                            || isFinishing() || isDestroyed()) return;
                    prefetching = false;
                    try {
                        int a = reply.indexOf('{');
                        int b = reply.lastIndexOf('}');
                        if (a >= 0 && b > a)
                            prefetchedDungeon = new org.json.JSONObject(
                                reply.substring(a, b + 1));
                    } catch (Exception ignored) {
                        // Passage falls back to a live generation call.
                    }
                    checkpoint();
                });
            }
            @Override public void onError(String r, String error) {
                runOnUiThread(() -> {
                    if (game == sourceRun && game.chapter == sourceChapter) prefetching = false;
                });
            }
        });
    }

    private void goNextRoom() {
        if (audio != null) audio.play("room");
        int chapterBefore = game.chapter;
        String roomResult = game.nextRoom();
        append(roomResult, Journal.withRewards(Journal.STORY, roomResult));
        if (game.chapter > chapterBefore) showLootOverview();
        if (game.chapter > chapterBefore) {
            generatingDungeon = false;
            prefetching = false;
            if (prefetchedDungeon != null) {
                // Prefetched from room 8: no waiting at the passage.
                append(game.applyDungeon(prefetchedDungeon));
                for(String line:game.applyTools(prefetchedDungeon.optJSONArray("tool_calls")))append(line,Journal.STORY);
                prefetchedDungeon = null;
            } else {
                // Exactly one generation call per dungeon (schema v1).
                generateDungeon();
            }
        }
        // An NPC may start the dialogue: the enemy taunts first.
        String script = game.onRescue()?"":game.scriptLineForRoom();
        if (!script.isEmpty()) append(script);
        if ("combat".equals(game.encounter) && game.enemiesAlive() > 0 && !game.enemyNeutral) {
            append(game.enemyDisplayName + ": " + enemyTaunt(), Journal.DIALOGUE);
        }
        afterTurn();
    }

    private String enemyTaunt() {
        if (game.currentTaunt != null && !game.currentTaunt.isEmpty())
            return game.currentTaunt;
        switch (game.enemyName) {
            case "Goblin": return "Something shiny in your pocket? Hand it over!";
            case "Skeleton": return "Your bones will join mine soon.";
            case "Cave Spider": return "Hiss… fresh food in my web.";
            case "Cultist": return "The abyss has already seen you.";
            case "Orc": return "Small hero. Big mistake.";
            case "Stone Golem": return "STONE. STAYS. STONE.";
            default: return "You shall not pass.";
        }
    }

    private void sendInput() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        if(text.matches("(?i)/?(sell|sell plunder|verkaufen|plunder verkaufen)")){
            showSalePreview(()->{});return;
        }
        if(text.matches("(?i)/?(equip|equip best)")){
            chooseEquipmentProfile(()->{});return;
        }
        if (text.startsWith("/") && game.fighting()) {
            String name = text.substring(1).trim();
            for(String id:game.skills){if(game.effect(id).name.equalsIgnoreCase(name)){useSkillFlow(id);return;}}
            for (int i = 0; i < GameState.SKILL_NAMES.length; i++) {
                if (GameState.SKILL_NAMES[i].equalsIgnoreCase(name)) {
                    useSkillFlow(GameState.SKILL_IDS[i]);
                    return;
                }
            }
            append("Use a skill button or / followed by its exact name.");
            return;
        }
        String command = text.startsWith("/") ? game.parseCommand(text.substring(1)) : null;
        if (command != null) {
            append("You: " + text, Journal.DIALOGUE);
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
            append("You (line ready): \u201c" + text
                + "\u201d - now press a skill and throw it!");
            afterTurn();
            return;
        }
        append("You: " + text, Journal.DIALOGUE);
        talkToNpc(text);
    }

    /** Throw the pending battle line with the skill, enemy reacts. */
    private void throwPendingLine(String skillName) {
        if (pendingLine.isEmpty()) return;
        String line = pendingLine;
        pendingLine = "";
        int combo = game.acceptBattleLine(line);
        if (combo == 0) append("The demon remembers that line. No extra power.");
        if (combo > 0) append("😈 " + GameState.comboTier(combo) + " COMBO +" + combo
            + " demon power (" + game.demonCharge + "/100) – You shout: \u201e" + line + "\u201c");
        String speaker = game.dialogueAddressee(line);
        if (speaker.isEmpty()) speaker = game.enemyDisplayName;
        String role = speaker.equals(game.enemyDisplayName) ? game.enemyName : speaker;
        String fallback = speaker.equals(game.enemyDisplayName) ? enemyTaunt() : "I'm with you.";
        append("You: " + line, Journal.DIALOGUE);
        requestDialogue(role, speaker, "The hero addresses " + speaker
            + " with these words: " + line + ". Intended action: " + skillName
            + ". Respond to the words, without inventing the action's result.", fallback);
    }

    /** Campfire dialogue between fights: the party talks, fates collide. */
    private void groupDialogue() {
        String xp=game.discuss();if(!xp.isEmpty())append(xp,Journal.STORY);
        append("Campfire: the party talks between fights.", Journal.STORY);
        requestDialogue("Party", "Party",
            game.campText()+" Continue the party's actual conversation and quest. Let present, living companions "
            + "discuss a previous decision or an unresolved promise, react to one another, "
            + "and suggest a next step. Do not invent completed goals or change state.",
            "Brumo: We have our quest, and I still guard your honey.");
        afterTurn();
    }

    private void loadLlmConfig() {
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        prefs.edit().remove("llm_key").remove("llm_endpoint").apply();
        llm=new LlmProvider(prefs.getString("llm_model",LlmProvider.DEFAULT_MODEL),
            prefs.getString("gm_model",LlmProvider.GAMEMASTER_MODEL));
    }

    // Resolve both roles on startup. A temporary outage must not overwrite saved preferences.
    private void syncCuratedModelOnStartup() {
        final LlmProvider current = llm;
        if (current == null || !current.isConfigured()) return;
        new Thread(() -> {
            try {
                java.util.List<CuratedCatalog.Entry> entries = CuratedCatalog.fetch();
                String dialog = current.candidates(entries, "Dialog").get(0);
                String gm = current.candidates(entries, "Gamemaster").get(0);
                if (dialog.equals(current.model) && gm.equals(current.gamemaster)) return;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || llm != current) return;
                    llm = new LlmProvider(dialog,gm);
                    append("TriForce · " + entries.size() + " verified free models. Dialogue: "
                        + dialog + ". Gamemaster: " + gm + ".");
                    checkpoint();
                });
            } catch (Exception failure) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed() && llm == current)
                        append("Model sync: " + LlmProvider.safeError(failure) + ". Preferences kept.");
                });
            }
        }).start();
    }

    private void chooseCuratedRole(java.util.List<CuratedCatalog.Entry> entries,EditText model,EditText gm){
        String[] roles={"Dialog","Gamemaster"};
        new AlertDialog.Builder(this).setTitle("Choose a role")
            .setItems(roles,(d,i)->chooseCuratedModel(entries,roles[i],model,gm))
            .setNegativeButton("Cancel",null).show();
    }
    private void chooseCuratedModel(java.util.List<CuratedCatalog.Entry> entries,String role,EditText model,EditText gm){
        java.util.List<CuratedCatalog.Entry> choices=CuratedCatalog.select(entries,role,true);
        if(choices.isEmpty()){
            new AlertDialog.Builder(this).setMessage("No matching models. Current model unchanged. Offline fallback remains available.").setPositiveButton("OK",null).show();
            return;
        }
        String[] labels=new String[choices.size()];
        for(int j=0;j<labels.length;j++)labels[j]=choices.get(j).toString();
        new AlertDialog.Builder(this).setTitle(role+" — verified free")
            .setItems(labels,(x,j)->{
                ("Gamemaster".equals(role)?gm:model).setText(choices.get(j).id);
            }).setNegativeButton("Cancel",null).show();
    }

    private void showLlmSettings() {
        SharedPreferences prefs = getSharedPreferences("ai-adventure", MODE_PRIVATE);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(12), dp(24), dp(12));
        form.addView(text(llm.statusText()
            + "\nDefault: TriForce verified free models via AI Adventure app key, no login.", 13, Color.LTGRAY));
        EditText model=settingField(form,"Dialogue",llm.model);
        EditText gm=settingField(form,"Gamemaster",llm.gamemaster);
        model.setFocusable(false);gm.setFocusable(false);
        TextView catalogStatus = text("TriForce curated models: tap to load", 13, Color.LTGRAY);
        form.addView(catalogStatus);
        Button catalogButton = smallButton("Choose TriForce curated model", v -> {
            v.setEnabled(false);
            catalogStatus.setText("Loading curated models…");
            new Thread(() -> {
                try {
                    java.util.List<CuratedCatalog.Entry> entries = CuratedCatalog.fetch();
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        v.setEnabled(true);
                        catalogStatus.setText(entries.size() + " verified free models");
                        chooseCuratedRole(entries,model,gm);
                    });
                } catch(Exception e) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        v.setEnabled(true);
                        catalogStatus.setText("Curated catalog unavailable ("+LlmProvider.safeError(e)+"). Retry; current model unchanged.");
                    });
                }
            }).start();
        });
        form.addView(catalogButton);
        form.addView(smallButton("Test dialogue model", v -> {
            final String id = model.getText().toString().trim();
            v.setEnabled(false);
            catalogStatus.setText("Testing " + id + "…");
            new Thread(() -> {
                String result;
                try {
                    LlmProvider probe = new LlmProvider(id,id);
                    java.util.List<CuratedCatalog.Entry> entries = CuratedCatalog.fetch();
                    java.util.List<CuratedCatalog.Entry> matches =
                        new java.util.ArrayList<>(entries);
                    matches.removeIf(entry -> !entry.id.equals(id));
                    if (matches.isEmpty()) {
                        // Honest default: name the model that really answers.
                        result = id + " is not in the verified free list. "
                            + "Active dialogue model: "
                            + probe.candidates(entries,"Dialog").get(0);
                    } else {
                        probe.request(matches,"Brumo","Campfire","Greet the party in one short sentence.");
                        result = "Reply received from " + id;
                    }
                } catch (Exception failure) {
                    result = id + " · " + LlmProvider.safeError(failure);
                }
                final String message = result;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    v.setEnabled(true);
                    catalogStatus.setText(message);
                });
            }).start();
        }));
        android.widget.SeekBar music = volumeField(form, "Music volume", audio.musicVolume);
        android.widget.SeekBar effects = volumeField(form, "Sound effects", audio.effectsVolume);
        form.addView(smallButton("Online rankings", v -> leaderboard.settings()));
        form.addView(smallButton("Check for updates", v -> updater.check()));
        android.widget.CheckBox autoUpdates = new android.widget.CheckBox(this);
        autoUpdates.setText("Check GitHub for updates automatically when opening the game");
        autoUpdates.setChecked(prefs.getBoolean(UpdateCheckPolicy.ENABLED, false));
        form.addView(autoUpdates);
        form.addView(smallButton("Load snapshot", v -> showSnapshots()));
        form.addView(smallButton("Export adventure", v -> chooseSaveFile(true)));
        form.addView(smallButton("Import adventure", v -> chooseSaveFile(false)));
        ScrollView settingsScroll = new ScrollView(this);
        settingsScroll.setFillViewport(true);
        settingsScroll.setScrollbarFadingEnabled(false);
        // Bound the custom view: an unbounded ScrollView measures the whole
        // form and can push Save/Cancel off-screen on tall settings forms.
        int settingsHeight = (int) (getResources().getDisplayMetrics().heightPixels * 0.60f);
        settingsScroll.setLayoutParams(new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, settingsHeight));
        settingsScroll.addView(form, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
            .setTitle("Game settings")
            .setView(settingsScroll)
            .setPositiveButton("Save", (d, w) -> {
                audio.musicVolume = music.getProgress()/100f;
                audio.effectsVolume = effects.getProgress()/100f;
                prefs.edit().putFloat("music_volume",audio.musicVolume)
                    .putFloat("effects_volume",audio.effectsVolume)
                    .putBoolean(UpdateCheckPolicy.ENABLED,autoUpdates.isChecked()).apply();
                prefs.edit()
                    .putString("gm_model",gm.getText().toString().trim())
                    .putString("llm_model", model.getText().toString().trim())
                    .remove("llm_key")
                    .apply();
                loadLlmConfig();
                append(llm.isConfigured()
                    ? "AI preferences saved. The next request will check availability."
                    : "Brumo: No LLM configured yet.");
                afterTurn();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private android.widget.SeekBar volumeField(LinearLayout form, String label, float value) {
        form.addView(text(label, 14, Color.WHITE));
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setMax(100);
        bar.setProgress(Math.round(value*100));
        form.addView(bar);
        return bar;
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
        return "Depth " + game.depth + " (" + game.areaName + "), room "
            + (game.currentScriptIndex >= 0
                ? (game.currentScriptIndex + 1) + "/10 " + game.currentRoomTitle
                : "passage")
            + ", encounter " + game.encounter
            + (game.npcName.isEmpty() ? "" : " with " + game.npcName)
            + ", player HP " + game.playerHp + "/" + game.playerMaxHp
            + ", Brumo HP " + game.companionHp + "/" + game.companionMaxHp
            + " Mana " + game.companionMana
            + ", " + game.chapterTitle + ", Goal: " + game.chapterGoal
            + ", Party: " + game.partyText()
            + ", Enemy Party: " + game.enemyGroupText()
            + ", Gold " + game.gold + ", Reputation " + game.reputation
            + ", Equipment Weapon " + GameState.itemText(game.weaponItem)
            + ", Armor " + GameState.itemText(game.armorItem)
            + ", Amulet " + GameState.itemText(game.amuletItem)
            + ", Supplies: healing potions " + countItem("Heal Potion")
            + ", mana potions " + countItem("Mana Potion") + ", revive scrolls " + game.reviveCount()
            + ", " + Journal.clip(game.skillsText(),650) + ", turn " + game.turn
            + ". " + game.questStatus()+" "+game.researchStatus()+" "+game.camp.stylePrompt()
            + " Mechanical outcomes are authoritative; dialogue does not change them."
            + "\nNarrative context (JSON data): " + game.storyContext()
            + "\nGamemaster snapshot (read-only JSON): "
            + Manifest.snapshot(game).toString();
    }

    /** Free speech goes to the NPC addressed; commands stay in code. */
    private void talkToNpc(String text) {
        String speaker = game.dialogueAddressee(text);
        if (speaker.isEmpty()) speaker = "Brumo";
        String role = speaker.equals(game.enemyDisplayName) && "combat".equals(game.encounter)
            ? game.enemyName : speaker;
        requestDialogue(role, speaker, text, "I hear you. Our journey continues.");
        afterTurn();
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
        if (audio != null) audio.update(game);
        int palette = "Cyberpunk".equals(game.camp.stylePreset) ? 4
            : "Knight Age".equals(game.camp.stylePreset) ? 5
            : "A-Team".equals(game.camp.stylePreset) ? 1
            : paletteIndex(game.dungeonPalette);
        sceneView.setScene(palette, game.encounter, game.chapter);
        statusLine.setText("Dungeon " + game.chapter + " · Rooms " + game.roomsCompleted
            + " (" + (game.roomsCompleted % 10) + "/10)"
            + " · " + (game.currentScriptIndex >= 0
                ? (game.currentScriptIndex + 1) + "/10" : ("trader".equals(game.encounter)
                    && game.roomsCompleted > 0 && game.roomsCompleted % 10 == 0 ? "passage"
                    : (game.roomsCompleted % 10 + 1) + "/10"))
            + " · 🪙 " + game.gold + " · Reputation " + game.reputation
            + " · Wins " + game.kills
            + (llm.isConfigured() ? " · AI configured" : " · LLM offline")
            + (game.finished ? " · [finished]" : ""));

        playerLabel.setText("Party " + game.partySize() + "/5 · "
            + GameState.condition(game.playerHp, game.playerMaxHp)
            + " · AC " + game.playerAc()
            + " · Resist " + game.resistanceText());
        rebuildSegmentBar(partyHpBar, game.partySegments(false), false);
        rebuildSegmentBar(partyManaBar, game.partySegments(true), true);
        companionLabel.setText("Heal "
            + (game.healCooldown > 0 ? game.healCooldown + " rounds" : "ready")
            + " · Lockpicks " + game.countInventory("Lockpick") + "/"
            + Mechanics.LOCKPICK_CAP
            + (game.lockedChest ? " · 🔒 locked chest here" : ""));

        if (game.fighting()) {
            enemyLabel.setText("Enemy " + game.enemiesAlive() + "/5 · " + game.enemyDisplayName
                + " " + game.enemyHp + "/" + game.enemyMaxHp
                + " · AC " + game.enemyAc()
                + ("boss".equals(game.roomKind) ? " · BOSS" : ""));
            enemyHpBar.setVisibility(View.VISIBLE);
            enemyManaBar.setVisibility(View.VISIBLE);
            rebuildSegmentBar(enemyHpBar, game.enemySegments(false), false);
            rebuildSegmentBar(enemyManaBar, game.enemySegments(true), true);
        } else {
            enemyHpBar.setVisibility(View.GONE);
            enemyManaBar.setVisibility(View.GONE);
            enemyLabel.setText("combat".equals(game.encounter) ? (game.enemyNeutral ? "Peaceful passage" : "Battle over") : encounterTitle());
        }
        if (input != null) input.setHint(
            game.fighting()
                ? "Your turn: write a line, Send, then press a skill …"
                : "Talk to your party or NPCs by name …");
        supplies.setText("Heal " + countItem("Heal Potion") + "/" + Mechanics.HEAL_POTION_CAP
            + " · Mana " + countItem("Mana Potion") + "/" + Mechanics.MANA_POTION_CAP
            + " · Lockpicks " + countItem("Lockpick") + "/" + Mechanics.LOCKPICK_CAP
            + " · Revive " + game.reviveCount() + "/" + GameState.REVIVE_LIMIT
            + " · Demon " + game.demonCharge + "/100"
            + " · 😤 Irritation " + game.irritation
            + " (+" + game.irritationHpBonus() + " HP toughness)");
        refreshJournal();
        rebuildSkills();
        rebuildActions();
        maybeShowShop();
    }

    /** Dungeon palette drives the scene colours (schema v1 enum). */
    private int paletteIndex(String palette) {
        switch (palette == null ? "" : palette) {
            case "ember": return 1;
            case "frost": return 2;
            case "swamp": return 3;
            case "void": return 4;
            case "honey": return 5;
            default: return 0; // crypt
        }
    }

    private String encounterTitle() {
        switch (game.encounter) {
            case "crossroads": return "🧭 Crossroads - left fight, right rest, straight secret";
            case "trader": return "🛒 Mira the Trader - buy, sell, talk";
            case "shrine": return "🕯 Shrine - Luma is waiting";
            case "wanderer": return game.canHearStory() ? "🔥 Jorin · Camp XP · Gift on Charisma 12+"
                : "🔥 Jorin · Story heard";
            case "event": return "✨ " + game.currentRoomTitle + " - something happened here";
            case "rest": return "🌙 " + game.currentRoomTitle + " - a quiet corner";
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
            {Color.rgb(24, 22, 54), Color.rgb(72, 52, 96)},    // Crypt
            {Color.rgb(46, 12, 10), Color.rgb(140, 52, 22)},   // Ember
            {Color.rgb(10, 34, 54), Color.rgb(52, 110, 140)},  // Ice
            {Color.rgb(10, 36, 26), Color.rgb(38, 92, 58)},    // Wald
            {Color.rgb(26, 10, 44), Color.rgb(84, 36, 110)},   // Shadow
            {Color.rgb(44, 28, 6), Color.rgb(150, 96, 20)},    // Honey
        };

        private static final String[] ART = {"crypt","ember","frost","swamp","void","honey"};
        private android.graphics.Bitmap background;
        private int loadedTheme = -1;

        SceneView(Context context) { super(context); }

        private void loadBackground() {
            int index = Math.floorMod(theme, ART.length);
            if (loadedTheme == index) return;
            loadedTheme = index;
            background = null;
            try (java.io.InputStream in = getContext().getAssets().open("backgrounds/" + ART[index] + ".webp")) {
                background = android.graphics.BitmapFactory.decodeStream(in);
            } catch (java.io.IOException ignored) {
                // Keep the procedural scene when the optional art pack is absent.
            }
        }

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
            loadBackground();
            if (background != null && w > 0 && h > 0) {
                float scale = Math.max((float)w/background.getWidth(), (float)h/background.getHeight());
                float bw = background.getWidth()*scale, bh = background.getHeight()*scale;
                paint.setColor(Color.WHITE);
                paint.setFilterBitmap(true);
                canvas.drawBitmap(background, null, new android.graphics.RectF((w-bw)/2,(h-bh)/2,(w+bw)/2,(h+bh)/2), paint);
                paint.setColor(Color.argb(108,0,0,0));
                canvas.drawRect(0,0,w,h,paint);
                return;
            }
            // Every chapter repaints the environment: palette rotates.
            int[] sky = SKIES[Math.abs(theme) % SKIES.length];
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
