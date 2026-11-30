package com.belov.deepallauncher;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads vehicle bus messages that the head unit mirrors into logcat.
 * Lines look like:
 * "I MessageProperty: receive DrivingInfo/Speed, value : CarPropertyValue{id=0x400000b, ..., value=1.0, ..."
 * Requires android.permission.READ_LOGS (granted via adb: pm grant).
 */
public class CarDataReader {

    public interface Listener {
        /** Called on a background thread. */
        void onCarValue(String topic, String rawValue);

        /** Called on a background thread. */
        void onStatus(String text);
    }

    private static final Pattern RECEIVE_LINE = Pattern.compile(
            "MessageProperty: receive ([^,]+), value : CarPropertyValue\\{id=(0x[0-9a-fA-F]+), .*?value=([^,]+),");

    private final Listener listener;
    private volatile Process process;
    private volatile boolean running;

    public CarDataReader(Listener listener) {
        this.listener = listener;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        Thread thread = new Thread(this::readLoop, "car-data-reader");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
        Process p = process;
        if (p != null) {
            p.destroy();
        }
    }

    private void readLoop() {
        try {
            process = new ProcessBuilder("logcat", "-v", "threadtime", "-T", "1", "MessageProperty:I", "*:S")
                    .redirectErrorStream(true)
                    .start();
            listener.onStatus("logcat: connected");
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while (running && (line = reader.readLine()) != null) {
                    Matcher m = RECEIVE_LINE.matcher(line);
                    if (m.find()) {
                        listener.onCarValue(m.group(1).trim(), m.group(3).trim());
                    }
                }
            }
            listener.onStatus("logcat: stopped");
        } catch (Exception e) {
            listener.onStatus("logcat error: " + e.getMessage());
        } finally {
            running = false;
        }
    }
}
