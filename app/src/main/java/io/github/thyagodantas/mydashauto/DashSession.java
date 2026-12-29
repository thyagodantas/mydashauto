package io.github.thyagodantas.mydashauto;

import android.content.Intent;
import android.content.res.Configuration;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.car.app.Screen;
import androidx.car.app.Session;

public class DashSession extends Session {
    /** Whether the panel is on the car's screen. */
    static volatile boolean visible;

    private Telemetry telemetry;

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
