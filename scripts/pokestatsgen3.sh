#!/system/bin/sh
export PATH="/system/bin:/system/xbin:/vendor/bin:$PATH"
umask 077
STATE=/data/local/pokestatsgen3
LOG="$STATE/watchdog.log"
READER="$STATE/pokestats_reader"

pid_start() {
    stat=$(cat "/proc/$1/stat" 2>/dev/null) || return 1
    set -- ${stat##*) }
    shift 19
    printf '%s\n' "$1"
}

stop_owned() {
    [ -n "$child" ] || return 0
    if [ -n "$child_start" ] && [ "$(pid_start "$child")" = "$child_start" ]; then
        kill -TERM "$child" 2>/dev/null
        for tick in 1 2 3; do
            [ "$(pid_start "$child")" = "$child_start" ] || break
            /system/bin/sleep 1 9>&-
        done
        if [ "$(pid_start "$child")" = "$child_start" ]; then
            kill -KILL "$child" 2>/dev/null
        fi
    fi
    wait "$child" 2>/dev/null
    child=
    child_start=
}

migrate_legacy() {
    # Identify the old launcher by its command and arguments, never by its PID file.
    for pid in $(/system/bin/pidof sh); do
        proc="/proc/$pid/cmdline"
        start=$(pid_start "$pid") || continue
        command=$(/system/bin/tr '\000' '\n' < "$proc" 2>/dev/null) || continue
        case "$command" in
            '/system/bin/sh
-c

    LOG="$1"'*'pokestatsgen3.sh watchdog started'*'/data/local/tmp/pokestatsgen3.pid'*)
                [ "$(pid_start "$pid")" = "$start" ] || continue
                legacy_hud=
                legacy_hud_start=
                for candidate in $(/system/bin/pidof pokestatsgen3_hud 2>/dev/null); do
                    ppid=$(/system/bin/awk '/^PPid:/ {print $2}' "/proc/$candidate/status")
                    [ "$ppid" = "$pid" ] || continue
                    [ "$(/system/bin/readlink "/proc/$candidate/exe")" = /system/bin/app_process64 ] || return 1
                    legacy_hud_start=$(pid_start "$candidate") || continue
                    legacy_hud=$candidate
                    break
                done
                kill -TERM "$pid" 2>/dev/null || return 1
                if [ -n "$legacy_hud" ] && [ "$(pid_start "$legacy_hud")" = "$legacy_hud_start" ]; then
                    kill -TERM "$legacy_hud" 2>/dev/null
                fi
                for tick in 1 2 3; do
                    [ "$(pid_start "$pid")" = "$start" ] || break
                    /system/bin/sleep 1 9>&-
                done
                [ "$(pid_start "$pid")" != "$start" ] || return 1
                ;;
        esac
    done
    # A remaining HUD may be the legacy child. Verify its executable and orphan status.
    for pid in $(/system/bin/pidof pokestatsgen3_hud 2>/dev/null); do
        start=$(pid_start "$pid") || continue
        [ "$(/system/bin/readlink "/proc/$pid/exe")" = /system/bin/app_process64 ] || return 1
        parent=$(/system/bin/awk '/^PPid:/ {print $2}' "/proc/$pid/status")
        [ "$parent" = 1 ] || return 1
        [ "$(pid_start "$pid")" = "$start" ] || continue
        kill -TERM "$pid" 2>/dev/null || return 1
        for tick in 1 2 3; do
            [ "$(pid_start "$pid")" = "$start" ] || break
            /system/bin/sleep 1 9>&-
        done
        [ "$(pid_start "$pid")" != "$start" ] || return 1
    done
}

[ "$(id -u)" = 0 ] || exit 1
[ ! -L "$STATE" ] || exit 1
mkdir -p "$STATE" || exit 1
[ "$(/system/bin/stat -c '%u:%a' "$STATE")" = 0:700 ] || exit 1

if [ "$1" != --supervise ]; then
    if [ "$1" = --restart ]; then
        pid=
        if [ -f "$STATE/supervisor.pid" ]; then
            IFS=' ' read -r pid start < "$STATE/supervisor.pid" || pid=
        fi
        case "$pid" in ''|*[!0-9]*) pid= ;; esac
        if [ -n "$pid" ] && [ -n "$start" ] && [ "$(pid_start "$pid")" = "$start" ]; then
            kill -HUP "$pid"
            exit $?
        fi
    fi
    /system/bin/sh "$0" --supervise </dev/null >/dev/null 2>&1 &
    exit 0
fi

exec 9>"$STATE/supervisor.lock" || exit 1
/system/bin/flock -xn 0 <&9 || exit 0
child=
child_start=
restart=0
trap 'restart=1' HUP
trap 'stop_owned; exit 0' TERM INT
printf '%s %s\n' "$$" "$(pid_start "$$")" > "$STATE/supervisor.pid"
migrate_legacy || { printf '%s\n' 'Legacy watchdog identity or shutdown could not be confirmed' >> "$LOG"; exit 1; }

while [ "$(/system/bin/getprop sys.boot_completed)" != 1 ]; do
    /system/bin/sleep 2 9>&-
done

while true; do
    restart=0
    APK_PATH=$(/system/bin/pm path com.rgds.pokestatsgen3 2>/dev/null | /system/bin/head -n 1 | /system/bin/cut -d: -f2)
    if [ ! -f "$APK_PATH" ] || [ ! -x "$READER" ]; then
        /system/bin/sleep 3 9>&-
        continue
    fi
    if [ -f "$LOG" ] && [ "$(/system/bin/wc -c < "$LOG")" -gt 262144 ]; then
        /system/bin/mv -f "$LOG" "$LOG.old"
    fi
    CLASSPATH="$APK_PATH" /system/bin/app_process64 /system/bin --nice-name=pokestatsgen3_hud com.rgds.pokestatsgen3.PokeStatsHudDaemon "$READER" 9>&- >> "$LOG" 2>&1 &
    child=$!
    child_start=$(pid_start "$child")
    [ "$restart" = 1 ] || wait "$child"
    stop_owned
    [ "$restart" = 1 ] || /system/bin/sleep 3 9>&-
done
