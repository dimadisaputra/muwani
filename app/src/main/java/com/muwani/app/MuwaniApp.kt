package com.muwani.app

import android.app.Application
import com.muwani.app.data.AppContainer

class MuwaniApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
