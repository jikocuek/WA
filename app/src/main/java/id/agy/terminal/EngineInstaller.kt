package id.agy.terminal

import android.content.Context
import java.io.File
import java.util.zip.ZipInputStream

/** Mengekstrak engine (agy.va39 + glibc + CA bundle) dari assets ke filesDir saat pertama jalan / saat versi berubah. */
object EngineInstaller {
    fun dir(c: Context) = File(c.filesDir, "engine")
    fun loader(c: Context) = File(dir(c), "glibc/ld-linux-aarch64.so.1")
    fun glibcDir(c: Context) = File(dir(c), "glibc")
    fun agy(c: Context) = File(dir(c), "agy.va39")
    fun certs(c: Context) = File(dir(c), "cacert.pem")

    fun ensure(c: Context, progress: (String) -> Unit): Boolean {
        val ver = c.assets.open("engine.version").bufferedReader().use { it.readText().trim() }
        val d = dir(c)
        val marker = File(d, ".version")
        if (marker.exists() && marker.readText() == ver && agy(c).exists() && loader(c).exists()) return true

        progress("Memasang engine v$ver (sekali saja)…")
        d.deleteRecursively()
        d.mkdirs()

        // 1. agy.va39 (besar) — streaming
        c.assets.open("agy.va39").use { input ->
            agy(c).outputStream().use { out ->
                val buf = ByteArray(256 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    total += n
                    if (total % (8L * 1024 * 1024) < buf.size) progress("Mengekstrak engine… ${total / 1048576} MB")
                }
            }
        }
        agy(c).setExecutable(true, false)

        // 2. glibc.zip
        progress("Mengekstrak glibc…")
        val gdir = glibcDir(c).apply { mkdirs() }
        ZipInputStream(c.assets.open("glibc.zip")).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                val out = File(gdir, e.name).canonicalFile
                if (!out.path.startsWith(gdir.canonicalPath + File.separator)) continue // zip-slip guard
                if (e.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                out.outputStream().use { zin.copyTo(it) }
                out.setReadable(true, false)
                out.setExecutable(true, false)
            }
        }
        loader(c).setExecutable(true, false)

        // 3. CA bundle
        c.assets.open("cacert.pem").use { i -> certs(c).outputStream().use { i.copyTo(it) } }

        if (!loader(c).exists()) throw IllegalStateException("ld-linux-aarch64.so.1 tidak ada di glibc.zip")
        marker.writeText(ver)
        return true
    }
}
