package com.rgds.pokestatsgen3

import android.app.Activity
import android.os.Bundle
import java.io.File
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val wasDismissed = File(PokeStatsHudDaemon.DISMISSED_FLAG_PATH).exists()
        Thread {
            if (wasDismissed) {
                signalHudReopen()
            }
            BootReceiver.startNativeDaemon()
        }.start()

        finish()
    }

    private fun signalHudReopen() {
        runCatching {
            val nullFile = File("/dev/null")
            val proc = ProcessBuilder(
                "su",
                "-c",
                "touch ${PokeStatsHudDaemon.REOPEN_SIGNAL_PATH}"
            )
                .redirectOutput(ProcessBuilder.Redirect.to(nullFile))
                .redirectError(ProcessBuilder.Redirect.to(nullFile))
                .start()
            proc.waitFor(3, TimeUnit.SECONDS)
        }
    }
}