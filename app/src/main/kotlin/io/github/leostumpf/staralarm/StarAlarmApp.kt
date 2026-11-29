package io.github.leostumpf.staralarm

import android.app.Application
import io.github.leostumpf.staralarm.data.Repository
import io.github.leostumpf.staralarm.work.Notifications
import io.github.leostumpf.staralarm.work.Scheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StarAlarmApp : Application() {
    val repo by lazy { Repository(this) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        scope.launch { Scheduler.ensure(this@StarAlarmApp, repo.currentSettings()) }
    }
}
