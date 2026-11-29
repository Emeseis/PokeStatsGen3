#!/system/bin/sh
export PATH="/system/bin:/system/xbin:/vendor/bin:$PATH"
LOG="/data/local/tmp/pokestatsgen3.log"
PIDFILE="/data/local/tmp/pokestatsgen3.pid"
READER="/data/local/tmp/pokestats_reader"

if [ "$1" != "--restart" ] && /system/bin/pidof pokestatsgen3_hud >/dev/null 2>&1; then
    exit 0
fi

if [ -f "$PIDFILE" ]; then
    OLD_PID=$(cat "$PIDFILE" 2>/dev/null)
    if [ -n "$OLD_PID" ]; then
        kill -9 "$OLD_PID" 2>/dev/null
    fi
fi
for p in $(/system/bin/pidof pokestatsgen3_hud 2>/dev/null) $(/system/bin/pidof pokestats_reader 2>/dev/null); do
    kill -9 "$p" 2>/dev/null
done

/system/bin/sh -c '
    LOG="$1"
    PIDFILE="$2"
    READER="$3"
    echo $$ > "$PIDFILE"
    echo "[$(/system/bin/date)] pokestatsgen3.sh watchdog started (pid=$$)" >> "$LOG"

    while [ "$(/system/bin/getprop sys.boot_completed)" != "1" ]; do
        /system/bin/sleep 2
    done
    /system/bin/sleep 2

    while true; do
        APK_PATH=$(/system/bin/pm path com.rgds.pokestatsgen3 2>/dev/null | /system/bin/head -n 1 | /system/bin/cut -d: -f2 | /system/bin/tr -d "\r")
        if [ -z "$APK_PATH" ] || [ ! -f "$APK_PATH" ]; then
            /system/bin/sleep 5
            continue
        fi

        if [ ! -x "$READER" ]; then
            LIB_PATH=$(ls /data/app/*/com.rgds.pokestatsgen3*/lib/arm64/libpokestats_reader.so 2>/dev/null | /system/bin/head -n 1)
            if [ -n "$LIB_PATH" ]; then
                READER="$LIB_PATH"
            fi
        fi

        if [ -f "$LOG" ]; then
            LOG_SIZE=$(/system/bin/wc -c < "$LOG" 2>/dev/null | /system/bin/tr -d " \r\n")
            if [ -n "$LOG_SIZE" ] && [ "$LOG_SIZE" -gt 262144 ] 2>/dev/null; then
                /system/bin/mv -f "$LOG" "$LOG.old" 2>/dev/null || : > "$LOG"
            fi
        fi

        echo "[$(/system/bin/date)] Starting pokestatsgen3_hud (apk=$APK_PATH reader=$READER)" >> "$LOG"
        CLASSPATH="$APK_PATH" /system/bin/app_process64 /system/bin --nice-name=pokestatsgen3_hud com.rgds.pokestatsgen3.PokeStatsHudDaemon "$READER" >> "$LOG" 2>&1
        echo "[$(/system/bin/date)] pokestatsgen3_hud exited ($?), restarting in 3s..." >> "$LOG"
        /system/bin/sleep 3
    done
' _ "$LOG" "$PIDFILE" "$READER" </dev/null >/dev/null 2>&1 &