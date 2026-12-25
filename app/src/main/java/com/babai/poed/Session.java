package com.babai.poed;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.ArrayList;

/**
 * The editing session, kept in app-private storage. It is too big for the instance-state
 * Bundle (Android limits that to about 1 MB), and a file also survives the task being closed.
 */
final class Session implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final String FILE = "session.bin";

    String uri, displayName, eol, lastQuery;
    ArrayList<Po.Entry> all;
    int selectedIndex, listFirst, listTop, caret;
    boolean listHidden;

    boolean unsaved() {
        for (Po.Entry e : all) if (e.modified()) return true;
        return false;
    }

    /** Writes to a temp file first, so a kill midway leaves the previous session intact. */
    void write(Context c) throws IOException {
        File tmp = new File(c.getFilesDir(), FILE + ".tmp");
        try (ObjectOutputStream out = new ObjectOutputStream(new FileOutputStream(tmp))) {
            out.writeObject(this);
        }
        if (!tmp.renameTo(new File(c.getFilesDir(), FILE)))
            throw new IOException("Cannot replace session file");
    }

    /** Null if there is no session or it cannot be read. */
    static Session read(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) return null;
        try (ObjectInputStream in = new ObjectInputStream(new FileInputStream(f))) {
            return (Session) in.readObject();
        } catch (IOException | ClassNotFoundException | ClassCastException ex) {
            return null;
        }
    }

    static void delete(Context c) {
        new File(c.getFilesDir(), FILE).delete();
    }
}
