package io.github.thyagodantas.mydashauto;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.service.media.MediaBrowserService;
import android.util.Log;
import android.view.KeyEvent;
import java.util.List;
import java.util.function.Consumer;

/** Shows and controls whatever is playing on the phone (Spotify, Deezer, YouTube Music...). */
public class MediaHub {
    public record Now(boolean allowed, String title, String artist, boolean playing, Bitmap art) {}

    private static final Now NO_ACCESS = new Now(false, null, null, false, null);

    private final Context context;
    private final Runnable onChange;
    private final MediaSessionManager manager;
    private final ComponentName component;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = this::update;
    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { pick(); }
        @Override public void onMetadataChanged(MediaMetadata m) { pick(); }
        @Override public void onSessionDestroyed() { pick(); }
    };
    /** Debug builds: {@code setprop debug.mydash.demo 1} shows a made-up song, for screenshots. */
    private final Now demo = BuildConfig.DEBUG && Telemetry.debug("demo").equals("1") ? new Now(true, "Sua música", "Seu artista", true, null) : null;

    private List<MediaController> controllers = List.of();
    private MediaController current;
    private MediaBrowser browser;
    private boolean listening;
    private volatile Now state = NO_ACCESS;

    public MediaHub(Context context, Runnable onChange) {
        this.context = context;
        this.onChange = onChange;
        manager = context.getSystemService(MediaSessionManager.class);
        component = new ComponentName(context, MediaAccess.class);
    }

    public Now now() { return demo != null ? demo : state; }

    public void start() {
        if (listening) return;
        try {
            manager.addOnActiveSessionsChangedListener(sessions, component, main);
            listening = true;
            update(manager.getActiveSessions(component));
        } catch (SecurityException e) {
            state = NO_ACCESS; // access not granted yet
        }
    }

    public void stop() {
        if (browser != null) browser.disconnect();
        browser = null;
        if (!listening) return;
        manager.removeOnActiveSessionsChangedListener(sessions);
        for (MediaController c : controllers) c.unregisterCallback(callback);
        controllers = List.of();
        current = null;
        listening = false;
    }

    private void update(List<MediaController> list) {
        for (MediaController c : controllers) c.unregisterCallback(callback);
        controllers = list == null ? List.of() : list;
        for (MediaController c : controllers) c.registerCallback(callback, main);
        pick();
    }

    private static boolean isPlaying(MediaController c) {
        PlaybackState s = c.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    /** What is playing now, else what was shown before, else anything there is. */
    private MediaController choose() {
        for (MediaController c : controllers) if (isPlaying(c)) return c;
        for (MediaController c : controllers) if (current != null && c.getSessionToken().equals(current.getSessionToken())) return current;
        return controllers.isEmpty() ? null : controllers.get(0);
    }

    private void pick() {
        current = choose();
        MediaMetadata m = current == null ? null : current.getMetadata();
        boolean playing = current != null && isPlaying(current);
        if (m == null) {
            state = new Now(true, null, null, playing, null);
        } else {
            Bitmap art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            state = new Now(true, m.getString(MediaMetadata.METADATA_KEY_TITLE), m.getString(MediaMetadata.METADATA_KEY_ARTIST), playing, art);
        }
        onChange.run();
    }

    public void toggle() {
        if (current == null) return;
        if (isPlaying(current)) current.getTransportControls().pause();
        else current.getTransportControls().play();
    }

    public void next() { if (current != null) current.getTransportControls().skipToNext(); }
    public void previous() { if (current != null) current.getTransportControls().skipToPrevious(); }

    private MediaController running(String pkg) {
        for (MediaController c : controllers) if (c.getPackageName().equals(pkg)) return c;
        return null;
    }

    /** Starts the app and reports, a few seconds later at most, whether it really began to play. */
    public void play(String pkg, Consumer<Boolean> onResult) {
        MediaController running = running(pkg);
        if (running != null) {
            start(running, onResult);
            return;
        }
        // Not running: wake it through the same service Android Auto uses to browse music apps.
        ServiceInfo service = carService(context, pkg);
        if (service == null) {
            onResult.accept(false);
            return;
        }
        if (browser != null) browser.disconnect();
        browser = new MediaBrowser(context, new ComponentName(service.packageName, service.name), new MediaBrowser.ConnectionCallback() {
            @Override public void onConnected() { if (browser != null) start(new MediaController(context, browser.getSessionToken()), onResult); }
            @Override public void onConnectionFailed() {
                Log.w("MyDashAuto", pkg + " refused the media connection");
                pressPlay(pkg, onResult);
            }
        }, null);
        browser.connect();
    }

    private void start(MediaController controller, Consumer<Boolean> onResult) {
        if (!isPlaying(controller)) controller.getTransportControls().play();
        awaitPlaying(controller, onResult, 8);
    }

    private void awaitPlaying(MediaController controller, Consumer<Boolean> onResult, int triesLeft) {
        if (isPlaying(controller)) onResult.accept(true);
        else if (triesLeft == 0) onResult.accept(false);
        else main.postDelayed(() -> awaitPlaying(controller, onResult, triesLeft - 1), 500);
    }

    /** For apps that only accept known cars: the same play button a headset sends. */
    private void pressPlay(String pkg, Consumer<Boolean> onResult) {
        List<ResolveInfo> receivers = context.getPackageManager().queryBroadcastReceivers(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg), 0);
        if (receivers.isEmpty()) {
            onResult.accept(false);
            return;
        }
        ActivityInfo receiver = receivers.get(0).activityInfo;
        for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
            context.sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(new ComponentName(receiver.packageName, receiver.name))
                .putExtra(Intent.EXTRA_KEY_EVENT, new KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY)));
        }
        awaitPlaying(pkg, onResult, 12);
    }

    private void awaitPlaying(String pkg, Consumer<Boolean> onResult, int triesLeft) {
        for (MediaController c : controllers) {
            if (c.getPackageName().equals(pkg) && isPlaying(c)) {
                onResult.accept(true);
                return;
            }
        }
        if (triesLeft == 0) onResult.accept(false);
        else main.postDelayed(() -> awaitPlaying(pkg, onResult, triesLeft - 1), 500);
    }

    /** The service that lets a car start this music app, or null. Some apps keep it switched off, e.g. YouTube Music on some accounts. */
    public static ServiceInfo carService(Context context, String pkg) {
        List<ResolveInfo> found = context.getPackageManager().queryIntentServices(new Intent(MediaBrowserService.SERVICE_INTERFACE).setPackage(pkg), 0);
        return found.isEmpty() ? null : found.get(0).serviceInfo;
    }
}
