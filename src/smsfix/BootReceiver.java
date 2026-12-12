package smsfix;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent intent) {
        if (!Core.enabled(c)) return;
        PendingResult done = goAsync();
        Context app = c.getApplicationContext();
        new Thread(new Runnable() { public void run() {
            try { Core.startWatcher(app); } catch (Throwable t) { Log.w(Core.TAG, "start failed: " + t); }
            finally { done.finish(); }
        } }).start();
    }
}
