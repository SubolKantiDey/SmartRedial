package com.smartclinic.redial;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Person;
import android.content.Intent;
import android.os.Build;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.InCallService;
import java.util.HashMap;
import java.util.Map;

public class ClinicCallService extends InCallService {
    static ClinicCallService current;
    final Map<Call, Call.Callback> callbacks = new HashMap<>();
    private static final int NOTICE = 4401;
    @Override public void onCreate() {
        super.onCreate(); current = this; Session.I.init(this);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("incoming", "Incoming calls", NotificationManager.IMPORTANCE_HIGH));
        nm.createNotificationChannel(new NotificationChannel("ongoing", "Ongoing calls", NotificationManager.IMPORTANCE_LOW));
    }
    @Override public void onCallAdded(Call c) {
        super.onCallAdded(c);
        Call.Callback cb = new Call.Callback() {
            @Override public void onStateChanged(Call call, int state) {
                Session.I.changed(call); updateNotification();
            }
            @Override public void onDetailsChanged(Call call, Call.Details details) {
                Session.I.changed(call); updateNotification();
            }
        };
        callbacks.put(c, cb); c.registerCallback(cb);
        Session.I.added(c); updateNotification();
    }
    @Override public void onCallRemoved(Call c) {
        Call.Callback cb = callbacks.remove(c);
        if (cb != null) c.unregisterCallback(cb);
        Session.I.removed(c); updateNotification(); super.onCallRemoved(c);
    }
    @Override public void onCallAudioStateChanged(CallAudioState state) { Session.I.refresh(); }
    static String number(Call call) {
        return call.getDetails().getHandle() == null ? "Unknown number" :
                call.getDetails().getHandle().getSchemeSpecificPart();
    }
    void updateNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        Call chosen = null;
        for (Call c : Session.I.calls) {
            if (c.getState() == Call.STATE_RINGING) { chosen = c; break; }
            if (c.getState() != Call.STATE_DISCONNECTED) chosen = c;
        }
        if (chosen == null) { nm.cancel(NOTICE); return; }
        boolean incoming = chosen.getState() == Call.STATE_RINGING;
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent ui = PendingIntent.getActivity(this, 10, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, incoming ? "incoming" : "ongoing")
                .setSmallIcon(com.smartclinic.redial.R.drawable.ic_phone)
                .setContentTitle(incoming ? "Incoming call" : "Phone call")
                .setContentText((incoming ? "Tap to answer or decline • " : "Tap for call controls • ") + number(chosen))
                .setContentIntent(ui).setOngoing(true).setCategory(Notification.CATEGORY_CALL)
                .setVisibility(Notification.VISIBILITY_PRIVATE);
        if (incoming) b.setFullScreenIntent(ui, true);
        try { nm.notify(NOTICE, b.build()); } catch (SecurityException ignored) {}
    }
    @Override public void onDestroy() {
        for (Map.Entry<Call, Call.Callback> e : callbacks.entrySet()) e.getKey().unregisterCallback(e.getValue());
        boolean lostCall = !callbacks.isEmpty();
        callbacks.clear(); Session.I.calls.clear();
        // Telecom may unbind this service between attempts; the foreground activity owns the retry timer.
        if (Session.I.running && lostCall) Session.I.stop("Phone service ended unexpectedly. Auto-retry stopped.");
        Session.I.tracked = null; current = null;
        getSystemService(NotificationManager.class).cancel(NOTICE); super.onDestroy();
    }
}
