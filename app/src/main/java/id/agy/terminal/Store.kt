package id.agy.terminal

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject

data class Account(val id: String, val label: String, val detail: String, val key: String)

/** Penyimpanan API key terenkripsi (fallback ke prefs privat jika Keystore bermasalah). */
object Store {
    private fun prefs(c: Context): SharedPreferences = try {
        val mk = MasterKey.Builder(c).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            c, "agy_secure", mk,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    } catch (e: Exception) {
        c.getSharedPreferences("agy_plain", Context.MODE_PRIVATE)
    }

    fun accounts(c: Context): List<Account> {
        val raw = prefs(c).getString("accounts", "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Account(o.getString("id"), o.getString("label"), o.optString("detail"), o.getString("key"))
        }
    }

    private fun write(c: Context, list: List<Account>, active: String?) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("label", it.label).put("detail", it.detail).put("key", it.key))
        }
        prefs(c).edit().putString("accounts", arr.toString()).putString("active", active).apply()
    }

    fun active(c: Context): Account? {
        val id = prefs(c).getString("active", null)
        val list = accounts(c)
        return list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }

    fun save(c: Context, a: Account) {
        val list = accounts(c).filter { it.id != a.id } + a
        write(c, list, a.id)
    }

    fun setActive(c: Context, id: String) = write(c, accounts(c), id)

    fun remove(c: Context, id: String) {
        val list = accounts(c).filter { it.id != id }
        val cur = prefs(c).getString("active", null)
        write(c, list, if (cur == id) list.firstOrNull()?.id else cur)
    }
}
