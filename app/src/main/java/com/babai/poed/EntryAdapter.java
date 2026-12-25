package com.babai.poed;

import android.content.Context;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.List;

/** Port of the desktop Cell renderer: status strip + tinted row + bold/dim text. */
public class EntryAdapter extends BaseAdapter {
    private static final int RED = 0xFFD64545, AMBER = 0xFFE0A100, GREEN = 0xFF3A9D5D;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SELECTED_BG = 0xFFE3F2FD;

    private final Context ctx;
    private final List<Po.Entry> entries;
    private int selectedPosition = -1;

    public EntryAdapter(Context ctx, List<Po.Entry> entries) {
        this.ctx = ctx;
        this.entries = entries;
    }

    public void setSelectedPosition(int p) { selectedPosition = p; }

    @Override public int getCount() { return entries.size(); }
    @Override public Po.Entry getItem(int i) { return entries.get(i); }
    @Override public long getItemId(int i) { return i; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder h;
        if (convertView == null) {
            convertView = LayoutInflater.from(ctx).inflate(R.layout.item_entry, parent, false);
            h = new ViewHolder();
            h.strip = convertView.findViewById(R.id.statusStrip);
            h.id = convertView.findViewById(R.id.entryId);
            h.str = convertView.findViewById(R.id.entryStr);
            convertView.setTag(h);
        } else {
            h = (ViewHolder) convertView.getTag();
        }

        Po.Entry e = entries.get(position);
        Po.Status s = e.status();
        int color = s == Po.Status.UNTRANSLATED ? RED
                  : s == Po.Status.FUZZY ? AMBER : GREEN;

        h.strip.setBackgroundColor(color);

        int bg = WHITE;
        if (position == selectedPosition) bg = SELECTED_BG;
        else if (s != Po.Status.TRANSLATED) bg = blend(WHITE, color, 0.10f);
        convertView.setBackgroundColor(bg);

        h.id.setText((e.modified() ? "* " : "") + oneLine(e.id));
        h.id.setTypeface(null, e.modified() ? Typeface.BOLD : Typeface.NORMAL);

        if (s == Po.Status.UNTRANSLATED) {
            h.str.setText("— untranslated —");
            h.str.setTypeface(null, Typeface.ITALIC);
        } else if (e.hasPlural) {
            h.str.setText("(plural)");
            h.str.setTypeface(null, Typeface.NORMAL);
        } else if (s == Po.Status.FUZZY) {
            h.str.setText("fuzzy: " + oneLine(e.str));
            h.str.setTypeface(null, Typeface.ITALIC);
        } else {
            h.str.setText(oneLine(e.str));
            h.str.setTypeface(null, Typeface.NORMAL);
        }

        return convertView;
    }

    private static String oneLine(String s) { return s.replace("\n", " ¶ "); }

    private static int blend(int base, int c, float t) {
        int br = (base >> 16) & 0xFF, bg = (base >> 8) & 0xFF, bb = base & 0xFF;
        int cr = (c >> 16) & 0xFF, cg = (c >> 8) & 0xFF, cb = c & 0xFF;
        int r = (int) (br * (1 - t) + cr * t);
        int g = (int) (bg * (1 - t) + cg * t);
        int b = (int) (bb * (1 - t) + cb * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    static class ViewHolder {
        View strip;
        TextView id, str;
    }
}
