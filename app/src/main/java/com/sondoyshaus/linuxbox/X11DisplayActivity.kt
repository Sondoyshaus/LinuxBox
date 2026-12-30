package com.sondoyshaus.linuxbox

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.SurfaceView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import kotlin.concurrent.thread

class X11DisplayActivity : Activity() {
    private var x11Process: Process? = null
    private lateinit var statusBar: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val distroId = intent.getStringExtra("id")
        val distro = Distros.all.firstOrNull { it.id == distroId } ?: Distros.all.first()

        statusBar = TextView(this).apply {
            text = "Starting X11 (:0) for ${distro.label}..."
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.DKGRAY)
            setPadding(24, 14, 24, 14)
        }

        val surface = SurfaceView(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        val closeBtn = Button(this).apply {
            text = "Stop & Close X11"
            setOnClickListener {
                stopSession()
                finish()
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(statusBar)
            addView(surface, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(closeBtn)
        }
        setContentView(root)

        startX11Session(distro)
    }

    private fun startX11Session(distro: Distro) {
        val rootDir = Distros.root(this, distro)
        if (!rootDir.isDirectory) {
            statusBar.text = "${distro.label} is not installed."
            return
        }

        thread {
            try {
                val native = applicationInfo.nativeLibraryDir
                val libs = File(filesDir, "lib").apply { mkdirs() }
                for (name in listOf("libtalloc.so.2", "libandroid-shmem.so")) {
                    val out = File(libs, name)
                    if (!out.exists()) {
                        assets.open(name).use { i -> out.outputStream().use { i.copyTo(it) } }
                    }
                }
                val tmp = File(cacheDir, "proot").apply { mkdirs() }
                val proot = "$native/libproot.so"

                val cmd = Distros.x11StartCmd(distro)
                val args = arrayOf(
                    proot, "--link2symlink", "--kill-on-exit", "-0", "-r", rootDir.path,
                    "-b", "/dev", "-b", "/proc", "-b", "/sys", "-b", "/dev/urandom:/dev/random",
                    "-w", "/root", "/usr/bin/env", "-i", "HOME=/root", "USER=root",
                    "DISPLAY=:0", "TERM=xterm-256color", "LANG=C.UTF-8",
                    "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                    "/bin/sh", "-lc", cmd
                )

                val pb = ProcessBuilder(*args).directory(filesDir).redirectErrorStream(true)
                pb.environment().apply {
                    put("PROOT_LOADER", "$native/libproot_loader.so")
                    put("PROOT_TMP_DIR", tmp.path)
                    put("LD_LIBRARY_PATH", libs.path)
                }

                val proc = pb.start()
                x11Process = proc
                runOnUiThread {
                    statusBar.text = "X11 (:0) active for ${distro.label} — waiting for display surface..."
                }

                proc.inputStream.bufferedReader().forEachLine { line ->
                    if (line.isNotBlank()) {
                        runOnUiThread {
                            statusBar.text = line.take(120)
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusBar.text = "X11 launch failed: ${e.message}"
                }
            }
        }
    }

    private fun stopSession() {
        x11Process?.destroy()
        x11Process = null
    }

    override fun onDestroy() {
        stopSession()
        super.onDestroy()
    }
}
