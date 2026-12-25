package com.babai.poed;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** PO file model: byte-preserving parse + render, ported from the desktop PoEditor. */
public final class Po {
    private Po() {}

    public enum Status { UNTRANSLATED, FUZZY, TRANSLATED }

    /** One block of the file (non-empty lines + the blank lines after it). */
    public static final class Entry implements Serializable {
        private static final long serialVersionUID = 1L;

        public List<String> lines = new ArrayList<>();
        public List<String> gap = new ArrayList<>();
        public String ctxt, id, plural, str = "", pluralView = "";
        public boolean isEntry, hasPlural, pluralFilled, obsolete, fuzzy;
        public String origStr = "";
        public boolean origFuzzy;
        public int flagsIdx = -1, strStart = -1, strEnd = -1;

        public Status status() {
            if (fuzzy) return Status.FUZZY;
            boolean empty = hasPlural ? !pluralFilled : str.isEmpty();
            return empty ? Status.UNTRANSLATED : Status.TRANSLATED;
        }

        public boolean modified() { return !str.equals(origStr) || fuzzy != origFuzzy; }

        void parse() {
            ctxt = id = plural = null;
            str = pluralView = "";
            hasPlural = pluralFilled = obsolete = fuzzy = false;
            flagsIdx = strStart = strEnd = -1;
            for (int i = 0; i < lines.size(); ) {
                String l = lines.get(i);
                StringBuilder sb = new StringBuilder();
                if (l.startsWith("#~")) { obsolete = true; i++; }
                else if (l.startsWith("#,")) {
                    flagsIdx = i;
                    fuzzy = ("," + l.substring(2).replace(" ", "") + ",").contains(",fuzzy,");
                    i++;
                } else if (l.startsWith("msgctxt ")) { i = read(i, 8, sb); ctxt = sb.toString(); }
                else if (l.startsWith("msgid_plural ")) { i = read(i, 13, sb); plural = sb.toString(); hasPlural = true; }
                else if (l.startsWith("msgid ")) { i = read(i, 6, sb); id = sb.toString(); }
                else if (l.startsWith("msgstr[") && l.indexOf(']') > 0) {
                    int close = l.indexOf(']');
                    i = read(i, Math.min(close + 2, l.length()), sb);
                    hasPlural = true;
                    if (sb.length() > 0) pluralFilled = true;
                    pluralView += l.substring(6, close + 1) + " " + sb + "\n";
                } else if (l.startsWith("msgstr ")) {
                    strStart = i;
                    i = read(i, 7, sb);
                    strEnd = i;
                    str = sb.toString();
                } else i++;
            }
            isEntry = id != null && !obsolete && !(id.isEmpty() && ctxt == null);
            origStr = str;
            origFuzzy = fuzzy;
        }

        private int read(int i, int kwLen, StringBuilder out) {
            out.append(unquote(lines.get(i).substring(kwLen)));
            i++;
            while (i < lines.size() && lines.get(i).trim().startsWith("\""))
                out.append(unquote(lines.get(i++)));
            return i;
        }

        /** The block's lines with only the changed parts regenerated. */
        List<String> rebuilt() {
            List<String> L = new ArrayList<>(lines);
            if (!hasPlural && !str.equals(origStr)) {
                List<String> ns = formatMsgstr(str);
                if (strStart >= 0) {
                    for (int k = strEnd - 1; k >= strStart; k--) L.remove(k);
                    L.addAll(strStart, ns);
                } else L.addAll(ns);
            }
            if (fuzzy != origFuzzy) {
                if (flagsIdx >= 0) {
                    List<String> keep = new ArrayList<>();
                    for (String p : L.get(flagsIdx).substring(2).split(",")) {
                        p = p.trim();
                        if (!p.isEmpty() && !p.equals("fuzzy")) keep.add(p);
                    }
                    if (fuzzy) keep.add(0, "fuzzy");
                    if (keep.isEmpty()) L.remove(flagsIdx);
                    else L.set(flagsIdx, "#, " + String.join(", ", keep));
                } else if (fuzzy) {
                    int at = 0;
                    while (at < L.size() && L.get(at).startsWith("#") && !L.get(at).startsWith("#|")) at++;
                    L.add(at, "#, fuzzy");
                }
            }
            return L;
        }
    }

    public static String unquote(String s) {
        s = s.trim();
        if (s.length() >= 2 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case '"': b.append('"'); break;
                    case '\\': b.append('\\'); break;
                    default: b.append('\\').append(n);
                }
            } else b.append(c);
        }
        return b.toString();
    }

    public static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
                .replace("\t", "\\t").replace("\r", "\\r");
    }

    public static List<String> formatMsgstr(String s) {
        List<String> out = new ArrayList<>();
        if (s.indexOf('\n') < 0) { out.add("msgstr \"" + escape(s) + "\""); return out; }
        out.add("msgstr \"\"");
        for (int start = 0; start < s.length(); ) {
            int nl = s.indexOf('\n', start);
            int end = nl < 0 ? s.length() : nl + 1;
            out.add("\"" + escape(s.substring(start, end)) + "\"");
            start = end;
        }
        return out;
    }

    public static List<Entry> parseBlocks(String text) {
        List<Entry> blocks = new ArrayList<>();
        Entry cur = new Entry();
        for (String l : text.split("\r?\n", -1)) {
            if (l.isEmpty()) cur.gap.add(l);
            else {
                if (!cur.gap.isEmpty()) { blocks.add(cur); cur = new Entry(); }
                cur.lines.add(l);
            }
        }
        blocks.add(cur);
        for (Entry e : blocks) e.parse();
        return blocks;
    }

    public static String render(List<Entry> blocks, String eol) {
        List<String> out = new ArrayList<>();
        for (Entry e : blocks) {
            out.addAll(e.modified() ? e.rebuilt() : e.lines);
            out.addAll(e.gap);
        }
        return String.join(eol, out);
    }
}