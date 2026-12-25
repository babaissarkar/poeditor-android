package com.babai.poed;

import java.util.ArrayDeque;
import java.util.Deque;

/** Per-entry undo/redo with time-based coalescing (like the desktop UndoManager). */
public final class EntryUndoManager {
    private static final long COALESCE_MS = 500;
    private static final int MAX_HISTORY = 200;

    public static final class State {
        public final String text;
        public final int caret;
        State(String t, int c) { text = t; caret = c; }
    }

    private final Deque<State> undo = new ArrayDeque<>();
    private final Deque<State> redo = new ArrayDeque<>();
    private long burstStartTime;

    public void reset() { undo.clear(); redo.clear(); burstStartTime = 0; }
    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }

    /**
     * Called after every text change. Pushes the state *before the first keystroke of the burst*,
     * and skips subsequent changes within COALESCE_MS unless `force` (paste / delete word).
     */
    public void push(String before, int beforeCaret, boolean force) {
        long now = System.currentTimeMillis();
        boolean newBurst = force || now - burstStartTime > COALESCE_MS;
        if (newBurst) {
            undo.push(new State(before, beforeCaret));
            if (undo.size() > MAX_HISTORY) undo.removeLast();
        }
        burstStartTime = now;
        redo.clear();
    }

    public State undo(State current) {
        if (undo.isEmpty()) return null;
        State s = undo.pop();
        redo.push(current);
        return s;
    }

    public State redo(State current) {
        if (redo.isEmpty()) return null;
        State s = redo.pop();
        undo.push(current);
        return s;
    }
}
