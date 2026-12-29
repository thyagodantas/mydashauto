package io.github.thyagodantas.mydashauto;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.BatteryManager;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 2D layer: clock and weather left, speed on top, trip left, music right, app dock at the bottom. The car sits in the middle. */
public class Dashboard {
    public enum Button {
        NAVIGATE("Navegar", null),
        SPOTIFY("Spotify", "com.spotify.music"), DEEZER("Deezer", "deezer.android.app"), YT_MUSIC("YT Music", "com.google.android.apps.youtube.music"),
        PHONE("Telefone", null), RESET("Zerar", null),
        // Not in the dock: parts of the cards.
        PREVIOUS("", null), TOGGLE("", null), NEXT("", null), MAP("", null);

        public final String label;
        /** The music app it opens, or null. */
        public final String pkg;

        Button(String label, String pkg) {
            this.label = label;
            this.pkg = pkg;
        }
    }

    /** Everything the panel shows besides the 3D scene. Weather, route, street and alert may be null. */
    public record Info(Telemetry.State state, MediaHub.Now music, Outside.Weather weather, Route route, String street, String alert, boolean credit) {}

    private record Target(RectF area, Button button) {}

    /** Width over height below which Android Auto is showing another app beside this one, and below which this one is a narrow column. */
    public static final float SPLIT = 1.35f;
    private static final float TALL = 0.8f;
    private static final float CARD = 39f;
    private static final int AMBER = 0xFFF2A33A, INK = 0xFF14181F;
    private static final Locale LOCALE = Locale.forLanguageTag("pt-BR");
    private static final List<Button> DOCK = List.of(Button.NAVIGATE, Button.SPOTIFY, Button.DEEZER, Button.YT_MUSIC, Button.PHONE, Button.RESET);

    private final Context context;
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm", LOCALE);
    private final SimpleDateFormat weekday = new SimpleDateFormat("EEEE", LOCALE);
    private final SimpleDateFormat shortDay = new SimpleDateFormat("EEE, d MMM", LOCALE);
    private final SimpleDateFormat day = new SimpleDateFormat("d 'de' MMMM", LOCALE);
    private final Brush brush = new Brush();
    private final Paint paint = brush.paint;
    private final Map<String, Drawable> icons = new HashMap<>(); // null: not available
    private final List<Button> dockItems;
    private volatile List<Target> targets = List.of();
    private volatile NavMenu menu;

    // Set at the start of each drawing: the unit everything is measured in, the colours and the layout.
    private float u;
    private int text, muted, accent, panel, edge;
    private float night;
    private boolean compact;

    public Dashboard(Context context) {
        this.context = context;
        dockItems = dock(context);
    }

    /** Shown instead of the panel while open; null when closed. */
    public NavMenu menu() { return menu; }
    public void setMenu(NavMenu menu) { this.menu = menu; }

    /** Dock entries, leaving out music apps that are missing or cannot be started from the car. */
    public static List<Button> dock(Context context) {
        List<Button> items = new ArrayList<>();
        for (Button b : DOCK) {
            boolean works = b == Button.NAVIGATE ? Navigator.app(context) != null : b.pkg == null || MediaHub.carService(context, b.pkg) != null;
            if (works) items.add(b);
        }
        return items;
    }

    private static float unit(float w, float h) {
        return Math.min(h / 100f, w / (w / h < TALL ? 92f : w / h < SPLIT ? 118f : 172f));
    }

    /** Share of the width not covered by the side cards. */
    public static float freeWidth(float w, float h) {
        return w / h < SPLIT ? 0.92f : 1f - 2f * (3.5f + CARD + 1f) * unit(w, h) / w;
    }

    /** What is at that point, or null. */
    public Button hit(float x, float y) {
        for (Target t : targets) if (t.area.contains(x, y)) return t.button;
        return null;
    }

    public void draw(Bitmap bitmap, int l, int t, int r, int b, Info info, float night, float topInset, boolean actionsLeft) {
        Canvas c = new Canvas(bitmap);
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        float w = r - l, h = b - t;
        this.night = night;
        compact = w / h < SPLIT; // split screen: Android Auto shows its own music card alongside
        u = unit(w, h);
        text = Brush.blend(0xFF10161E, 0xFFF1F4F8, night);
        muted = Brush.blend(0xFF3C4858, 0xFFA3AEBD, night);
        accent = Brush.blend(0xFF8F4B00, AMBER, night);
        panel = Brush.blend(0xD9F4F7FA, 0xC4121821, night);
        edge = Brush.blend(0x33FFFFFF, 0x1FFFFFFF, night);
        brush.align(Paint.Align.LEFT);

        NavMenu open = menu;
        if (open != null) {
            NavMenu.Colors colors = new NavMenu.Colors(text, muted, accent, onAccent(), panel, Brush.blend(0x263C4858, 0x26FFFFFF, night), Brush.blend(0xFFCFD8E3, 0xFF0A0E14, night));
            open.draw(brush, c, l, t, r, b, u, colors, actionsLeft && !compact);
            return;
        }

        List<Target> hits = new ArrayList<>();
        float x = l + 3.5f * u, right = r - 3.5f * u, center = (l + r) / 2f, dockTop = b - 19.5f * u;
        veil(c, l, t, r);
        corner(c, info, x, t, actionsLeft && !compact ? l + 21.5f * u : x);
        speed(c, info, w / h < TALL ? l + w * 0.68f : compact ? l + w * 0.56f : center, center, t, w);
        if (info.street != null && !(compact && info.alert != null)) street(c, info.street, x, t + (info.weather != null ? 34f : 27.5f) * u);

        // Trip: what is left when there is a route, what was driven when there is none
        RectF card = compact ? new RectF(x, dockTop - 23 * u, right, dockTop - 2.5f * u) : new RectF(x, t + 38 * u, x + CARD * u, dockTop - 3 * u);
        if (!compact || info.route != null || info.state.tripKm() > 0.05f) {
            card(c, card);
            if (info.route == null) driven(c, card, info.state);
            else if (info.route.turn() != null) nextTurn(c, card, info.route);
            else remaining(c, card, info.state, info.route);
            if (info.route != null) hits.add(new Target(card, Button.MAP));
        }
        if (!compact) music(c, new RectF(right - CARD * u, t + (actionsLeft ? 5f : Math.max(5f, topInset)) * u, right, dockTop - 3 * u), info.music, hits);
        dock(c, new RectF(x, dockTop, right, b - 3 * u), hits);

        if (info.credit) { // the map licence asks for this
            brush.align(compact ? Paint.Align.RIGHT : Paint.Align.CENTER);
            brush.text(c, "© OpenStreetMap", compact ? right - 2 * u : center, (compact ? card.top : dockTop) - 1.4f * u, 2.5f * u, muted);
        }
        brush.align(Paint.Align.LEFT);
        targets = hits;
    }

    private int onAccent() { return night > 0.5f ? INK : Color.WHITE; }
    private void card(Canvas c, RectF r) { brush.card(c, r, 4.5f * u, 0.25f * u, panel, edge); }

    /** Keeps the clock and speed readable over sky and buildings. */
    private void veil(Canvas c, int l, int t, int r) {
        int veil = Brush.blend(0xFFE9EEF4, 0xFF05080D, night) & 0xFFFFFF;
        paint.setColor(Color.BLACK); // its alpha scales the gradient
        paint.setShader(new LinearGradient(0f, t, 0f, t + 40 * u, new int[]{veil | 0xE0 << 24, veil | 0xB0 << 24, veil}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(l, t, r, t + 40 * u, paint);
        paint.setShader(null);
    }

    /** Top left: clock, date, weather. */
    private void corner(Canvas c, Info info, float x, float t, float clockX) {
        Date now = new Date();
        brush.text(c, clock.format(now), clockX, t + 14.5f * u, 14.5f * u, text);
        String date = compact ? capital(shortDay.format(now).replace(".", "")) : capital(weekday.format(now).split("-")[0]) + ", " + day.format(now);
        brush.text(c, date, x, t + 21 * u, 4.3f * u, muted);
        if (info.weather == null || (compact && info.alert != null)) return; // in split view the alert takes this line
        weatherIcon(c, info.weather, x + 2.8f * u, t + 26.6f * u);
        brush.text(c, info.weather.celsius() + "°  " + info.weather.label(), x + 7.2f * u, t + 28.1f * u, 4.3f * u, text);
    }

    private static String capital(String s) { return s.substring(0, 1).toUpperCase(LOCALE) + s.substring(1); }

    /** Top centre: speed, with the headlight alert right under it, clear of the car. */
    private void speed(Canvas c, Info info, float x, float center, float t, float w) {
        Telemetry.State s = info.state;
        brush.align(Paint.Align.CENTER);
        brush.text(c, s.speedKmh() == null ? "--" : String.valueOf(Math.round(s.speedKmh())), x, t + 18.5f * u, 20 * u, text);
        String below = !s.permission() ? "Libere a localização no celular" : s.speedKmh() == null ? "buscando GPS" : "km/h";
        brush.text(c, below, x, t + 23.6f * u, 4f * u, accent);
        if (info.alert != null) {
            float size = 4f * u, ax = compact ? center : x, top = t + (compact ? 25.2f : 26f) * u;
            brush.measureAt(size);
            float half = Math.min(paint.measureText(info.alert) / 2 + 6.5f * u, w / 2 - 3.5f * u);
            RectF box = new RectF(ax - half, top, ax + half, top + 7.6f * u);
            brush.rounded(c, box, 3.8f * u, AMBER);
            headlight(c, box.left + 4.8f * u, box.centerY(), u * 0.7f);
            brush.text(c, brush.fit(info.alert, size, half * 2 - 10 * u), ax + 2.6f * u, box.centerY() + 1.4f * u, size, INK);
        }
        brush.align(Paint.Align.LEFT);
    }

    private void street(Canvas c, String name, float x, float y) {
        Path pin = Brush.polygon(x + 0.15f * u, y - 1.1f * u, x + 2.45f * u, y - 1.1f * u, x + 1.3f * u, y + 0.9f * u);
        pin.addCircle(x + 1.3f * u, y - 1.7f * u, 1.3f * u, Path.Direction.CW);
        paint.setColor(accent);
        c.drawPath(pin, paint);
        brush.text(c, brush.fit(name, 3.5f * u, (compact ? 36 : 40) * u), x + 3.8f * u, y, 3.5f * u, muted);
    }

    /** Without a route: what was driven so far. */
    private void driven(Canvas c, RectF box, Telemetry.State s) {
        float x = box.left + 4 * u, inner = box.width() - 8 * u;
        String time = span((int) (s.movingMs() / 60_000)), driven = kilometres(s);
        String average = s.movingMs() > 60_000 ? Math.round(s.tripKm() / (s.movingMs() / 3_600_000f)) + " km/h" : null;
        if (compact) {
            float column = inner / 3;
            String[][] cells = {{"Rodados", driven}, {"Tempo", time}, {"Média", average == null ? "--" : average}};
            for (int i = 0; i < cells.length; i++) {
                brush.text(c, cells[i][0], x + column * i, box.top + 7 * u, 3.8f * u, muted);
                brush.shrink(c, cells[i][1], x + column * i, box.top + 14.5f * u, 6.2f * u, column - 2 * u, text);
            }
            return;
        }
        brush.text(c, "Viagem", x, box.top + 7 * u, 4f * u, muted);
        brush.shrink(c, driven, x, box.top + 17 * u, 9 * u, inner, text);
        brush.shrink(c, time + " rodando", x, box.top + 24.5f * u, 4.3f * u, inner, text);
        brush.text(c, average == null ? "Sem destino" : "Média " + average, x, box.top + 31 * u, 4.3f * u, muted);
    }

    /** Waze's next turn: arrow, distance and street. */
    private void nextTurn(Canvas c, RectF box, Route route) {
        float x = box.left + 4 * u, inner = box.width() - 8 * u, size = (compact ? 11 : 10) * u;
        float top = compact ? box.centerY() - size / 2 : box.top + 9.5f * u;
        float textX = route.arrow() == null ? x : x + size + 2 * u, room = box.right - 4 * u - textX;
        turnArrow(c, route.arrow(), new RectF(x, top, x + size, top + size));
        String street = route.instruction() == null ? "" : route.instruction();
        if (compact) {
            brush.shrink(c, route.turn(), textX, box.top + 9.2f * u, 7.4f * u, room, text);
            brush.text(c, brush.fit(street, 4.2f * u, room), textX, box.top + 15 * u, 4.2f * u, muted);
            return;
        }
        brush.text(c, "Próxima curva", x, box.top + 6.4f * u, 4f * u, muted);
        brush.shrink(c, route.turn(), textX, top + size * 0.78f, 8 * u, room, text);
        twoLines(c, street, x, box.top + 26.5f * u, 5.5f * u, 4.2f * u, inner, text, true);
    }

    /** With a route: distance left, arrival, progress and the next instruction. */
    private void remaining(Canvas c, RectF box, Telemetry.State s, Route route) {
        float x = box.left + 4 * u, right = box.right - 4 * u, inner = right - x;
        Integer minutes = route.minutesLeft();
        String about = route.estimated() ? "~" : "";
        String left = route.remainingM() != null ? distance(route.remainingM()) : minutes != null ? span(minutes) : "Em rota";
        String arrival = route.arrival() == null ? "" : "Chega " + about + route.arrival();
        String time = minutes == null || route.remainingM() == null ? "" : about + span(minutes);
        float bar = box.top + (compact ? 13 : 25) * u;
        if (compact) {
            brush.shrink(c, left, x, box.top + 9.2f * u, 8.4f * u, inner * 0.42f, text);
            brush.align(Paint.Align.RIGHT);
            brush.shrink(c, arrival.isEmpty() || time.isEmpty() ? arrival + time : arrival + "  ·  " + time, right, box.top + 8.4f * u, 4.8f * u, inner * 0.55f, text);
            brush.align(Paint.Align.LEFT);
            float side = route.arrow() == null ? 0f : 6 * u;
            turnArrow(c, route.arrow(), new RectF(x, box.bottom - 6.4f * u, x + 5 * u, box.bottom - 1.4f * u));
            String line = route.instruction() == null ? "Rodados " + kilometres(s) : route.instruction();
            brush.text(c, brush.fit(line, 4f * u, inner - side), x + side, box.bottom - 2.4f * u, 4f * u, muted);
        } else {
            brush.text(c, "Faltam", x, box.top + 6.4f * u, 4f * u, muted);
            brush.shrink(c, left, x, box.top + 15f * u, 8.6f * u, inner, text);
            brush.shrink(c, arrival, x, box.top + 21.2f * u, 4f * u, inner * (time.isEmpty() ? 1f : 0.56f), text);
            brush.align(Paint.Align.RIGHT);
            brush.shrink(c, time, right, box.top + 21.2f * u, 4f * u, inner * (arrival.isEmpty() ? 1f : 0.40f), muted);
            brush.align(Paint.Align.LEFT);
            if (route.instruction() != null) {
                float side = route.arrow() == null ? 0f : 9.5f * u;
                turnArrow(c, route.arrow(), new RectF(x - 0.6f * u, box.top + 28 * u, x + 7.9f * u, box.top + 36.5f * u));
                twoLines(c, route.instruction(), x + side, box.top + 31.6f * u, 4.6f * u, 3.8f * u, inner - side, route.arrow() == null ? muted : text, box.bottom > box.top + 37.4f * u);
            }
        }
        if (route.totalM() == null || route.remainingM() == null) return;
        float done = 1f - (float) route.remainingM() / route.totalM(), dot = x + inner * MathF.clamp(done, 0.02f, 1f);
        brush.rounded(c, new RectF(x, bar - 0.7f * u, right, bar + 0.7f * u), 0.7f * u, Brush.blend(0x403C4858, 0x40A3AEBD, night));
        brush.rounded(c, new RectF(x, bar - 0.7f * u, dot, bar + 0.7f * u), 0.7f * u, accent);
        brush.circle(c, dot, bar, 1.5f * u, accent);
    }

    private void twoLines(Canvas c, String s, float x, float y, float lineHeight, float size, float width, int color, boolean second) {
        if (s.isEmpty()) return;
        int n = brush.lineBreak(s, size, width);
        brush.text(c, s.substring(0, n), x, y, size, color);
        if (second && n < s.length()) brush.text(c, brush.fit(s.substring(n).trim(), size, width), x, y + lineHeight, size, color);
    }

    /** The arrow comes from the map app in white; it is recoloured to stand out on the card. */
    private void turnArrow(Canvas c, Bitmap arrow, RectF box) {
        if (arrow == null) return;
        paint.setColor(text);
        paint.setColorFilter(new PorterDuffColorFilter(text, PorterDuff.Mode.SRC_IN));
        c.drawBitmap(arrow, null, box, paint);
        paint.setColorFilter(null);
    }

    /** Right: cover, song and controls. */
    private void music(Canvas c, RectF box, MediaHub.Now m, List<Target> hits) {
        card(c, box);
        float x = box.centerX(), width = box.width() - 8 * u, side = Math.min(31 * u, box.height() - 35 * u);
        RectF art = new RectF(x - side / 2, box.top + 4 * u, x + side / 2, box.top + 4 * u + side);
        brush.rounded(c, art, 3 * u, edge);
        brush.align(Paint.Align.CENTER);
        if (m.art() != null && !m.art().isRecycled()) {
            c.save();
            c.clipPath(Brush.roundRect(art, 3 * u));
            paint.setColor(Color.WHITE);
            c.drawBitmap(m.art(), null, art, paint);
            c.restore();
        } else {
            brush.text(c, "♪", x, art.centerY() + 4 * u, 12 * u, muted);
        }
        String title = m.title() != null ? m.title() : m.allowed() ? "Nada tocando" : "Música";
        String artist = m.artist() != null ? m.artist() : m.allowed() ? "Escolha um app" : "Libere no celular";
        brush.text(c, brush.fit(title, 5 * u, width), x, art.bottom + 7 * u, 5 * u, text);
        brush.text(c, brush.fit(artist, 3.9f * u, width), x, art.bottom + 12.4f * u, 3.9f * u, muted);

        float y = box.bottom - 9 * u;
        brush.circle(c, x, y, 6.4f * u, accent);
        if (m.playing()) {
            bar(c, x - 1.6f * u, y, u * 0.9f, onAccent());
            bar(c, x + 1.6f * u, y, u * 0.9f, onAccent());
        } else {
            triangle(c, x + 0.5f * u, y, 2.8f * u, onAccent());
        }
        triangle(c, x - 13.5f * u, y, -2.4f * u, text);
        bar(c, x - 16.5f * u, y, 0.75f * u, text);
        triangle(c, x + 13.5f * u, y, 2.4f * u, text);
        bar(c, x + 16.5f * u, y, 0.75f * u, text);
        hits.add(new Target(new RectF(box.left, y - 9 * u, x - 7.5f * u, y + 9 * u), Button.PREVIOUS));
        hits.add(new Target(new RectF(x - 7.5f * u, y - 9 * u, x + 7.5f * u, y + 9 * u), Button.TOGGLE));
        hits.add(new Target(new RectF(x + 7.5f * u, y - 9 * u, box.right, y + 9 * u), Button.NEXT));
    }

    /** Bottom: phone battery and apps. */
    private void dock(Canvas c, RectF dock, List<Target> hits) {
        card(c, dock);
        float step = dock.width() / (dockItems.size() + 1), y = dock.top + 6.6f * u, labelY = dock.bottom - 2.2f * u;
        brush.align(Paint.Align.CENTER);
        battery(c, dock.left + step / 2, y);
        brush.text(c, "Bateria", dock.left + step / 2, labelY, 3.6f * u, muted);
        for (int i = 0; i < dockItems.size(); i++) {
            Button item = dockItems.get(i);
            float x = dock.left + step * (i + 1.5f), half = 4.9f * u;
            Drawable icon = item.pkg == null ? null : icon(item.pkg);
            if (icon != null) {
                icon.setBounds((int) (x - half), (int) (y - half), (int) (x + half), (int) (y + half));
                icon.draw(c);
            } else {
                int color = switch (item) {
                    case PHONE -> 0xFF1E8E4E;
                    case NAVIGATE -> 0xFF1A73E8;
                    default -> Brush.blend(0xFF5A6778, 0xFF3C4757, night);
                };
                brush.circle(c, x, y, half * 0.94f, color);
                if (item == Button.NAVIGATE) brush.shape(c, Color.WHITE, x, y - 3 * u, x + 2.4f * u, y + 2.4f * u, x, y + 1.2f * u, x - 2.4f * u, y + 2.4f * u);
                else brush.text(c, item == Button.PHONE ? "✆" : "0", x, y + 2.1f * u, 6 * u, Color.WHITE);
            }
            brush.text(c, item.label, x, labelY, 3.6f * u, muted);
            hits.add(new Target(new RectF(x - step / 2, dock.top, x + step / 2, dock.bottom), item));
        }
    }

    private Drawable icon(String pkg) {
        if (!icons.containsKey(pkg)) {
            Drawable icon = null;
            try {
                icon = context.getPackageManager().getApplicationIcon(pkg);
            } catch (PackageManager.NameNotFoundException e) {
                // drawn as a plain circle
            }
            icons.put(pkg, icon);
        }
        return icons.get(pkg);
    }

    private void battery(Canvas c, float x, float y) {
        Intent state = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int percent = state == null ? 0 : state.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, state.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        RectF cell = new RectF(x - 5.4f * u, y - 2.9f * u, x + 5.4f * u, y + 2.9f * u);
        brush.rounded(c, cell, 1.5f * u, edge);
        brush.rounded(c, cell, 1.5f * u, Brush.blend(0x553C4858, 0x55A3AEBD, night));
        c.save();
        c.clipRect(cell.left, cell.top, cell.left + cell.width() * percent / 100f, cell.bottom);
        brush.rounded(c, cell, 1.5f * u, percent > 20 ? 0xFF2E9E5B : 0xFFD2452F);
        c.restore();
        brush.text(c, String.valueOf(percent), x, y + 1.5f * u, 4.3f * u, percent > 45 ? Color.WHITE : text);
    }

    private static String kilometres(Telemetry.State s) { return String.format(LOCALE, "%.1f km", s.tripKm()); }
    private static String distance(int m) { return m < 1000 ? m / 10 * 10 + " m" : String.format(LOCALE, m < 100_000 ? "%.1f km" : "%.0f km", m / 1000f); }
    private static String span(int minutes) { return minutes < 60 ? minutes + " min" : minutes / 60 + " h " + String.format(LOCALE, "%02d", minutes % 60); }

    /** The dashboard symbol for low beam. */
    private void headlight(Canvas c, float x, float y, float u) {
        Path lens = new Path();
        lens.moveTo(x, y - 2.4f * u);
        lens.cubicTo(x + 4 * u, y - 2.4f * u, x + 4 * u, y + 2.4f * u, x, y + 2.4f * u);
        lens.close();
        paint.setColor(INK);
        c.drawPath(lens, paint);
        brush.stroke(INK, 0.6f * u);
        for (int i = -1; i <= 1; i++) c.drawLine(x - u, y + i * 1.6f * u, x - 3.4f * u, y + (i * 1.6f + 0.8f) * u, paint);
        brush.fill();
    }

    private void weatherIcon(Canvas c, Outside.Weather w, float x, float y) {
        boolean clear = w.sky() == Outside.Sky.CLEAR;
        if (clear || w.sky() == Outside.Sky.CLOUDS) {
            float sx = clear ? x : x + 1.2f * u, sy = clear ? y : y - 1.1f * u;
            int color = w.daylight() ? accent : text;
            if (w.daylight() || !clear) {
                brush.circle(c, sx, sy, 1.7f * u, color);
            } else {
                Path moon = Brush.disc(sx, sy, 2f * u);
                moon.op(Brush.disc(sx + 1.1f * u, sy - 0.7f * u, 1.7f * u), Path.Op.DIFFERENCE);
                paint.setColor(color);
                c.drawPath(moon, paint);
            }
        }
        if (clear) return;
        brush.circle(c, x - 1.2f * u, y + 0.4f * u, 1.3f * u, text);
        brush.circle(c, x + 0.5f * u, y - 0.2f * u, 1.7f * u, text);
        brush.rounded(c, new RectF(x - 2.5f * u, y + 0.1f * u, x + 2.6f * u, y + 1.7f * u), 0.8f * u, text);
        if (w.sky() == Outside.Sky.CLOUDS) return;
        brush.stroke(text, 0.5f * u);
        for (int i = -1; i <= 1; i++) {
            if (w.sky() == Outside.Sky.FOG) c.drawLine(x - 2.2f * u, y + (3f + i * 0.4f) * u, x + 2.2f * u, y + (3f + i * 0.4f) * u, paint);
            else c.drawLine(x + (i * 1.5f + 0.3f) * u, y + 2.4f * u, x + (i * 1.5f - 0.2f) * u, y + 3.7f * u, paint);
        }
        brush.fill();
    }

    private void bar(Canvas c, float x, float y, float u, int color) {
        paint.setColor(color);
        c.drawRect(x - 0.8f * u, y - 3 * u, x + 0.8f * u, y + 3 * u, paint);
    }

    /** Points left when the size is negative. */
    private void triangle(Canvas c, float x, float y, float size, int color) {
        float half = Math.abs(size);
        brush.shape(c, color, x - size * 0.8f, y - half, x + size, y, x - size * 0.8f, y + half);
    }
}
