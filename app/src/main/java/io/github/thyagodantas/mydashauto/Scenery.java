package io.github.thyagodantas.mydashauto;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Random;

/**
 * Miniature houses, buildings and trees that slide past beside the road. One strip of LENGTH metres is drawn
 * repeatedly. Vertex: position 3, normal 3, u, v, kind, seed; kind is matched in scenery.frag.
 */
public class Scenery {
    public static final float LENGTH = 64f;
    private static final int WALL = 0, ROOF = 1, TILES = 2, PLAIN = 3, LEAVES = 4, TRUNK = 5;
    private static final int[][] LID = {{-1, -1}, {1, -1}, {1, 1}, {-1, -1}, {1, 1}, {-1, 1}};

    private float[] data = new float[1 << 15];
    private int floats;

    public Scenery(Streets.Around around) {
        Random random = new Random(around.ordinal() + 5);
        boolean highway = around == Streets.Around.HIGHWAY;
        float built = highway ? 0.12f : 0.86f;
        float tall = switch (around) { case CITY -> 0.62f; case TOWN -> 0.16f; case HIGHWAY -> 0f; };
        for (int side = 1; side >= -1; side -= 2) {
            float x = 0f;
            while (x < LENGTH - 5f) {
                float seed = random.nextFloat(), roll = random.nextFloat();
                float wide = 2.4f + random.nextFloat() * 1.1f, deep = 2.2f + random.nextFloat() * 0.8f, y = side * (6.4f + deep / 2);
                if (roll < built) {
                    if (random.nextFloat() < tall) box(x + wide / 2, y, wide, deep, 2.0f + random.nextFloat() * 2.6f, seed);
                    else house(x + wide / 2, y, wide, deep, seed);
                    if (random.nextFloat() < 0.45f) tree(x + wide + 0.6f, side * 5.9f, 0.75f + random.nextFloat() * 0.35f, seed);
                } else {
                    tree(x + wide * 0.4f, side * (6.2f + random.nextFloat() * 3f), 0.9f + random.nextFloat() * 0.6f, seed);
                    if (random.nextFloat() < 0.5f) tree(x + wide * 0.9f, side * (8f + random.nextFloat() * 3f), 1f + random.nextFloat() * 0.6f, 1f - seed);
                }
                x += wide + 1.2f + random.nextFloat() * (highway ? 3.5f : 1.2f);
            }
        }
    }

    public int vertices() { return floats / 10; }

    public ByteBuffer buffer() {
        ByteBuffer b = ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder());
        b.asFloatBuffer().put(data, 0, floats);
        return b;
    }

    private void vertex(float x, float y, float z, float nx, float ny, float nz, float u, float v, int kind, float seed) {
        if (floats + 10 > data.length) data = Arrays.copyOf(data, data.length * 2);
        float[] vertex = {x, y, z, nx, ny, nz, u, v, kind, seed};
        System.arraycopy(vertex, 0, data, floats, 10);
        floats += 10;
    }

    private void walls(float cx, float cy, float wide, float deep, float z0, float z1, int kind, float seed) {
        float a = wide / 2, b = deep / 2, u = 0f;
        float[] px = {-a, -a, a, a}, py = {-b, b, b, -b};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float x1 = cx + px[i], y1 = cy + py[i], x2 = cx + px[j], y2 = cy + py[j];
            float d = MathF.hypot(x2 - x1, y2 - y1), nx = -(y2 - y1) / d, ny = (x2 - x1) / d;
            vertex(x1, y1, z0, nx, ny, 0f, u, z0, kind, seed);
            vertex(x2, y2, z0, nx, ny, 0f, u + d, z0, kind, seed);
            vertex(x2, y2, z1, nx, ny, 0f, u + d, z1, kind, seed);
            vertex(x1, y1, z0, nx, ny, 0f, u, z0, kind, seed);
            vertex(x2, y2, z1, nx, ny, 0f, u + d, z1, kind, seed);
            vertex(x1, y1, z1, nx, ny, 0f, u, z1, kind, seed);
            u += d;
        }
    }

    private void box(float x, float y, float wide, float deep, float h, float seed) {
        walls(x, y, wide, deep, 0f, h, WALL, seed);
        lid(x, y, wide, deep, h, seed);
        walls(x, y, wide * 0.35f, deep * 0.35f, h, h + 0.45f, ROOF, seed);
        lid(x, y, wide * 0.35f, deep * 0.35f, h + 0.45f, seed);
    }

    private void lid(float x, float y, float wide, float deep, float z, float seed) {
        for (int[] c : LID) vertex(x + c[0] * wide / 2, y + c[1] * deep / 2, z, 0f, 0f, 1f, 0f, 0f, ROOF, seed);
    }

    private void house(float x, float y, float wide, float deep, float seed) {
        float h = seed > 0.7f ? 1.7f : 1f;
        walls(x, y, wide, deep, 0f, h, WALL, seed);
        float eaves = 0.22f, top = h + 0.6f, low = h - 0.08f, a = wide / 2 + eaves, b = deep / 2 + eaves, slope = MathF.hypot(b, top - low);
        for (int s = 1; s >= -1; s -= 2) {
            float ny = s * (top - low) / slope, nz = b / slope;
            float[][] roof = {{-a, s * b, low}, {a, s * b, low}, {a, 0f, top}, {-a, s * b, low}, {a, 0f, top}, {-a, 0f, top}};
            for (float[] v : roof) vertex(x + v[0], y + v[1], v[2], 0f, ny, nz, v[0], v[1], TILES, seed);
            float[][] gable = {{-deep / 2, h}, {deep / 2, h}, {0f, top - 0.05f}};
            for (float[] v : gable) vertex(x + s * wide / 2, y + v[0], v[1], s, 0f, 0f, 0f, 0f, PLAIN, seed);
        }
    }

    private void tree(float x, float y, float h, float seed) {
        walls(x, y, 0.1f, 0.1f, 0f, h, TRUNK, seed);
        int rings = 5, around = 9;
        for (int i = 0; i < rings; i++) {
            for (int k = 0; k < around; k++) {
                int[][] corners = {{i, k}, {i, k + 1}, {i + 1, k + 1}, {i, k}, {i + 1, k + 1}, {i + 1, k}};
                for (int[] c : corners) leaf(x, y, h, (float) (c[0] * Math.PI / rings - Math.PI / 2), (float) (c[1] * 2 * Math.PI / around), seed);
            }
        }
    }

    /** A point of the round treetop, by its latitude and longitude. */
    private void leaf(float x, float y, float h, float lat, float lon, float seed) {
        float r = h * 0.55f, nx = MathF.cos(lat) * MathF.cos(lon), ny = MathF.cos(lat) * MathF.sin(lon), nz = MathF.sin(lat);
        vertex(x + nx * r, y + ny * r, h + r * 0.4f + nz * r, nx, ny, nz, 0f, 0f, LEAVES, seed);
    }
}
