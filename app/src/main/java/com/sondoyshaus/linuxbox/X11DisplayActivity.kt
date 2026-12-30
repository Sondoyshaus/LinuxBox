package com.sondoyshaus.linuxbox

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class X11DisplayActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val distroId = intent.getStringExtra("id")
        val distro = Distros.all.firstOrNull { it.id == distroId } ?: Distros.all.first()

        val infoBar = TextView(this).apply {
            text = "X11 Display (:0) - ${distro.label}\n" +
                "Command: ${Distros.x11StartCmd(distro)}"
            textSize = 13f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.DKGRAY)
            setPadding(24, 16, 24, 16)
        }

        val surface = SurfaceView(this).apply {
            // Attach native X11 / Lorie surface rendering here when wired
        }

        val openTermBtn = Button(this).apply {
            text = "Open Terminal for X11"
            setOnClickListener {
                startActivity(
                    Intent(this@X11DisplayActivity, TerminalActivity::class.java)
                        .putExtra("id", distro.id)
                )
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(infoBar)
            addView(surface, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(openTermBtn)
        }
        setContentView(root)
    }
}
