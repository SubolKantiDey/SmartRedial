package com.smartclinic.redial;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.telecom.Call;
import android.telecom.CallAudioState;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int INK=0xff14352f, TEAL=0xff087e75, BG=0xfff3f7f6, MUTED=0xff537068, RED=0xffa63132;
    private final Session s = Session.I;
    private EditText number, maxAttempts, retryDelay;
    private TextView roleText, status, metrics, history;
    private Button setup, start, stop, manual, notifications;
    private LinearLayout callPanel;
    private final Runnable tick = new Runnable() {
        @Override public void run() { updateStatus(); s.handler.postDelayed(this, 500); }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state); s.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(build());
        number.setText(getPreferences(MODE_PRIVATE).getString("number", ""));
        maxAttempts.setText(getPreferences(MODE_PRIVATE).getString("attempts", "10"));
        retryDelay.setText(getPreferences(MODE_PRIVATE).getString("delay", "0"));
        handleIntent(getIntent());
    }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); handleIntent(intent); }
    private void handleIntent(Intent i) {
        if (Intent.ACTION_DIAL.equals(i.getAction()) && i.getData() != null && !s.running)
            number.setText(i.getData().getSchemeSpecificPart());
    }
    @Override protected void onStart() {
        super.onStart(); s.visible=true; s.listener=this::render;
        render(); s.handler.removeCallbacks(tick); s.handler.post(tick);
    }
    @Override protected void onResume() { super.onResume(); render(); }
    @Override protected void onStop() {
        s.listener=null; s.handler.removeCallbacks(tick);
        s.background();
        super.onStop();
    }
    @Override public void onBackPressed() {
        if (s.running) {
            new AlertDialog.Builder(this).setTitle("Stop automatic retries?")
                .setMessage("An ongoing call will stay connected.")
                .setNegativeButton("Stay", null)
                .setPositiveButton("Stop and leave", (d,w)->{s.stop("Stopped by user. Call preserved."); finish();}).show();
        } else super.onBackPressed();
    }
    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private void gap(LinearLayout l, int height) { View v=new View(this); l.addView(v,new LinearLayout.LayoutParams(1,dp(height))); }
    private TextView text(String value, int sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout l=column(); l.setPadding(dp(18),dp(16),dp(18),dp(16)); l.setBackground(bg(Color.WHITE,20));
        parent.addView(l,new LinearLayout.LayoutParams(-1,-2)); gap(parent,12); return l;
    }
    private Button button(String title, int color, Runnable action) {
        Button b = new Button(this); b.setText(title); b.setTextColor(Color.WHITE); b.setAllCaps(false);
        b.setTextSize(15); b.setGravity(Gravity.CENTER); b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48));
        b.setPadding(dp(8),dp(8),dp(8),dp(8)); b.setBackgroundTintList(ColorStateList.valueOf(color));
        b.setOnClickListener(v->action.run()); return b;
    }
    private void two(LinearLayout parent, Button a, Button b) {
        LinearLayout r=row(); r.addView(a,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1); p.setMarginStart(dp(8));
        r.addView(b,p); parent.addView(r);
    }
    private EditText field(String hint, int kind) {
        EditText x=new EditText(this); x.setSingleLine(); x.setHint(hint); x.setInputType(kind);
        x.setTextColor(INK); x.setHintTextColor(MUTED); x.setTextSize(18); x.setPadding(dp(12),dp(10),dp(12),dp(10)); x.setBackground(bg(BG,12)); return x;
    }
    private View build() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root=column(); scroll.addView(root); root.setPadding(dp(18),dp(18),dp(18),dp(24));
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
                root.setPadding(dp(18)+bars.left,dp(18)+bars.top,dp(18)+bars.right,dp(24)+bars.bottom);
            }
            return insets;
        });
        root.addView(text("Smart Redial",30,TEAL,true));
        gap(root,4); root.addView(text("Retry only confirmed busy calls.",15,MUTED,false)); gap(root,18);
        LinearLayout c=card(root);
        roleText=text("Phone setup required",15,INK,true); c.addView(roleText); gap(c,6);
        setup=button("Set as default phone app",TEAL,this::requestSetup); c.addView(setup);
        notifications=button("Enable call notifications",MUTED,this::requestNotifications); c.addView(notifications);
        callPanel=column(); root.addView(callPanel);
        c=card(root); c.addView(text("Phone number",18,INK,true)); gap(c,8);
        number=field("Enter phone number",InputType.TYPE_CLASS_PHONE); c.addView(number);
        gap(c,14);
        LinearLayout r=row(), left=column(), right=column();
        left.addView(text("Max attempts",14,MUTED,true)); gap(left,6);
        maxAttempts=field("1–100",InputType.TYPE_CLASS_NUMBER); left.addView(maxAttempts);
        right.addView(text("Retry delay (seconds)",14,MUTED,true)); gap(right,6);
        retryDelay=field("0–120",InputType.TYPE_CLASS_NUMBER); right.addView(retryDelay);
        r.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(0,-2,1); rp.setMarginStart(dp(12)); r.addView(right,rp); c.addView(r);
        gap(c,10);
        manual=button("Call once",MUTED,()->{ if (ready()) {save(); s.manual(number.getText().toString());} });
        start=button("Start smart redial",TEAL,this::confirmStart); two(c,manual,start);
        stop=button("Stop retries",RED,()->s.stop("Stopped by user. Call preserved.")); c.addView(stop);
        gap(c,5); c.addView(text("Keep this screen open. One call at a time; 20-minute session limit.",13,MUTED,false));
        c=card(root); c.addView(text("Session status",18,INK,true)); gap(c,10);
        metrics=text("0 attempts",26,TEAL,true); c.addView(metrics);
        gap(c,6); status=text("Ready",16,INK,false); c.addView(status);
        gap(c,10); c.addView(text("A ringing or connected call is never automatically disconnected.",13,MUTED,false));
        c=card(root); c.addView(text("Session activity",18,INK,true)); gap(c,10);
        history=text("No attempts yet.",14,MUTED,false); c.addView(history);
        gap(root,8);
        TextView credit=text("Made by Subol Kanti Dey",14,INK,true);
        credit.setGravity(Gravity.CENTER);
        root.addView(credit);
        gap(root,4);
        TextView email=text("subolkantidey@gmail.com",13,MUTED,false);
        email.setGravity(Gravity.CENTER);
        email.setTextIsSelectable(true);
        root.addView(email);
        gap(root,8);
        return scroll;
    }
    private boolean hasPhone() { return checkSelfPermission(Manifest.permission.CALL_PHONE)==PackageManager.PERMISSION_GRANTED && checkSelfPermission(Manifest.permission.READ_PHONE_STATE)==PackageManager.PERMISSION_GRANTED; }
    private boolean ready() {
        if (!s.roleHeld() || !hasPhone()) {requestSetup(); return false;} return true;
    }
    private void requestSetup() {
        RoleManager rm=getSystemService(RoleManager.class);
        if (!rm.isRoleAvailable(RoleManager.ROLE_DIALER)) {s.note("Default phone role unavailable on this device.");return;}
        if(!s.roleHeld()) {startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER),1);}
        else if(!hasPhone()) requestPermissions(new String[]{Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE},2);
        else requestNotifications();
    }
    private void requestNotifications() {
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},3);
        else if (Build.VERSION.SDK_INT>=34 && !getSystemService(NotificationManager.class).canUseFullScreenIntent()) {
            try { startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,Uri.parse("package:"+getPackageName()))); }
            catch(RuntimeException e){ s.note("Check alert permissions in Android settings."); }
        } else if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        } else Toast.makeText(this,"Call notifications enabled",Toast.LENGTH_SHORT).show();
    }
    @Override protected void onActivityResult(int req,int result,Intent data) {
        super.onActivityResult(req,result,data);
        if(req==1 && s.roleHeld() && !hasPhone()) requestPermissions(new String[]{Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE},2);
        render();
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g) { super.onRequestPermissionsResult(r,p,g); render(); }
    private void save() {
        getPreferences(MODE_PRIVATE).edit().putString("number",number.getText().toString())
                .putString("attempts",maxAttempts.getText().toString())
                .putString("delay",retryDelay.getText().toString()).apply();
    }
    private void confirmStart() {
        if(!ready())return;
        final int count,seconds;
        try {count=Integer.parseInt(maxAttempts.getText().toString()); seconds=Integer.parseInt(retryDelay.getText().toString());}
        catch(NumberFormatException e){s.note("Enter valid numeric settings.");return;}
        String n=Session.clean(number.getText().toString());
        if(!s.safeNumber(n)||!RetryPolicy.validConfig(count,seconds)){s.note("Enter a phone number (5–15 digits), 1–100 attempts, 0–120 seconds.");return;}
        new AlertDialog.Builder(this).setTitle("Start automatic calls?")
            .setMessage("Call "+n+" up to "+count+" times, "+seconds+" second retry delay, only after a confirmed busy result. Carrier charges may apply. Respect the recipient’s calling policy and avoid unwanted repeated calls.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Start",(d,w)->{save();s.start(n,count,seconds);}).show();
    }
    private void updateStatus() {
        if(status==null)return;
        metrics.setText(s.limit==0?"0 attempts":s.attempts+" / "+s.limit+" attempts");
        long remaining=Math.max(0,(s.nextAt-SystemClock.elapsedRealtime()+999)/1000);
        status.setText(s.status+(s.nextAt>0 && remaining>0?" in "+remaining+"s":""));
    }
    private void render() {
        if(status==null||isFinishing())return;
        boolean ok=s.roleHeld()&&hasPhone();
        roleText.setText(ok?"Default phone app • Ready":"Default phone app / call permission required");
        setup.setVisibility(ok?View.GONE:View.VISIBLE);
        boolean callAlert=getSystemService(NotificationManager.class).areNotificationsEnabled()
                && (Build.VERSION.SDK_INT<34 || getSystemService(NotificationManager.class).canUseFullScreenIntent());
        notifications.setVisibility(callAlert?View.GONE:View.VISIBLE);
        start.setEnabled(ok&&!s.running&&s.calls.isEmpty()); manual.setEnabled(ok&&!s.running&&s.calls.isEmpty());
        stop.setEnabled(s.running); number.setEnabled(!s.running); maxAttempts.setEnabled(!s.running); retryDelay.setEnabled(!s.running);
        updateStatus(); history.setText(s.log.isEmpty()?"No attempts yet.":String.join("\n\n",s.log));
        callPanel.removeAllViews();
        for(Call c:new ArrayList<>(s.calls)) addCall(c);
    }
    private String stateName(int state) {
        switch(state) {
            case Call.STATE_RINGING:return "Incoming call";
            case Call.STATE_ACTIVE:return "Connected";
            case Call.STATE_HOLDING:return "On hold";
            case Call.STATE_SELECT_PHONE_ACCOUNT:return "Select SIM";
            case Call.STATE_DISCONNECTED:return "Disconnected";
            case Call.STATE_DISCONNECTING:return "Ending call";
            default:return "Calling / ringing / waiting";
        }
    }
    private void addCall(Call call) {
        int state=call.getState();
        LinearLayout c=card(callPanel); c.addView(text(stateName(state),20,TEAL,true));
        gap(c,4); c.addView(text(ClinicCallService.number(call),22,INK,true)); gap(c,8);
        if(state==Call.STATE_RINGING) {
            two(c,button("Answer",TEAL,()->call.answer(0)),button("Decline",RED,()->call.reject(false,null)));return;
        }
        if(state==Call.STATE_DISCONNECTED)return;
        if(state==Call.STATE_SELECT_PHONE_ACCOUNT) {
            Button sim=button("Choose SIM",TEAL,()->chooseSim(call));c.addView(sim);
        }
        if(state==Call.STATE_ACTIVE||state==Call.STATE_HOLDING) {
            ClinicCallService service=ClinicCallService.current;
            if(service!=null&&service.getCallAudioState()!=null) {
                CallAudioState a=service.getCallAudioState();
                two(c,button(a.isMuted()?"Unmute":"Mute",MUTED,()->service.setMuted(!a.isMuted())),
                    button(a.getRoute()==CallAudioState.ROUTE_SPEAKER?"Earpiece":"Speaker",MUTED,()->service.setAudioRoute(
                        a.getRoute()==CallAudioState.ROUTE_SPEAKER?CallAudioState.ROUTE_WIRED_OR_EARPIECE:CallAudioState.ROUTE_SPEAKER)));
            }
            if(call.getDetails().can(Call.Details.CAPABILITY_HOLD))
                c.addView(button(state==Call.STATE_HOLDING?"Resume call":"Hold call",MUTED,()->{
                    if(call.getState()==Call.STATE_HOLDING)call.unhold();else call.hold();
                }));
            c.addView(button("Keypad / IVR",TEAL,()->dtmf(call)));
        }
        c.addView(button("End call",RED,()->{if(s.running)s.stop("Manually ended. No automatic retry.");call.disconnect();}));
    }
    @android.annotation.SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private void chooseSim(Call call) {
        try {
            TelecomManager tm=s.telecom();
            if(!hasPhone()){s.note("Phone permissions are required for SIM selection.");return;}
            List<PhoneAccountHandle> list=tm.getCallCapablePhoneAccounts();
            if(list.isEmpty()){s.note("No available SIM. Set a preferred calling SIM in Android settings.");return;}
            String[] labels=new String[list.size()];
            for(int i=0;i<list.size();i++){PhoneAccount pa=tm.getPhoneAccount(list.get(i));labels[i]=pa==null?"SIM "+(i+1):String.valueOf(pa.getLabel());}
            new AlertDialog.Builder(this).setTitle("Choose calling SIM").setItems(labels,(d,w)->call.phoneAccountSelected(list.get(w),false)).show();
        }catch(RuntimeException e){s.note("SIM selection unavailable. Set a preferred calling SIM in Android settings.");}
    }
    private void dtmf(Call call) {
        LinearLayout keypad=column(); keypad.setPadding(dp(16),dp(8),dp(16),dp(8));
        for(String line:new String[]{"123","456","789","*0#"}) {
            LinearLayout r=row();
            for(char digit:line.toCharArray()) {
                Button b=button(String.valueOf(digit),TEAL,()->{});
                b.setOnTouchListener((v,event)->{
                    if(event.getAction()==MotionEvent.ACTION_DOWN){call.playDtmfTone(digit);return true;}
                    if(event.getAction()==MotionEvent.ACTION_UP||event.getAction()==MotionEvent.ACTION_CANCEL){call.stopDtmfTone();v.performClick();return true;}
                    return true;
                });
                r.addView(b,new LinearLayout.LayoutParams(0,-2,1));
            }
            keypad.addView(r);
        }
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Call keypad").setView(keypad).setPositiveButton("Close",null).create();
        dialog.setOnDismissListener(d->call.stopDtmfTone());dialog.show();
    }
}
