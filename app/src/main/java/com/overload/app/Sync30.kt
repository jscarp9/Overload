package com.overload.app

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.addJsonObject

/*
 * 0.30: every finished workout goes into the crew feed on its own — no more remembering to tap
 * Post to crew. Settings.ap30 tracks what's already been sent (session key -> a signature of its
 * sets, day and times), so edits to a workout update its post and nothing goes up twice. Workouts
 * already posted by hand before this existed are marked "manual" on first run and left alone.
 * Shares the server's "post" (single, for a workout just finished) and "post/bulk" (for backfilling
 * history) routes with the web app.
 */
private const val AP30_DAYS = 60L
private const val AP30_CHUNK = 15

/** A cheap local signature of a session's sets/day/times, to detect edits — never sent to the server. */
fun sig30(s: Session, unit: String): String {
    var h = 17
    h = h * 31 + s.ex.hashCode(); h = h * 31 + s.day.hashCode()
    h = h * 31 + (s.start ?: 0L).hashCode(); h = h * 31 + (s.end ?: 0L).hashCode(); h = h * 31 + unit.hashCode()
    return java.lang.Integer.toHexString(h)
}

class Ap30Service(private val vm: OverloadViewModel) {
    private val scope get() = vm.viewModelScope
    private var busy = false
    private var loop: Job? = null

    fun start() {
        loop?.cancel()
        loop = scope.launch { while (isActive) { delay(30_000); sync() } }
        scope.launch { delay(2500); sync() }
    }

    /** First run only: workouts already posted by hand are marked so they're never auto-posted again. */
    private fun ensureInit() {
        val st = vm.data.value.settings
        if (st.ap30.isNotEmpty()) return
        val seed = vm.data.value.sessions.filterValues { it.posted }.keys.associateWith { "manual" }
        vm.setSettings { it.copy(ap30 = seed.ifEmpty { mapOf("_init30" to "1") }) }
    }

    private fun candidates(): Map<String, Session> {
        val td = iso(today()); val from = iso(today().minusDays(AP30_DAYS))
        return vm.data.value.sessions.filter { (_, s) ->
            s.date >= from && s.ex.values.any { a -> a.any { x -> full(x) || timed(x) } } && !(s.end == null && s.date >= td)
        }
    }

    fun sync() {
        if (busy || !vm.crew.on || vm.data.value.plan == null) return
        busy = true
        scope.launch {
            try { run() } finally { busy = false }
        }
    }

    private suspend fun run() {
        ensureInit()
        val unit = vm.unit; val sent = vm.data.value.settings.ap30; val now = System.currentTimeMillis(); val td = iso(today())
        val fresh = mutableListOf<Triple<String, Session, String>>(); val back = mutableListOf<Triple<String, Session, String>>()
        candidates().forEach { (k, s) ->
            if (sent[k] == "manual") return@forEach
            val h = sig30(s, unit); if (sent[k] == h) return@forEach
            val isNew = sent[k] == null && s.end != null && now - s.end!! < 6 * 3_600_000L && s.date == td
            (if (isNew) fresh else back).add(Triple(k, s, h))
        }
        if (fresh.isEmpty() && back.isEmpty()) return
        fresh.forEach { (k, s, h) ->
            val r = vm.crew.call("post", buildJsonObject { put("post", buildJsonObject { put("type", "workout"); put("k", k); put("data", vm.crew.postData(s, k)) }) })
            if (r.err != null) return
            vm.setSettings { it.copy(ap30 = it.ap30 + (k to h)) }
            vm.update { d -> d.copy(sessions = d.sessions + (k to s.copy(posted = true))) }
        }
        back.sortedByDescending { it.second.date }.chunked(AP30_CHUNK).forEach { chunk ->
            val items = buildJsonArray { chunk.forEach { (k, s, _) -> addJsonObject {
                put("k", k); put("ts", s.end ?: s.start ?: toD(s.date).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()); put("data", vm.crew.postData(s, k))
            } } }
            val r = vm.crew.call("post/bulk", buildJsonObject { put("items", items) })
            if (r.err != null) return
            vm.setSettings { st -> st.copy(ap30 = st.ap30 + chunk.associate { (k, _, h) -> k to h }) }
            vm.update { d -> d.copy(sessions = d.sessions + chunk.associate { (k, s, _) -> k to s.copy(posted = true) }) }
        }
        if (vm.ui.value.tab == "crew" && vm.ui.value.sheet == null) vm.crew.sync(true)
    }
}
