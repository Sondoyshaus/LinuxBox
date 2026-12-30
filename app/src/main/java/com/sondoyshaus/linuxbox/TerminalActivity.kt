package com.sondoyshaus.linuxbox

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.io.File

class TerminalActivity : Activity(), TerminalViewClient, TerminalSessionClient {
    private lateinit var view: TerminalView
    private var session: TerminalSession? = null
    private var ctrl = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val d = Distros.all.first { it.id == intent.getStringExtra("id") }
        view = TerminalView(this, null).apply {
            setTextSize((14 * resources.displayMetrics.scaledDensity).toInt())
            setTerminalViewClient(this@TerminalActivity)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val keys = LinearLayout(this)
        fun key(label: String, action: () -> Unit) = keys.addView(
            Button(this, null, android.R.attr.borderlessButtonStyle).apply {
                text = label
                textSize = 11f
                setPadding(4, 0, 4, 0)
                isSingleLine = true
                minWidth = 0
                minimumWidth = 0
                setOnClickListener { action() }
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )
        key("ESC") { session?.write("\u001b") }
        key("TAB") { session?.write("\t") }
        key("CTRL") { ctrl = true }
        key("UP") { session?.write("\u001b[A") }
        key("DOWN") { session?.write("\u001b[B") }
        key("LEFT") { session?.write("\u001b[D") }
        key("RIGHT") { session?.write("\u001b[C") }
        key("XFCE") {
            AlertDialog.Builder(this)
                .setTitle("Install XFCE")
                .setMessage("Download and install the XFCE desktop environment for ${d.label}?")
                .setPositiveButton("Install") { _, _ ->
                    session?.write("${Distros.xfceInstallCmd(d)}\n")
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(keys)
        })
        session = start(Distros.root(this, d))
        view.attachSession(session)
        view.requestFocus()
    }

    private fun start(root: File): TerminalSession {
        val native = applicationInfo.nativeLibraryDir
        val libs = File(filesDir, "lib").apply { mkdirs() }
        for (name in listOf("libtalloc.so.2", "libandroid-shmem.so")) {
            assets.open(name).use { i -> File(libs, name).outputStream().use { i.copyTo(it) } }
        }
        val tmp = File(cacheDir, "proot").apply { mkdirs() }
        val proot = "$native/libproot.so"
        val args = arrayOf(
            proot, "--link2symlink", "--kill-on-exit", "-0", "-r", root.path,
            "-b", "/dev", "-b", "/proc", "-b", "/sys", "-b", "/dev/urandom:/dev/random",
            "-w", "/root", "/usr/bin/env", "-i", "HOME=/root", "USER=root",
            "TERM=xterm-256color", "LANG=C.UTF-8",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "/bin/sh", "-l"
        )
        val env = arrayOf(
            "PROOT_LOADER=$native/libproot_loader.so",
            "PROOT_TMP_DIR=${tmp.path}",
            "LD_LIBRARY_PATH=${libs.path}"
        )
        return TerminalSession(proot, filesDir.path, args, env, 4000, this)
    }

    override fun onDestroy() {
        session?.finishIfRunning()
        super.onDestroy()
    }

    override fun onTextChanged(s: TerminalSession) = view.onScreenUpdated()
    override fun onTitleChanged(s: TerminalSession) {}
    override fun onSessionFinished(s: TerminalSession) {
        Toast.makeText(this, "Session ended (${s.exitStatus})", Toast.LENGTH_LONG).show()
    }
    override fun onCopyTextToClipboard(s: TerminalSession, text: String) {
        (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText("term", text))
    }
    override fun onPasteTextFromClipboard(s: TerminalSession?) {
        val clip = (getSystemService(CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        clip?.getItemAt(0)?.coerceToText(this)?.let { session?.emulator?.paste(it.toString()) }
    }
    override fun onBell(s: TerminalSession) {}
    override fun onColorsChanged(s: TerminalSession) {}
    override fun onTerminalCursorStateChange(state: Boolean) {}
    override fun getTerminalCursorStyle(): Int? = null

    override fun onScale(scale: Float) = 1f
    override fun onSingleTapUp(e: MotionEvent) {
        view.requestFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(view, 0)
    }
    override fun shouldBackButtonBeMappedToEscape() = false
    override fun shouldEnforceCharBasedInput() = true
    override fun shouldUseCtrlSpaceWorkaround() = false
    override fun isTerminalViewSelected() = true
    override fun copyModeChanged(on: Boolean) {}
    override fun onKeyDown(code: Int, e: KeyEvent, s: TerminalSession) = false
    override fun onKeyUp(code: Int, e: KeyEvent) = false
    override fun onLongPress(e: MotionEvent) = false
    override fun readControlKey() = ctrl.also { ctrl = false }
    override fun readAltKey() = false
    override fun readShiftKey() = false
    override fun readFnKey() = false
    override fun onCodePoint(cp: Int, ctrlDown: Boolean, s: TerminalSession) = false
    override fun onEmulatorSet() {}

    override fun logError(tag: String?, m: String?) {}
    override fun logWarn(tag: String?, m: String?) {}
    override fun logInfo(tag: String?, m: String?) {}
    override fun logDebug(tag: String?, m: String?) {}
    override fun logVerbose(tag: String?, m: String?) {}
    override fun logStackTraceWithMessage(tag: String?, m: String?, e: Exception?) {}
    override fun logStackTrace(tag: String?, e: Exception?) {}
}
