package com.inspect4d.planner

import android.app.Application
import android.content.Context

/**
 * Loads the DJI SDK's helper, but never lets it trap the app in a crash loop:
 * if the app died while loading it, this version skips it from then on and drone features turn off.
 */
object SdkGuard {
    private const val PREFS = "inspect4d_sdk"
    private const val LOADING = "helper_loading_version"
    private const val FAILED = "helper_failed_version"

    @Volatile var helperLoaded = false
        private set
    @Volatile var problem: String? = null
        private set

    fun installHelper(app: Application) {
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val version = BuildConfig.VERSION_CODE
        if (prefs.getInt(FAILED, -1) == version) {
            problem = "The DJI SDK closed the app while loading, so drone features are off in this version. Map Plan still works."
            return
        }
        if (prefs.getInt(LOADING, -1) == version) {
            prefs.edit().putInt(FAILED, version).remove(LOADING).commit()
            problem = "The DJI SDK closed the app while loading last time, so drone features are off in this version. Map Plan still works."
            return
        }
        prefs.edit().putInt(LOADING, version).commit()   // written before loading, so a native crash leaves it behind
        try {
            com.cySdkyc.clx.Helper.install(app)
            helperLoaded = true
        } catch (t: Throwable) {
            problem = "The DJI SDK could not load: ${t.javaClass.simpleName}: ${t.message}"
            CrashLog.save(app, "DJI SDK helper", t)
        }
        prefs.edit().remove(LOADING).commit()
    }
}
