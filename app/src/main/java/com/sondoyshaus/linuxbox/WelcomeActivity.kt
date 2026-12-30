package com.sondoyshaus.linuxbox

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class WelcomeActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        val prefs = getSharedPreferences("linuxbox", MODE_PRIVATE)
        if (prefs.getBoolean("welcomed", false)) {
            openMain()
            return
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 96, 48, 64)
        }

        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_logo)
            adjustViewBounds = true
            layoutParams = LinearLayout.LayoutParams(240, 240).apply {
                bottomMargin = 32
            }
        }

        val title = TextView(this).apply {
            text = "Welcome to LinuxDroid"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 12 }
        }

        val subtitle = TextView(this).apply {
            text = "Version 0.3 by Sondoyshaus"
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 40 }
        }

        val info = TextView(this).apply {
            text = buildString {
                append("How it works:\n")
                append("- Use Distros to download a Linux rootfs.\n")
                append("- Use Installed to launch Terminal or X11 Display.\n")
                append("- Long-press Terminal in Installed to delete a distro.\n\n")
                append("Good to know:\n")
                append("- No systemd or Docker inside PRoot.\n")
                append("- Root is simulated via PRoot.\n")
                append("- Leaving the terminal with Back ends the session.")
            }
            textSize = 15f
            setLineSpacing(8f, 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 48 }
        }

        val startBtn = Button(this).apply {
            text = "Get Started"
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                prefs.edit().putBoolean("welcomed", true).apply()
                openMain()
            }
        }

        root.addView(logo)
        root.addView(title)
        root.addView(subtitle)
        root.addView(info)
        root.addView(startBtn)

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
    }

    private fun openMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
