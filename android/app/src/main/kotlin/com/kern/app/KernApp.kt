package com.kern.app

import android.app.Application
import com.kern.core.AppContainer
import com.kern.core.KernContainerOwner

class KernApp : Application(), KernContainerOwner {
    override lateinit var container: AppContainer

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
