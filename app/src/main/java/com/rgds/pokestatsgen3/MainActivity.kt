package com.rgds.pokestatsgen3

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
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

        if (wasDismissed) {
            finish()
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B101D"))
            setPadding(40, 40, 40, 40)
            gravity = Gravity.CENTER
        }

        val title = TextView(this).apply {
            text = "PokéStats Gen 3"
            setTextColor(Color.parseColor("#56B6F7"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        root.addView(title)

        val info = TextView(this).apply {
            text = "Native SurfaceFlinger mode started.\n\n" +
                "When you open any Gen 3 Pokémon game in RetroArch (gpSP),\n" +
                "the HUD appears automatically on the bottom screen\n" +
                "without taking control focus from the top screen.\n\n" +
                "Helper: ${MemoryReader.resolveBinaryPath(this@MainActivity)}"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 0)
        }
        root.addView(info)

        setContentView(root)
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