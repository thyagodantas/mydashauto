package io.github.thyagodantas.mydashauto;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

/** Starts a route in Waze or Google Maps, whichever was picked. Android Auto has no way to bring another app's map up, so the panel stays. */
public final class Navigator {
    public enum App {
        WAZE("Waze", "com.waze"), MAPS("Maps", "com.google.android.apps.maps");

        public final String label;
        public final String pkg;

        App(String label, String pkg) {
            this.label = label;
            this.pkg = pkg;
        }
    }

    private Navigator() {}

    private static SharedPreferences prefs(Context context) { return context.getSharedPreferences("navigate", Context.MODE_PRIVATE); }

    public static List<App> installed(Context context) {
        List<App> found = new ArrayList<>();
        for (App a : App.values()) if (context.getPackageManager().getLaunchIntentForPackage(a.pkg) != null) found.add(a);
        return found;
    }

    /** The app picked for routes, or null when neither is installed. */
    public static App app(Context context) {
        String saved = prefs(context).getString("app", null);
        List<App> all = installed(context);
        for (App a : all) if (a.name().equals(saved)) return a;
        return all.isEmpty() ? null : all.get(0);
    }

    /** The app guiding right now, or else the one picked. */
    public static App showing(Context context) {
        Route route = Route.current();
        for (App a : App.values()) if (route != null && a.pkg.equals(route.app())) return a;
        return app(context);
    }

    public static void use(Context context, App app) { prefs(context).edit().putString("app", app.name()).apply(); }

    /** Whether there is a route, here or in the map app. */
    public static boolean routing() { return Trip.active() || Route.current() != null; }

    /** Returns whether the map app could be started. */
    public static boolean to(Context context, double lat, double lon) {
        App app = app(context);
        if (app == null) return false;
        String uri = switch (app) {
            case WAZE -> "waze://?ll=" + lat + "," + lon + "&navigate=yes";
            case MAPS -> "google.navigation:q=" + lat + "," + lon + "&mode=d";
        };
        // The car context belongs to the car's display; the map app has to open on the phone.
        Context phone = context.getApplicationContext();
        if (!open(phone, new Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(app.pkg))) return false;
        // Map apps keep their turns to themselves while open on the phone's own screen, so the phone goes back home.
        new Handler(Looper.getMainLooper()).postDelayed(() -> open(phone, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)), 6_000);
        return true;
    }

    private static boolean open(Context context, Intent intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (RuntimeException e) {
            Log.w("MyDashAuto", "navigate", e);
            return false;
        }
    }
}
