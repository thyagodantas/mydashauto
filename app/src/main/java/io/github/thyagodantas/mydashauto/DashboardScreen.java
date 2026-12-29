package io.github.thyagodantas.mydashauto;

import android.Manifest;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.car.app.AppManager;
import androidx.car.app.CarContext;
import androidx.car.app.CarToast;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import java.util.ArrayList;
import java.util.List;

/** The panel on the car's screen: hands the surface to the renderer and reacts to touches. */
public class DashboardScreen extends PanelScreen implements SurfaceCallback, DefaultLifecycleObserver {
    private static final String TAG = "MyDashAuto";

    private final Telemetry telemetry;
    private final MediaHub media;
    private final CarRenderer renderer;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable glide = this::glide;
    private float fling; // pixels per frame
    private final OnBackPressedCallback back = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() { show(null); }
    };

    public DashboardScreen(CarContext carContext, Telemetry telemetry) {
        super(carContext);
        this.telemetry = telemetry;
        media = new MediaHub(carContext, this::refresh);
        renderer = new CarRenderer(carContext, telemetry, media, 20f); // the host's "Apps" button covers the top right corner
        getLifecycle().addObserver(this);
    }

    private void refresh() { renderer.refresh(); }

    // ---- Life of the screen ----

    @Override public void onCreate(@NonNull LifecycleOwner owner) {
        getCarContext().getCarService(AppManager.class).setSurfaceCallback(this);
        getCarContext().getOnBackPressedDispatcher().addCallback(this, back);
        telemetry.start();
        if (!telemetry.snapshot().permission()) {
            getCarContext().requestPermissions(List.of(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), (granted, rejected) -> telemetry.start());
        }
    }

    @Override public void onStart(@NonNull LifecycleOwner owner) {
        NavMenu m = renderer.menu();
        // Places may have been saved, renamed or removed on the screen that was on top.
        if (m != null) show(m.query != null ? results(m.query, m.places, m.scroll()) : saved(m.editing && !Places.all(getCarContext()).isEmpty(), m.scroll()));
        media.start();
        DashSession.visible = true;
        MediaAccess.panelShown();
    }

    @Override public void onStop(@NonNull LifecycleOwner owner) {
        main.removeCallbacks(glide);
        DashSession.visible = false;
        MediaAccess.panelHidden();
    }

    @Override public void onDestroy(@NonNull LifecycleOwner owner) {
        media.stop();
        telemetry.stop();
        renderer.release();
    }

    // ---- Surface and touch ----

    @Override public void onSurfaceAvailable(@NonNull SurfaceContainer container) {
        Log.i(TAG, "surface available " + container.getWidth() + "x" + container.getHeight() + " " + container.getSurface());
        renderer.setActionsLeft(container.getWidth() * 160f / Math.max(1, container.getDpi()) >= 840f);
        if (container.getSurface() != null) renderer.attach(container.getSurface(), container.getWidth(), container.getHeight());
    }

    @Override public void onVisibleAreaChanged(@NonNull Rect area) {
        Log.i(TAG, "visible " + area);
        renderer.setVisibleSides(area.left, area.right);
    }

    @Override public void onSurfaceDestroyed(@NonNull SurfaceContainer container) {
        Log.i(TAG, "surface destroyed " + container.getWidth() + "x" + container.getHeight() + " " + container.getSurface());
        renderer.detach(container.getSurface());
    }

    @Override public void onScroll(float distanceX, float distanceY) {
        NavMenu menu = renderer.menu();
        if (menu == null) {
            renderer.rotateBy(distanceX, distanceY);
            return;
        }
        fling = 0f;
        if (menu.scrollBy(distanceY)) refresh();
    }

    @Override public void onFling(float velocityX, float velocityY) {
        if (renderer.menu() == null) return;
        main.removeCallbacks(glide);
        fling = -velocityY / 60;
        main.post(glide);
    }

    /** Lets the list glide to a stop after a quick drag. */
    private void glide() {
        NavMenu menu = renderer.menu();
        if (menu == null || Math.abs(fling) < 1f || !menu.scrollBy(fling)) return;
        refresh();
        fling *= 0.93f;
        main.postDelayed(glide, 16);
    }

    @Override public void onClick(float x, float y) {
        NavMenu menu = renderer.menu();
        if (menu != null) {
            NavMenu.Tap tap = menu.hit(x, y);
            if (tap != null) tapped(menu, tap);
            return;
        }
        Dashboard.Button button = renderer.hit(x, y);
        if (button != null) run(button);
    }

    // ---- The "Navegar" menu ----

    /** Opens, changes or closes (null) the menu; the host's button follows. */
    private void show(NavMenu menu) {
        boolean changed = (menu == null) != (renderer.menu() == null);
        renderer.setMenu(menu);
        back.setEnabled(menu != null);
        if (changed) invalidate();
    }

    private NavMenu saved(boolean editing, float scroll) {
        CarContext c = getCarContext();
        return NavMenu.saved(Places.all(c), Navigator.installed(c), Navigator.app(c), Navigator.routing(), editing, scroll);
    }

    private NavMenu results(String query, List<Place> found, float scroll) {
        CarContext c = getCarContext();
        Telemetry.State here = telemetry.snapshot();
        List<String> details = new ArrayList<>();
        for (Place p : found) details.add(p.detail(here));
        return NavMenu.results(query, found, details, Places.all(c), Navigator.installed(c), Navigator.app(c), scroll);
    }

    private void search(String text) {
        getScreenManager().push(new SearchScreen(getCarContext(), telemetry, true, text, (query, found) -> {
            getScreenManager().popToRoot();
            show(results(query, found, 0f));
        }, this::goAndClose));
    }

    private void goAndClose(Place place) {
        go(place);
        show(null);
    }

    private void tapped(NavMenu menu, NavMenu.Tap tap) {
        Log.i(TAG, "menu " + tap.action());
        switch (tap.action()) {
            case BACK -> show(menu.query != null || menu.editing ? saved(false, 0f) : null);
            case SEARCH -> search(menu.query == null ? "" : menu.query);
            case END -> {
                endRoute();
                show(null);
            }
            case EDIT -> show(saved(!menu.editing, 0f));
            case USE -> {
                Navigator.use(getCarContext(), tap.app());
                show(menu.query != null ? results(menu.query, menu.places, menu.scroll()) : saved(menu.editing, menu.scroll()));
            }
            case OPEN -> {
                if (menu.editing) getScreenManager().push(new EditPlaceScreen(getCarContext(), tap.place(), name -> redefine(name, telemetry)));
                else goAndClose(tap.place());
            }
            case STAR -> {
                Place known = menu.known(tap.place());
                if (known != null) toast("Já salvo como " + known.name());
                else saveAs(tap.place());
            }
        }
    }

    // ---- The panel's buttons ----

    private void run(Dashboard.Button button) {
        media.start(); // picks up access granted while already connected
        Log.i(TAG, "tap " + button);
        switch (button) {
            case NAVIGATE -> show(saved(false, 0f));
            case PHONE -> dial();
            case SPOTIFY, DEEZER, YT_MUSIC -> media.play(button.pkg, ok -> {
                Log.i(TAG, button.label + " playing: " + ok);
                toast(ok ? "Tocando no " + button.label : "O " + button.label + " não respondeu. Dê play nele uma vez");
            });
            case RESET -> {
                telemetry.resetTrip();
                refresh();
                toast("Viagem zerada");
            }
            case MAP -> {
                // Android Auto hands a navigation request to the last navigation app opened, which is this one; only the user can switch.
                Navigator.App app = Navigator.showing(getCarContext());
                if (app != null) toast("Toque no ícone do " + app.label + " na barra");
            }
            case PREVIOUS -> media.previous();
            case TOGGLE -> media.toggle();
            case NEXT -> media.next();
        }
    }

    private void dial() {
        try {
            getCarContext().startCarApp(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:")));
        } catch (RuntimeException e) {
            Log.w(TAG, "dial", e);
            toast("Não consegui abrir o telefone");
        }
    }

    private void toast(String s) { CarToast.makeText(getCarContext(), s, CarToast.LENGTH_SHORT).show(); }

    private void openApps() {
        getScreenManager().push(new AppsScreen(getCarContext(), button -> {
            if (button == Dashboard.Button.NAVIGATE) getScreenManager().push(new NavigateScreen(getCarContext(), telemetry));
            else run(button);
        }));
    }

    // The host requires an action strip. "Apps" doubles as the fallback on head units that do not forward taps on the drawing.
    @NonNull @Override public Template onGetTemplate() {
        Action action = renderer.menu() != null
            ? new Action.Builder().setTitle("Painel").setOnClickListener(() -> show(null)).build()
            : new Action.Builder().setTitle("Apps").setOnClickListener(this::openApps).build();
        return new NavigationTemplate.Builder()
            .setActionStrip(new ActionStrip.Builder().addAction(action).build())
            .setMapActionStrip(new ActionStrip.Builder().addAction(Action.PAN).build())
            .build();
    }
}
