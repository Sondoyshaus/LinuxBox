package com.sondoyshaus.linuxbox

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    private var busy = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        status = TextView(this).apply { textSize = 16f }
        setContentView(ScrollView(this).apply { addView(list) })
        render()
    }

    private fun render() {
        list.removeAllViews()
        list.addView(status)
        for (d in Distros.all) {
            val installed = Distros.root(this, d).isDirectory
            list.addView(Button(this).apply {
                text = if (installed) "Open ${d.label}" else "Download ${d.label}"
                isEnabled = !busy
                setOnClickListener {
                    if (installed) startActivity(Intent(context, TerminalActivity::class.java).putExtra("id", d.id))
                    else install(d)
                }
                if (installed) setOnLongClickListener {
                    AlertDialog.Builder(context).setMessage("Delete ${d.label} and all its files?")
                        .setPositiveButton("Delete") { _, _ -> work { Distros.delete(Distros.root(this@MainActivity, d)) } }
                        .setNegativeButton("Cancel", null).show()
                    true
                }
            })
        }
    }

    private fun install(d: Distro) = work {
        Distros.install(applicationContext, d) { msg -> runOnUiThread { status.text = "${d.label}: $msg" } }
    }

    private fun work(job: () -> Unit) {
        busy = true; status.text = "Working…"; render()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        thread {
            val error = runCatching(job).exceptionOrNull()
            runOnUiThread {
                busy = false
                status.text = error?.let { "Failed: ${it.message}" } ?: "Done. Long-press a distro to delete it."
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                render()
            }
        }
    }
}
