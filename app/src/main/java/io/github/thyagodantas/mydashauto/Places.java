package io.github.thyagodantas.mydashauto;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Places saved in the panel, under whatever name. They stay on the phone. */
public final class Places {
    /** Suggested names; these also come first in the list. */
    public static final List<String> USUAL = List.of("Casa", "Trabalho");

    private Places() {}

    private static SharedPreferences prefs(Context context) { return context.getSharedPreferences("navigate", Context.MODE_PRIVATE); }

    public static List<Place> all(Context context) {
        List<Place> places = new ArrayList<>();
        try {
            JSONArray list = new JSONArray(prefs(context).getString("places", "[]"));
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.getJSONObject(i);
                places.add(new Place(o.getString("name"), o.getString("address"), o.getDouble("lat"), o.getDouble("lon")));
            }
        } catch (JSONException e) {
            return new ArrayList<>();
        }
        places.sort(Comparator.comparingInt(p -> USUAL.contains(p.name()) ? USUAL.indexOf(p.name()) : USUAL.size()));
        return places;
    }

    /** Takes the place of old (may be null), or of a place that already has this name. */
    public static void save(Context context, Place place, String old) {
        List<Place> rest = new ArrayList<>();
        int at = -1;
        for (Place p : all(context)) {
            if (!p.name().equals(old) && !p.name().equalsIgnoreCase(place.name())) rest.add(p);
            else if (at < 0) at = rest.size();
        }
        rest.add(at < 0 ? rest.size() : at, place);
        write(context, rest);
    }

    public static void remove(Context context, String name) {
        List<Place> rest = all(context);
        rest.removeIf(p -> p.name().equals(name));
        write(context, rest);
    }

    private static void write(Context context, List<Place> places) {
        JSONArray list = new JSONArray();
        try {
            for (Place p : places) list.put(new JSONObject().put("name", p.name()).put("address", p.address()).put("lat", p.lat()).put("lon", p.lon()));
        } catch (JSONException e) {
            throw new IllegalArgumentException(e); // only for coordinates that are not numbers
        }
        prefs(context).edit().putString("places", list.toString()).apply();
    }
}
