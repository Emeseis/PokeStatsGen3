package com.rgds.pokestatsgen3

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File
import java.util.concurrent.TimeUnit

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
                val nullFile = File("/dev/null")
                val proc = ProcessBuilder(
                    "su",
                    "-c",
                    "setsid /data/adb/service.d/pokestatsgen3.sh </dev/null >/dev/null 2>&1"
                )
                    .redirectOutput(ProcessBuilder.Redirect.to(nullFile))
                    .redirectError(ProcessBuilder.Redirect.to(nullFile))
                    .start()
                proc.waitFor(5, TimeUnit.SECONDS)
            }
        }
    }
}