package io.github.thyagodantas.mydashauto;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tells which street the car is on, from OpenStreetMap data served by OpenFreeMap (free, no key).
 * Only the number of the ~2.4 km map square leaves the phone; squares are kept on disk for a month.
 */
public class Streets {
    public enum Around { TOWN, CITY, HIGHWAY }
    public record Street(String name, Around around) {}

    private static final String TAG = "MyDashAuto";
    private static final Set<String> DRIVABLE = Set.of("motorway", "trunk", "primary", "secondary", "tertiary", "minor", "service");
    private static final Pattern TEMPLATE = Pattern.compile("\"tiles\"\\s*:\\s*\\[\\s*\"([^\"]+)\"");
    private static final Pattern NUMBERED = Pattern.compile("^(BR|[A-Z]{2})-?\\d+");
    private static final long MONTH = 30L * 86_400_000;

    private final Context context;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private MapTile tile; // worker only
    private volatile long nextAt;
    private volatile Street street;

    public Streets(Context context) { this.context = context; }

    /** Null while unknown. */
    public Street street() { return street; }

    public void update(double latitude, double longitude) {
        if (SystemClock.elapsedRealtime() < nextAt) return;
        nextAt = Long.MAX_VALUE;
        worker.execute(() -> {
            long wait = 1_500;
            try {
                Mercator at = Mercator.of(latitude, longitude);
                int x = (int) Math.floor(at.u()), y = (int) Math.floor(at.v());
                if (tile == null || tile.x != x || tile.y != y) tile = load(x, y);
                if (tile == null) {
                    street = null;
                    wait = 20_000;
                } else {
                    street = locate(tile, (float) (at.u() - x), (float) (at.v() - y), (float) at.scale());
                }
            } catch (Exception e) {
                Log.w(TAG, "streets: " + e.getClass().getSimpleName());
                wait = 20_000;
            }
            nextAt = SystemClock.elapsedRealtime() + wait;
        });
    }

    private static Street locate(MapTile t, float x, float y, float scale) {
        float limit = 28f / scale;
        MapTile.Road road = null;
        float best = limit;
        for (MapTile.Road r : t.roads) {
            float d = DRIVABLE.contains(r.kind()) ? distance(r.points(), x, y) : Float.MAX_VALUE;
            if (d < best) {
                best = d;
                road = r;
            }
        }
        if (road == null) return null;
        MapTile.Name label = null;
        best = limit;
        for (MapTile.Name n : t.names) {
            float d = distance(n.points(), x, y);
            if (d < best) {
                best = d;
                label = n;
            }
        }
        boolean numbered = label != null && label.ref() != null && NUMBERED.matcher(label.ref()).find();
        Around around = numbered ? Around.HIGHWAY : switch (road.kind()) {
            case "motorway", "trunk" -> Around.HIGHWAY;
            case "primary", "secondary" -> Around.CITY;
            default -> Around.TOWN;
        };
        return new Street(label == null ? null : label.name() != null ? label.name() : label.ref(), around);
    }

    /** From a point to a line, in tile units. */
    private static float distance(float[] p, float x, float y) {
        float best = 9f;
        for (int i = 0; i < p.length - 2; i += 2) {
            float dx = p[i + 2] - p[i], dy = p[i + 3] - p[i + 1], n = dx * dx + dy * dy;
            if (n == 0f) continue;
            float k = MathF.clamp(((x - p[i]) * dx + (y - p[i + 1]) * dy) / n, 0f, 1f);
            best = Math.min(best, MathF.hypot(p[i] + dx * k - x, p[i + 1] + dy * k - y));
        }
        return best;
    }

    private MapTile load(int x, int y) {
        File file = new File(context.getCacheDir(), "map/" + x + "-" + y + ".pbf");
        boolean fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < MONTH;
        if (!fresh) {
            try {
                download(x, y, file);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "map square: " + e.getClass().getSimpleName());
            }
        }
        if (!file.exists()) return null;
        try {
            return new MapTile(x, y, Files.readAllBytes(file.toPath()));
        } catch (IOException | RuntimeException e) {
            file.delete(); // damaged: fetched again next time
            return null;
        }
    }

    private static void download(int x, int y, File file) throws IOException {
        Matcher template = TEMPLATE.matcher(Http.text("https://tiles.openfreemap.org/planet"));
        if (!template.find()) throw new IOException("no tile address");
        String url = template.group(1).replace("{z}", "" + Mercator.ZOOM).replace("{x}", "" + x).replace("{y}", "" + y);
        byte[] bytes = Http.bytes(url);
        File folder = file.getParentFile();
        folder.mkdirs();
        File part = new File(file.getPath() + ".part");
        Files.write(part.toPath(), bytes);
        part.renameTo(file);
        // Keep the 300 newest squares.
        File[] all = folder.listFiles();
        if (all == null) return;
        Arrays.sort(all, Comparator.comparingLong(File::lastModified).reversed());
        for (int i = 300; i < all.length; i++) all[i].delete();
    }

    public void release() { worker.shutdownNow(); }
}
