package com.sondoyshaus.linuxbox

import android.content.Context
import android.system.Os
import android.system.OsConstants
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.net.URL
import java.security.MessageDigest

/** release = null means "newest numbered release". */
data class Distro(val id: String, val label: String, val release: String?)

object Distros {
    val all = listOf(
        Distro("debian", "Debian", "trixie"),
        Distro("ubuntu", "Ubuntu", "noble"),
        Distro("alpine", "Alpine", null),
        Distro("fedora", "Fedora", null),
        Distro("archlinux", "Arch Linux", "current"),
        Distro("opensuse", "openSUSE", null),
        Distro("almalinux", "Red Hat (AlmaLinux)", null)
    )
    private const val HOST = "https://images.linuxcontainers.org"

    fun root(c: Context, d: Distro) = File(c.filesDir, "distros/${d.id}")

    fun xfceInstallCmd(d: Distro): String = when (d.id) {
        "debian", "ubuntu" ->
            "apt update && apt install -y xfce4 xfce4-goodies dbus-x11"
        "alpine" ->
            "apk update && apk add xfce4 xfce4-terminal dbus"
        "fedora", "almalinux" ->
            "dnf install -y @xfce-desktop-environment dbus-x11"
        "archlinux" ->
            "pacman -Sy --noconfirm xfce4 xfce4-goodies dbus"
        "opensuse" ->
            "zypper --non-interactive install -t pattern xfce && zypper --non-interactive install dbus-1-x11"
        else ->
            "echo 'XFCE install command not set for ${d.label}'"
    }

    fun x11StartCmd(d: Distro): String = when (d.id) {
        "alpine" ->
            "export DISPLAY=:0 XDG_RUNTIME_DIR=/tmp/runtime-root && mkdir -p \$XDG_RUNTIME_DIR && chmod 700 \$XDG_RUNTIME_DIR && dbus-launch --exit-with-session startxfce4"
        else ->
            "export DISPLAY=:0 XDG_RUNTIME_DIR=/tmp/runtime-root && mkdir -p \$XDG_RUNTIME_DIR && chmod 700 \$XDG_RUNTIME_DIR && dbus-launch --exit-with-session xfce4-session"
    }

    private fun open(url: String) = URL(url).openConnection().apply {
        connectTimeout = 20000
        readTimeout = 60000
    }.getInputStream()

    private fun releaseScore(release: String): Int =
        release.split(".").fold(0) { acc, part -> acc * 1000 + (part.toIntOrNull() ?: 0) }

    private fun imageDir(d: Distro): String {
        val rows = open("$HOST/meta/1.0/index-system").bufferedReader().readLines()
            .map { it.split(";") }
            .filter { it.size >= 6 && it[0] == d.id && it[2] == "arm64" && it[3] == "default" }
        val numberedReleases = rows.map { it[1] }.filter { r -> r.isNotEmpty() && r.all { it.isDigit() || it == '.' } }
        val release = d.release ?: numberedReleases.maxByOrNull(::releaseScore)
        val row = rows.filter { it[1] == release }.maxByOrNull { it[4] } ?: error("No image found")
        return HOST + row[5]
    }

    fun install(c: Context, d: Distro, progress: (String) -> Unit) {
        val archive = File(c.cacheDir, "${d.id}.tar.xz")
        val tmp = File(c.filesDir, "distros/${d.id}.tmp")
        try {
            progress("Finding image...")
            val dir = imageDir(d)
            val expected = open("${dir}SHA256SUMS").bufferedReader().readLines()
                .first { it.endsWith("rootfs.tar.xz") }.substringBefore(' ')
            val sha = MessageDigest.getInstance("SHA-256")
            open("${dir}rootfs.tar.xz").use { input ->
                archive.outputStream().use { out ->
                    val buf = ByteArray(1 shl 16)
                    var total = 0L
                    var shown = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        sha.update(buf, 0, n)
                        total += n
                        if (total - shown > 1_000_000) {
                            shown = total
                            progress("Downloading ${total / 1_000_000} MB")
                        }
                    }
                }
            }
            check(sha.digest().joinToString("") { "%02x".format(it) } == expected) { "Checksum mismatch" }
            progress("Extracting...")
            delete(tmp)
            tmp.mkdirs()
            extract(archive, tmp)
            configure(tmp)
            check(tmp.renameTo(root(c, d))) { "Could not finish install" }
        } finally {
            archive.delete()
            delete(tmp)
        }
    }

    private fun extract(archive: File, dest: File) {
        val base = dest.canonicalPath
        fun inside(f: File) = f.canonicalPath.let { it == base || it.startsWith("$base/") }
        TarArchiveInputStream(XZCompressorInputStream(archive.inputStream().buffered())).use { tar ->
            while (true) {
                val e = tar.nextEntry ?: break
                val f = File(dest, e.name)
                if (!inside(f.parentFile!!)) continue
                f.parentFile!!.mkdirs()
                when {
                    e.isDirectory -> {
                        f.mkdirs()
                        Os.chmod(f.path, (e.mode and 511) or 448)
                    }
                    e.isSymbolicLink -> {
                        try {
                            f.delete()
                            Os.symlink(e.linkName, f.path)
                        } catch (_: Exception) {
                        }
                    }
                    e.isLink -> {
                        val src = File(dest, e.linkName)
                        if (inside(src) && src.isFile) {
                            src.copyTo(f, true)
                            Os.chmod(f.path, (e.mode and 511) or 384)
                        }
                    }
                    e.isFile -> {
                        f.delete()
                        f.outputStream().use { tar.copyTo(it) }
                        Os.chmod(f.path, (e.mode and 511) or 384)
                    }
                }
            }
        }
    }

    private fun configure(root: File) {
        fun write(path: String, text: String) {
            val f = File(root, path)
            f.parentFile!!.mkdirs()
            f.delete()
            f.writeText(text)
        }
        write("etc/resolv.conf", "nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        write("etc/hosts", "127.0.0.1 localhost\n::1 localhost\n")
        if (File(root, "etc/apt").isDirectory) {
            write("etc/apt/apt.conf.d/99android", "APT::Sandbox::User \"root\";\n")
        }
    }

    /** Never follows symlinks, unlike File.deleteRecursively. */
    fun delete(f: File) {
        val mode = try { Os.lstat(f.path).st_mode } catch (_: Exception) { return }
        if (OsConstants.S_ISDIR(mode)) {
            Os.chmod(f.path, 448)
            f.listFiles()?.forEach { delete(it) }
        }
        f.delete()
    }
}
