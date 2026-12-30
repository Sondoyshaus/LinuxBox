package com.sondoyshaus.linuxbox

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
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

        statusView = TextView(this).apply {
            text = "Launching Termux:X11 (:1) for ${distro.label}..."
            textSize = 13f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.DKGRAY)
            setPadding(24, 24, 24, 24)
        }

        val openTermX11Btn = Button(this).apply {
            text = "Bring Termux:X11 to Front"
            setOnClickListener { launchTermuxX11Activity() }
        }

        val stopBtn = Button(this).apply {
            text = "Stop X11 Session & Close"
            setOnClickListener {
                stopSession()
                finish()
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(statusView, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(openTermX11Btn)
            addView(stopBtn)
        }
        setContentView(root)

        launchTermuxX11Activity()
        startContainerX11(distro)
    }

    private fun launchTermuxX11Activity() {
        val intent = Intent().apply {
            component = ComponentName("com.termux.x11", "com.termux.x11.MainActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }.onFailure {
            appendLog("Termux:X11 app not found (${it.message}). Install Termux:X11 on the device first.")
        }
    }

    private fun startContainerX11(distro: Distro) {
        val rootDir = Distros.root(this, distro)
        if (!rootDir.isDirectory) {
            appendLog("${distro.label} is not installed.")
            return
        }

        val sharedTmp = File(cacheDir, "x11_tmp").apply { mkdirs() }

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
                    "-b", "${sharedTmp.path}:/tmp",
                    "-w", "/root", "/usr/bin/env", "-i", "HOME=/root", "USER=root",
                    "DISPLAY=:1", "TMPDIR=/tmp", "TERM=xterm-256color", "LANG=C.UTF-8",
                    "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
                    "/bin/sh", "-lc", cmd
                )

                val pb = ProcessBuilder(*args).directory(filesDir).redirectErrorStream(true)
                pb.environment().apply {
                    put("PROOT_LOADER", "$native/libproot_loader.so")
                    put("PROOT_TMP_DIR", prootTmp.path)
                    put("LD_LIBRARY_PATH", libs.path)
                    put("TMPDIR", sharedTmp.path)
                }

                val proc = pb.start()
                sessionProcess = proc
                appendLog("Started ${distro.label} X11 session on DISPLAY=:1")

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
            if (logs.size >= 18) logs.removeFirst()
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
