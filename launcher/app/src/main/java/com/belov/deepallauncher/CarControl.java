package com.belov.deepallauncher;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Sends vehicle function commands through the Mega assistant action pipeline,
 * the same path the Panda app uses.
 *
 * Mechanism (reverse-engineered from SolvangCarSettings.apk / mega.assistant.action):
 *   Intent action  com.mega.assist.action.POST
 *   data URI       DC://com.mega.assist.action   (scheme DC = Device Control)
 *   target         com.mega.carsettings/.mars.CarSettingsActionService
 *   extra          "NluResponse_str" = JSON of ActionNluData
 * CarSettings runs under uid system with the mega.car.* permissions and performs
 * the actual bus write; our app only needs to post the intent.
 *
 * metaId catalog (from live logs): 1094 = mirrors unfold, 1095 = mirrors fold,
 * 1042 = low beam (with params op open/close).
 */
public final class CarControl {

    public static final int META_MIRROR_FOLD = 1095;
    public static final int META_MIRROR_UNFOLD = 1094;
    public static final int META_LOW_BEAM = 1042;

    private static final String TAG = "DeepalLauncher";
    private static final String ACTION_POST = "com.mega.assist.action.POST";
    private static final String DATA_URI = "DC://com.mega.assist.action";
    private static final String TARGET_PKG = "com.mega.carsettings";
    private static final String TARGET_CLS = "com.mega.carsettings.mars.CarSettingsActionService";
    private static final String EXTRA_KEY = "NluResponse_str";

    private CarControl() {
    }

    /** op may be null, or "open"/"close" for functions that need it. */
    public static String send(Context ctx, int metaId, String op) {
        java.util.Map<String, String> p = null;
        if (op != null) {
            p = new java.util.LinkedHashMap<>();
            p.put("op", op);
        }
        return send(ctx, metaId, p);
    }

    /**
     * Send a function with arbitrary params. Each entry key=value becomes
     * params[key] = [{canonical:value, literal:value}] in ActionNluData —
     * the structure the assistant uses (e.g. position=main_driver,
     * scale_offset=temperature_up for climate).
     */
    public static String send(Context ctx, int metaId, java.util.Map<String, String> paramMap) {
        try {
            JSONObject operation = new JSONObject();
            operation.put("metaId", metaId);
            operation.put("originMetaId", 0);
            operation.put("order", 0);
            operation.put("type", "");
            JSONObject params = new JSONObject();
            if (paramMap != null) {
                for (java.util.Map.Entry<String, String> e : paramMap.entrySet()) {
                    JSONObject p = new JSONObject();
                    p.put("canonical", e.getValue());
                    p.put("literal", e.getValue());
                    params.put(e.getKey(), new JSONArray().put(p));
                }
            }
            operation.put("params", params);

            JSONObject nlu = new JSONObject();
            nlu.put("requestId", "launcher_" + System.currentTimeMillis());
            nlu.put("operations", new JSONArray().put(operation));
            nlu.put("resultType", "finish");
            nlu.put("regionId", 0);
            nlu.put("soundLocation", 0);
            nlu.put("useChatGLM", false);
            nlu.put("useOffline", false);
            nlu.put("asrRejected", false);

            String json = nlu.toString();
            Intent intent = new Intent(ACTION_POST);
            intent.setData(Uri.parse(DATA_URI));
            intent.addCategory(Intent.CATEGORY_DEFAULT);
            intent.setClassName(TARGET_PKG, TARGET_CLS);
            intent.putExtra(EXTRA_KEY, json);
            Log.i(TAG, "CarControl send metaId=" + metaId + " json=" + json);
            try {
                intent.getComponent();
                ctx.startService(intent);
                Log.i(TAG, "CarControl startService ok");
            } catch (Exception e) {
                Log.e(TAG, "CarControl startService failed, trying foreground", e);
                ctx.startForegroundService(intent);
            }
            return "sent metaId=" + metaId;
        } catch (Exception e) {
            Log.e(TAG, "CarControl send failed", e);
            return "send failed: " + e.getMessage();
        }
    }
}
