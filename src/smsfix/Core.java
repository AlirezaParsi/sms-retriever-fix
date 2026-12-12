package smsfix;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

final class Core {
    static final String TAG = Main.TAG;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("smsfix", Context.MODE_PRIVATE); }

    static boolean enabled(Context c) { return prefs(c).getBoolean("enabled", true); }

    static boolean onlyWhenFailing(Context c) { return prefs(c).getBoolean("only_failing", false); }

    static final String PROC = "smsretrieverfix";

    static void startWatcher(Context c) throws Exception {
        String apk = c.getApplicationInfo().sourceDir;

        su("kill $(pidof " + PROC + ") 2>/dev/null; setsid nohup nsenter -t 1 -m -- app_process -cp '" + apk + "' / --nice-name=" + PROC + " smsfix.Main watch"
                + (onlyWhenFailing(c) ? " strict" : "") + " </dev/null >/dev/null 2>&1 &");
    }

    static void stopWatcher() throws Exception { su("kill $(pidof " + PROC + ") 2>/dev/null"); }

    static boolean watcherRunning() throws Exception { return !su("pidof " + PROC).trim().isEmpty(); }

    static String delivered() throws Exception {
        StringBuilder sb = new StringBuilder();
        String[] lines = su("logcat -d -v time -s " + TAG + ":I").split("\n");
        for (int i = lines.length - 1; i >= 0 && sb.length() < 2000; i--)
            if (lines[i].contains("delivered to ")) {
                String l = lines[i];
                sb.append(l.length() > 18 ? l.substring(0, 18) : l).append("  ").append(l.substring(l.indexOf("delivered to ") + 13)).append('\n');
            }
        return sb.toString().trim();
    }

    static boolean gmsFailedRecently() throws Exception {
        long now = System.currentTimeMillis();
        for (String line : su("logcat -d -v epoch -s SmsRetriever:E").split("\n")) {
            if (!line.contains("NameNotFoundException")) continue;
            try {
                if (now - (long) (Double.parseDouble(line.trim().split("\\s+", 2)[0]) * 1000) < Main.WINDOW_MS) return true;
            } catch (NumberFormatException ignored) {}
        }
        return false;
    }

    static void send(Context c, String pkg, String body) throws Exception {
        File f = new File(c.getCacheDir(), "sms");
        try (OutputStream o = new FileOutputStream(f)) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
        try {
            String apk = c.getApplicationInfo().sourceDir;
            su("app_process -cp '" + apk + "' / smsfix.Main send '" + pkg + "' '" + f.getAbsolutePath() + "'");
        } finally {
            f.delete();
        }
    }

    static String su(String cmd) throws Exception { return Main.run("su", "-c", cmd); }
}
