package smsfix;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

public final class MainActivity extends Activity {
    TextView status, log;
    final Handler ui = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = dp(20);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad, pad, pad);

        col.addView(text("SMS Retriever Fix", 22));
        col.addView(text("by AlirezaParsi", 13));
        col.addView(text("Brings back one-tap SMS code autofill on ROMs where Play Services fails to hand the code to the "
                + "app. Each new SMS is checked for an installed app's SMS Retriever code; a match goes to that app only. "
                + "Nothing is stored or sent anywhere.", 14));

        Switch on = new Switch(this);
        on.setText("Enabled");
        on.setChecked(Core.enabled(this));
        on.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(android.widget.CompoundButton v, boolean c) { Core.prefs(MainActivity.this).edit().putBoolean("enabled", c).commit(); apply(); } });
        col.addView(on, row());

        Switch only = new Switch(this);
        only.setText("Only when Play Services logs a failure (strict; some ROMs log nothing)");
        only.setChecked(Core.onlyWhenFailing(this));
        only.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() { public void onCheckedChanged(android.widget.CompoundButton v, boolean c) { Core.prefs(MainActivity.this).edit().putBoolean("only_failing", c).commit(); apply(); } });
        col.addView(only, row());

        status = text("Checking…", 14);
        col.addView(status, row());
        Button refresh = new Button(this);
        refresh.setText("Check again");
        refresh.setOnClickListener(new android.view.View.OnClickListener() { public void onClick(android.view.View v) { check(); } });
        col.addView(refresh, row());

        col.addView(text("Delivered", 18), row());
        log = text("", 14);
        col.addView(log);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(sv);
    }

    void apply() {
        new Thread(new Runnable() { public void run() {
            try { if (Core.enabled(MainActivity.this)) Core.startWatcher(MainActivity.this); else Core.stopWatcher(); }
            catch (Throwable ignored) {}
            ui.post(new Runnable() { public void run() { check(); } });
        } }).start();
    }

    @Override protected void onResume() {
        super.onResume();

        new Thread(new Runnable() { public void run() {
            try { if (Core.enabled(MainActivity.this) && !Core.watcherRunning()) Core.startWatcher(MainActivity.this); } catch (Throwable ignored) {}
            ui.post(new Runnable() { public void run() { check(); } });
        } }).start();
    }

    void check() {
        status.setText("Checking…");
        new Thread(new Runnable() { public void run() {
            String root, gms;
            try { root = Core.su("id").contains("uid=0") ? "Root: granted" : null; }
            catch (Throwable t) { root = null; }

            if (root == null) root = "Root: not granted. Allow SMS Retriever Fix in your root manager (KernelSU: Superuser list), then tap Check again";
            try { gms = Core.gmsFailedRecently() ? "Play Services: failing in the last 5 minutes, codes will be delivered"
                    : "Play Services: no failure seen in the last 5 minutes"; }
            catch (Throwable t) { gms = "Play Services: unknown until root is allowed"; }
            String watch;
            try { watch = Core.watcherRunning() ? "Watcher: running" : (Core.enabled(MainActivity.this) ? "Watcher: not running, needs root" : "Watcher: off"); }
            catch (Throwable t) { watch = "Watcher: unknown until root is allowed"; }
            String d;
            try { d = Core.delivered(); } catch (Throwable t) { d = ""; }
            String s = root + "\n" + watch + "\n" + gms;
            String dl = d.isEmpty() ? "Nothing yet." : d;
            ui.post(new Runnable() { public void run() { status.setText(s); log.setText(dl); } });
        } }).start();
    }

    TextView text(String s, int sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setPadding(0, dp(4), 0, dp(4));
        return t;
    }

    LinearLayout.LayoutParams row() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(12);
        return p;
    }

    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
