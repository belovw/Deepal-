package com.belov.deepallauncher;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Diagnostics: every MessageProperty topic the head unit mirrors into logcat,
 * with its latest value, live. Use it to discover topic names (engine coolant
 * temperature, fuel level, SoC, etc.) that are not yet wired into the launcher.
 */
public class RawDataActivity extends Activity implements CarDataReader.Listener {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final TreeMap<String, String> values = new TreeMap<>();
    private CarDataReader reader;
    private ArrayAdapter<String> adapter;
    private EditText filter;
    private TextView status;
    private boolean dirty;

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            if (dirty) {
                dirty = false;
                applyFilter();
            }
            ui.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(12, 12, 16));
        root.setPadding(dp(16), dp(16), dp(16), dp(8));

        TextView title = tv(16, Color.LTGRAY);
        title.setText("Сырые данные — все топики шины (живые)");
        root.addView(title);

        filter = new EditText(this);
        filter.setHint("поиск топика: temp, engine, coolant, fuel, soc, двигат…");
        filter.setTextColor(Color.WHITE);
        filter.setHintTextColor(Color.GRAY);
        filter.setSingleLine(true);
        filter.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(); }
            public void afterTextChanged(Editable s) {}
        });
        root.addView(filter);

        status = tv(12, Color.rgb(29, 158, 117));
        status.setText("—");
        root.addView(status);

        ListView list = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        list.setAdapter(adapter);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        reader = new CarDataReader(this);
        reader.start();
        ui.post(refresh);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(refresh);
        if (reader != null) reader.stop();
        super.onPause();
    }

    @Override
    public void onCarValue(String topic, String rawValue) {
        synchronized (values) {
            values.put(topic, rawValue);
        }
        dirty = true;
    }

    @Override
    public void onStatus(String text) {
        final String t = text + " · топиков: " + values.size();
        ui.post(() -> status.setText(t));
    }

    private void applyFilter() {
        String q = filter.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<String> lines = new ArrayList<>();
        synchronized (values) {
            for (Map.Entry<String, String> e : values.entrySet()) {
                if (q.isEmpty() || e.getKey().toLowerCase(Locale.ROOT).contains(q)) {
                    lines.add(e.getKey() + " = " + e.getValue());
                }
            }
        }
        adapter.clear();
        adapter.addAll(lines);
        adapter.notifyDataSetChanged();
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
