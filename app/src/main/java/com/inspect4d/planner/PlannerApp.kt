package com.inspect4d.planner

import android.app.Application
import android.content.Context

class PlannerApp : Application() {

    override fun attachBaseContext(base: Context?) {
        super.attachBaseContext(base)
        // DJI Mobile SDK v5 must be loaded here, before anything else touches it.
        // SdkGuard skips it if it crashed the app last time, so the planner still opens.
        SdkGuard.installHelper(this)
    }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
