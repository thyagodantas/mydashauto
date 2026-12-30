package io.github.thyagodantas.mydashauto;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** One decoded vector tile (OpenMapTiles schema). Coordinates are tile units (0..1 inside the tile). */
public class MapTile {
    /** kind is the OpenMapTiles class; points is x0,y0,x1,y1... */
    public record Road(String kind, float[] points) {}
    public record Name(String name, String ref, float[] points) {}

    public final int x;
    public final int y;
    public final List<Road> roads = new ArrayList<>();
    public final List<Name> names = new ArrayList<>();

    public MapTile(int x, int y, byte[] bytes) {
        this.x = x;
        this.y = y;
        Reader r = new Reader(bytes, 0, bytes.length);
        while (r.more()) {
            if (r.tag() == 3 && r.wire == 2) layer(r.sub());
            else r.skip();
        }
    }

    private void layer(Reader r) {
        String name = "";
        int extent = 4096;
        List<String> keys = new ArrayList<>();
        List<Object> values = new ArrayList<>();
        List<Reader> features = new ArrayList<>();
        while (r.more()) {
            switch (r.tag()) {
                case 1 -> name = r.string();
                case 2 -> features.add(r.sub());
                case 3 -> keys.add(r.string());
                case 4 -> values.add(value(r.sub()));
                case 5 -> extent = (int) r.varint();
                default -> r.skip();
            }
        }
        boolean transportation = name.equals("transportation");
        if (!transportation && !name.equals("transportation_name")) return;
        for (Reader f : features) feature(f, transportation, name, extent, keys, values);
    }

    private void feature(Reader f, boolean transportation, String layer, int extent, List<String> keys, List<Object> values) {
        Reader tags = null, geometry = null;
        int type = 0;
        while (f.more()) {
            switch (f.tag()) {
                case 2 -> tags = f.sub();
                case 3 -> type = (int) f.varint();
                case 4 -> geometry = f.sub();
                default -> f.skip();
            }
        }
        if (geometry == null || type != 2) return; // lines only
        Map<String, Object> attributes = new HashMap<>();
        while (tags != null && tags.more()) {
            int k = (int) tags.varint(), v = (int) tags.varint();
            if (k < keys.size()) attributes.put(keys.get(k), v < values.size() ? values.get(v) : null);
        }
        String kind = text(attributes, "class");
        for (float[] part : parts(geometry, extent)) {
            if (transportation) roads.add(new Road(kind == null ? layer : kind, part));
            else names.add(new Name(text(attributes, "name"), text(attributes, "ref"), part));
        }
    }

    private static String text(Map<String, Object> attributes, String key) {
        return attributes.get(key) instanceof String s ? s : null;
    }

    private static List<float[]> parts(Reader r, int extent) {
        List<float[]> out = new ArrayList<>();
        float[] points = new float[32];
        int n = 0, px = 0, py = 0;
        while (r.more()) {
            int command = (int) r.varint(), id = command & 7;
            if (id == 7) continue;
            if (id == 1) { // a new line begins
                if (n >= 4) out.add(Arrays.copyOf(points, n));
                n = 0;
            }
            for (int i = command >>> 3; i > 0; i--) {
                px += zigzag(r.varint());
                py += zigzag(r.varint());
                if (n + 2 > points.length) points = Arrays.copyOf(points, n * 2);
                points[n++] = (float) px / extent;
                points[n++] = (float) py / extent;
            }
        }
        if (n >= 4) out.add(Arrays.copyOf(points, n));
        return out;
    }

    private static Object value(Reader r) {
        Object v = null;
        while (r.more()) {
            switch (r.tag()) {
                case 1 -> v = r.string();
                case 2 -> v = Float.intBitsToFloat((int) r.fixed(4));
                case 3 -> v = Double.longBitsToDouble(r.fixed(8));
                case 4, 5 -> v = r.varint();
                case 6 -> {
                    long z = r.varint();
                    v = (z >>> 1) ^ -(z & 1);
                }
                case 7 -> v = r.varint() != 0;
                default -> r.skip();
            }
        }
        return v;
    }

    private static int zigzag(long v) { return (int) ((v >>> 1) ^ -(v & 1)); }

    /** Minimal protobuf cursor. */
    private static final class Reader {
        private final byte[] b;
        private final int end;
        private int i;
        int wire;

        Reader(byte[] b, int start, int end) {
            this.b = b;
            this.i = start;
            this.end = end;
        }

        boolean more() { return i < end; }

        long varint() {
            long r = 0;
            for (int s = 0; ; s += 7) {
                byte c = b[i++];
                r |= (long) (c & 127) << s;
                if (c >= 0) return r;
            }
        }

        int tag() {
            int k = (int) varint();
            wire = k & 7;
            return k >>> 3;
        }

        /** Size of the next field. A damaged file could send the cursor backwards and loop forever. */
        private int length() {
            long n = varint();
            if (n < 0 || n > end - i) throw new IllegalArgumentException("damaged map square");
            return (int) n;
        }

        Reader sub() {
            int n = length();
            Reader r = new Reader(b, i, i + n);
            i += n;
            return r;
        }

        String string() {
            int n = length();
            String s = new String(b, i, n, StandardCharsets.UTF_8);
            i += n;
            return s;
        }

        long fixed(int n) {
            long r = 0;
            for (int k = 0; k < n; k++) r |= (b[i + k] & 255L) << (8 * k);
            i += n;
            return r;
        }

        void skip() {
            switch (wire) {
                case 0 -> varint();
                case 1 -> i += 8;
                case 2 -> {
                    int n = length();
                    i += n;
                }
                case 5 -> i += 4;
                default -> { }
            }
        }
    }
}
