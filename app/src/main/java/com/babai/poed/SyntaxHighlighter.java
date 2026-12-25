package com.babai.poed;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.widget.EditText;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Port of the desktop `highlight()`: <tag attr=val>, </tag>, $var, "...", ‘...’, ctx^ prefix. */
public final class SyntaxHighlighter {
    private SyntaxHighlighter() {}

    // \p{L} = any Unicode letter, \p{N} = any Unicode digit. Android's Pattern does not
    // support UNICODE_CHARACTER_CLASS (desktop-only), so spell out the class explicitly.
private static final Pattern TAG = Pattern.compile(
        "</?[\\p{L}_][\\p{L}\\p{N}_:.-]*([^<>]*)>?");
private static final Pattern ATTR = Pattern.compile(
        "[\\p{L}_][\\p{L}\\p{N}_:.-]*(?==)");
private static final Pattern VAR = Pattern.compile(
        "\\$[\\p{L}_][\\p{L}\\p{N}_.]*");
    // "double", 'single' (not apostrophes: must not touch a word on the outside), “typographic”, ‘typographic’
private static final Pattern STR = Pattern.compile(
        "\"[^\"\\n]*\"|\u201C[^\u201C\u201D\\n]*\u201D"
        + "|(?<![\\p{L}\\p{N}_])'[^'\\n]*'(?![\\p{L}\\p{N}_])"
        + "|(?<![\\p{L}\\p{N}_])\u2018[^\u2018\u2019\\n]*\u2019(?![\\p{L}\\p{N}_])");
private static final Pattern CTX = Pattern.compile(
        "\\A[\\p{L}\\p{N}_.:-]+\\^");

    public static final class Palette {
        public final int tag, attr, var, str, ctx;
        private Palette(int t, int a, int v, int s, int c) { tag=t; attr=a; var=v; str=s; ctx=c; }
        public static Palette light() {
            return new Palette(0xFF0B63C5, 0xFFB35900, 0xFF1A8F3C, 0xFFA626A4, 0xFF8A8A8A);
        }
        public static Palette dark() {
            return new Palette(0xFF6CB6FF, 0xFFE5A55D, 0xFF7EE787, 0xFFD2A8FF, 0xFF8B949E);
        }
    }

    /** Colour a read-only TextView (spans are replaced along with the text). */
    public static CharSequence highlight(CharSequence text, Palette p) {
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        paint(sb, sb.toString(), p, true);
        return sb;
    }

    /** Re-colour an editable EditText in place (no cursor / IME reset). */
    public static void apply(EditText edit, Palette p) {
        Editable text = edit.getText();
        if (text == null || text.length() == 0) return;
        for (ForegroundColorSpan s : text.getSpans(0, text.length(), ForegroundColorSpan.class))
            text.removeSpan(s);
        for (StyleSpan s : text.getSpans(0, text.length(), StyleSpan.class))
            text.removeSpan(s);
        paint(text, text.toString(), p, false);
    }

    private static void paint(Spannable span, String s, Palette p, boolean replace) {
        Matcher m = STR.matcher(s);
        while (m.find()) span.setSpan(new ForegroundColorSpan(p.str), m.start(), m.end(), 0);

        m = TAG.matcher(s);
        while (m.find()) {
            int innerStart = m.start(1);
            if (innerStart > m.start())
                span.setSpan(new ForegroundColorSpan(p.tag), m.start(), innerStart, 0);
            Matcher a = ATTR.matcher(s);
            a.region(innerStart, m.end(1));
            while (a.find()) span.setSpan(new ForegroundColorSpan(p.attr), a.start(), a.end(), 0);
            if (m.end() > 0 && s.charAt(m.end() - 1) == '>') {
                int closeStart = m.end() - 1;
                if (closeStart > innerStart && s.charAt(closeStart - 1) == '/') closeStart--;
                span.setSpan(new ForegroundColorSpan(p.tag), closeStart, m.end(), 0);
            }
        }

        m = VAR.matcher(s);
        while (m.find()) span.setSpan(new ForegroundColorSpan(p.var), m.start(), m.end(), 0);

        m = CTX.matcher(s);
        if (m.find()) {
            span.setSpan(new ForegroundColorSpan(p.ctx), m.start(), m.end(), 0);
            span.setSpan(new StyleSpan(Typeface.ITALIC), m.start(), m.end(), 0);
        }
    }
}
