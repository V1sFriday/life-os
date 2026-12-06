package cn.lifeos.app

import android.content.Context

/** Device-only presentation/update choices, separate from the user's life records. */
class AppOptions(context: Context) {
    private val prefs=context.getSharedPreferences("app-options",Context.MODE_PRIVATE)
    var previewStyle: Int
        get()=prefs.getInt("preview-style",0).coerceIn(0,2)
        set(value) {prefs.edit().putInt("preview-style",value.coerceIn(0,2)).apply()}
    var motionEnabled: Boolean
        get()=prefs.getBoolean("motion-enabled",true)
        set(value) { prefs.edit().putBoolean("motion-enabled",value).apply() }
    var updateUrl: String
        get()=prefs.getString("update-url",null).orEmpty().ifBlank { BuildConfig.DEFAULT_UPDATE_URL }
        set(value) { prefs.edit().putString("update-url",value).putLong("last-update-attempt",0).apply() }
    var autoCheck: Boolean
        get()=prefs.getBoolean("auto-check",false)
        set(value) { prefs.edit().putBoolean("auto-check",value).apply() }
    var lastUpdateAttempt: Long
        get()=prefs.getLong("last-update-attempt",0)
        set(value) { prefs.edit().putLong("last-update-attempt",value).apply() }
}
