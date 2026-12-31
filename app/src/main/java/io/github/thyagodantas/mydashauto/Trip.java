package io.github.thyagodantas.mydashauto;

import android.location.Location;
import android.os.SystemClock;
import android.util.Log;
import java.time.LocalTime;
import java.util.Locale;
import org.json.JSONObject;

/**
 * A destination picked in the panel itself. Waze says nothing until its map was opened on the car's screen, so distance
 * and arrival are worked out here, from OpenStreetMap roads. There is no traffic in it: Waze's own time can be longer.
 */
public final class Trip {
    /** The road data assumes empty streets; this was 21 min where Waze said 34 at midnight. */
    private static final double TRAFFIC = 1.5;
    private static volatile Goal goal;

    private static final class Goal {
        final String name;
        final Location place;
        volatile Integer totalM, remainingM;
        volatile String arrival;
        volatile boolean asking;
        long askedAt;
        Location from;

        Goal(String name, Location place) {
            this.name = name;
            this.place = place;
        }
    }

    private Trip() {}

    public static boolean active() { return goal != null; }

    public static void start(String name, double lat, double lon) {
        MediaAccess.newRoute();
        goal = new Goal(name, at(lat, lon));
    }

    public static void end() {
        goal = null;
        Navigator.forget();
    }

    /** What the panel shows. Called on every redraw, so asking for a new distance is spaced out in here. */
    public static Route route(Telemetry.State s) {
        Route shared = Route.current();
        Goal g = goal;
        if (g == null) return shared;
        if (shared != null && shared.turn() == null) return shared; // Maps tells everything itself
        if (s.located()) {
            Location here = at(s.latitude(), s.longitude());
            if (here.distanceTo(g.place) < 80f) {
                end();
                return shared;
            }
            update(g, here);
        }
        if (g.remainingM == null && shared != null) return shared;
        String text = g.name;
        if (shared != null) {
            String street = shared.instruction() == null ? "" : shared.instruction().replace(". ", ".\u00A0");
            text = "Em " + shared.turn() + ", " + street;
        }
        return new Route("trip", g.remainingM, g.totalM, g.arrival, text, null, shared == null ? null : shared.arrow(), true);
    }

    private static void update(Goal g, Location here) {
        long now = SystemClock.elapsedRealtime();
        float moved = g.from == null ? Float.MAX_VALUE : g.from.distanceTo(here);
        long wait = g.remainingM == null ? 10_000 : moved > 200f ? 20_000 : 60_000;
        if (g.asking || (g.askedAt != 0L && now - g.askedAt < wait)) return;
        g.asking = true;
        g.askedAt = now;
        g.from = here;
        new Thread(() -> {
            try {
                String points = String.format(Locale.US, "%.5f,%.5f;%.5f,%.5f", here.getLongitude(), here.getLatitude(), g.place.getLongitude(), g.place.getLatitude());
                String answer = Http.text("https://routing.openstreetmap.de/routed-car/route/v1/driving/" + points + "?overview=false");
                JSONObject r = new JSONObject(answer).getJSONArray("routes").getJSONObject(0);
                int left = (int) r.getDouble("distance");
                g.totalM = g.totalM == null ? left : Math.max(g.totalM, left);
                g.arrival = LocalTime.now().plusSeconds((long) (r.getDouble("duration") * TRAFFIC)).toString().substring(0, 5);
                g.remainingM = left;
            } catch (Exception e) {
                Log.w("MyDashAuto", "trip " + e.getClass().getSimpleName());
            }
            g.asking = false;
        }).start();
    }

    private static Location at(double lat, double lon) {
        Location l = new Location("");
        l.setLatitude(lat);
        l.setLongitude(lon);
        return l;
    }
}
