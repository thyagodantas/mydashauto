package io.github.thyagodantas.mydashauto;

import android.content.Intent;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

public class DashSession extends Session {
    /** Whether the panel is on the car's screen. */
    static volatile boolean visible;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable deliver = this::deliver;
    private Telemetry telemetry;

    public DashSession() {
        getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override public void onStart(@NonNull LifecycleOwner owner) { main.removeCallbacks(deliver); }
            // Other apps sit beside the panel. It only leaves the screen for another map app, or for the car's own screens.
            @Override public void onStop(@NonNull LifecycleOwner owner) { main.postDelayed(deliver, 1_500); }
            @Override public void onDestroy(@NonNull LifecycleOwner owner) { main.removeCallbacks(deliver); }
        });
    }

    /** Maps would add the new place as a stop on a route it already has, so that one ends first. Waze replaces it by itself. */
    private void deliver() {
        Route old = Route.current();
        if (Navigator.waiting() && old != null && old.app().equals(Navigator.App.MAPS.pkg)) {
            MediaAccess.endRoute(old.app());
            main.postDelayed(deliver, 1_500);
        } else {
            Navigator.deliver(getCarContext());
        }
    }

    @Override public void onNewIntent(@NonNull Intent intent) { Navigator.returned(intent); }

    @NonNull @Override public Screen onCreateScreen(@NonNull Intent intent) {
        telemetry = new Telemetry(getCarContext());
        telemetry.setNight(getCarContext().isDarkMode());
        Log.i("MyDashAuto", "start, dark mode " + telemetry.isNight() + ", car api " + getCarContext().getCarAppApiLevel());
        return new DashboardScreen(getCarContext(), telemetry);
    }

    // Android Auto flips this when the car reports headlights on (theme set to automatic).
    @Override public void onCarConfigurationChanged(@NonNull Configuration newConfiguration) {
        telemetry.setNight(getCarContext().isDarkMode());
        Log.i("MyDashAuto", "dark mode " + telemetry.isNight());
    }
}
