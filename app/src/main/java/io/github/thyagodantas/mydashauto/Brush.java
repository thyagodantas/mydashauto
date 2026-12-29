package io.github.thyagodantas.mydashauto;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;

/** The drawing basics shared by the panel and its menu. All sizes are in pixels. */
final class Brush {
    final Typeface medium = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    final TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

    void align(Paint.Align align) { paint.setTextAlign(align); }

    void text(Canvas c, String s, float x, float y, float size, int color) {
        measureAt(size);
        paint.setColor(color);
        c.drawText(s, x, y, paint);
    }

    /** Lowers the text size until the line fits the width, so numbers are never cut nor spill out of their card. */
    void shrink(Canvas c, String s, float x, float y, float size, float width, int color) {
        measureAt(size);
        text(c, s, x, y, size * Math.min(1f, width / Math.max(1f, paint.measureText(s))), color);
    }

    /** Cuts the text with "..." where the width ends. */
    String fit(String s, float size, float width) {
        measureAt(size);
        return TextUtils.ellipsize(s, paint, width, TextUtils.TruncateAt.END).toString();
    }

    /** How many characters fit on one line, breaking between words when possible. */
    int lineBreak(String s, float size, float width) {
        measureAt(size);
        int n = paint.breakText(s, true, width, null);
        if (n >= s.length()) return s.length();
        int space = s.lastIndexOf(' ', n);
        return Math.max(1, space > 0 ? space : n);
    }

    void measureAt(float size) {
        paint.setTypeface(medium);
        paint.setTextSize(size);
    }

    void rounded(Canvas c, RectF r, float radius, int color) {
        paint.setColor(color);
        c.drawRoundRect(r, radius, radius, paint);
    }

    /** A filled card with a thin edge. */
    void card(Canvas c, RectF r, float radius, float line, int fill, int edge) {
        rounded(c, r, radius, fill);
        stroke(edge, line);
        c.drawRoundRect(r, radius, radius, paint);
        fill();
    }

    void circle(Canvas c, float x, float y, float radius, int color) {
        paint.setColor(color);
        c.drawCircle(x, y, radius, paint);
    }

    /** A closed shape from x, y pairs. */
    void shape(Canvas c, int color, float... points) {
        paint.setColor(color);
        c.drawPath(polygon(points), paint);
    }

    static Path polygon(float... points) {
        Path p = new Path();
        p.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) p.lineTo(points[i], points[i + 1]);
        p.close();
        return p;
    }

    static Path disc(float x, float y, float radius) {
        Path p = new Path();
        p.addCircle(x, y, radius, Path.Direction.CW);
        return p;
    }

    static Path roundRect(RectF r, float radius) {
        Path p = new Path();
        p.addRoundRect(r, radius, radius, Path.Direction.CW);
        return p;
    }

    /** Draws lines until {@link #fill()}. */
    void stroke(int color, float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
    }

    void fill() { paint.setStyle(Paint.Style.FILL); }

    /** From colour a to colour b, transparency included. */
    static int blend(int a, int b, float k) {
        return Color.argb(mix(Color.alpha(a), Color.alpha(b), k), mix(Color.red(a), Color.red(b), k), mix(Color.green(a), Color.green(b), k), mix(Color.blue(a), Color.blue(b), k));
    }

    private static int mix(int a, int b, float k) { return MathF.clamp(Math.round(a + (b - a) * k), 0, 255); }
}
