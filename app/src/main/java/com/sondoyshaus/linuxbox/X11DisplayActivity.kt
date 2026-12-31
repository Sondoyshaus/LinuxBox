package com.sondoyshaus.linuxbox

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.termux.x11.LorieView
import java.io.File
import kotlin.concurrent.thread

class X11DisplayActivity : Activity() {
    private var sessionProcess: Process? = null
    private lateinit var statusView: TextView
    private val logs = ArrayDeque<String>()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val distroId = intent.getStringExtra("id")
        val distro = Distros.all.firstOrNull { it.id == distroId } ?: Distros.all.first()

        val lorieView = LorieView(this, null).apply {
            setBackgroundColor(Color.BLACK)
        }

        statusView = TextView(this).apply {
            text = "Starting X11 (:0) for ${distro.label}..."
            textSize = 12f
            setTextColor(Color.WHITE)
            setBackgroundColor(0xAA1E1E1E.toInt())
            setPadding(24, 14, 24, 14)
        }

        val stopBtn = Button(this).apply {
            text = "Stop X11 & Close"
            setOnClickListener {
                stopSession()
                finish()
            }
        }

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(statusView)
            addView(stopBtn)
        }

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(lorieView, FrameLayout.LayoutParams(-1, -1))
            addView(
                controls,
                FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
            )
        }
        setContentView(root)

        startContainerX11(distro)
    }

    private fun startContainerX11(distro: Distro) {
        val rootDir = Distros.root(this, distro)
        if (!rootDir.isDirectory) {
            appendLog("${distro.label} is not installed.")
            return
        }

        val x11UnixDir = File(cacheDir, "x11_unix").apply { mkdirs() }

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
                val prootTmp = File(cacheDir, "proot").apply { mkdirs() }
                val proot = "$native/libproot.so"

                val cmd = Distros.x11StartCmd(distro)
                val args = arrayOf(
                    proot, "--link2symlink", "--kill-on-exit", "-0", "-r", rootDir.path,
                    "-b", "/dev", "-b", "/proc", "-b", "/sys", "-b", "/dev/urandom:/dev/random",
                    "-b", "${x11UnixDir.path}:/tmp/.X11-unix",
                    "-w", "/root", "/usr/bin/env", "-i", "HOME=/root", "USER=root",
                    "DISPLAY=:0", "XDG_SESSION_TYPE=x11", "TERM=xterm-256color", "LANG=C.UTF-8",
                    "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                    "/bin/sh", "-lc", cmd
                )

                val pb = ProcessBuilder(*args).directory(filesDir).redirectErrorStream(true)
                pb.environment().apply {
                    put("PROOT_LOADER", "$native/libproot_loader.so")
                    put("PROOT_TMP_DIR", prootTmp.path)
                    put("LD_LIBRARY_PATH", libs.path)
                }

                val proc = pb.start()
                sessionProcess = proc
                appendLog("Started ${distro.label} X11 session on DISPLAY=:0")

                proc.inputStream.bufferedReader().forEachLine { line ->
                    if (line.isNotBlank()) appendLog(line)
                }

                val code = proc.waitFor()
                appendLog("Session exited with code $code")
            } catch (e: Exception) {
                appendLog("Failed to start X11 session: ${e.message}")
            }
        }
    }

    private fun appendLog(line: String) {
        runOnUiThread {
            if (logs.size >= 8) logs.removeFirst()
            logs.addLast(line)
            statusView.text = logs.joinToString("\n")
        }
    }

    private fun stopSession() {
        sessionProcess?.destroy()
        sessionProcess = null
    }

    override fun onDestroy() {
        stopSession()
        super.onDestroy()
    }
}
