package io.github.leostumpf.staralarm.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.leostumpf.staralarm.StarAlarmApp
import io.github.leostumpf.staralarm.sky.Plan
import io.github.leostumpf.staralarm.sky.Settings
import io.github.leostumpf.staralarm.work.DailyWorker
import io.github.leostumpf.staralarm.work.Notifications
import io.github.leostumpf.staralarm.work.Scheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val plan: Plan? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val nightIndex: Int = 0,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as StarAlarmApp).repo
    val settings: StateFlow<Settings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            // Nach Änderungen an Standort/Sichtfeld kurz warten (Slider), dann neu rechnen.
            repo.settings.distinctUntilChanged { a, b -> a.copy(nightMode = false) == b.copy(nightMode = false) }.collect {
                recompute(it, refresh = false, debounce = true)
            }
        }
    }

    fun refresh() = settings.value?.let { recompute(it, refresh = true, debounce = false) }

    private fun recompute(s: Settings, refresh: Boolean, debounce: Boolean) {
        job?.cancel()
        job = viewModelScope.launch {
            if (debounce && _state.value.plan != null) delay(600)
            _state.update { it.copy(loading = true, error = null) }
            runCatching { repo.plan(s, days = DAYS, refresh = refresh) }
                .onSuccess { p -> _state.update { it.copy(plan = p, loading = false) } }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: e.toString()) } }
        }
    }

    fun selectNight(i: Int) = _state.update { it.copy(nightIndex = i) }

    fun update(f: (Settings) -> Settings) {
        val cur = settings.value ?: return
        val next = f(cur)
        viewModelScope.launch {
            repo.save(next)
            val schedule = cur.notifyEnabled != next.notifyEnabled || cur.notifyHour != next.notifyHour || cur.notifyMinute != next.notifyMinute
            if (schedule) Scheduler.ensure(getApplication(), next, replace = true)
        }
    }

    fun testNotification() {
        val s = settings.value ?: return
        viewModelScope.launch {
            val tonight = _state.value.plan?.nights?.firstOrNull()
            val msg = tonight?.let { Notifications.tonightMessage(it, s.copy(minScore = 0, maxCloudPct = 100)) }
                ?: ("StarAlarm" to "Heute Nacht steht nichts im Sichtfeld.")
            Notifications.show(getApplication(), 99, Notifications.CH_TONIGHT, msg.first, msg.second)
        }
    }

    fun runDailyNow() {
        val s = settings.value ?: return
        viewModelScope.launch { DailyWorker.runChecks(getApplication(), repo, s, force = true) }
    }

    companion object {
        const val DAYS = 30
    }
}
