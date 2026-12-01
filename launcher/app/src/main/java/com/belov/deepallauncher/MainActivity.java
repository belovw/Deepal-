package com.belov.deepallauncher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity implements CarDataReader.Listener {

    /** Topic from the head unit log -> label shown on the car panel. */
    private static final Map<String, String> CAR_LABELS = new java.util.LinkedHashMap<>();
    static {
        CAR_LABELS.put("DrivingInfo/Speed", "Скорость, км/ч");
        CAR_LABELS.put("DrivingInfo/Gear", "Передача");
        CAR_LABELS.put("DrivingInfo/SteeringWheelAngle", "Руль, ° (+ влево)");
        CAR_LABELS.put("EnergyInfo/LowVoltBatteryVoltage", "АКБ 12 В, В");
        CAR_LABELS.put("EnergyInfo/SocPercent", "Заряд батареи, %");
        CAR_LABELS.put("EnergyInfo/SocResidualRange", "Запас хода (эл.), км");
        CAR_LABELS.put("EnergyInfo/FuelResidualRange", "Запас хода (топливо), км");
        CAR_LABELS.put("DrivingInfo/TotalDriveDistance", "Пробег, км");
        CAR_LABELS.put("DrivingInfo/EnginePower", "Мощность (+тяга/−рекуп.)");
        CAR_LABELS.put(CarDataReader.TOPIC_ENGINE, "ДВС (генератор)");
        CAR_LABELS.put("BodyInfo/EPB", "Ручник (EPB)");
        CAR_LABELS.put("BodyInfo/GasDetection", "Проверка газов (прогон ДВС)");
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final List<ResolveInfo> apps = new ArrayList<>();
    private final Map<String, TextView> carViews = new HashMap<>();
    private TextView clockView;
    private TextView statusView;
    private AppAdapter adapter;
    private CarDataReader reader;

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            clockView.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            ui.postDelayed(this, 15_000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Color.rgb(12, 12, 16));
        root.setPadding(dp(16), dp(16), dp(16), dp(16));

        // Left: header + app grid.
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 3f);
        root.addView(left, leftLp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        clockView = text(40, Color.WHITE);
        statusView = text(14, Color.GRAY);
        statusView.setPadding(dp(16), 0, 0, 0);
        header.addView(clockView);
        header.addView(statusView);
        TextView buildView = text(12, Color.GRAY);
        buildView.setText("build " + BuildConfig.BUILD_ID);
        buildView.setPadding(dp(16), 0, 0, 0);
        header.addView(buildView);
        left.addView(header);

        GridView grid = new GridView(this);
        grid.setNumColumns(5);
        grid.setVerticalSpacing(dp(12));
        grid.setHorizontalSpacing(dp(12));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        adapter = new AppAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                launch(apps.get(position).activityInfo.packageName);
            }
        });
        left.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Right: scrollable car panel + controls.
        ScrollView scroll = new ScrollView(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(8), 0, 0);
        scroll.addView(panel);

        TextView title = text(18, Color.LTGRAY);
        title.setText("Авто");
        panel.addView(title);
        for (Map.Entry<String, String> e : CAR_LABELS.entrySet()) {
            TextView row = text(22, Color.WHITE);
            row.setText(e.getValue() + ": —");
            row.setPadding(0, dp(10), 0, 0);
            carViews.put(e.getKey(), row);
            panel.addView(row);
        }

        // Controls. metaId pairs from the firmware catalog; direction (вкл/выкл) to confirm on the car.
        TextView ctlTitle = text(16, Color.LTGRAY);
        ctlTitle.setText("Управление");
        ctlTitle.setPadding(0, dp(24), 0, dp(6));
        panel.addView(ctlTitle);
        addControlRow(panel, "Ближний свет", 1042, 1043, "Вкл", "Выкл");
        addControlRow(panel, "Габариты", 1044, 1045, "Вкл", "Выкл");
        addControlRow(panel, "Задние ПТФ", 1047, 1048, "Вкл", "Выкл");
        addControlRow(panel, "Авто-дальний", 1040, 1041, "Вкл", "Выкл");
        addControlRow(panel, "Зеркала", 1094, 1095, "Разложить", "Сложить");
        addControlRow(panel, "Обогрев зеркал", 1360, 1361, "Вкл", "Выкл");
        addControlRow(panel, "Обогрев руля", 1307, 1308, "Вкл", "Выкл");
        addParamRow(panel, "Темп. водителя", "hvac", 1276,
                "+°", map("position", "main_driver", "scale_offset", "temperature_up"),
                "−°", map("position", "main_driver", "scale_offset", "temperature_down"));

        Button testBtn = new Button(this);
        testBtn.setText("Тест всех функций");
        testBtn.setOnClickListener(v -> startActivity(new Intent(this, FunctionTestActivity.class)));
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tbLp.topMargin = dp(16);
        panel.addView(testBtn, tbLp);

        Button rawBtn = new Button(this);
        rawBtn.setText("Сырые данные (все топики)");
        rawBtn.setOnClickListener(v -> startActivity(new Intent(this, RawDataActivity.class)));
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rbLp.topMargin = dp(8);
        panel.addView(rawBtn, rbLp);

        root.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        setContentView(root);
        loadApps();
        reader = new CarDataReader(this);
        reader.start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(clockTick);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(clockTick);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        reader.stop();
        super.onDestroy();
    }

    /** Launcher must not close on Back. */
    @Override
    public void onBackPressed() {
    }

    @Override
    public void onCarValue(String topic, String rawValue) {
        final TextView view = carViews.get(topic);
        if (view == null) {
            return;
        }
        final String shown;
        if ("DrivingInfo/Gear".equals(topic)) {
            shown = gearName(rawValue);
        } else if (CarDataReader.TOPIC_ENGINE.equals(topic)) {
            shown = "true".equals(rawValue) ? "работает" : "стоит";
        } else if ("BodyInfo/GasDetection".equals(topic)) {
            shown = "1".equals(rawValue) ? "ВКЛ" : "выкл (" + rawValue + ")";
        } else {
            shown = rawValue;
        }
        final String text = CAR_LABELS.get(topic) + ": " + shown;
        ui.post(new Runnable() {
            @Override
            public void run() {
                view.setText(text);
            }
        });
    }

    @Override
    public void onStatus(String status) {
        ui.post(new Runnable() {
            @Override
            public void run() {
                statusView.setText(status);
            }
        });
    }

    /** One control row: a label and two buttons that send the two metaIds of the function. */
    private void addControlRow(LinearLayout panel, String label, int metaA, int metaB, String aText, String bText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, 0);
        TextView lbl = text(14, Color.WHITE);
        lbl.setText(label);
        lbl.setWidth(dp(150));
        row.addView(lbl);
        Button a = new Button(this);
        a.setText(aText);
        a.setOnClickListener(v -> sendMeta(metaA, label + " " + aText));
        row.addView(a);
        Button b = new Button(this);
        b.setText(bText);
        b.setOnClickListener(v -> sendMeta(metaB, label + " " + bText));
        row.addView(b);
        panel.addView(row);
    }

    private void sendMeta(int metaId, String label) {
        String result = CarControl.send(this, metaId, (String) null);
        Toast.makeText(this, label + " (" + metaId + "): " + result, Toast.LENGTH_SHORT).show();
    }

    /** Control row whose buttons send the same metaId (to a target service) with different params. */
    private void addParamRow(LinearLayout panel, String label, String target, int metaId,
                             String aText, java.util.Map<String, String> aParams,
                             String bText, java.util.Map<String, String> bParams) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, 0);
        TextView lbl = text(14, Color.WHITE);
        lbl.setText(label);
        lbl.setWidth(dp(150));
        row.addView(lbl);
        Button a = new Button(this);
        a.setText(aText);
        a.setOnClickListener(v -> {
            String r = CarControl.send(this, target, metaId, aParams);
            Toast.makeText(this, label + " " + aText + " (" + metaId + "): " + r, Toast.LENGTH_SHORT).show();
        });
        row.addView(a);
        Button b = new Button(this);
        b.setText(bText);
        b.setOnClickListener(v -> {
            String r = CarControl.send(this, target, metaId, bParams);
            Toast.makeText(this, label + " " + bText + " (" + metaId + "): " + r, Toast.LENGTH_SHORT).show();
        });
        row.addView(b);
        panel.addView(row);
    }

    private static java.util.Map<String, String> map(String... kv) {
        java.util.Map<String, String> m = new java.util.LinkedHashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i], kv[i + 1]);
        return m;
    }

    /** Gear values confirmed on the car: 0 = P, 1 = R, 2 = N, 3 = D. */
    private static String gearName(String raw) {
        switch (raw) {
            case "0": return "P (0)";
            case "1": return "R (1)";
            case "2": return "N (2)";
            case "3": return "D (3)";
            default: return raw;
        }
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo info : pm.queryIntentActivities(main, 0)) {
            if (!info.activityInfo.packageName.equals(getPackageName())) {
                apps.add(info);
            }
        }
        apps.sort((a, b) -> a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
    }

    private void launch(String packageName) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(packageName);
        if (intent != null) {
            startActivity(intent);
        }
    }

    private TextView text(int sp, int color) {
        TextView tv = new TextView(this);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return apps.size();
        }

        @Override
        public Object getItem(int position) {
            return apps.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            PackageManager pm = getPackageManager();
            ResolveInfo info = apps.get(position);
            LinearLayout cell = new LinearLayout(MainActivity.this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(4), dp(8), dp(4), dp(8));

            ImageView icon = new ImageView(MainActivity.this);
            Drawable d = info.loadIcon(pm);
            icon.setImageDrawable(d);
            cell.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));

            TextView label = text(13, Color.WHITE);
            label.setGravity(Gravity.CENTER);
            label.setSingleLine(true);
            label.setText(info.loadLabel(pm));
            cell.addView(label);
            return cell;
        }
    }
}
