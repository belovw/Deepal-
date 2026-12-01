package com.belov.deepallauncher;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads vehicle bus messages that the head unit mirrors into logcat.
 * Lines look like:
 * "I MessageProperty: receive DrivingInfo/Speed, value : CarPropertyValue{id=0x400000b, ..., value=1.0, ..."
 * Requires android.permission.READ_LOGS (granted via adb: pm grant).
 *
 * The first pass reads the whole logcat buffer, so values that are sent only
 * on change (such as gear) are known right after start. Later passes poll the
 * tail of the buffer every 500 ms.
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
    /** Engine (range extender) on/off flag, logged by CarPropManager.checkNap. */
    private static final Pattern ENGINE_STS = Pattern.compile("engineSts\\s*:\\s*(true|false)");
    /** Synthetic topic key for the engine running flag. */
    static final String TOPIC_ENGINE = "Engine/Running";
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
        boolean first = true;
        int lines = 0;
        int matched = 0;
        while (running) {
            try {
                List<String> dump = dumpLogcat(first ? 0 : DUMP_TAIL);
                first = false;
                int start = 0;
                if (lastLine != null) {
                    int idx = dump.lastIndexOf(lastLine);
                    start = idx >= 0 ? idx + 1 : 0;
                }
                // Keep only the newest value per topic, then publish once per poll.
                Map<String, String> latest = new LinkedHashMap<>();
                for (int i = start; i < dump.size(); i++) {
                    lines++;
                    String line = dump.get(i);
                    Matcher m = RECEIVE_LINE.matcher(line);
                    if (m.find()) {
                        matched++;
                        latest.put(m.group(1).trim(), m.group(3).trim());
                        continue;
                    }
                    Matcher e = ENGINE_STS.matcher(line);
                    if (e.find()) {
                        matched++;
                        latest.put(TOPIC_ENGINE, e.group(1));
                    }
                }
                for (Map.Entry<String, String> e : latest.entrySet()) {
                    listener.onCarValue(e.getKey(), e.getValue());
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

    /** tail == 0 dumps the whole buffer; otherwise only the last {@code tail} lines. */
    private List<String> dumpLogcat(int tail) throws Exception {
        List<String> cmd = new ArrayList<>();
        cmd.add("logcat");
        cmd.add("-d");
        cmd.add("-v");
        cmd.add("threadtime");
        if (tail > 0) {
            cmd.add("-T");
            cmd.add(String.valueOf(tail));
        }
        cmd.add("MessageProperty:V");
        cmd.add("CarPropManager:I");
        cmd.add("*:S");
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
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
