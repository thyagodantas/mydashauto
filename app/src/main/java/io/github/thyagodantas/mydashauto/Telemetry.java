package io.github.thyagodantas.mydashauto;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Trip data from the phone GPS. Nothing is stored; see Streets and Outside for the coarse area sent to the map and weather services. */
public class Telemetry implements LocationListener {
    /** speedKmh and headingDeg are null while there is no usable GPS fix. */
    public record State(Float speedKmh, Float headingDeg, float tripKm, long movingMs, float maxKmh, boolean permission, boolean night,
                        Double latitude, Double longitude, long fixAt) {
        public boolean located() { return latitude != null && longitude != null; }
    }

    private final Context context;
    private final LocationManager manager;
    private boolean running;
    private Location last;
    private long lastAt;
    private float speed;
    private Float heading;
    private float meters;
    private long movingMs;
    private float maxKmh;
    private volatile boolean night = true;

    public Telemetry(Context context) {
        this.context = context;
        manager = context.getSystemService(LocationManager.class);
    }

    public boolean isNight() { return night; }
    public void setNight(boolean night) { this.night = night; }

    private boolean granted() {
        return context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission") // granted() is the check
    public void start() {
        if (running || !granted()) return;
        if (BuildConfig.DEBUG && simulate()) {
            running = true;
            return;
        }
        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, this, Looper.getMainLooper());
        running = true;
    }

    public void stop() {
        if (running) manager.removeUpdates(this);
        running = false;
    }

    /**
     * Bench test, debug builds only: {@code adb shell setprop debug.mydash.speed 60} before starting the app replaces the GPS.
     * With a {@code path.txt} (one "lat,lon" per line) in the app's external files folder the car drives along it, in a loop.
     */
    private boolean simulate() {
        if (debugFloat("speed") == null) return false;
        List<double[]> path = readPath();
        Handler handler = new Handler(Looper.getMainLooper());
        handler.post(new Runnable() {
            private final float[] leg = new float[2]; // length, bearing
            private int i;
            private double along;

            @Override public void run() {
                if (!running) return;
                Float kmh = debugFloat("speed");
                float v = (kmh == null ? 0f : kmh) / 3.6f;
                Location l = new Location("simulated");
                l.setSpeed(v);
                l.setAccuracy(5f);
                if (path.size() > 1) {
                    along += v * 0.5;
                    while (true) {
                        double[] a = path.get(i), b = path.get((i + 1) % path.size());
                        Location.distanceBetween(a[0], a[1], b[0], b[1], leg);
                        if (along > leg[0]) {
                            along -= leg[0];
                            i = (i + 1) % (path.size() - 1);
                            continue;
                        }
                        double k = leg[0] > 0 ? along / leg[0] : 0;
                        l.setLatitude(a[0] + (b[0] - a[0]) * k);
                        l.setLongitude(a[1] + (b[1] - a[1]) * k);
                        l.setBearing(leg[1]);
                        break;
                    }
                }
                onLocationChanged(l);
                handler.postDelayed(this, 500);
            }
        });
        return true;
    }

    private List<double[]> readPath() {
        List<double[]> path = new ArrayList<>();
        try {
            for (String line : Files.readAllLines(new File(context.getExternalFilesDir(null), "path.txt").toPath())) {
                String[] parts = line.split(",");
                path.add(new double[]{Double.parseDouble(parts[0]), Double.parseDouble(parts[1])});
            }
        } catch (IOException | RuntimeException e) {
            path.clear(); // no path: the car stays where it is
        }
        return path;
    }

    @Override public synchronized void onLocationChanged(Location l) {
        long now = SystemClock.elapsedRealtime();
        if (l.hasAccuracy() && l.getAccuracy() > 40f) return;
        speed = l.hasSpeed() && l.getSpeed() > 0.6f ? l.getSpeed() * 3.6f : 0f;
        if (last != null && speed > 3f && now - lastAt < 10_000) {
            meters += last.distanceTo(l);
            movingMs += now - lastAt;
        }
        if (speed > 5f && l.hasBearing()) heading = l.getBearing();
        maxKmh = Math.max(maxKmh, speed);
        last = l;
        lastAt = now;
    }

    // Required on API 29.
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}
    @SuppressWarnings("deprecation") @Override public void onStatusChanged(String provider, int status, Bundle extras) {}

    public synchronized void resetTrip() {
        meters = 0f;
        movingMs = 0;
        maxKmh = 0f;
    }

    public synchronized State snapshot() {
        boolean fresh = last != null && SystemClock.elapsedRealtime() - lastAt < 5_000;
        return new State(fresh ? Float.valueOf(speed) : null, heading, meters / 1000f, movingMs, maxKmh, granted(), night,
            last == null ? null : Double.valueOf(last.getLatitude()), last == null ? null : Double.valueOf(last.getLongitude()), lastAt);
    }

    /** {@code adb shell setprop debug.mydash.<name> <value>} */
    static String debug(String name) {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(Runtime.getRuntime().exec(new String[]{"getprop", "debug.mydash." + name}).getInputStream()))) {
            String line = r.readLine();
            return line == null ? "" : line.trim();
        } catch (IOException e) {
            return "";
        }
    }

    private static Float debugFloat(String name) {
        try {
            return Float.valueOf(debug(name));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
