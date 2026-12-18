package id.agy.terminal

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Memverifikasi API key Gemini dan mendeteksi "akun" (identitas key + model yang tersedia). */
object AccountDetector {
    val KEY_REGEX = Regex("AIza[0-9A-Za-z_\\-]{35}")

    data class Result(
        val ok: Boolean,
        val message: String,
        val network: Boolean = false,
        val account: Account? = null
    )

    fun idOf(key: String): String =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            .take(4).joinToString("") { "%02x".format(it) }

    /** Blocking — panggil dari thread background. */
    fun detect(key: String): Result {
        var c: HttpURLConnection? = null
        try {
            c = (URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("x-goog-api-key", key)
            }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            val tail = key.takeLast(4)
            return when {
                code in 200..299 -> {
                    val arr = try { JSONObject(body).optJSONArray("models") ?: JSONArray() } catch (e: Exception) { JSONArray() }
                    val names = (0 until arr.length())
                        .map { arr.getJSONObject(it).optString("name").removePrefix("models/") }
                        .filter { it.startsWith("gemini") }
                    val top = names.firstOrNull { it.contains("pro") } ?: names.firstOrNull() ?: "-"
                    val acc = Account(idOf(key), "Gemini API ••••$tail", "${names.size} model Gemini · $top", key)
                    Result(true, "Key valid: ${acc.detail}", account = acc)
                }
                code == 429 -> {
                    val acc = Account(idOf(key), "Gemini API ••••$tail", "valid, kuota sedang habis", key)
                    Result(true, "Key valid, tapi kuota sedang habis.", account = acc)
                }
                code == 400 || code == 401 || code == 403 -> {
                    val msg = try { JSONObject(body).getJSONObject("error").optString("message") } catch (e: Exception) { "" }
                    Result(false, "Key ditolak (HTTP $code). ${msg.take(140)}")
                }
                else -> Result(false, "Respon tak terduga dari server (HTTP $code).")
            }
        } catch (e: IOException) {
            return Result(false, "Tidak bisa terhubung ke server Google: ${e.message}", network = true)
        } finally {
            c?.disconnect()
        }
    }
}
