package io.github.thyagodantas.mydashauto;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;
import androidx.annotation.NonNull;
import java.util.ArrayList;
import java.util.List;

/** Phone preview of the car screen; also where permissions are granted. Tapping the car toggles the headlights. */
public class MainActivity extends Activity implements SurfaceHolder.Callback {
    private Telemetry telemetry;
    private CarRenderer renderer;
    private MediaHub media;
    private Button access;
    private float x, y, moved;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        telemetry = new Telemetry(getApplicationContext());
        media = new MediaHub(getApplicationContext(), () -> renderer.refresh());
        renderer = new CarRenderer(getApplicationContext(), telemetry, media, 0f);

        SurfaceView surface = new SurfaceView(this);
        surface.getHolder().addCallback(this);
        surface.setOnTouchListener(this::touch);
        access = new Button(this);
        access.setText("Liberar controle de música");
        access.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        FrameLayout layout = new FrameLayout(this);
        layout.addView(surface);
        layout.addView(access, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        setContentView(layout);
        askPermissions();
    }

    private void askPermissions() {
        List<String> wanted = new ArrayList<>(List.of(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION));
        if (Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS); // the "open the panel" banner in the car
        for (String p : wanted) {
            if (checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) continue;
            requestPermissions(wanted.toArray(new String[0]), 1);
            return;
        }
    }

    private boolean touch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> moved = 0f;
            case MotionEvent.ACTION_MOVE -> {
                renderer.rotateBy(x - e.getX(), y - e.getY());
                moved += Math.abs(e.getX() - x) + Math.abs(e.getY() - y);
            }
            case MotionEvent.ACTION_UP -> {
                if (moved < 24) {
                    tap(e.getX(), e.getY());
                    v.performClick();
                }
            }
            default -> { }
        }
        x = e.getX();
        y = e.getY();
        return true;
    }

    private void tap(float x, float y) {
        Dashboard.Button b = renderer.hit(x, y);
        if (b == null) {
            telemetry.setNight(!telemetry.isNight());
            return;
        }
        switch (b) {
            case MAP -> {
                Navigator.App app = Navigator.showing(this);
                if (app != null) launch(app.pkg);
            }
            case PREVIOUS -> media.previous();
            case TOGGLE -> media.toggle();
            case NEXT -> media.next();
            case RESET -> telemetry.resetTrip();
            case PHONE -> startActivity(new Intent(Intent.ACTION_DIAL));
            case NAVIGATE -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=")));
                } catch (ActivityNotFoundException e) {
                    toast("Nenhum app de mapa instalado");
                }
            }
            default -> {
                if (!launch(b.pkg)) toast(b.label + " não instalado");
            }
        }
    }

    private boolean launch(String pkg) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(pkg);
        if (intent != null) startActivity(intent);
        return intent != null;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    @Override public void onRequestPermissionsResult(int code, @NonNull String[] permissions, @NonNull int[] results) { telemetry.start(); }

    @Override protected void onStart() {
        super.onStart();
        telemetry.start();
        media.start();
        access.setVisibility(media.now().allowed() ? View.GONE : View.VISIBLE);
    }

    @Override protected void onStop() {
        telemetry.stop();
        media.stop();
        super.onStop();
    }

    @Override protected void onDestroy() {
        renderer.release();
        super.onDestroy();
    }

    @Override public void surfaceCreated(@NonNull SurfaceHolder holder) {}
    @Override public void surfaceChanged(@NonNull SurfaceHolder holder, int format, int w, int h) { renderer.attach(holder.getSurface(), w, h); }
    @Override public void surfaceDestroyed(@NonNull SurfaceHolder holder) { renderer.detach(null); }
}
