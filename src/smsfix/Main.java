package smsfix;

import android.content.Intent;
import android.os.Bundle;
import android.os.FileObserver;
import android.util.Base64;
import android.util.Log;
import com.google.android.gms.common.api.Status;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Main {
    static final String TAG = "SmsFix";
    static final String ACTION = "com.google.android.gms.auth.api.phone.SMS_RETRIEVED";

    static final String[] DB_DIRS = {"/data/user_de/0/com.android.providers.telephony/databases",
            "/data/data/com.android.providers.telephony/databases"};

    static final long WINDOW_MS = 5 * 60 * 1000;

    static long lastDate;
    static final Object wake = new Object();

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("send")) {
            send(args[1], new String(Files.readAllBytes(Paths.get(args[2])), StandardCharsets.UTF_8));
            System.out.println("sent to " + args[1]);
            return;
        }
        if (args.length > 0 && args[0].equals("hashes")) {
            for (Map.Entry<String, Set<String>> e : hashes(args.length > 1 ? args[1] : null).entrySet())
                for (String h : e.getValue()) System.out.println(h + " " + e.getKey());
            return;
        }

        watch(args.length > 1 && args[0].equals("watch") && args[1].equals("strict"));
    }

    static boolean strict;

    static final java.util.List<FileObserver> keep = new java.util.ArrayList<>();

    static void watch(boolean onlyWhenFailing) throws Exception {
        strict = onlyWhenFailing;
        lastDate = newestDate();
        Log.i(TAG, "watching" + (strict ? ", only when Play Services fails" : ""));

        for (String dir : DB_DIRS) {
            Log.i(TAG, dir + (new File(dir, "mmssms.db").exists() ? ": sms database here" : ": no sms database"));
            if (!new File(dir, "mmssms.db").exists()) continue;
            FileObserver fo = new FileObserver(new File(dir), FileObserver.MODIFY | FileObserver.CLOSE_WRITE) {
                @Override public void onEvent(int event, String path) {
                    if (path != null && path.startsWith("mmssms.db")) synchronized (wake) { wake.notifyAll(); }
                }
            };
            fo.startWatching();
            keep.add(fo);
        }
        if (keep.isEmpty()) Log.w(TAG, "no sms database found: started outside the system's mount namespace?");
        while (true) {
            synchronized (wake) { wake.wait(); }
            Thread.sleep(700);
            try { check(); } catch (Throwable t) { Log.w(TAG, "check failed: " + t); }
        }
    }

    static void check() throws Exception {
        String out = run("content", "query", "--uri", "content://sms/inbox", "--projection", "date:body",
                "--where", "date>" + lastDate, "--sort", "date ASC");
        Matcher m = Pattern.compile("(?s)Row: \\d+ date=(\\d+), body=(.*?)(?=\\nRow: \\d+ date=|\\n?\\z)").matcher(out);
        Map<String, Set<String>> hashes = null;
        boolean needed = false;
        while (m.find()) {
            long date = Long.parseLong(m.group(1));
            if (date <= lastDate) continue;
            lastDate = date;
            String body = m.group(2);
            if (hashes == null) {
                needed = !strict || gmsFailedRecently();
                if (!needed) Log.i(TAG, "new sms; Play Services is working, nothing to do");
                hashes = needed ? hashes(null) : new HashMap<>();
            }
            if (!needed) continue;
            for (Map.Entry<String, Set<String>> e : hashes.entrySet())
                for (String h : e.getValue())
                    if (body.contains(h)) { send(e.getKey(), body); Log.i(TAG, "delivered to " + e.getKey()); break; }
        }
    }

    static boolean gmsFailedRecently() throws Exception {
        long now = System.currentTimeMillis();
        for (String line : run("logcat", "-d", "-v", "epoch", "-s", "SmsRetriever:E").split("\n")) {
            if (!line.contains("NameNotFoundException")) continue;
            try {
                if (now - (long) (Double.parseDouble(line.trim().split("\\s+", 2)[0]) * 1000) < WINDOW_MS) return true;
            } catch (NumberFormatException ignored) {}
        }
        return false;
    }

    static void send(String pkg, String body) throws Exception {
        Intent i = new Intent(ACTION);
        i.setPackage(pkg);
        i.addFlags(0x01000000 | Intent.FLAG_RECEIVER_FOREGROUND);
        Bundle b = new Bundle();
        b.putParcelable("com.google.android.gms.auth.api.phone.EXTRA_STATUS", new Status(0));
        b.putString("com.google.android.gms.auth.api.phone.EXTRA_SMS_MESSAGE", body);
        i.putExtras(b);

        Object am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        Method send = null;
        for (Method m : am.getClass().getMethods()) if (m.getName().equals("broadcastIntentWithFeature")) send = m;
        if (send == null) throw new IllegalStateException("no broadcastIntentWithFeature");

        Class<?>[] t = send.getParameterTypes();
        Object[] a = new Object[t.length];
        int ints = 0;
        for (int k = 0; k < t.length; k++) {
            if (t[k] == Intent.class) a[k] = i;
            else if (t[k] == int.class) { a[k] = ints == 1 ? -1 : 0; ints++; }
            else if (t[k] == boolean.class) a[k] = false;
        }
        send.invoke(am, a);
    }

    static Map<String, Set<String>> hashes(String only) throws Exception {
        Map<String, Set<String>> out = new HashMap<>();
        Object pm = Class.forName("android.app.ActivityThread").getMethod("getPackageManager").invoke(null);
        Method info = null;
        for (Method x : pm.getClass().getMethods())
            if (x.getName().equals("getPackageInfo") && x.getParameterTypes().length == 3
                    && x.getParameterTypes()[0] == String.class) info = x;
        if (info == null) throw new IllegalStateException("no getPackageInfo");
        boolean longFlags = info.getParameterTypes()[1] == long.class;
        String[] pkgs = only != null ? new String[]{only}
                : run("pm", "list", "packages").replace("package:", "").trim().split("\\s+");
        for (String pkg : pkgs) {
            try {
                Object pi = info.invoke(pm, pkg, longFlags ? (Object) 64L : (Object) 64, 0);
                android.content.pm.Signature[] sigs = pi == null ? null : ((android.content.pm.PackageInfo) pi).signatures;
                if (sigs == null) continue;
                Set<String> hs = new HashSet<>();
                for (android.content.pm.Signature s : sigs) hs.add(hash(pkg, s.toCharsString()));
                out.put(pkg, hs);
            } catch (Throwable ignored) {}
        }
        return out;
    }

    static String hash(String pkg, String sigHex) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest((pkg + " " + sigHex).getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(Arrays.copyOfRange(d, 0, 9), Base64.NO_PADDING | Base64.NO_WRAP).substring(0, 11);
    }

    static long newestDate() throws Exception {
        Matcher m = Pattern.compile("date=(\\d+)").matcher(run("content", "query", "--uri", "content://sms/inbox",
                "--projection", "date", "--sort", "date DESC LIMIT 1"));
        return m.find() ? Long.parseLong(m.group(1)) : 0;
    }

    static String run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            for (String l; (l = r.readLine()) != null; ) sb.append(l).append('\n');
        }
        p.waitFor();
        return sb.toString();
    }
}
