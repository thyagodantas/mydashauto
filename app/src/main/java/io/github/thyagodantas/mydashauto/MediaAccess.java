package io.github.thyagodantas.mydashauto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import androidx.car.app.connection.CarConnection;
import androidx.car.app.notification.CarAppExtender;
import androidx.car.app.notification.CarPendingIntent;
import androidx.core.app.NotificationCompat;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;

/**
 * Android ties media-session access to notification access. Of the notifications themselves only the route
 * shown by Google Maps or Waze is read; every other app is ignored, and nothing is stored or sent.
 */
public class MediaAccess extends NotificationListenerService {
    private static final String TAG = "MyDashAuto";
    private static final int ID = 7;
    private static final String CHANNEL = "open";
    private static final String QUIET = "return";
    private static volatile MediaAccess instance;
    private static volatile boolean ended;

    private final Handler main = new Handler(Looper.getMainLooper());
    private LiveData<Integer> connection;
    private boolean inCar;
    private String routeKey;

    private final Observer<Integer> connected = type -> {
        inCar = type == CarConnection.CONNECTION_TYPE_PROJECTION;
        if (inCar) {
            main.postDelayed(() -> invite(false), 2_500);
        } else {
            Trip.end();
            cancelInvite();
        }
    };

    /** The panel left the screen: leave a way back that does not depend on the car listing the app. */
    public static void panelHidden() {
        MediaAccess m = instance;
        if (m != null) m.main.postDelayed(() -> m.invite(true), 1_500);
    }

    public static void panelShown() {
        MediaAccess m = instance;
        if (m != null) m.cancelInvite();
    }

    public static void newRoute() { ended = false; }

    public static void endRoute(String app) {
        MediaAccess m = instance;
        if (m != null) m.pressEnd(app);
    }

    /** Presses the map app's own button: "leave navigation" in Maps, "switch off" in Waze, which has nothing milder. */
    private void pressEnd(String app) {
        PendingIntent button = null;
        for (StatusBarNotification s : active()) {
            Notification n = s.getNotification();
            if (button != null || !s.getPackageName().equals(app) || n.actions == null || n.actions.length == 0) continue;
            boolean holds = app.equals(Navigator.App.WAZE.pkg) ? (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0 : Route.read(this, app, n) != null;
            if (holds) button = n.actions[0].actionIntent;
        }
        ended = routeKey != null; // whatever is still announced belongs to the route just ended
        Route.setCurrent(null);
        try {
            if (button != null) button.send();
        } catch (PendingIntent.CanceledException e) {
            Log.w(TAG, "end route", e);
        }
        Log.i(TAG, "end route in " + app + ": " + (button != null));
    }

    private StatusBarNotification[] active() {
        try {
            StatusBarNotification[] all = getActiveNotifications();
            return all == null ? new StatusBarNotification[0] : all;
        } catch (RuntimeException e) { // not connected at this moment
            return new StatusBarNotification[0];
        }
    }

    @Override public void onListenerConnected() {
        instance = this;
        for (StatusBarNotification n : active()) onNotificationPosted(n);
        if (connection == null) {
            connection = new CarConnection(this).getType();
            connection.observeForever(connected);
        }
    }

    @Override public void onListenerDisconnected() { stopWatching(); }

    @Override public void onDestroy() {
        stopWatching();
        super.onDestroy();
    }

    private void stopWatching() {
        instance = null;
        if (connection != null) connection.removeObserver(connected);
        connection = null;
        Route.setCurrent(null);
    }

    @Override public void onNotificationPosted(StatusBarNotification n) {
        if (ended || !Route.APPS.contains(n.getPackageName())) return;
        Route route = Route.read(this, n.getPackageName(), n.getNotification());
        if (route == null) return;
        Route.setCurrent(route);
        routeKey = n.getKey();
    }

    @Override public void onNotificationRemoved(StatusBarNotification n) {
        if (!n.getKey().equals(routeKey)) return;
        Route.setCurrent(null);
        routeKey = null;
        ended = false;
    }

    /** When Waze or Maps was used last, Android Auto opens that instead; the banner brings the panel up with one tap. */
    private void invite(boolean quiet) {
        if (!inCar || DashSession.visible) return;
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.deleteNotificationChannel("back"); // used by early versions
        manager.createNotificationChannel(new NotificationChannel(CHANNEL, "Abrir no carro", NotificationManager.IMPORTANCE_HIGH));
        // Quiet: no banner over the map, it just waits in the car's notification list as a way back.
        int importance = quiet ? NotificationManager.IMPORTANCE_DEFAULT : NotificationManager.IMPORTANCE_HIGH;
        if (quiet) {
            NotificationChannel channel = new NotificationChannel(QUIET, "Voltar ao painel", importance);
            channel.setSound(null, null);
            manager.createNotificationChannel(channel);
        }
        if (!manager.areNotificationsEnabled()) {
            Log.i(TAG, "notifications are off, no invite");
            return;
        }
        PendingIntent open = CarPendingIntent.getCarApp(this, 1, new Intent(Intent.ACTION_VIEW).setComponent(new ComponentName(this, DashCarService.class)), PendingIntent.FLAG_UPDATE_CURRENT);
        String title = "MyDashAuto", text = "Toque para abrir o painel";
        manager.notify(ID, new NotificationCompat.Builder(this, quiet ? QUIET : CHANNEL)
            .setSmallIcon(R.drawable.ic_car).setContentTitle(title).setContentText(text)
            .setAutoCancel(!quiet).setOnlyAlertOnce(quiet)
            .extend(new CarAppExtender.Builder().setContentTitle(title).setContentText(text).setContentIntent(open).setImportance(importance).build())
            .build());
    }

    private void cancelInvite() {
        main.removeCallbacksAndMessages(null);
        getSystemService(NotificationManager.class).cancel(ID);
    }
}
