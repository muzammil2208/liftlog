package com.liftlog.app

import android.app.Application
import com.liftlog.app.data.Repository
import com.liftlog.app.service.WorkoutService

class LiftLogApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repository.init(this)
        WorkoutService.createChannels(this)
    }
}
