package com.babai.poed;

import android.app.ActionBar;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

public class TranslateActivity extends Activity {

    private static final int REQ_SAVE_AS = 2001;
    private static final int REQ_OPEN = 2002;

    private Uri uri;
    private String displayName;
    private String eol = "\n";
    private List<Po.Entry> all = new ArrayList<>();
    private final List<Po.Entry> entries = new ArrayList<>();
    private int selectedIndex = -1;
    private String lastQuery;

    private ListView list;
    private EntryAdapter adapter;
    private TextView title, status, source;
    private EditText target;
    private final EntryUndoManager undo = new EntryUndoManager();
    private final SyntaxHighlighter.Palette palette = SyntaxHighlighter.Palette.light();

    private boolean suppress;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingHighlight;

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_translate);

        ActionBar ab = getActionBar();
        if (ab != null) ab.hide();

        title = findViewById(R.id.titleText);
        status = findViewById(R.id.statusLabel);
        source = findViewById(R.id.sourceText);
        target = findViewById(R.id.targetText);
        list = findViewById(R.id.entryList);

        adapter = new EntryAdapter(this, entries);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> select(pos));

        findViewById(R.id.btnBack).setOnClickListener(v -> onBackPressed());
        findViewById(R.id.btnOverflow).setOnClickListener(this::showMenu);

        target.addTextChangedListener(new TextWatcher() {
            private String before;
            private int beforeCaret;

            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {
                if (suppress) return;
                before = s.toString();
                beforeCaret = target.getSelectionStart();
            }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (suppress) return;
                Po.Entry e = current();
                if (e == null || e.hasPlural) return;
                String now = s.toString();
                boolean force = Math.abs(now.length() - before.length()) > 1;
                undo.push(before, beforeCaret, force);
                e.str = now;
                if (e.fuzzy) e.fuzzy = false;   // editing accepts it
                adapter.notifyDataSetChanged();
                updateStatus();
                scheduleHighlight();
            }
        });

        if (savedInstanceState != null) restore(savedInstanceState);
        else {
            Uri u = getIntent().getData();
            if (u != null) {
                String name = getIntent().getStringExtra("display_name");
                try { load(u, name); }
                catch (IOException ex) { toast("Cannot open: " + ex.getMessage()); finish(); }
            }
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("uri", uri == null ? null : uri.toString());
        out.putString("displayName", displayName);
        out.putString("eol", eol);
        out.putInt("selectedIndex", selectedIndex);
        out.putSerializable("all", new ArrayList<>(all));
    }

    @SuppressWarnings("unchecked")
    private void restore(Bundle b) {
        String u = b.getString("uri");
        uri = u == null ? null : Uri.parse(u);
        displayName = b.getString("displayName");
        eol = b.getString("eol", "\n");
        List<Po.Entry> restored = (List<Po.Entry>) b.getSerializable("all");
        if (restored != null) all = new ArrayList<>(restored);
        rebuildEntries();
        int sel = b.getInt("selectedIndex", -1);
        if (sel >= 0 && sel < entries.size()) select(sel);
        else { adapter.notifyDataSetChanged(); updateStatus(); }
    }

    // ------------------------------------------------------------ file I/O

    private void load(Uri u, String name) throws IOException {
        String text = readAll(u);
        uri = u;
        displayName = name;
        eol = text.contains("\r\n") ? "\r\n" : "\n";
        all = Po.parseBlocks(text);
        rebuildEntries();
        if (!entries.isEmpty()) select(0);
        else { adapter.notifyDataSetChanged(); updateStatus(); }
    }

    private String readAll(Uri u) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(u)) {
            if (in == null) throw new IOException("Cannot open stream");
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] tmp = new byte[8192];
            int n;
            while ((n = in.read(tmp)) > 0) buf.write(tmp, 0, n);
            return buf.toString(StandardCharsets.UTF_8.name());
        }
    }

    private boolean save() {
        if (uri == null) return false;
        try {
            String text = Po.render(all, eol);
            try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("Cannot open for writing");
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
            for (Po.Entry e : all) if (e.modified()) { e.lines = e.rebuilt(); e.parse(); }
            adapter.notifyDataSetChanged();
            updateStatus();
            toast("Saved");
            return true;
        } catch (IOException ex) {
            toast("Save failed: " + ex.getMessage());
            return false;
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri newUri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(newUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException ignored) {}
        if (req == REQ_SAVE_AS) {
            uri = newUri;
            displayName = newUri.getLastPathSegment();
            save();
        } else if (req == REQ_OPEN) {
            try { load(newUri, newUri.getLastPathSegment()); }
            catch (IOException ex) { toast("Cannot open: " + ex.getMessage()); }
        }
    }

    private void rebuildEntries() {
        entries.clear();
        for (Po.Entry e : all) if (e.isEntry) entries.add(e);
    }

    // ------------------------------------------------------------ UI actions

    private Po.Entry current() {
        if (selectedIndex < 0 || selectedIndex >= entries.size()) return null;
        return entries.get(selectedIndex);
    }

    private void select(int i) {
        if (i < 0 || i >= entries.size()) return;
        selectedIndex = i;
        adapter.setSelectedPosition(i);
        adapter.notifyDataSetChanged();
        list.smoothScrollToPosition(i);
        showEntry(entries.get(i));
    }

    private void showEntry(Po.Entry e) {
        suppress = true;
        StringBuilder src = new StringBuilder();
        if (e.ctxt != null) src.append("Context: ").append(e.ctxt).append("\n\n");
        src.append(e.id);
        if (e.plural != null) src.append("\n\nPlural: ").append(e.plural);
        source.setText(SyntaxHighlighter.highlight(src, palette), TextView.BufferType.SPANNABLE);

        target.setText(e.hasPlural ? e.pluralView : e.str);
        target.setEnabled(!e.hasPlural);
        target.setSelection(target.getText().length());
        suppress = false;

        undo.reset();
        if (!e.hasPlural) SyntaxHighlighter.apply(target, palette);
        updateStatus();
    }

    private void updateStatus() {
        int t = 0, f = 0, u = 0;
        for (Po.Entry e : entries) {
            switch (e.status()) {
                case TRANSLATED: t++; break;
                case FUZZY: f++; break;
                default: u++;
            }
        }
        String s = "Translated " + t + " · Fuzzy " + f + " · Untranslated " + u;
        if (selectedIndex >= 0) s += "   |   " + (selectedIndex + 1) + " / " + entries.size();
        status.setText(s);
        String dirty = unsaved() ? "* " : "";
        title.setText(dirty + (displayName != null ? displayName : "PO Editor"));
    }

    private boolean unsaved() {
        for (Po.Entry e : all) if (e.modified()) return true;
        return false;
    }

    private void scheduleHighlight() {
        if (pendingHighlight != null) handler.removeCallbacks(pendingHighlight);
        pendingHighlight = () -> {
            pendingHighlight = null;
            if (target.isEnabled()) SyntaxHighlighter.apply(target, palette);
        };
        handler.postDelayed(pendingHighlight, 60);
    }

    // ------------------------------------------------------------ navigation

    private void jump(Predicate<Po.Entry> p, int dir) {
        int n = entries.size();
        if (n == 0) return;
        int cur = selectedIndex;
        if (cur < 0) cur = dir > 0 ? -1 : n;
        for (int k = 1; k <= n; k++) {
            int i = Math.floorMod(cur + dir * k, n);
            if (p.test(entries.get(i))) { select(i); return; }
        }
        toast("None found");
    }

    private void toggleFuzzy() {
        Po.Entry e = current();
        if (e == null) return;
        e.fuzzy = !e.fuzzy;
        adapter.notifyDataSetChanged();
        updateStatus();
    }

    private void undo() {
        Po.Entry e = current();
        if (e == null || e.hasPlural) return;
        EntryUndoManager.State s = undo.undo(new EntryUndoManager.State(target.getText().toString(), target.getSelectionStart()));
        if (s == null) return;
        applyUndo(e, s);
    }

    private void redo() {
        Po.Entry e = current();
        if (e == null || e.hasPlural) return;
        EntryUndoManager.State s = undo.redo(new EntryUndoManager.State(target.getText().toString(), target.getSelectionStart()));
        if (s == null) return;
        applyUndo(e, s);
    }

    private void applyUndo(Po.Entry e, EntryUndoManager.State s) {
        suppress = true;
        target.setText(s.text);
        target.setSelection(Math.min(s.caret, s.text.length()));
        suppress = false;
        e.str = s.text;
        adapter.notifyDataSetChanged();
        updateStatus();
        scheduleHighlight();
    }

    private void showFindDialog() {
        EditText input = new EditText(this);
        if (lastQuery != null) input.setText(lastQuery);
        input.setHint("Search in msgctxt / msgid / msgstr");
        new AlertDialog.Builder(this)
                .setTitle("Find")
                .setView(input)
                .setPositiveButton("Find", (d, w) -> {
                    String q = input.getText().toString();
                    if (!q.isEmpty()) { lastQuery = q; jump(e -> matches(e, q), 1); }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private static boolean matches(Po.Entry e, String q) {
        String needle = q.toLowerCase();
        for (String s : new String[]{e.ctxt, e.id, e.plural, e.hasPlural ? e.pluralView : e.str})
            if (s != null && s.toLowerCase().contains(needle)) return true;
        return false;
    }

    // ------------------------------------------------------------ menu

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        String[] items = {
                "Save", "Save As…", "Open…",
                "Find…", "Find Next", "Find Previous",
                "Next Untranslated", "Previous Untranslated",
                "Next Fuzzy", "Previous Fuzzy",
                "Toggle Fuzzy",
                "Undo", "Redo"
        };
        for (int i = 0; i < items.length; i++) pm.getMenu().add(0, i, i, items[i]);
        pm.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 0: save(); return true;
                case 1: saveAs(); return true;
                case 2: pickOpen(); return true;
                case 3: showFindDialog(); return true;
                case 4: if (lastQuery != null) jump(e -> matches(e, lastQuery), 1); return true;
                case 5: if (lastQuery != null) jump(e -> matches(e, lastQuery), -1); return true;
                case 6: jump(e -> e.status() == Po.Status.UNTRANSLATED, 1); return true;
                case 7: jump(e -> e.status() == Po.Status.UNTRANSLATED, -1); return true;
                case 8: jump(e -> e.status() == Po.Status.FUZZY, 1); return true;
                case 9: jump(e -> e.status() == Po.Status.FUZZY, -1); return true;
                case 10: toggleFuzzy(); return true;
                case 11: undo(); return true;
                case 12: redo(); return true;
            }
            return false;
        });
        pm.show();
    }

    private void saveAs() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TITLE, displayName != null ? displayName : "messages.po");
        startActivityForResult(i, REQ_SAVE_AS);
    }

    private void pickOpen() {
        if (!confirmDiscard()) return;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        startActivityForResult(i, REQ_OPEN);
    }

    // ------------------------------------------------------------ back / dirty

    @Override
    public void onBackPressed() {
        if (!confirmDiscard()) return;
        finish();
    }

    private boolean confirmDiscard() {
        if (!unsaved()) return true;
        final boolean[] ok = {false};
        new AlertDialog.Builder(this)
                .setMessage("Save changes?")
                .setPositiveButton("Save", (d, w) -> ok[0] = save())
                .setNegativeButton("Discard", (d, w) -> ok[0] = true)
                .setNeutralButton("Cancel", null)
                .show();
        return ok[0];
    }

    // ------------------------------------------------------------ hardware keys

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        boolean ctrl = event.isCtrlPressed();
        boolean alt = event.isAltPressed();
        boolean shift = event.isShiftPressed();
        if (ctrl && keyCode == KeyEvent.KEYCODE_S) { save(); return true; }
        if (ctrl && keyCode == KeyEvent.KEYCODE_U) { toggleFuzzy(); return true; }
        if (ctrl && keyCode == KeyEvent.KEYCODE_F) { showFindDialog(); return true; }
        if (alt && keyCode == KeyEvent.KEYCODE_DPAD_DOWN) { jump(e -> e.status() == Po.Status.UNTRANSLATED, 1); return true; }
        if (alt && keyCode == KeyEvent.KEYCODE_DPAD_UP)   { jump(e -> e.status() == Po.Status.UNTRANSLATED, -1); return true; }
        if (alt && keyCode == KeyEvent.KEYCODE_F) { jump(e -> e.status() == Po.Status.FUZZY, shift ? -1 : 1); return true; }
        return super.onKeyDown(keyCode, event);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
