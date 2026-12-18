package id.agy.terminal

import android.content.Context
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import java.io.File

/** Memegang sesi terminal + proxy di level proses, supaya selamat dari rotasi / recreate Activity. */
object SessionHost {
    var session: TerminalSession? = null
        private set
    private var accId: String? = null
    private var proxy: LocalProxy? = null

    fun stop() {
        session?.finishIfRunning()
        session = null
        accId = null
    }

    fun ensure(ctx: Context, acc: Account, client: TerminalSessionClient): TerminalSession {
        val app = ctx.applicationContext
        val cur = session
        if (cur != null && accId == acc.id && cur.isRunning) {
            cur.updateTerminalSessionClient(client)
            return cur
        }
        stop()

        val p = proxy ?: LocalProxy().also { it.start(); proxy = it }
        val home = File(app.filesDir, "home").apply { mkdirs() }
        val tmp = File(app.filesDir, "tmp").apply { mkdirs() }
        val work = File(home, "workspace").apply { mkdirs() }
        val proxyUrl = "http://127.0.0.1:${p.port}"

        val env = arrayOf(
            "HOME=${home.absolutePath}",
            "TMPDIR=${tmp.absolutePath}",
            "PWD=${work.absolutePath}",
            "TERM=xterm-256color",
            "COLORTERM=truecolor",
            "LANG=C.UTF-8",
            "SHELL=/system/bin/sh",
            "PATH=/system/bin:/system/xbin",
            "ANDROID_ROOT=/system",
            "ANDROID_DATA=/data",
            "GEMINI_API_KEY=${acc.key}",
            "SSL_CERT_FILE=${EngineInstaller.certs(app).absolutePath}",
            "HTTPS_PROXY=$proxyUrl", "https_proxy=$proxyUrl",
            "HTTP_PROXY=$proxyUrl", "http_proxy=$proxyUrl",
            "NO_PROXY=localhost,127.0.0.1,::1", "no_proxy=localhost,127.0.0.1,::1"
        )
        val loader = EngineInstaller.loader(app).absolutePath
        val args = arrayOf(
            loader, "--library-path", EngineInstaller.glibcDir(app).absolutePath,
            EngineInstaller.agy(app).absolutePath
        )
        val s = TerminalSession(loader, work.absolutePath, args, env, 4000, client)
        session = s
        accId = acc.id
        return s
    }
}
