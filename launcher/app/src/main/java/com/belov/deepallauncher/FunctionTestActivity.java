package com.belov.deepallauncher;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Test screen: every function from the firmware catalog (metaId + name).
 * Tap a row to send that metaId through the assistant action pipeline.
 * The op switch adds params.op = open/close for functions that need it.
 */
public class FunctionTestActivity extends Activity {

    private static final class Fn {
        final int metaId;
        final String ru, en, cat;
        Fn(int metaId, String ru, String en, String cat) {
            this.metaId = metaId; this.ru = ru; this.en = en; this.cat = cat;
        }
        String line() {
            return metaId + " · " + ru + "   [" + cat + "]";
        }
    }

    private final List<Fn> all = new ArrayList<>();
    private final List<Fn> shown = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private TextView status;
    private String op = null; // null | "open" | "close"

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadCsv();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 12, 16));
        root.setPadding(dp(16), dp(16), dp(16), dp(8));

        TextView title = tv(16, Color.LTGRAY);
        title.setText("Тест функций (" + all.size() + ") — тап шлёт команду");
        root.addView(title);

        EditText filter = new EditText(this);
        filter.setHint("поиск: название, категория или metaId");
        filter.setTextColor(Color.WHITE);
        filter.setHintTextColor(Color.GRAY);
        filter.setSingleLine(true);
        root.addView(filter);

        // op switch
        LinearLayout opRow = new LinearLayout(this);
        opRow.setOrientation(LinearLayout.HORIZONTAL);
        opRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView opLbl = tv(13, Color.GRAY);
        opLbl.setText("параметр op: ");
        opRow.addView(opLbl);
        final Button bNone = new Button(this), bOpen = new Button(this), bClose = new Button(this);
        bNone.setText("нет"); bOpen.setText("open"); bClose.setText("close");
        View.OnClickListener opSel = v -> {
            op = (v == bOpen) ? "open" : (v == bClose) ? "close" : null;
            bNone.setAlpha(op == null ? 1f : 0.5f);
            bOpen.setAlpha("open".equals(op) ? 1f : 0.5f);
            bClose.setAlpha("close".equals(op) ? 1f : 0.5f);
        };
        bNone.setOnClickListener(opSel); bOpen.setOnClickListener(opSel); bClose.setOnClickListener(opSel);
        opSel.onClick(bNone);
        opRow.addView(bNone); opRow.addView(bOpen); opRow.addView(bClose);
        root.addView(opRow);

        status = tv(13, Color.rgb(29, 158, 117));
        status.setText("—");
        root.addView(status);

        ListView list = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> send(shown.get(position)));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        filter.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(s.toString()); }
            public void afterTextChanged(Editable s) {}
        });

        setContentView(root);
        applyFilter("");
    }

    private void send(Fn f) {
        String result = CarControl.send(this, f.metaId, op);
        String msg = f.metaId + " " + f.ru + (op == null ? "" : " [" + op + "]") + ": " + result;
        status.setText(msg);
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void applyFilter(String q) {
        q = q.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        List<String> lines = new ArrayList<>();
        for (Fn f : all) {
            if (q.isEmpty()
                    || f.ru.toLowerCase(Locale.ROOT).contains(q)
                    || f.en.toLowerCase(Locale.ROOT).contains(q)
                    || f.cat.toLowerCase(Locale.ROOT).contains(q)
                    || String.valueOf(f.metaId).contains(q)) {
                shown.add(f);
                lines.add(f.line());
            }
        }
        adapter.clear();
        adapter.addAll(lines);
        adapter.notifyDataSetChanged();
    }

    private void loadCsv() {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("functions.csv")))) {
            String ln;
            while ((ln = r.readLine()) != null) {
                String[] p = ln.split("\\|", -1);
                if (p.length >= 4) {
                    try {
                        all.add(new Fn(Integer.parseInt(p[0].trim()), p[1], p[2], p[3]));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (Exception e) {
            Toast.makeText(this, "Каталог не загружен: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private TextView tv(int sp, int color) {
        TextView t = new TextView(this);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
