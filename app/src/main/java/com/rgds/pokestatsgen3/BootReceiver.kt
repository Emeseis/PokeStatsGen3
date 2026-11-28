package com.rgds.pokestatsgen3

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            return
        }
        val pending = goAsync()
        Thread {
            try {
                startNativeDaemon()
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        fun startNativeDaemon() {
            runCatching {
                val proc = ProcessBuilder(
                    "su",
                    "-c",
                    "setsid /data/adb/service.d/pokestatsgen3.sh </dev/null >/dev/null 2>&1"
                ).redirectErrorStream(true).start()
                proc.waitFor()
            }
        }
    }
}