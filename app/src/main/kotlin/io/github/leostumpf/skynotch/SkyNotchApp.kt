package io.github.leostumpf.skynotch

import android.app.Application
import io.github.leostumpf.skynotch.data.Repository
import io.github.leostumpf.skynotch.work.Notifications
import io.github.leostumpf.skynotch.work.Scheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SkyNotchApp : Application() {
    val repo by lazy { Repository(this) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        scope.launch { Scheduler.ensure(this@SkyNotchApp, repo.currentSettings()) }
    }
}
