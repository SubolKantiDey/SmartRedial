package com.smartclinic.redial;

import android.app.role.RoleManager;
import android.Manifest;
import android.content.pm.PackageManager;
import android.annotation.SuppressLint;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telecom.Call;
import android.telecom.DisconnectCause;
import android.telecom.TelecomManager;
import android.telephony.TelephonyManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** All session and call callbacks run on the main thread. No session survives process death. */
final class Session {
    static final Session I = new Session();
    static final String TOKEN_KEY = "com.smartclinic.redial.ATTEMPT_TOKEN";
    final Handler handler = new Handler(Looper.getMainLooper());
    final List<Call> calls = new ArrayList<>();
    final List<String> log = new ArrayList<>();
    Context context;
    Runnable listener;
    boolean visible, running, awaiting;
    int attempts, limit, delay;
    long started, nextAt, releaseDeadline;
    String target = "", status = "Ready to call", token = "";
    Call tracked;
    boolean connected;
    final Runnable retry = this::placeAttempt;
    final Runnable setupTimeout = () -> {
        if (awaiting && tracked == null) stop("Call setup not confirmed. No automatic retry.");
    };

    void init(Context c) { context = c.getApplicationContext(); }
    void refresh() { if (listener != null) listener.run(); }
    void note(String s) {
        status = s;
        log.add(0, android.text.format.DateFormat.format("HH:mm:ss", System.currentTimeMillis()) + "  " + s);
        while (log.size() > 220) log.remove(log.size()-1);
        refresh();
    }
    boolean roleHeld() {
        RoleManager rm = context.getSystemService(RoleManager.class);
        return rm != null && rm.isRoleHeld(RoleManager.ROLE_DIALER);
    }
    TelecomManager telecom() { return context.getSystemService(TelecomManager.class); }
    boolean phoneGranted() {
        return context.checkSelfPermission(Manifest.permission.CALL_PHONE)==PackageManager.PERMISSION_GRANTED
            && context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==PackageManager.PERMISSION_GRANTED;
    }
    @SuppressLint("MissingPermission")
    boolean busyDevice() {
        if (!phoneGranted() || !calls.isEmpty()) return true;
        try { return telecom().isInCall(); } catch (RuntimeException e) { return true; }
    }
    static String clean(String raw) { return raw.replaceAll("[\\s().-]", ""); }
    @SuppressLint("MissingPermission")
    boolean safeNumber(String n) {
        if (!phoneGranted() || !n.matches("\\+?[0-9]{5,15}")) return false;
        try {
            return !context.getSystemService(TelephonyManager.class).isEmergencyNumber(n);
        } catch (RuntimeException e) { return false; }
    }
    void start(String raw, int count, int seconds) {
        if (running || busyDevice()) { note("Another call or session is active."); return; }
        String n = clean(raw);
        if (!roleHeld() || !visible || !safeNumber(n) || !RetryPolicy.validConfig(count, seconds)) {
            note("Check dialer setup, phone number and retry settings."); return;
        }
        target = n; attempts = 0; limit = count; delay = seconds;
        started = SystemClock.elapsedRealtime(); releaseDeadline = 0; running = true;
        log.clear(); placeAttempt();
    }
    @SuppressLint("MissingPermission")
    void placeAttempt() {
        nextAt = 0;
        if (!running) return;
        if (!visible || !roleHeld() || !phoneGranted() || attempts >= limit
                || SystemClock.elapsedRealtime() - started >= RetryPolicy.MAX_SESSION_MS) {
            stop("Session ended. No further calls."); return;
        }
        // No intentional delay at 0 seconds. Still wait for Telecom to finish
        // releasing the previous confirmed-busy call, never overlap calls.
        if (busyDevice()) {
            if (attempts > 0 && calls.isEmpty()
                    && SystemClock.elapsedRealtime() < releaseDeadline) {
                status = "Waiting for Android to release the previous call";
                refresh();
                handler.postDelayed(retry, 100);
            } else stop("Phone line not released or another call is active. No retry.");
            return;
        }
        releaseDeadline = 0;
        attempts++; awaiting = true; tracked = null; connected = false;
        token = UUID.randomUUID().toString();
        Bundle extras = new Bundle();
        Bundle outgoing = new Bundle();
        outgoing.putString(TOKEN_KEY, token);
        extras.putBundle(TelecomManager.EXTRA_OUTGOING_CALL_EXTRAS, outgoing);
        note("Calling — attempt " + attempts + " of " + limit);
        try {
            telecom().placeCall(Uri.fromParts("tel", target, null), extras);
            handler.postDelayed(setupTimeout, 45_000);
        } catch (RuntimeException e) {
            stop("Unable to place call. Check permissions and SIM.");
        }
    }
    @SuppressLint("MissingPermission")
    void manual(String raw) {
        if (running || busyDevice()) { note("Stop the retry session or finish the call first."); return; }
        String n = clean(raw);
        if (!n.matches("\\+?[0-9]{2,15}") || !roleHeld()) { note("Check number and default phone setup."); return; }
        try { telecom().placeCall(Uri.fromParts("tel", n, null), new Bundle()); }
        catch (RuntimeException e) { note("Unable to place call. Check phone permission."); }
    }
    void added(Call c) {
        calls.add(c);
        if (running) {
            Call.Details d = c.getDetails();
            Uri handle = d.getHandle();
            Bundle extras = d.getIntentExtras();
            String received = extras == null ? null : extras.getString(TOKEN_KEY);
            if (awaiting && tracked == null && d.getCallDirection() == Call.Details.DIRECTION_OUTGOING
                    && handle != null && target.equals(clean(handle.getSchemeSpecificPart()))
                    && (received == null || token.equals(received))) {
                tracked = c; awaiting = false; handler.removeCallbacks(setupTimeout);
                changed(c);
            } else { stop("Another or unverified call appeared. Auto-retry stopped."); }
        }
        refresh();
    }
    void changed(Call c) {
        if (c == tracked) {
            int s = c.getState();
            if (s == Call.STATE_ACTIVE || s == Call.STATE_HOLDING) {
                connected = true;
                if (running) stop("Connected / on hold — auto-retry stopped. Call preserved.");
            } else if (running && (s == Call.STATE_DIALING || s == Call.STATE_CONNECTING)) {
                status = "Calling / ringing / waiting — keeping call open";
            } else if (running && s == Call.STATE_SELECT_PHONE_ACCOUNT) {
                status = "Select a SIM to continue";
            }
        }
        refresh();
    }
    void removed(Call c) {
        calls.remove(c);
        if (c != tracked) { refresh(); return; }
        tracked = null; awaiting = false;
        DisconnectCause dc = c.getDetails().getDisconnectCause();
        int cause = dc == null ? DisconnectCause.UNKNOWN : dc.getCode();
        RetryPolicy.Result result = connected ? RetryPolicy.Result.CONNECTED :
                cause == DisconnectCause.BUSY ? RetryPolicy.Result.BUSY : RetryPolicy.Result.OTHER;
        if (!running) { refresh(); return; }
        if (RetryPolicy.canRetry(result, running, visible, attempts, limit,
                SystemClock.elapsedRealtime()-started, delay*1000L) && calls.isEmpty()) {
            nextAt = SystemClock.elapsedRealtime() + delay*1000L;
            releaseDeadline = nextAt + 2000L;
            note(delay == 0 ? "Busy confirmed — retrying immediately" : "Busy confirmed — next attempt scheduled");
            handler.postDelayed(retry, delay*1000L);
        } else {
            stop(result == RetryPolicy.Result.BUSY ? "Busy — retry limit or session deadline reached."
                : "Call ended without a confirmed busy result. No retry.");
        }
    }
    void stop(String why) {
        running = false; awaiting = false; nextAt = 0; releaseDeadline = 0;
        handler.removeCallbacks(retry); handler.removeCallbacks(setupTimeout);
        note(why);
    }
    void background() {
        visible = false;
        if (running) stop("Auto-retry stopped because the app left the foreground. Call preserved.");
    }
}
