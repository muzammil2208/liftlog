package com.liftlog.app

import android.app.Application
import com.liftlog.app.data.Repository
import com.liftlog.app.service.WorkoutService

import kotlinx.coroutines.launch

class LiftLogApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repository.init(this)
        WorkoutService.createChannels(this)
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            runCatching { com.liftlog.app.widget.WidgetPreviews.publishIfNeeded(this@LiftLogApp) }
        }
    }
}
