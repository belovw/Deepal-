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
 *   data URI       DC://com.mega.assist.action
 *   extra          "NluResponse_str" = JSON of ActionNluData
 *   target         an app-specific *ActionService (shared ActionClientService base)
 *
 * Each function family is handled by its OWNING app's action service, NOT one
 * global service:
 *   lights / mirrors / body / doors   -> com.mega.carsettings/.mars.CarSettingsActionService
 *   climate (temp, fan, A/C, defrost) -> com.mega.hvac/.mars.HvacActionService
 *   seats                             -> (own cabin service; discover via capture)
 * Confirmed on car: mirror fold/unfold + mirror heating via CarSettings; climate
 * driver-temp received by HvacActionService (pid logged) when Panda sent it.
 *
 * The receiving service runs with the mega.car.* permissions and performs the
 * actual bus write; our app only posts the intent (explicit component, so the
 * intent-filter scheme does not have to match).
 *
 * metaId catalog (from live logs): 1094 = mirrors unfold, 1095 = mirrors fold,
 * 1042 = low beam, 1360/1361 = mirror heat on/off, 1276 = driver temp (HVAC).
 */
public final class CarControl {

    public static final int META_MIRROR_FOLD = 1095;
    public static final int META_MIRROR_UNFOLD = 1094;
    public static final int META_LOW_BEAM = 1042;

    private static final String TAG = "DeepalLauncher";
    private static final String ACTION_POST = "com.mega.assist.action.POST";
    private static final String DATA_URI = "DC://com.mega.assist.action";
    private static final String EXTRA_KEY = "NluResponse_str";

    /** Known action-service targets, keyed by short code. */
    public static final String TARGET_CARSETTINGS =
            "com.mega.carsettings/com.mega.carsettings.mars.CarSettingsActionService";
    public static final String TARGET_HVAC =
            "com.mega.hvac/com.mega.hvac.mars.HvacActionService";

    private CarControl() {
    }

    /**
     * Resolve a short target code (or full "pkg/cls") to a {pkg, cls} pair.
     * null / ""  / "dc" / "carsettings" -> CarSettings
     * "hvac" / "climate"                -> Hvac
     * "pkg/cls"                         -> used verbatim
     * "foo"                             -> com.mega.foo/com.mega.foo.mars.FooActionService
     */
    private static String[] resolveTarget(String target) {
        String t = target == null ? "" : target.trim().toLowerCase();
        String full;
        if (t.isEmpty() || t.equals("dc") || t.equals("carsettings") || t.equals("cs")) {
            full = TARGET_CARSETTINGS;
        } else if (t.equals("hvac") || t.equals("climate") || t.equals("ac")) {
            full = TARGET_HVAC;
        } else if (target.contains("/")) {
            full = target.trim();
        } else {
            String cap = t.substring(0, 1).toUpperCase() + t.substring(1);
            full = "com.mega." + t + "/com.mega." + t + ".mars." + cap + "ActionService";
        }
        int slash = full.indexOf('/');
        return new String[]{full.substring(0, slash), full.substring(slash + 1)};
    }

    /** op may be null, or "open"/"close" for functions that need it. CarSettings target. */
    public static String send(Context ctx, int metaId, String op) {
        java.util.Map<String, String> p = null;
        if (op != null) {
            p = new java.util.LinkedHashMap<>();
            p.put("op", op);
        }
        return send(ctx, null, metaId, p);
    }

    /** Send with params, default CarSettings target. */
    public static String send(Context ctx, int metaId, java.util.Map<String, String> paramMap) {
        return send(ctx, null, metaId, paramMap);
    }

    /**
     * Send a function with arbitrary params to a chosen action service.
     * Each key=value becomes params[key] = [{canonical:value, literal:value}] in
     * ActionNluData (e.g. position=main_driver, scale_offset=temperature_up for climate).
     *
     * @param target short code ("hvac") or full "pkg/cls"; null = CarSettings.
     */
    public static String send(Context ctx, String target, int metaId,
                              java.util.Map<String, String> paramMap) {
        try {
            String[] tc = resolveTarget(target);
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
            intent.setClassName(tc[0], tc[1]);
            intent.putExtra(EXTRA_KEY, json);
            Log.i(TAG, "CarControl send metaId=" + metaId + " -> " + tc[0] + "/" + tc[1]
                    + " json=" + json);
            try {
                ctx.startService(intent);
                Log.i(TAG, "CarControl startService ok");
            } catch (Exception e) {
                Log.e(TAG, "CarControl startService failed, trying foreground", e);
                ctx.startForegroundService(intent);
            }
            return "sent metaId=" + metaId + " -> " + tc[0];
        } catch (Exception e) {
            Log.e(TAG, "CarControl send failed", e);
            return "send failed: " + e.getMessage();
        }
    }
}
