package io.github.thyagodantas.mydashauto;

import static android.opengl.GLES30.*;

import android.content.Context;
import android.graphics.Bitmap;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLUtils;
import android.opengl.Matrix;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Draws the 3D scene plus the 2D dashboard straight onto a Surface (car screen or phone preview). All drawing happens on its own thread. */
public class CarRenderer {
    private record Mesh(int vao, int count) {}
    private record Lamp(float x, float z, float r, float g, float b, float size) {}

    private static final String TAG = "MyDashAuto";
    private static final float NEAR = 0.5f;
    private static final float FAR = 90f;
    private static final float WHEEL_RADIUS = 0.3256f;
    private static final float TRACK = 0.749f;
    private static final float WHEEL_SPIN = 5f; // radians per second; at 30 fps, anything much faster makes the spokes flicker or run backwards
    /** What the spokes average out to when they turn: radius, how far out, and how much of that ring is metal. */
    private static final float[][] SPOKES = {
        {0f, 0.077f, 1f}, {0.055f, 0.077f, 0.98f}, {0.085f, 0.084f, 0.73f}, {0.105f, 0.090f, 0.45f}, {0.135f, 0.097f, 0.37f},
        {0.165f, 0.100f, 0.39f}, {0.187f, 0.100f, 0.45f}, {0.203f, 0.092f, 0.95f}, {0.225f, 0.100f, 0.98f}, {0.241f, 0.104f, 0.98f},
    };
    private static final float MOVING_YAW = 190f;
    private static final float[] AXLES = {1.280f, -1.280f};
    private static final float[] SIDES = {1f, -1f};
    private static final float[] BG_NIGHT = {0.050f, 0.058f, 0.075f}; // dark, but light enough for the black car to stand out
    private static final float[] BG_DAY = {0.70f, 0.75f, 0.82f};
    private static final Lamp[] LAMPS = {new Lamp(2.0f, 0.77f, 0.38f, 0.62f, 1f, 0.9f), new Lamp(-2.0f, 1.06f, 0.8f, 0.03f, 0.03f, 0.45f)}; // 8000K headlights, tail lights

    private final Context context;
    private final Telemetry telemetry;
    private final MediaHub media;
    private final float topInset;
    private final HandlerThread thread = new HandlerThread("mydash-gl");
    private final Handler handler;
    private final Dashboard dashboard;
    private final Streets streets;
    private final Outside outside = new Outside();
    private final HeadlightAdvice headlights = new HeadlightAdvice();
    private final Runnable frame = this::frame;

    private EGLDisplay display = EGL14.EGL_NO_DISPLAY;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLConfig config;
    private EGLSurface eglSurface = EGL14.EGL_NO_SURFACE;
    private Surface current;
    private int width, height;
    private int left, top, right, bottom; // the part of the surface that is visible

    private int carProgram, floorProgram, hudProgram, glowProgram, sceneryProgram, rainProgram;
    private Mesh car, wheel, spinning;
    private int quadVao;
    private int hudTexture;
    private Bitmap hud;
    private long hudAt;
    private final Map<Streets.Around, Mesh> strips = new EnumMap<>(Streets.Around.class);
    private final Map<Integer, Map<String, Integer>> locations = new HashMap<>();

    private float yaw = 215f;
    private float pitch = 0.17f;
    private long lastTouch;
    private float night = -1f;
    private float road; // 0 = showroom, 1 = driving scene
    private Streets.Around around = Streets.Around.TOWN;
    private float strip; // fades the roadside out and in when the surroundings change
    private float rain;
    private long movedAt;
    private float roll, wheelTurn;
    private float blur; // 0 = the spokes are seen, 1 = they have melted into a disc
    private long lastFrame;
    private float shownSpeed;
    private float brake;
    private volatile boolean actionsLeft;

    private final float[] proj = new float[16];
    private final float[] view = new float[16];
    private final float[] vp = new float[16];
    private final float[] model = new float[16];
    private final float[] bg = new float[3];
    private final float[] eye = new float[3];

    private long frames, framesAt, worst;
    private final Route benchRoute;

    /** topInset is the height, in panel units, that the host's button covers at the top right. */
    public CarRenderer(Context context, Telemetry telemetry, MediaHub media, float topInset) {
        this.context = context;
        this.telemetry = telemetry;
        this.media = media;
        this.topInset = topInset;
        dashboard = new Dashboard(context);
        streets = new Streets(context);
        benchRoute = benchRoute();
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    /** Debug builds: {@code setprop debug.mydash.route 1} shows the widest texts a real route can produce. */
    private static Route benchRoute() {
        if (!BuildConfig.DEBUG) return null;
        if (Telemetry.debug("demo").equals("1")) {
            return new Route("demo", 12_400, 18_000, LocalTime.now().plusMinutes(21).toString().substring(0, 5), "Vire à direita na Rua Augusta", null, null, false);
        }
        if (Telemetry.debug("route").equals("1")) {
            return new Route("test", 1_288_800, 1_950_000, "22:48", "Em 1,2 km, pegue a saída à direita para Avenida Presidente Juscelino Kubitschek de Oliveira", null, null, false);
        }
        return null;
    }

    public void attach(Surface surface, int w, int h) {
        post(() -> {
            detachSurface();
            current = surface;
            width = w;
            height = h;
            left = 0;
            top = 0;
            right = w;
            bottom = h;
            if (eglContext == EGL14.EGL_NO_CONTEXT) createContext();
            eglSurface = EGL14.eglCreateWindowSurface(display, config, surface, new int[]{EGL14.EGL_NONE}, 0);
            check(eglSurface != EGL14.EGL_NO_SURFACE, "eglCreateWindowSurface 0x" + Integer.toHexString(EGL14.eglGetError()));
            check(EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglContext), "eglMakeCurrent");
            if (carProgram == 0) loadScene();
            if (hud != null) hud.recycle();
            hud = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            hudAt = 0;
            lastFrame = SystemClock.uptimeMillis();
            handler.removeCallbacks(frame);
            handler.post(frame);
        });
    }

    /**
     * In split screen the host keeps the full-width surface and crops it. Small insets are only the host's
     * floating buttons, so the layout reacts to large ones alone and does not jump when buttons fade.
     */
    public void setVisibleSides(int l, int r) {
        post(() -> {
            int newLeft = l > width * 0.2f ? l - 12 : 0, newRight = r < width * 0.8f ? r + 12 : width;
            if (newRight - newLeft <= 100 || (newLeft == left && newRight == right)) return;
            left = newLeft;
            right = newRight;
            hudAt = 0;
        });
    }

    /** On wide screens the host puts its "Apps" button over the top left corner instead of the right one. */
    public void setActionsLeft(boolean actionsLeft) { this.actionsLeft = actionsLeft; }

    /** Drag: horizontal spins the car, vertical tilts the camera. */
    public void rotateBy(float dx, float dy) {
        post(() -> {
            yaw = (yaw + dx * 0.3f) % 360f;
            pitch = MathF.clamp(pitch - dy * 0.004f, 0.05f, 0.75f);
            lastTouch = SystemClock.uptimeMillis();
        });
    }

    /** What the user tapped on the dashboard, or null. Safe from any thread. */
    public Dashboard.Button hit(float x, float y) { return dashboard.hit(x, y); }

    public NavMenu menu() { return dashboard.menu(); }

    public void setMenu(NavMenu menu) {
        dashboard.setMenu(menu);
        refresh();
    }

    /** Redraws the 2D layer on the next frame. */
    public void refresh() { post(() -> hudAt = 0); }

    /**
     * Blocks until the GL thread lets go of the surface, as SurfaceHolder and the car host require.
     * When switching apps the host may announce the new surface before destroying the old one, so a
     * notice about any surface other than the current one is ignored. Null means whatever is current.
     */
    public void detach(Surface gone) {
        CountDownLatch done = new CountDownLatch(1);
        handler.post(() -> {
            if (gone == null || gone == current) detachSurface();
            else Log.i(TAG, "ignored: not the current surface");
            done.countDown();
        });
        try {
            done.await(500, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public void release() {
        handler.post(() -> {
            detachSurface();
            streets.release();
            outside.release();
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglContext);
            thread.quitSafely();
        });
    }

    private interface Job { void run() throws IOException; }

    private void post(Job job) {
        handler.post(() -> {
            try {
                job.run();
            } catch (IOException | RuntimeException e) {
                Log.e(TAG, "render", e);
            }
        });
    }

    private static void check(boolean ok, String problem) {
        if (!ok) throw new IllegalStateException(problem);
    }

    private void detachSurface() {
        handler.removeCallbacks(frame);
        if (eglSurface == EGL14.EGL_NO_SURFACE) return;
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
        EGL14.eglDestroySurface(display, eglSurface);
        eglSurface = EGL14.EGL_NO_SURFACE;
        current = null;
    }

    private void frame() {
        if (eglSurface == EGL14.EGL_NO_SURFACE) return;
        long start = SystemClock.uptimeMillis();
        draw(start);
        if (!EGL14.eglSwapBuffers(display, eglSurface)) {
            Log.w(TAG, "surface lost");
            detachSurface();
            return;
        }
        if (BuildConfig.DEBUG) {
            frames++;
            worst = Math.max(worst, SystemClock.uptimeMillis() - start);
            if (start - framesAt > 5_000) {
                Log.d(TAG, "fps " + frames * 1000 / (start - framesAt) + ", slowest frame " + worst + " ms");
                frames = 0;
                worst = 0;
                framesAt = start;
            }
        }
        // The car link is 30 fps at best; parked scenes do not need more either.
        handler.postDelayed(frame, Math.max(1L, 33L - (SystemClock.uptimeMillis() - start)));
    }

    // ---- Setup ----

    private void createContext() {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] v = new int[2];
        check(EGL14.eglInitialize(display, v, 0, v, 1), "eglInitialize");
        for (int samples : new int[]{4, 0}) {
            int[] wanted = {
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_DEPTH_SIZE, 24,
                EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR, EGL14.EGL_SAMPLES, samples, EGL14.EGL_NONE,
            };
            EGLConfig[] found = new EGLConfig[1];
            if (EGL14.eglChooseConfig(display, wanted, 0, found, 0, 1, v, 0) && v[0] > 0) {
                config = found[0];
                break;
            }
        }
        eglContext = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE}, 0);
        check(eglContext != EGL14.EGL_NO_CONTEXT, "eglCreateContext");
    }

    private void loadScene() throws IOException {
        floorProgram = program("floor");
        hudProgram = program("hud");
        glowProgram = program("glow");
        sceneryProgram = program("scenery");
        rainProgram = program("rain");

        // car.bin: vertex and index counts of the body and of one wheel, then the data of both.
        byte[] file = Http.readAll(context.getAssets().open("car.bin"));
        ByteBuffer bytes = ByteBuffer.allocateDirect(file.length).order(ByteOrder.nativeOrder());
        bytes.put(file).rewind();
        int bodyVertices = bytes.getInt(0), bodyIndices = bytes.getInt(4), wheelVertices = bytes.getInt(8), wheelIndices = bytes.getInt(12);
        car = mesh(bytes, 16, bodyVertices, bodyIndices);
        wheel = mesh(bytes, 16 + bodyVertices * 40 + bodyIndices * 4, wheelVertices, wheelIndices);
        spinning = spinningWheel();

        // A square for the floor, the glows, the rain and the 2D layer.
        int[] ids = new int[3];
        glGenVertexArrays(1, ids, 0);
        glGenBuffers(1, ids, 1);
        glGenTextures(1, ids, 2);
        quadVao = ids[0];
        hudTexture = ids[2];
        glBindVertexArray(quadVao);
        glBindBuffer(GL_ARRAY_BUFFER, ids[1]);
        FloatBuffer quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quad.put(new float[]{-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f}).rewind();
        glBufferData(GL_ARRAY_BUFFER, 32, quad, GL_STATIC_DRAW);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, 0);
        glBindTexture(GL_TEXTURE_2D, hudTexture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        carProgram = program("car"); // last: marks the scene as loaded
    }

    private static Mesh mesh(ByteBuffer bytes, int offset, int vertices, int indices) {
        int[] vao = new int[1], buffers = new int[2];
        glGenVertexArrays(1, vao, 0);
        glGenBuffers(2, buffers, 0);
        glBindVertexArray(vao[0]);
        bytes.position(offset);
        glBindBuffer(GL_ARRAY_BUFFER, buffers[0]);
        glBufferData(GL_ARRAY_BUFFER, vertices * 40, bytes, GL_STATIC_DRAW);
        bytes.position(offset + vertices * 40);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, buffers[1]);
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, indices * 4, bytes, GL_STATIC_DRAW);
        vertexLayout();
        return new Mesh(vao[0], indices);
    }

    /** A shallow dish just in front of the spokes, drawn over them as the wheel gets faster. */
    private static Mesh spinningWheel() {
        int rings = SPOKES.length, steps = 48, vertices = rings * (steps + 1), indices = (rings - 1) * steps * 6;
        ByteBuffer bytes = ByteBuffer.allocateDirect(vertices * 40 + indices * 4).order(ByteOrder.nativeOrder());
        for (float[] ring : SPOKES) {
            for (int i = 0; i <= steps; i++) {
                float a = MathF.radians(360f * i / steps), x = MathF.cos(a), z = MathF.sin(a);
                for (float v : new float[]{x * ring[0], Math.min(ring[1] + 0.02f, 0.112f), z * ring[0], x * 0.2f, 0.98f, z * 0.2f, 14f, 0f, 0f, ring[2]}) bytes.putFloat(v);
            }
        }
        for (int r = 0; r < rings - 1; r++) {
            for (int i = 0; i < steps; i++) {
                int a = r * (steps + 1) + i, b = a + steps + 1;
                for (int v : new int[]{a, b, a + 1, a + 1, b, b + 1}) bytes.putInt(v);
            }
        }
        return mesh(bytes, 0, vertices, indices);
    }

    private static Mesh upload(Scenery s) {
        int[] ids = new int[2];
        glGenVertexArrays(1, ids, 0);
        glGenBuffers(1, ids, 1);
        glBindVertexArray(ids[0]);
        glBindBuffer(GL_ARRAY_BUFFER, ids[1]);
        glBufferData(GL_ARRAY_BUFFER, s.vertices() * 40, s.buffer(), GL_STATIC_DRAW);
        vertexLayout();
        return new Mesh(ids[0], s.vertices());
    }

    /** Position 3, normal 3, material 4: ten floats per vertex. */
    private static void vertexLayout() {
        int[] sizes = {3, 3, 4}, offsets = {0, 12, 24};
        for (int i = 0; i < 3; i++) {
            glEnableVertexAttribArray(i);
            glVertexAttribPointer(i, sizes[i], GL_FLOAT, false, 40, offsets[i]);
        }
    }

    private int program(String name) throws IOException {
        int p = glCreateProgram();
        int[] ok = new int[1];
        for (String ext : new String[]{"vert", "frag"}) {
            int s = glCreateShader(ext.equals("vert") ? GL_VERTEX_SHADER : GL_FRAGMENT_SHADER);
            glShaderSource(s, new String(Http.readAll(context.getAssets().open(name + "." + ext)), StandardCharsets.UTF_8));
            glCompileShader(s);
            glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0);
            check(ok[0] != 0, name + "." + ext + ": " + glGetShaderInfoLog(s));
            glAttachShader(p, s);
        }
        glLinkProgram(p);
        glGetProgramiv(p, GL_LINK_STATUS, ok, 0);
        check(ok[0] != 0, name + ": " + glGetProgramInfoLog(p));
        return p;
    }

    private int loc(int program, String name) {
        return locations.computeIfAbsent(program, p -> new HashMap<>()).computeIfAbsent(name, n -> glGetUniformLocation(program, n));
    }

    private void set(int program, String name, float v) { glUniform1f(loc(program, name), v); }
    private void set(int program, String name, float x, float y, float z) { glUniform3f(loc(program, name), x, y, z); }

    /** Starts a program that draws in the 3D scene. */
    private void use(int program) {
        glUseProgram(program);
        glUniformMatrix4fv(loc(program, "uVP"), 1, false, vp, 0);
    }

    // ---- Every frame ----

    /** Moves a value towards its target, faster with a higher rate, whatever the frame rate. */
    private static float approach(float value, float target, float dt, float rate) { return value + (target - value) * (1f - MathF.exp(-dt * rate)); }

    private void draw(long now) {
        float dt = MathF.clamp((now - lastFrame) / 1000f, 0f, 0.1f);
        lastFrame = now;
        Telemetry.State state = telemetry.snapshot();
        float target = state.speedKmh() == null ? 0f : state.speedKmh(), before = shownSpeed;
        shownSpeed = approach(shownSpeed, target, dt, 4f);
        brake = approach(brake, before - shownSpeed > dt * 4f ? 1f : 0f, dt, 6f);
        if (target > 3f) movedAt = now;
        boolean moving = movedAt > 0 && now - movedAt < 40_000; // traffic lights do not end the drive

        if (state.located()) {
            outside.poll(state.latitude(), state.longitude());
            if (moving) streets.update(state.latitude(), state.longitude());
        }
        Outside.Weather weather = outside.now();
        rain = approach(rain, weather != null && weather.wet() ? 1f : 0f, dt, 1f);
        Streets.Street street = streets.street();
        Streets.Around wanted = street == null ? around : street.around();
        strip = approach(strip, wanted == around ? 1f : 0f, dt, 2.5f);
        if (wanted != around && strip < 0.04f) around = wanted;
        moveCamera(now, dt, moving);

        float nightTarget = state.night() ? 1f : 0f;
        night = night < 0f ? nightTarget : approach(night, nightTarget, dt, 3f);
        if (Math.abs(nightTarget - night) > 0.02f) hudAt = 0;
        float day = 1f - night;
        for (int i = 0; i < 3; i++) bg[i] = BG_NIGHT[i] + (BG_DAY[i] - BG_NIGHT[i]) * day;
        roll = (roll + shownSpeed / 3.6f * dt) % (Scenery.LENGTH * 10);
        float spin = shownSpeed / 3.6f / WHEEL_RADIUS;
        wheelTurn = (wheelTurn + spin / MathF.sqrt(1f + spin * spin / (WHEEL_SPIN * WHEEL_SPIN)) * dt) % MathF.radians(360f);
        float fast = MathF.clamp((shownSpeed - 6f) / 30f, 0f, 1f);
        blur = fast * fast * (3f - 2f * fast);

        aim();
        glViewport(0, 0, width, height);
        glClearColor(bg[0], bg[1], bg[2], 1f);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
        drawCar(-1f, 0.4f, day); // the reflection
        drawFloor(day);
        if (road * strip > 0.02f) drawScenery(day);
        drawCar(1f, 1f, day);

        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        drawGlows();
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        if (rain * road > 0.02f) drawRain(now);
        drawHud(now, state, weather, moving ? street : null);
    }

    /** Parked: slow showroom spin. Moving: chase view. A drag takes over for a few seconds in both cases. */
    private void moveCamera(long now, float dt, boolean moving) {
        road = approach(road, moving ? 1f : 0f, dt, 1.5f);
        long idle = now - lastTouch;
        if (moving && idle > 6_000) {
            float turn = ((MOVING_YAW - yaw) % 360f + 540f) % 360f - 180f; // the short way round
            yaw = approach(yaw, yaw + turn, dt, 1.4f);
            pitch = approach(pitch, 0.24f, dt, 1.4f);
        } else if (!moving && idle > 20_000) {
            yaw = (yaw + dt * 8f) % 360f;
            pitch = approach(pitch, 0.17f, dt, 1f);
        }
    }

    /** Places the camera so that the car fits in the part of the screen the cards leave free. */
    private void aim() {
        float visibleW = right - left, visibleH = bottom - top, aspect = visibleW / visibleH, focal = 1f / MathF.tan(0.26f);
        boolean split = aspect < Dashboard.SPLIT;
        float a = MathF.radians(yaw);
        // Far enough for the whole car to fit, from whatever side it is seen.
        float reach = 2.45f * (1f - road) + (2.45f * Math.abs(MathF.sin(a)) + Math.abs(MathF.cos(a))) * road;
        float distance = Math.max(split ? 14f : 10.4f, reach * focal / (aspect * Dashboard.freeWidth(visibleW, visibleH)) + 1f);
        float sy = focal * visibleH / height;
        Matrix.setIdentityM(proj, 0);
        proj[0] = sy * height / width;
        proj[5] = sy;
        proj[8] = -((left + visibleW * 0.50f) / width * 2f - 1f);
        proj[9] = -(1f - (top + visibleH * (split ? 0.47f - 0.06f * road : 0.53f)) / height * 2f);
        proj[10] = -(FAR + NEAR) / (FAR - NEAR);
        proj[11] = -1f;
        proj[14] = -2f * FAR * NEAR / (FAR - NEAR);
        proj[15] = 0f;
        eye[0] = MathF.cos(a) * MathF.cos(pitch) * distance;
        eye[1] = MathF.sin(a) * MathF.cos(pitch) * distance;
        eye[2] = 0.62f + MathF.sin(pitch) * distance;
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], 0f, 0f, 0.62f, 0f, 0f, 1f);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
    }

    /** side is 1 for the car and -1 for its reflection in the floor. */
    private void drawCar(float side, float fade, float day) {
        use(carProgram);
        set(carProgram, "uEye", eye[0], eye[1], eye[2]);
        set(carProgram, "uFade", fade);
        set(carProgram, "uLights", night);
        set(carProgram, "uBrake", brake);
        set(carProgram, "uDay", day);
        glUniform3fv(loc(carProgram, "uBg"), 1, bg, 0);
        int uModel = loc(carProgram, "uModel");
        Matrix.setIdentityM(model, 0);
        model[10] = side;
        glUniformMatrix4fv(uModel, 1, false, model, 0);
        glBindVertexArray(car.vao);
        glDrawElements(GL_TRIANGLES, car.count, GL_UNSIGNED_INT, 0);

        drawWheels(wheel, wheelTurn, side);
        if (blur < 0.01f) return;
        set(carProgram, "uBlur", blur * 0.8f); // a hint of the spokes stays, so that it still looks like it turns
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
        drawWheels(spinning, 0f, side);
        glDisable(GL_BLEND);
    }

    private void drawWheels(Mesh mesh, float turn, float side) {
        int uModel = loc(carProgram, "uModel");
        glBindVertexArray(mesh.vao);
        float c = MathF.cos(turn), s = MathF.sin(turn);
        for (float x : AXLES) {
            for (float y : SIDES) {
                // Rolling forward turns the top of the wheel towards +x.
                Matrix.setIdentityM(model, 0);
                model[0] = c;
                model[2] = -s * side;
                model[5] = y;
                model[8] = s;
                model[10] = c * side;
                model[12] = x;
                model[13] = y * TRACK;
                model[14] = WHEEL_RADIUS * side;
                glUniformMatrix4fv(uModel, 1, false, model, 0);
                glDrawElements(GL_TRIANGLES, mesh.count, GL_UNSIGNED_INT, 0);
            }
        }
    }

    private void drawSquare() {
        glBindVertexArray(quadVao);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
    }

    private void drawFloor(float day) {
        glDisable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        use(floorProgram);
        set(floorProgram, "uAccent", 0.95f, 0.62f, 0.20f);
        set(floorProgram, "uScroll", roll % 4f);
        set(floorProgram, "uLights", night);
        set(floorProgram, "uDay", day);
        set(floorProgram, "uRoad", road);
        glUniform3fv(loc(floorProgram, "uBg"), 1, bg, 0);
        drawSquare();
        glDisable(GL_BLEND);
        glEnable(GL_DEPTH_TEST);
        glClear(GL_DEPTH_BUFFER_BIT);
    }

    private void drawScenery(float day) {
        Mesh mesh = strips.computeIfAbsent(around, a -> upload(new Scenery(a)));
        use(sceneryProgram);
        set(sceneryProgram, "uEye", eye[0], eye[1], eye[2]);
        glUniform3fv(loc(sceneryProgram, "uBg"), 1, bg, 0);
        set(sceneryProgram, "uDay", day);
        set(sceneryProgram, "uLights", night);
        set(sceneryProgram, "uRoad", road * strip);
        glBindVertexArray(mesh.vao);
        for (int i = -1; i <= 1; i++) {
            set(sceneryProgram, "uOffset", i * Scenery.LENGTH - roll % Scenery.LENGTH);
            glDrawArrays(GL_TRIANGLES, 0, mesh.count);
        }
    }

    /** The light of the lamps facing the camera. */
    private void drawGlows() {
        glBlendFunc(GL_ONE, GL_ONE);
        use(glowProgram);
        float facing = MathF.cos(MathF.radians(yaw));
        for (Lamp lamp : LAMPS) {
            float k = Math.max(0f, facing * Math.signum(lamp.x)) * Math.max(night, lamp.x < 0 ? brake : 0f);
            if (k <= 0.01f) continue;
            glUniform2f(loc(glowProgram, "uSize"), proj[0] * lamp.size, proj[5] * lamp.size);
            set(glowProgram, "uColor", lamp.r * k, lamp.g * k, lamp.b * k);
            for (float y : SIDES) {
                set(glowProgram, "uCenter", lamp.x, y * 0.64f, lamp.z);
                drawSquare();
            }
        }
    }

    private void drawRain(long now) {
        glUseProgram(rainProgram);
        set(rainProgram, "uRain", rain * road);
        set(rainProgram, "uAspect", (float) width / height);
        set(rainProgram, "uTime", (now % 100_000) / 1000f);
        drawSquare();
    }

    /** The 2D layer changes slowly, so it is redrawn five times a second and shown as a texture. */
    private void drawHud(long now, Telemetry.State state, Outside.Weather weather, Streets.Street street) {
        if (hud == null) return;
        glUseProgram(hudProgram);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, hudTexture);
        if (now - hudAt > 200) {
            String alert = headlights.update(state, weather, street != null && street.around() == Streets.Around.HIGHWAY, now);
            Route route = benchRoute != null ? benchRoute : Trip.route(state);
            dashboard.draw(hud, left, top, right, bottom, new Dashboard.Info(state, media.now(), weather, route, street == null ? null : street.name(), alert, street != null), night, topInset, actionsLeft);
            GLUtils.texImage2D(GL_TEXTURE_2D, 0, hud, 0);
            hudAt = now;
        }
        glUniform1i(loc(hudProgram, "uTex"), 0);
        drawSquare();
    }
}
