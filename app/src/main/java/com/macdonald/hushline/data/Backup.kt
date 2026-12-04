package com.macdonald.hushline.data

import com.macdonald.hushline.core.Countries
import com.macdonald.hushline.core.PhoneNumbers
import com.macdonald.hushline.core.RuleInput
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** The message is written for the owner to read. */
class BackupException(message: String) : Exception(message)

/** Rules, always-allowed numbers and settings. The list of blocked calls and any pause are left out on purpose. */
data class Backup(
    val rules: List<RuleEntity>,
    val allowed: List<AllowedNumberEntity>,
    val settings: List<SettingEntity>,
    /** Entries in the file that make no sense and were left out. */
    val skipped: Int = 0,
) {
    fun toJson(): String {
        val app = settings.toAppSettings()
        val ruleItems = rules.map {
            JSONObject().put("prefix", it.prefix).put("note", it.label).put("enabled", it.enabled).put("silence", it.silence)
        }
        val allowedItems = allowed.map { JSONObject().put("number", it.number).put("note", it.label) }
        return JSONObject()
            .put("app", APP)
            .put("version", VERSION)
            .put("rules", JSONArray(ruleItems))
            .put("alwaysAllow", JSONArray(allowedItems))
            .put(
                "settings",
                JSONObject()
                    .put("blockForeign", app.blockForeign)
                    .put("trustedCodes", JSONArray(app.trustedCodes.sorted()))
                    .put("homeCode", app.homeCode)
                    .put("notifyBlocked", app.notifyBlocked)
                    .put("keepDays", app.keepDays ?: 0),
            )
            .toString(2)
    }

    companion object {
        private const val APP = "hushline"
        private const val VERSION = 1

        fun of(rules: List<RuleEntity>, allowed: List<AllowedNumberEntity>, settings: AppSettings) =
            Backup(rules, allowed, settings.toBackupEntities())

        /** Checks every entry as strictly as the editors do, so a damaged file cannot start blocking the wrong calls. */
        fun parse(text: String): Backup {
            try {
                val root = JSONObject(text)
                if (root.optString("app") != APP) throw BackupException("This is not a Hushline backup")
                if (root.getInt("version") > VERSION) {
                    throw BackupException("This backup was made by a newer version of Hushline")
                }
                val saved = root.getJSONObject("settings")
                val home = saved.getString("homeCode")
                if (!Countries.isCode(home)) throw BackupException("This backup is damaged")

                val ruleItems = root.getJSONArray("rules").objects()
                val rules = ruleItems.mapNotNull { item ->
                    (RuleInput.check(item.optString("prefix"), emptyList(), home) as? RuleInput.Valid)?.let {
                        RuleEntity(
                            prefix = it.prefix,
                            label = item.optString("note"),
                            enabled = item.optBoolean("enabled", true),
                            silence = item.optBoolean("silence", false),
                        )
                    }
                }.distinctBy { it.prefix }
                val allowedItems = root.getJSONArray("alwaysAllow").objects()
                val allowed = allowedItems.mapNotNull { item ->
                    PhoneNumbers.normalize(item.optString("number"), home)
                        ?.takeIf { it.startsWith("+") }
                        ?.let { AllowedNumberEntity(number = it, label = item.optString("note")) }
                }.distinctBy { it.number }

                val trusted = saved.optJSONArray("trustedCodes") ?: JSONArray()
                val settings = AppSettings(
                    blockForeign = saved.optBoolean("blockForeign", false),
                    homeCode = home,
                    notifyBlocked = saved.optBoolean("notifyBlocked", false),
                    trustedCodes = (0 until trusted.length()).map { trusted.optString(it) }.filter(Countries::isCode).toSet(),
                    keepDays = saved.optInt("keepDays", 0).takeIf { it > 0 },
                )
                val skipped = ruleItems.size - rules.size + allowedItems.size - allowed.size
                return Backup(rules, allowed, settings.toBackupEntities(), skipped)
            } catch (_: JSONException) {
                throw BackupException("This is not a Hushline backup, or it is damaged")
            }
        }

        private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    }
}
