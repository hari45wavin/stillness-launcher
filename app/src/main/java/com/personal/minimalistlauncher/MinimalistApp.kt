package com.personal.minimalistlauncher

import android.app.Application
import com.personal.minimalistlauncher.data.AppRepository
import com.personal.minimalistlauncher.data.LauncherStore

class MinimalistApp : Application() {
    lateinit var store: LauncherStore
        private set
    lateinit var appRepository: AppRepository
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = LauncherStore(this)
        appRepository = AppRepository(this)
    }

    companion object {
        @Volatile
        lateinit var instance: MinimalistApp
            private set
    }
}
