package io.github.thyagodantas.mydashauto;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import androidx.car.app.CarContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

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

    /** STARTED: the map app has the route. WAITING: it gets the route once the driver opens it on the car's screen. */
    public enum Result { STARTED, WAITING, FAILED }

    private static volatile Uri waiting;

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

    public static Result to(Context context, double lat, double lon) {
        waiting = null;
        App app = app(context);
        if (app == null) return Result.FAILED;
        if (locked(context)) {
            waiting = Uri.parse(String.format(Locale.US, "geo:%.6f,%.6f", lat, lon));
            return Result.WAITING;
        }
        String uri = switch (app) {
            case WAZE -> "waze://?ll=" + lat + "," + lon + "&navigate=yes";
            case MAPS -> "google.navigation:q=" + lat + "," + lon + "&mode=d";
        };
        // The car context belongs to the car's display; the map app has to open on the phone.
        Context phone = context.getApplicationContext();
        if (!open(phone, new Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(app.pkg))) return Result.FAILED;
        // Map apps keep their turns to themselves while open on the phone's own screen, so the phone goes back home.
        new Handler(Looper.getMainLooper()).postDelayed(() -> open(phone, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)), 6_000);
        return Result.STARTED;
    }

    /** Behind the lock screen Android freezes the map app right after it opens, before it reads the route. */
    private static boolean locked(Context context) {
        return context.getSystemService(KeyguardManager.class).isKeyguardLocked() || !context.getSystemService(PowerManager.class).isInteractive();
    }

    public static boolean waiting() { return waiting != null; }

    public static void forget() { waiting = null; }

    /**
     * Hands over the waiting route. Android Auto gives it to the navigation app opened last, so this only works after
     * another one took the screen from the panel. It goes out once.
     */
    public static void deliver(CarContext car) {
        Uri place = waiting;
        if (place == null) return;
        waiting = null;
        try {
            car.startCarApp(new Intent(CarContext.ACTION_NAVIGATE, place));
            Log.i("MyDashAuto", "route handed over");
        } catch (RuntimeException e) {
            waiting = place;
            Log.w("MyDashAuto", "hand over", e);
        }
    }

    /** The request came back to the panel because no other map app was opened yet. */
    public static void returned(Intent intent) {
        if (!CarContext.ACTION_NAVIGATE.equals(intent.getAction()) || !Trip.active()) return;
        waiting = intent.getData();
        Log.i("MyDashAuto", "route came back");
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
