package io.github.thyagodantas.mydashauto;

import androidx.annotation.NonNull;
import androidx.car.app.CarAppService;
import androidx.car.app.Session;
import androidx.car.app.SessionInfo;
import androidx.car.app.validation.HostValidator;

/** Opens by itself: Android Auto starts the last navigation app used, and this one is registered as such. */
public class DashCarService extends CarAppService {
    // Debug builds also accept the desktop simulator; release only accepts Google's signed hosts.
    @NonNull @Override public HostValidator createHostValidator() {
        if (BuildConfig.DEBUG) return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR;
        return new HostValidator.Builder(getApplicationContext()).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build();
    }

    @NonNull @Override public Session onCreateSession(@NonNull SessionInfo sessionInfo) { return new DashSession(); }
}
