package com.babai.poed;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.provider.OpenableColumns;
import android.widget.Button;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int REQ_OPEN_PO = 1001;
    private static final int REQ_CREATE_PO = 1002;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Button btnOpen = findViewById(R.id.btnOpenPo);
        btnOpen.setOnClickListener(v -> guardSession(this::openPoFile));

        Button btnNew = findViewById(R.id.btnNewPo);
        if (btnNew != null) btnNew.setOnClickListener(v -> guardSession(this::newPoFile));

        findViewById(R.id.btnResume).setOnClickListener(v -> resumeSession());
    }

    @Override
    protected void onResume() {
        super.onResume();
        Session s = Session.read(this);
        Button b = findViewById(R.id.btnResume);
        b.setVisibility(s == null ? View.GONE : View.VISIBLE);
        if (s != null) b.setText("Resume " + s.displayName + (s.unsaved() ? " (unsaved changes)" : ""));
    }

    private void resumeSession() {
        startActivity(new Intent(this, TranslateActivity.class).putExtra("resume", true));
    }

    /** Opening another file replaces the stored session, so ask if that would lose edits. */
    private void guardSession(Runnable then) {
        Session s = Session.read(this);
        if (s == null || !s.unsaved()) { then.run(); return; }
        new AlertDialog.Builder(this)
                .setMessage(s.displayName + " has unsaved changes.")
                .setPositiveButton("Resume", (d, w) -> resumeSession())
                .setNegativeButton("Discard", (d, w) -> {
                    Session.delete(this);
                    onResume();
                    then.run();
                })
                .setNeutralButton("Cancel", null)
                .show();
    }

    private void openPoFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_OPEN_PO);
    }

    private void newPoFile() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, "messages.po");
        startActivityForResult(intent, REQ_CREATE_PO);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (SecurityException ignored) {}

        String name = displayName(uri);
        if (requestCode == REQ_OPEN_PO) {
            if (name != null && !name.toLowerCase().endsWith(".po")) {
                Toast.makeText(this, "Not a .po file: " + name, Toast.LENGTH_SHORT).show();
                return;
            }
            launchEditor(uri, name);
        } else if (requestCode == REQ_CREATE_PO) {
            launchEditor(uri, name);
        }
    }

    private void launchEditor(Uri uri, String name) {
        Intent i = new Intent(this, TranslateActivity.class);
        i.setData(uri);
        i.putExtra("display_name", name);
        startActivity(i);
    }

    /** Reliable name for document providers; falls back to the path segment. */
    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) return c.getString(i);
            }
        } catch (Exception ignored) {}
        return uri.getLastPathSegment();
    }
}
