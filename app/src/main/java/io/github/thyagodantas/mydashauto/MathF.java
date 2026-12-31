package io.github.thyagodantas.mydashauto;

/** Float versions of a few functions, so the drawing code stays free of casts. */
final class MathF {
    private MathF() {}

    static float sin(float a) { return (float) Math.sin(a); }
    static float cos(float a) { return (float) Math.cos(a); }
    static float tan(float a) { return (float) Math.tan(a); }
    static float exp(float a) { return (float) Math.exp(a); }
    static float sqrt(float a) { return (float) Math.sqrt(a); }
    static float hypot(float a, float b) { return (float) Math.hypot(a, b); }
    static float radians(float degrees) { return (float) Math.toRadians(degrees); }
    static float clamp(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }
    static int clamp(int v, int min, int max) { return Math.max(min, Math.min(max, v)); }
}
