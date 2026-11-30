package com.belov.deepallauncher;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads vehicle bus messages that the head unit mirrors into logcat.
 * Lines look like:
 * "I MessageProperty: receive DrivingInfo/Speed, value : CarPropertyValue{id=0x400000b, ..., value=1.0, ..."
 * Requires android.permission.READ_LOGS (granted via adb: pm grant).
 *
 * Uses periodic "logcat -d" dumps instead of a streaming pipe: the streaming
 * pipe delivered only the first line on the head unit.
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
    private static final long POLL_INTERVAL_MS = 500;
    private static final int DUMP_TAIL = 300;

    private final Listener listener;
    private volatile boolean running;

    public CarDataReader(Listener listener) {
        this.listener = listener;
    }

    public void start() {
        if (running) {
            return;
        }
        running = true;
        Thread thread = new Thread(this::pollLoop, "car-data-reader");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
    }

    private void pollLoop() {
        String lastLine = null;
        int lines = 0;
        int matched = 0;
        while (running) {
            try {
                List<String> dump = dumpLogcat();
                int start = 0;
                if (lastLine != null) {
                    int idx = dump.lastIndexOf(lastLine);
                    start = idx >= 0 ? idx + 1 : 0;
                }
                for (int i = start; i < dump.size(); i++) {
                    String line = dump.get(i);
                    lines++;
                    Matcher m = RECEIVE_LINE.matcher(line);
                    if (m.find()) {
                        matched++;
                        listener.onCarValue(m.group(1).trim(), m.group(3).trim());
                    }
                }
                if (!dump.isEmpty()) {
                    lastLine = dump.get(dump.size() - 1);
                }
                listener.onStatus("logcat lines=" + lines + " matched=" + matched);
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                running = false;
            } catch (Exception e) {
                listener.onStatus("logcat error: " + e.getMessage());
                try {
                    Thread.sleep(2000);
                } catch (InterruptedException ie) {
                    running = false;
                }
            }
        }
        listener.onStatus("logcat: stopped");
    }

    private List<String> dumpLogcat() throws Exception {
        Process p = new ProcessBuilder("logcat", "-d", "-v", "threadtime",
                "-T", String.valueOf(DUMP_TAIL), "MessageProperty:V", "*:S")
                .redirectErrorStream(true)
                .start();
        List<String> out = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                out.add(line);
            }
        }
        p.waitFor();
        return out;
    }
}
