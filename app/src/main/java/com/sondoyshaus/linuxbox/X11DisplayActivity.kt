package com.sondoyshaus.linuxbox

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.preference.PreferenceManager
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.termux.x11.LorieView
import com.termux.x11.Prefs
import java.io.File
import java.io.FileNotFoundException
import kotlin.concurrent.thread

class X11DisplayActivity : Activity() {
    private var sessionProcess: Process? = null
    private var lorieView: LorieView? = null
    private lateinit var statusView: TextView
    private val logs = ArrayDeque<String>()

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val distroId = intent.getStringExtra("id")
        val distro = Distros.all.firstOrNull { it.id == distroId } ?: Distros.all.first()

        statusView = TextView(this).apply {
            text = "Initializing X11 (:0) for ${distro.label}..."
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
            addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        }

        try {
            val prefs = Prefs().apply {
                @Suppress("DEPRECATION")
                attach(this@X11DisplayActivity, PreferenceManager.getDefaultSharedPreferences(this@X11DisplayActivity))
            }
            val view = LorieView(this, null).apply {
                setBackgroundColor(Color.BLACK)
                reloadPreferences(prefs)
            }
            lorieView = view
            root.addView(view, 0, FrameLayout.LayoutParams(-1, -1))
            setContentView(root)
        } catch (e: Throwable) {
            setContentView(root)
            appendLog("LorieView init/layout failed: ${e.javaClass.simpleName}: ${e.message}")
        }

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
                val requiredLibs = listOf("libtalloc.so.2", "libandroid-shmem.so")
                val copiedLibs = mutableListOf<String>()

                for (name in requiredLibs) {
                    val out = File(libs, name)
                    if (out.exists()) {
                        copiedLibs.add(out.absolutePath)
                        continue
                    }
                    try {
                        assets.open(name).use { input ->
                            out.outputStream().use { output -> input.copyTo(output) }
                        }
                        copiedLibs.add(out.absolutePath)
                    } catch (_: FileNotFoundException) {
                        val nativeCandidate = File(native, name)
                        if (nativeCandidate.exists()) {
                            copiedLibs.add(nativeCandidate.absolutePath)
                        } else {
                            appendLog("Warning: missing asset/native lib $name (no assets/ directory)")
                        }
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
                    val ldPaths = buildList {
                        if (copiedLibs.isNotEmpty()) add(libs.path)
                        add(native)
                    }
                    put("LD_LIBRARY_PATH", ldPaths.joinToString(":"))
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
                appendLog("Failed to start X11 session: ${e.javaClass.simpleName}: ${e.message}")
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
