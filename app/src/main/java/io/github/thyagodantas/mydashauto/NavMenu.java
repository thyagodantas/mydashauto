package io.github.thyagodantas.mydashauto;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The "Navegar" menu, drawn in the style of the panel. Typing still happens on Android Auto's own search screen. */
public class NavMenu {
    public enum Action { BACK, SEARCH, END, EDIT, USE, OPEN, STAR }

    /** What was tapped: app comes with USE, place with OPEN and STAR. */
    public record Tap(Action action, Navigator.App app, Place place) {
        Tap(Action action) { this(action, null, null); }
    }

    public record Colors(int text, int muted, int accent, int onAccent, int panel, int edge, int veil) {}

    private record Target(RectF area, Tap tap) {}
    private record Pill(String label, Tap tap, boolean red) {}

    public final List<Place> places;
    /** What was searched for; null shows the saved places. */
    public final String query;
    public final boolean editing;
    private final List<Navigator.App> apps;
    private final Navigator.App app;
    private final boolean routing;
    private final List<Place> saved;
    private final List<String> details;

    private volatile float scroll; // how far the list has been dragged up, in pixels
    private volatile float maxScroll = Float.MAX_VALUE; // known once drawn
    private volatile List<Target> targets = List.of();

    private NavMenu(List<Place> places, String query, boolean editing, List<Navigator.App> apps, Navigator.App app, boolean routing, List<Place> saved, List<String> details, float scroll) {
        this.places = places;
        this.query = query;
        this.editing = editing;
        this.apps = apps;
        this.app = app;
        this.routing = routing;
        this.saved = saved;
        this.details = details;
        this.scroll = scroll;
    }

    public static NavMenu saved(List<Place> places, List<Navigator.App> apps, Navigator.App app, boolean routing, boolean editing, float scroll) {
        List<String> addresses = new ArrayList<>();
        for (Place p : places) addresses.add(p.address());
        return new NavMenu(places, null, editing, apps, app, routing, places, addresses, scroll);
    }

    /** details has one line per place found. */
    public static NavMenu results(String query, List<Place> found, List<String> details, List<Place> saved, List<Navigator.App> apps, Navigator.App app, float scroll) {
        return new NavMenu(found, query, false, apps, app, false, saved, details, scroll);
    }

    public float scroll() { return scroll; }

    /** Returns whether the list moved. */
    public boolean scrollBy(float dy) {
        float before = scroll;
        scroll = MathF.clamp(before + dy, 0f, maxScroll);
        return scroll != before;
    }

    /** What is at that point, or null. */
    public Tap hit(float x, float y) {
        for (Target t : targets) if (t.area.contains(x, y)) return t.tap;
        return null;
    }

    /** The saved place at the same spot, or null. */
    public Place known(Place place) {
        for (Place p : saved) if (p.sameSpot(place)) return p;
        return null;
    }

    /** u is the panel's unit; stripLeft tells on which side Android Auto puts its own button. */
    void draw(Brush brush, Canvas c, float l, float t, float r, float b, float u, Colors k, boolean stripLeft) {
        List<Target> hits = new ArrayList<>();
        float x = l + 3.5f * u, right = r - 3.5f * u;
        brush.rounded(c, new RectF(l, t, r, b), 0f, k.veil);
        header(brush, c, stripLeft ? x + 21.5f * u : x, stripLeft ? right : right - 30 * u, t, u, k, hits);
        float y = searchRow(brush, c, x, right, t + 21 * u, u, k, hits) + 3 * u;
        RectF area = new RectF(x, y, right, b - 3 * u);
        if (places.isEmpty()) empty(brush, c, area, u, k);
        else list(brush, c, area, u, k, hits);
        brush.align(Paint.Align.LEFT);
        targets = hits;
    }

    /** Back, title and map app. Android Auto's own button sits in one of the corners. */
    private void header(Brush brush, Canvas c, float x, float right, float t, float u, Colors k, List<Target> hits) {
        float y = t + 11 * u, each = 20 * u;
        brush.rounded(c, new RectF(x, y - 6 * u, x + 12 * u, y + 6 * u), 6 * u, k.panel);
        Path chevron = new Path();
        chevron.moveTo(x + 7.3f * u, y - 2.8f * u);
        chevron.lineTo(x + 4.5f * u, y);
        chevron.lineTo(x + 7.3f * u, y + 2.8f * u);
        brush.stroke(k.text, 1.1f * u);
        c.drawPath(chevron, brush.paint);
        brush.fill();
        hits.add(new Target(new RectF(x - 2 * u, t, x + 14 * u, y + 8 * u), new Tap(Action.BACK)));

        RectF choice = new RectF(right - each * apps.size(), y - 6 * u, right, y + 6 * u);
        if (!apps.isEmpty()) brush.rounded(c, choice, 6 * u, k.panel);
        brush.align(Paint.Align.CENTER);
        for (int i = 0; i < apps.size(); i++) {
            Navigator.App a = apps.get(i);
            RectF s = new RectF(choice.left + each * i, choice.top, choice.left + each * (i + 1), choice.bottom);
            if (a == app) brush.rounded(c, new RectF(s.left + u, s.top + u, s.right - u, s.bottom - u), 5 * u, k.accent);
            brush.text(c, a.label, s.centerX(), y + 1.6f * u, 4.6f * u, a == app ? k.onAccent : k.muted);
            hits.add(new Target(s, new Tap(Action.USE, a, null)));
        }
        brush.align(Paint.Align.LEFT);

        String title = query != null ? "Resultados" : editing ? "Editar lugares" : "Navegar";
        float room = choice.left - x - 18 * u;
        if (room > 24 * u) brush.shrink(c, title, x + 15 * u, y + 2.7f * u, 7.6f * u, room, k.text);
    }

    /** Search bar and buttons, on two rows when it is narrow. Returns where they end. */
    private float searchRow(Brush brush, Canvas c, float x, float right, float top, float u, Colors k, List<Target> hits) {
        List<Pill> pills = new ArrayList<>(); // from the right
        if (routing) pills.add(new Pill("Encerrar rota", new Tap(Action.END), true));
        if (query == null && !places.isEmpty()) pills.add(new Pill(editing ? "Pronto" : "Editar", new Tap(Action.EDIT), false));
        boolean narrow = right - x < 100 * u && !pills.isEmpty();
        float h = 13 * u, y = narrow ? top + h + 2.5f * u : top, end = right;
        for (Pill pill : pills) {
            RectF box = new RectF(end - (pill.red ? 38 : 25) * u, y, end, y + h);
            if (pill.red) brush.rounded(c, box, h / 2, 0xFFD2452F);
            else card(brush, c, box, h / 2, u, k);
            brush.align(Paint.Align.CENTER);
            brush.text(c, pill.label, box.centerX(), box.centerY() + 1.6f * u, 4.6f * u, pill.red ? Color.WHITE : k.text);
            brush.align(Paint.Align.LEFT);
            hits.add(new Target(box, pill.tap));
            end = box.left - 2.5f * u;
        }

        RectF bar = new RectF(x, top, narrow ? right : end, top + h);
        card(brush, c, bar, h / 2, u, k);
        brush.stroke(k.accent, 0.9f * u);
        c.drawCircle(bar.left + 7 * u, bar.centerY() - 0.5f * u, 2.4f * u, brush.paint);
        c.drawLine(bar.left + 8.8f * u, bar.centerY() + 1.3f * u, bar.left + 10.6f * u, bar.centerY() + 3.1f * u, brush.paint);
        brush.fill();
        String text = brush.fit(query == null ? "Buscar endereço" : query, 5 * u, bar.width() - 18 * u);
        brush.text(c, text, bar.left + 14 * u, bar.centerY() + 1.7f * u, 5 * u, query == null ? k.muted : k.text);
        hits.add(new Target(bar, new Tap(Action.SEARCH)));
        return y + h;
    }

    private void empty(Brush brush, Canvas c, RectF box, float u, Colors k) {
        card(brush, c, box, 4.5f * u, u, k);
        star(brush, c, box.centerX(), box.centerY() - 7 * u, 5 * u, k.accent, true);
        brush.align(Paint.Align.CENTER);
        brush.shrink(c, "Seus lugares aparecem aqui", box.centerX(), box.centerY() + 6 * u, 5.4f * u, box.width() - 8 * u, k.text);
        brush.shrink(c, "Busque um endereço e toque na estrela para salvar", box.centerX(), box.centerY() + 13 * u, 4.2f * u, box.width() - 8 * u, k.muted);
    }

    private void list(Brush brush, Canvas c, RectF area, float u, Colors k, List<Target> hits) {
        float row = 19 * u, all = places.size() * row, height = area.height();
        maxScroll = Math.max(0f, all - height);
        float offset = MathF.clamp(scroll, 0f, maxScroll);
        scroll = offset;
        RectF list = new RectF(area.left, area.top, area.right, area.top + Math.min(height, all));
        card(brush, c, list, 4.5f * u, u, k);
        c.save();
        c.clipPath(Brush.roundRect(list, 4.5f * u));
        for (int i = 0; i < places.size(); i++) {
            RectF box = new RectF(list.left, list.top + i * row - offset, list.right, list.top + (i + 1) * row - offset);
            RectF seen = new RectF(box);
            if (!seen.intersect(list)) continue;
            if (i > 0) brush.rounded(c, new RectF(box.left + 17.5f * u, box.top - 0.12f * u, box.right - 5 * u, box.top + 0.12f * u), 0f, k.edge);
            row(brush, c, places.get(i), details.get(i), box, seen, u, k, hits);
        }
        c.restore();
        if (maxScroll > 0) { // shows that there is more, and where the list is
            float track = height - 6 * u, size = track * height / all, top = list.top + 3 * u + (track - size) * offset / maxScroll;
            brush.rounded(c, new RectF(list.right - 2.2f * u, top, list.right - 1.2f * u, top + size), 0.5f * u, k.muted);
        }
    }

    /** Name on top, address below, on a second line when it is long. seen is the part of the row inside the list. */
    private void row(Brush brush, Canvas c, Place place, String detail, RectF box, RectF seen, float u, Colors k, List<Target> hits) {
        float y = box.centerY(), x = box.left + 17.5f * u, end = box.right - 6 * u;
        brush.circle(c, box.left + 9 * u, y, 5.4f * u, k.accent);
        icon(brush, c, place.name(), box.left + 9 * u, y, u, k.onAccent);
        if (query != null) {
            float sx = box.right - 11 * u;
            end = box.right - 20 * u;
            brush.circle(c, sx, y, 6 * u, k.edge);
            star(brush, c, sx, y, 3.4f * u, k.accent, known(place) != null);
            hits.add(new Target(new RectF(end, seen.top, box.right, seen.bottom), new Tap(Action.STAR, null, place)));
        }
        List<String> lines = wrap(brush, detail, 3.8f * u, end - x);
        float ty = y - (5.8f + lines.size() * 4.7f) * u / 2 + 5.8f * u;
        brush.text(c, brush.fit(place.name(), 5 * u, end - x), x, ty - 1.2f * u, 5 * u, k.text);
        for (String line : lines) {
            ty += 4.7f * u;
            brush.text(c, line, x, ty - 0.8f * u, 3.8f * u, k.muted);
        }
        hits.add(new Target(seen, new Tap(Action.OPEN, null, place)));
    }

    private static void card(Brush brush, Canvas c, RectF r, float radius, float u, Colors k) { brush.card(c, r, radius, 0.25f * u, k.panel, k.edge); }

    /** One or two lines; none for an empty text. */
    private static List<String> wrap(Brush brush, String s, float size, float width) {
        String all = s.trim();
        if (all.isEmpty()) return Collections.emptyList();
        int n = brush.lineBreak(all, size, width);
        String first = all.substring(0, n).trim(), rest = all.substring(n).trim();
        return rest.isEmpty() ? List.of(first) : List.of(first, brush.fit(rest, size, width));
    }

    private static void star(Brush brush, Canvas c, float x, float y, float size, int color, boolean full) {
        float[] points = new float[20];
        for (int i = 0; i < 10; i++) {
            float a = (float) (Math.PI * (i / 5.0 - 0.5)), reach = i % 2 == 0 ? size : size * 0.45f;
            points[i * 2] = x + MathF.cos(a) * reach;
            points[i * 2 + 1] = y + MathF.sin(a) * reach;
        }
        if (!full) brush.stroke(color, size * 0.2f);
        brush.shape(c, color, points);
        brush.fill();
    }

    /** A pencil while editing; else a house, a briefcase, or a map pin for any other name. */
    private void icon(Brush brush, Canvas c, String name, float x, float y, float u, int color) {
        Paint p = brush.paint;
        String lower = name.toLowerCase(Locale.ROOT);
        if (editing) {
            brush.stroke(color, 1.5f * u);
            p.setStrokeCap(Paint.Cap.BUTT);
            c.drawLine(x - 1.6f * u, y + 1.6f * u, x + 2.4f * u, y - 2.4f * u, p);
            brush.fill();
            brush.shape(c, color, x - 2.9f * u, y + 2.9f * u, x - 2.4f * u, y + 1.2f * u, x - 1.2f * u, y + 2.4f * u);
        } else if (lower.startsWith("casa")) {
            brush.shape(c, color, x, y - 3.3f * u, x + 3.4f * u, y - 0.2f * u, x + 2.5f * u, y - 0.2f * u, x + 2.5f * u, y + 2.8f * u, x + 0.8f * u, y + 2.8f * u, x + 0.8f * u, y + 0.7f * u,
                x - 0.8f * u, y + 0.7f * u, x - 0.8f * u, y + 2.8f * u, x - 2.5f * u, y + 2.8f * u, x - 2.5f * u, y - 0.2f * u, x - 3.4f * u, y - 0.2f * u);
        } else if (lower.startsWith("trabalho")) {
            brush.rounded(c, new RectF(x - 3.2f * u, y - 1.5f * u, x + 3.2f * u, y + 2.7f * u), 0.7f * u, color);
            brush.stroke(color, 0.7f * u);
            c.drawRoundRect(new RectF(x - 1.3f * u, y - 2.8f * u, x + 1.3f * u, y - 0.6f * u), 0.5f * u, 0.5f * u, p);
            brush.fill();
        } else {
            Path pin = Brush.disc(x, y - 0.9f * u, 2.3f * u);
            pin.op(Brush.polygon(x - 2.05f * u, y + 0.1f * u, x + 2.05f * u, y + 0.1f * u, x, y + 3.5f * u), Path.Op.UNION);
            pin.op(Brush.disc(x, y - 0.9f * u, 0.9f * u), Path.Op.DIFFERENCE);
            p.setColor(color);
            c.drawPath(pin, p);
        }
    }
}
