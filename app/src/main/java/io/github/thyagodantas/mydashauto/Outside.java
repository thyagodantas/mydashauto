package io.github.thyagodantas.mydashauto;

import android.location.Location;
import android.os.SystemClock;
import android.util.Log;
import java.io.IOException;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Weather: what the nearest airport measured (aviationweather.gov) when there is one within 50 km, completed by
 * Open-Meteo's forecast. Both are free and need no key. The position sent is rounded to about 10 km.
 */
public class Outside {
    public enum Sky { CLEAR, CLOUDS, FOG, RAIN, STORM }
    public record Weather(int celsius, Sky sky, String label, float visibilityM, boolean daylight, long at) {
        public boolean wet() { return sky == Sky.RAIN || sky == Sky.STORM; }
    }
    private record Measured(int celsius, int code, float visibilityM) {}

    private static final String TAG = "MyDashAuto";
    private static final float FAR = 20_000f;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile long nextAt;
    private volatile Weather latest;

    /** Null once the reading is too old to act on. */
    public Weather now() {
        Weather w = latest;
        return w != null && SystemClock.elapsedRealtime() - w.at < 60 * 60_000 ? w : null;
    }

    public void poll(double latitude, double longitude) {
        long now = SystemClock.elapsedRealtime();
        if (now < nextAt) return;
        nextAt = now + 60_000;
        worker.execute(() -> {
            try {
                latest = fetch(latitude, longitude);
                nextAt = SystemClock.elapsedRealtime() + 10 * 60_000;
            } catch (Exception e) {
                Log.w(TAG, "weather: " + e.getClass().getSimpleName());
            }
        });
    }

    private static Weather fetch(double latitude, double longitude) throws IOException, JSONException {
        double lat = Math.round(latitude * 10) / 10.0, lon = Math.round(longitude * 10) / 10.0;
        JSONObject forecast = null;
        try {
            forecast = new JSONObject(Http.text("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                + "&current=temperature_2m,precipitation,weather_code,visibility,is_day")).getJSONObject("current");
        } catch (IOException | JSONException e) {
            Log.w(TAG, "forecast: " + e.getClass().getSimpleName());
        }
        Measured measured = null;
        try {
            measured = measured(latitude, longitude, lat, lon);
        } catch (IOException | JSONException e) {
            Log.w(TAG, "station: " + e.getClass().getSimpleName());
        }
        if (forecast == null && measured == null) throw new IOException("no weather");

        int hour = LocalTime.now().getHour();
        boolean day = forecast != null ? forecast.getInt("is_day") == 1 : hour >= 6 && hour <= 17;
        Integer guess = null;
        if (forecast != null) {
            guess = forecast.getInt("weather_code");
            // Models report drizzle for traces nobody would notice; only believe rain that wets the road.
            boolean wet = forecast.optDouble("precipitation", 0) >= 0.3;
            if (guess >= 51 && guess <= 99 && !wet) guess = 3;
        }
        int code = measured != null && (guess == null || guess < 51) ? measured.code : guess == null ? 3 : guess;
        int celsius = measured != null ? measured.celsius : (int) Math.round(forecast.getDouble("temperature_2m"));
        float visibility = measured != null ? measured.visibilityM : (float) forecast.optDouble("visibility", FAR);
        Weather w = read(code, celsius, visibility, day);
        Log.i(TAG, "weather: " + w.celsius + " " + w.label + ", " + (measured != null ? "measured" : "forecast"));
        return w;
    }

    /** The latest report, at most 100 minutes old, of the closest station. */
    private static Measured measured(double latitude, double longitude, double lat, double lon) throws IOException, JSONException {
        String box = String.format(Locale.US, "%.1f,%.1f,%.1f,%.1f", lat - 0.5, lon - 0.5, lat + 0.5, lon + 0.5);
        String text = Http.text("https://aviationweather.gov/api/data/metar?bbox=" + box + "&format=json&hours=2").trim();
        if (text.isEmpty()) return null;
        JSONArray all = new JSONArray(text);
        long now = System.currentTimeMillis() / 1000;
        JSONObject best = null;
        float nearest = 50_000;
        float[] d = new float[1];
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.getJSONObject(i);
            if (o.isNull("temp") || o.isNull("lat") || o.isNull("lon") || now - o.getLong("obsTime") >= 100 * 60) continue;
            Location.distanceBetween(latitude, longitude, o.getDouble("lat"), o.getDouble("lon"), d);
            boolean newer = best != null && d[0] == nearest && o.getLong("obsTime") > best.getLong("obsTime");
            if (d[0] < nearest || newer) {
                nearest = d[0];
                best = o;
            }
        }
        if (best == null) return null;
        String visibility = best.isNull("visib") ? "" : best.get("visib").toString();
        float metres = FAR;
        try {
            float miles = Float.parseFloat(visibility.endsWith("+") ? visibility.substring(0, visibility.length() - 1) : visibility);
            if (miles < 6) metres = miles * 1609;
        } catch (NumberFormatException e) {
            // not reported: assume a clear view
        }
        return new Measured((int) Math.round(best.getDouble("temp")), code(best), metres);
    }

    /** The station's report as a forecast weather code. */
    private static int code(JSONObject report) {
        StringBuilder text = new StringBuilder();
        // "VC" is in the vicinity, not here.
        for (String s : (report.isNull("wxString") ? "" : report.optString("wxString")).split(" ")) if (!s.startsWith("VC")) text.append(s).append(' ');
        String here = text.toString();
        if (here.contains("TS")) return 95;
        if (here.contains("DZ")) return 53;
        if (here.contains("-SHRA") || here.contains("-RA")) return 61;
        if (here.contains("RA")) return 63;
        if (here.contains("FG") && !here.contains("BCFG") && !here.contains("MIFG")) return 45;
        Set<String> clouds = new HashSet<>();
        JSONArray layers = report.optJSONArray("clouds");
        for (int i = 0; layers != null && i < layers.length(); i++) {
            JSONObject layer = layers.optJSONObject(i);
            if (layer != null) clouds.add(layer.optString("cover"));
        }
        if (clouds.contains("OVC") || clouds.contains("BKN")) return 3;
        return clouds.contains("SCT") || clouds.contains("FEW") ? 1 : 0;
    }

    private static Weather read(int measuredCode, int celsius, float visibility, boolean day) {
        int code = measuredCode;
        boolean forced = false;
        if (BuildConfig.DEBUG) {
            try {
                code = Integer.parseInt(Telemetry.debug("weather"));
                forced = true;
            } catch (NumberFormatException e) {
                // not set
            }
        }
        Sky sky = Sky.CLOUDS;
        String label = "Nublado";
        if (code == 0) { sky = Sky.CLEAR; label = day ? "Sol" : "Céu limpo"; }
        else if (code == 1 || code == 2) label = "Poucas nuvens";
        else if (code == 45 || code == 48) { sky = Sky.FOG; label = "Neblina"; }
        else if (code >= 51 && code <= 57) { sky = Sky.RAIN; label = "Garoa"; }
        else if (code == 61 || code == 80) { sky = Sky.RAIN; label = "Chuva fraca"; }
        else if (code >= 62 && code <= 82) { sky = Sky.RAIN; label = "Chuva"; }
        else if (code >= 95 && code <= 99) { sky = Sky.STORM; label = "Temporal"; }
        return new Weather(celsius, sky, label, visibility, day || forced, SystemClock.elapsedRealtime());
    }

    public void release() { worker.shutdownNow(); }
}
