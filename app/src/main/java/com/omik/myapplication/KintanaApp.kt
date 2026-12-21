package com.omik.myapplication

import android.app.Application
import com.omik.myapplication.data.update.UpdateCheckWorker
import com.omik.myapplication.data.update.UpdateNotifier

class KintanaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        UpdateNotifier.createChannel(this)
        UpdateCheckWorker.schedule(this)
    }
}
