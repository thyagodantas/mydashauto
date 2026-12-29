package io.github.thyagodantas.mydashauto;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.net.Uri;
import android.text.TextUtils;
import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Finds places by name or kind (Photon, on OpenStreetMap data) and addresses with house numbers (Android's own geocoder). Call from a background thread. */
final class PlaceSearch {
    /** distance is 0 when it is not known where the car is. */
    private record Hit(Place place, boolean minor, float distance) {}

    /** Named after a place without being it. */
    private static final Set<String> MINOR = Set.of("bus_stop", "platform", "stop_position", "bicycle_parking", "parking", "parking_entrance", "service", "charging_station", "taxi");
    private static final Map<String, String> KINDS = new LinkedHashMap<>();
    static {
        KINDS.put("shopping", "shop:mall");
        KINDS.put("shoppings", "shop:mall");
        KINDS.put("farmacia", "amenity:pharmacy");
        KINDS.put("posto", "amenity:fuel");
        KINDS.put("posto de gasolina", "amenity:fuel");
        KINDS.put("mercado", "shop:supermarket");
        KINDS.put("supermercado", "shop:supermarket");
        KINDS.put("padaria", "shop:bakery");
        KINDS.put("hospital", "amenity:hospital");
        KINDS.put("banco", "amenity:bank");
        KINDS.put("restaurante", "amenity:restaurant");
        KINDS.put("oficina", "shop:car_repair");
        KINDS.put("borracharia", "shop:tyres");
        KINDS.put("estacionamento", "amenity:parking");
        KINDS.put("academia", "leisure:fitness_centre");
    }

    private PlaceSearch() {}

    /**
     * Position is rounded to about 10 km: enough to put nearby places first without telling where the car is.
     * A kind of place ("shopping", "farmácia") lists the closest ones; a name keeps the order of the search.
     */
    static List<Place> places(String text, Telemetry.State here, int limit) throws IOException, JSONException {
        List<Hit> found = new ArrayList<>();
        String kind = kind(text);
        if (kind != null) {
            for (Hit h : read(url(kind, here) + "&osm_tag=" + KINDS.get(kind), here)) if (h.distance < 60_000f) found.add(h);
            found.sort(Comparator.comparingDouble(Hit::distance));
        }
        if (found.isEmpty()) {
            found = read(url(text, here), here);
            found.sort(Comparator.comparing(Hit::minor));
        }
        List<Place> kept = new ArrayList<>();
        for (Hit h : found) if (kept.size() < limit && !repeated(h.place, kept)) kept.add(h.place);
        return kept;
    }

    /** The kind of place meant, or null; "farm" already means "farmacia". */
    private static String kind(String text) {
        String plain = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        if (KINDS.containsKey(plain)) return plain;
        if (plain.length() >= 4) for (String k : KINDS.keySet()) if (k.startsWith(plain)) return k;
        return null;
    }

    private static String url(String text, Telemetry.State here) {
        String near = here.located() ? String.format(Locale.US, "&lat=%.1f&lon=%.1f", here.latitude(), here.longitude()) : "";
        return "https://photon.komoot.io/api/?limit=40&q=" + Uri.encode(text) + near;
    }

    /** The same place is often mapped more than once: the building, its car park, its bus stop. */
    private static boolean repeated(Place b, List<Place> kept) {
        String second = b.name().toLowerCase(Locale.ROOT);
        for (Place a : kept) {
            String first = a.name().toLowerCase(Locale.ROOT);
            float apart = a.metresTo(b.lat(), b.lon());
            if (first.equals(second) && apart < 1_500f) return true;
            if (apart < 300f && (first.startsWith(second) || second.startsWith(first))) return true;
        }
        return false;
    }

    private static List<Hit> read(String url, Telemetry.State here) throws IOException, JSONException {
        JSONArray features = new JSONObject(Http.text(url)).getJSONArray("features");
        List<Hit> hits = new ArrayList<>();
        for (int i = 0; i < features.length(); i++) {
            JSONObject f = features.getJSONObject(i), p = f.getJSONObject("properties");
            JSONArray at = f.getJSONObject("geometry").getJSONArray("coordinates");
            String street = join(", ", get(p, "street"), get(p, "housenumber"));
            String name = get(p, "name").isEmpty() ? street : get(p, "name");
            if (name.isEmpty()) continue;
            String address = join(" · ", street.equals(name) ? "" : street, get(p, "district"), get(p, "city"));
            Place place = new Place(name, address, at.getDouble(1), at.getDouble(0));
            boolean minor = get(p, "osm_key").equals("railway") || MINOR.contains(get(p, "osm_value"));
            hits.add(new Hit(place, minor, here.located() ? place.metresTo(here.latitude(), here.longitude()) : 0f));
        }
        return hits;
    }

    /** The first of several values, or an empty text. */
    private static String get(JSONObject o, String key) {
        String s = o.optString(key);
        int end = s.indexOf(';');
        return end < 0 ? s : s.substring(0, end);
    }

    /** Leaves out what is missing or repeated. */
    private static String join(String separator, String... parts) {
        Set<String> kept = new LinkedHashSet<>();
        for (String s : parts) if (s != null && !s.isEmpty()) kept.add(s);
        return TextUtils.join(separator, kept);
    }

    @SuppressWarnings("deprecation") // the replacement needs Android 13
    static List<Place> addresses(Context context, String text, Telemetry.State here) throws IOException {
        Geocoder geocoder = new Geocoder(context, Locale.forLanguageTag("pt-BR"));
        List<Address> found = null;
        if (here.located()) {
            double lat = here.latitude(), lon = here.longitude();
            found = geocoder.getFromLocationName(text, 3, lat - 0.5, lon - 0.5, lat + 0.5, lon + 0.5);
        }
        if (found == null || found.isEmpty()) found = geocoder.getFromLocationName(text, 3);
        List<Place> places = new ArrayList<>();
        if (found == null) return places;
        for (Address a : found) {
            String line = a.getAddressLine(0);
            if (!a.hasLatitude() || !a.hasLongitude() || line == null) continue;
            // An address that does not contain what was asked for keeps the asked name on top, so the row is recognisable.
            boolean numbered = a.getThoroughfare() != null && hasDigit(text);
            String name = numbered ? join(", ", a.getThoroughfare(), a.getSubThoroughfare()) : NameScreen.capital(text);
            String address = numbered ? join(" · ", a.getSubLocality(), a.getLocality() != null ? a.getLocality() : a.getSubAdminArea()) : line;
            places.add(new Place(name, address, a.getLatitude(), a.getLongitude()));
        }
        return places;
    }

    static boolean hasDigit(String s) { return s.chars().anyMatch(Character::isDigit); }
}
