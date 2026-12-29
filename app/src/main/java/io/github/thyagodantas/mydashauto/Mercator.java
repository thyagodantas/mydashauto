package io.github.thyagodantas.mydashauto;

/** Web Mercator position in zoom-14 tile units, the grid the map data is cut in. */
public record Mercator(double u, double v) {
    public static final int ZOOM = 14;
    private static final double N = 16384;

    public static Mercator of(double lat, double lon) {
        double phi = Math.toRadians(lat);
        return new Mercator((lon + 180) / 360 * N, (1 - Math.log(Math.tan(phi) + 1 / Math.cos(phi)) / Math.PI) / 2 * N);
    }

    public double latitude() { return Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * v / N)))); }

    /** Metres per tile unit at this latitude. */
    public double scale() { return 40_075_016.686 / N * Math.cos(Math.toRadians(latitude())); }
}
