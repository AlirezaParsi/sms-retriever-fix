#!/system/bin/sh
MODDIR=${0%/*}
until [ "$(getprop sys.boot_completed)" = "1" ]; do sleep 5; done
kill $(pidof smsretrieverfix) 2>/dev/null
nohup /system/bin/app_process -cp "$MODDIR/smsfix.dex" / --nice-name=smsretrieverfix smsfix.Main >/dev/null 2>&1 &
