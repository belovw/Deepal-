package com.belov.deepallauncher;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Test screen: every function from the firmware catalog (metaId + name).
 * Tap a row to send that metaId through the assistant action pipeline.
 * The params field adds ActionNluData params, e.g.:
 *   op=open
 *   position=main_driver;scale_offset=temperature_up   (climate)
 */
public class FunctionTestActivity extends Activity {

    private static final class Fn {
        final int metaId;
        final String ru, en, cat;
        Fn(int metaId, String ru, String en, String cat) {
            this.metaId = metaId; this.ru = ru; this.en = en; this.cat = cat;
        }
        String line() { return metaId + " · " + ru + "   [" + cat + "]"; }
    }

    private final List<Fn> all = new ArrayList<>();
    private final List<Fn> shown = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private TextView status;
    private EditText paramsField;
    private EditText targetField;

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

        paramsField = new EditText(this);
        paramsField.setHint("params (необязательно): op=open  ·  position=main_driver;scale_offset=temperature_up");
        paramsField.setTextColor(Color.WHITE);
        paramsField.setHintTextColor(Color.GRAY);
        paramsField.setSingleLine(true);
        paramsField.setTextSize(12);
        root.addView(paramsField);

        targetField = new EditText(this);
        targetField.setHint("приёмник: пусто=авто · dc · hvac · pkg/cls");
        targetField.setTextColor(Color.WHITE);
        targetField.setHintTextColor(Color.GRAY);
        targetField.setSingleLine(true);
        targetField.setTextSize(12);
        root.addView(targetField);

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

    /** Parse "k=v;k2=v2" into an ordered map, or null if empty. */
    private Map<String, String> parseParams() {
        String raw = paramsField.getText().toString().trim();
        if (raw.isEmpty()) return null;
        Map<String, String> m = new LinkedHashMap<>();
        for (String pair : raw.split("[;,]")) {
            int i = pair.indexOf('=');
            if (i > 0) m.put(pair.substring(0, i).trim(), pair.substring(i + 1).trim());
        }
        return m.isEmpty() ? null : m;
    }

    private void send(Fn f) {
        Map<String, String> p = parseParams();
        String target = targetField.getText().toString().trim();
        if (target.isEmpty()) target = guessTarget(f);
        String result = CarControl.send(this, target, f.metaId, p);
        String msg = f.metaId + " " + f.ru + " →" + (target.isEmpty() ? "dc" : target)
                + (p == null ? "" : " " + p) + ": " + result;
        status.setText(msg);
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    /** Guess the owning action service from the function's category/name. */
    private String guessTarget(Fn f) {
        String s = (f.cat + " " + f.en + " " + f.ru).toLowerCase(Locale.ROOT);
        if (s.contains("hvac") || s.contains("climate") || s.contains("aircon")
                || s.contains("air_con") || s.contains("defrost") || s.contains("blow")
                || s.contains("fan") || s.contains("temperature") || s.contains("климат")
                || s.contains("кондицион") || s.contains("обдув") || s.contains("вентил")) {
            return "hvac";
        }
        return "dc";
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
