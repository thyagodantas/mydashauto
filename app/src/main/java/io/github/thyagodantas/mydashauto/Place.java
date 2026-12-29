package io.github.thyagodantas.mydashauto;

import android.location.Location;
import java.util.Locale;

/** A place to go: its name as people say it, and the address below. */
public record Place(String name, String address, double lat, double lon) {
    public Place named(String name) { return new Place(name, address, lat, lon); }
    public boolean sameSpot(Place other) { return lat == other.lat && lon == other.lon; }

    /** In a straight line. */
    public float metresTo(double latitude, double longitude) {
        float[] d = new float[1];
        Location.distanceBetween(lat, lon, latitude, longitude, d);
        return d[0];
    }

    /** How far it is, then the address. */
    public String detail(Telemetry.State here) {
        if (!here.located()) return address;
        float m = metresTo(here.latitude(), here.longitude());
        String distance = m < 1_000 ? (int) (m / 100) * 100 + " m" : String.format(Locale.forLanguageTag("pt-BR"), m < 10_000 ? "%.1f km" : "%.0f km", m / 1000);
        return address.isEmpty() ? distance : distance + " · " + address;
    }
}
