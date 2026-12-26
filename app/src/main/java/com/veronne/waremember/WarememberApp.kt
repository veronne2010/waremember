package com.veronne.waremember

import android.app.Application
import com.veronne.waremember.notifications.NotificationHelper

class WarememberApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // I canali vanno creati prima di qualsiasi notifica.
        NotificationHelper.createChannels(this)
    }
}
