package com.btcusdt.lab.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class WorkspaceBackupPreview(
    val valid: Boolean,
    val schemaVersion: Int = 1,
    val exportedAtMs: Long = 0L,
    val entryCount: Int = 0,
    val drawingsCount: Int = 0,
    val customScriptsCount: Int = 0,
    val notesCount: Int = 0,
    val alertsCount: Int = 0,
    val error: String? = null
)

object WorkspaceBackupManager {
    const val FORMAT_ID = "btclab-workspace-backup"
    const val SCHEMA_VERSION = 1

    private val SECRET_KEYS = setOf(
        "mt5_token",
        "mt5_metaapi_token",
        "mt5_bridge_token"
    )

    fun exportToJson(
        prefs: SharedPreferences,
        appVersionName: String = "1.0",
        excludeSecrets: Boolean = true
    ): String {
        val entries = JSONArray()
        for ((key, value) in prefs.all.toSortedMap()) {
            if (excludeSecrets && key in SECRET_KEYS) continue
            if (value == null) continue
            val obj = JSONObject().put("key", key)
            when (value) {
                is String -> obj.put("type", "STRING").put("value", value)
                is Int -> obj.put("type", "INT").put("value", value)
                is Long -> obj.put("type", "LONG").put("value", value)
                is Float -> obj.put("type", "FLOAT").put("value", value.toDouble())
                is Boolean -> obj.put("type", "BOOLEAN").put("value", value)
                is Set<*> -> {
                    val arr = JSONArray()
                    value.filterIsInstance<String>().forEach { arr.put(it) }
                    obj.put("type", "STRING_SET").put("value", arr)
                }
                else -> continue
            }
            entries.put(obj)
        }
        return JSONObject()
            .put("format", FORMAT_ID)
            .put("schemaVersion", SCHEMA_VERSION)
            .put("exportedAtMs", System.currentTimeMillis())
            .put("appVersionName", appVersionName)
            .put("excludeSecrets", excludeSecrets)
            .put("entries", entries)
            .toString(2)
    }

    fun inspectBackup(rawJson: String): WorkspaceBackupPreview {
        return runCatching {
            val root = JSONObject(rawJson)
            val fmt = root.optString("format", "")
            val ver = root.optInt("schemaVersion", 0)
            if (fmt != FORMAT_ID || ver <= 0 || ver > SCHEMA_VERSION) {
                return WorkspaceBackupPreview(valid = false, error = "Unsupported backup format ($fmt v$ver)")
            }
            val arr = root.optJSONArray("entries") ?: JSONArray()
            var drawings = 0
            var scripts = 0
            var notes = 0
            var alerts = 0
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                val k = e.optString("key", "")
                val v = e.optString("value", "")
                when {
                    k.startsWith("vela_drawings_") -> drawings += runCatching { JSONArray(v).length() }.getOrDefault(0)
                    k == "custom_pine_scripts_v1" -> scripts += runCatching { JSONArray(v).length() }.getOrDefault(0)
                    k == "journal_notes_v1" -> notes += runCatching { JSONArray(v).length() }.getOrDefault(0)
                    k.startsWith("price_alerts_") -> alerts += runCatching { JSONArray(v).length() }.getOrDefault(0)
                }
            }
            WorkspaceBackupPreview(
                valid = true,
                schemaVersion = ver,
                exportedAtMs = root.optLong("exportedAtMs", 0L),
                entryCount = arr.length(),
                drawingsCount = drawings,
                customScriptsCount = scripts,
                notesCount = notes,
                alertsCount = alerts
            )
        }.getOrElse {
            WorkspaceBackupPreview(valid = false, error = it.message ?: "Invalid .btclab JSON")
        }
    }

    fun restoreFromJson(prefs: SharedPreferences, rawJson: String): Result<Int> {
        return runCatching {
            val root = JSONObject(rawJson)
            val fmt = root.optString("format", "")
            val ver = root.optInt("schemaVersion", 0)
            require(fmt == FORMAT_ID && ver in 1..SCHEMA_VERSION) {
                "Invalid .btclab backup format ($fmt v$ver)"
            }
            val arr = root.getJSONArray("entries")
            val editor = prefs.edit()
            var count = 0
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val key = obj.getString("key")
                val type = obj.getString("type")
                when (type) {
                    "STRING" -> editor.putString(key, obj.getString("value"))
                    "INT" -> editor.putInt(key, obj.getInt("value"))
                    "LONG" -> editor.putLong(key, obj.getLong("value"))
                    "FLOAT" -> editor.putFloat(key, obj.getDouble("value").toFloat())
                    "BOOLEAN" -> editor.putBoolean(key, obj.getBoolean("value"))
                    "STRING_SET" -> {
                        val sArr = obj.getJSONArray("value")
                        val set = LinkedHashSet<String>(sArr.length())
                        for (j in 0 until sArr.length()) set.add(sArr.getString(j))
                        editor.putStringSet(key, set)
                    }
                    else -> continue
                }
                count++
            }
            check(editor.commit()) { "Failed committing restored preferences" }
            count
        }
    }

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("btc_lab_prefs", Context.MODE_PRIVATE)
}
