package io.github.thyagodantas.mydashauto;

import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The route running in the navigation app, as far as that app tells; unknown parts are null. Waze only shares the next
 * turn, and only while its own map is off the screen: distance to it, the street and an arrow.
 */
public record Route(String app, Integer remainingM, Integer totalM, String arrival, String instruction, String turn, Bitmap arrow, boolean estimated) {
    public static final Set<String> APPS = Set.of("com.google.android.apps.maps", "com.waze");
    private static final Pattern CLOCK = Pattern.compile("\\b(\\d{1,2}:\\d{2})\\b");
    private static final Pattern DISTANCE = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(km|m)\\b");
    private static volatile Route current;

    public static Route current() { return current; }
    public static void setCurrent(Route route) { current = route; }

    public Integer minutesLeft() {
        if (arrival == null) return null;
        try {
            LocalTime at = LocalTime.parse(arrival.length() < 5 ? "0" + arrival : arrival);
            return (int) ((Duration.between(LocalTime.now(), at).toMinutes() + 1440) % 1440);
        } catch (DateTimeException e) {
            return null;
        }
    }

    /** Null when the notification is not about a route. */
    public static Route read(Context context, String app, Notification n) {
        Bundle e = n.extras;
        int max = e.getInt("android.progressMax"), done = e.getInt("android.progress");
        String title = text(e, "android.title"), body = text(e, "android.text"), sub = text(e, "android.subText");
        String arrival = null;
        for (String s : new String[]{sub, body, title}) if (arrival == null) arrival = clock(s);
        // Android 16+ route notifications carry the progress bar in metres; older ones spell it out.
        Integer metres = max > 100 ? Integer.valueOf(max - done) : metres(sub);
        Bitmap arrow = arrow(context, n);
        if (arrival == null && metres == null) {
            if (!Notification.CATEGORY_NAVIGATION.equals(n.category) || title == null) return null;
            return new Route(app, null, null, null, body, title, arrow, false);
        }
        String instruction = title == null ? body : body == null ? title : title + " · " + body;
        return new Route(app, metres, max > 100 ? Integer.valueOf(max) : null, arrival, instruction, null, arrow, false);
    }

    private static String text(Bundle extras, String key) {
        CharSequence s = extras.getCharSequence(key);
        String text = s == null ? "" : s.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private static String clock(String s) {
        Matcher m = s == null ? null : CLOCK.matcher(s);
        return m != null && m.find() ? m.group() : null;
    }

    private static Integer metres(String s) {
        Matcher m = s == null ? null : DISTANCE.matcher(s);
        if (m == null || !m.find()) return null;
        float v = Float.parseFloat(m.group(1).replace(',', '.'));
        return (int) (m.group(2).equals("km") ? v * 1000 : v);
    }

    private static Bitmap arrow(Context context, Notification n) {
        try {
            Icon icon = n.getLargeIcon();
            Drawable d = icon == null ? null : icon.loadDrawable(context);
            if (d == null) return null;
            Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 96, 96);
            d.draw(new Canvas(b));
            return b;
        } catch (RuntimeException e) {
            return null; // a route without its arrow is still useful
        }
    }
}
