package com.sondoyshaus.linuxbox

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var tabInstalledBtn: Button
    private lateinit var tabDistrosBtn: Button
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private var selectedTab = 0 // 0 = Installed, 1 = Distros
    private var busy = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 32)
        }

        val tabsBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        tabInstalledBtn = Button(this).apply {
            text = "Installed"
            setOnClickListener {
                selectedTab = 0
                render()
            }
        }
        tabDistrosBtn = Button(this).apply {
            text = "Distros"
            setOnClickListener {
                selectedTab = 1
                render()
            }
        }
        tabsBar.addView(tabInstalledBtn, LinearLayout.LayoutParams(0, -2, 1f))
        tabsBar.addView(tabDistrosBtn, LinearLayout.LayoutParams(0, -2, 1f))

        status = TextView(this).apply {
            textSize = 15f
            setPadding(0, 16, 0, 16)
        }

        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        root.addView(tabsBar)
        root.addView(status)
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        render()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        tabInstalledBtn.isEnabled = !busy && selectedTab != 0
        tabDistrosBtn.isEnabled = !busy && selectedTab != 1
        list.removeAllViews()

        if (selectedTab == 0) {
            renderInstalledTab()
        } else {
            renderDistrosTab()
        }
    }

    private fun renderInstalledTab() {
        val installedDistros = Distros.all.filter { Distros.root(this, it).isDirectory }
        if (installedDistros.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "No distros installed yet. Switch to the Distros tab to download one."
                textSize = 15f
            })
            return
        }

        for (d in installedDistros) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 12, 0, 24)
            }

            row.addView(TextView(this).apply {
                text = "${d.label} (${d.release ?: "latest"})"
                textSize = 17f
            })

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val terminalBtn = Button(this).apply {
                text = "Terminal"
                isEnabled = !busy
                setOnClickListener {
                    startActivity(
                        Intent(context, TerminalActivity::class.java).putExtra("id", d.id)
                    )
                }
                setOnLongClickListener {
                    AlertDialog.Builder(context)
                        .setMessage("Delete ${d.label} and all its files?")
                        .setPositiveButton("Delete") { _, _ ->
                            work { Distros.delete(Distros.root(this@MainActivity, d)) }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                    true
                }
            }

            val x11Btn = Button(this).apply {
                text = "X11 Display"
                isEnabled = !busy
                setOnClickListener {
                    startActivity(
                        Intent(context, X11DisplayActivity::class.java).putExtra("id", d.id)
                    )
                }
            }

            actions.addView(terminalBtn, LinearLayout.LayoutParams(0, -2, 1f))
            actions.addView(x11Btn, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(actions)
            list.addView(row)
        }
    }

    private fun renderDistrosTab() {
        for (d in Distros.all) {
            val installed = Distros.root(this, d).isDirectory
            list.addView(Button(this).apply {
                text = if (installed) "${d.label} (Installed)" else "Download ${d.label}"
                isEnabled = !busy && !installed
                setOnClickListener { install(d) }
            })
        }
    }

    private fun install(d: Distro) = work {
        Distros.install(applicationContext, d) { msg ->
            runOnUiThread { status.text = "${d.label}: $msg" }
        }
    }

    private fun work(job: () -> Unit) {
        busy = true
        status.text = "Working..."
        render()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread {
            val error = runCatching(job).exceptionOrNull()
            runOnUiThread {
                busy = false
                status.text = error?.let { "Failed: ${it.message}" }
                    ?: "Done. Long-press Terminal in Installed to delete a distro."
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                render()
            }
        }
    }
}
