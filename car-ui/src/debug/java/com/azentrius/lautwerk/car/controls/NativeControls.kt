// SPDX-License-Identifier: Apache-2.0
package com.azentrius.lautwerk.car.controls

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.azentrius.lautwerk.car.LautwerkCarService
import com.azentrius.lautwerk.car.handoff.OfficialAssistant
import com.azentrius.lautwerk.voice.ControlLeaseStore
import java.io.Closeable

enum class NativeResult {
    READY, NEEDS_ROLE, NEEDS_LISTENER, NEEDS_SHORTCUT, LOCKED, BUSY,
    NEEDS_CHATGPT, NEEDS_PRIVACY, NEEDS_PIN, ASSIST_WAITING, ASSIST_ACCEPTED, ASSIST_FAILED,
    START_REQUESTED, END_REQUESTED, UNAVAILABLE, BLOCKED, RELEASE_FAILED
}

interface NativeControlPort {
    fun usesAssist(target: OfficialAssistant): Boolean = false
    fun usesPin(target: OfficialAssistant): Boolean = false
    fun assistStatus(): NativeResult? = null
    fun cancelPendingAssist() = Unit
    fun readiness(target: OfficialAssistant): NativeResult
    fun start(target: OfficialAssistant): NativeResult
    fun ticket(target: OfficialAssistant): ControlLeaseStore.Ticket?
    fun end(ticket: ControlLeaseStore.Ticket): NativeResult
    fun observe(changed: () -> Unit): Closeable
}

/** In-process state only. Holds no notification body, transcript, private intent or session token. */
object NativeControls {
    private val assistGate = AssistRequestGate()
    private val leases = ControlLeaseStore<PendingIntent>()
    private val listeners = mutableSetOf<() -> Unit>()
    private var service: NativeControlListener? = null
    private var startPending = false
    private val main = Handler(Looper.getMainLooper())
    private val expire = Runnable { assistGate.cancel(); startPending = false; notifyChanged() }

    fun connect(source: NativeControlListener) {
        assistGate.cancel()
        service = source
        refresh()
        notifyChanged()
    }
    fun disconnect(source: NativeControlListener) {
        if (service !== source) return
        service = null; leases.clear(); startPending = false
        main.removeCallbacks(expire); assistGate.cancel(); notifyChanged()
    }
    fun changed(source: NativeControlListener) { if (service === source) { refresh(); notifyChanged() } }
    private fun notifyChanged() { listeners.toList().forEach { it() } }
    internal fun setupChanged() { assistGate.cancel(); notifyChanged() }

    private fun refresh(): Boolean {
        val source = service ?: return false
        return try {
            if (!source.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(
                    ComponentName(source, NativeControlListener::class.java))) {
                disconnect(source); false
            } else {
                val records = source.readControls()
                leases.retain(records.map { it.key }.toSet())
                records.forEach { leases.update(it.key, it.target.ordinal, it.postedAt, it.action) }
                if (leases.hasRecords) {
                    startPending = false
                    main.removeCallbacks(expire)
                    assistGate.cancel()
                }
                true
            }
        } catch (_: Exception) { disconnect(source); false }
    }

    internal fun assistPending(id: String) = assistGate.pending(id)
    internal fun cancelAssist(id: String) = assistGate.cancel(id)
    internal fun showAssistOnce(id: String, app: Context, invoke: () -> Boolean): Boolean =
        assistGate.consume(id, {
            refresh() && startPending && !leases.hasRecords &&
                NativeAssist(app).readiness() == NativeResult.READY
        }, invoke)

    fun port(context: Context): NativeControlPort = object : NativeControlPort {
        private val app = context.applicationContext
        private val shortcuts = NativeShortcuts(app)
        private val assist = NativeAssist(app)
        private var status: NativeResult? = null
        override fun usesAssist(target: OfficialAssistant) =
            target == OfficialAssistant.CHATGPT && assist.selected
        override fun usesPin(target: OfficialAssistant) = shortcuts.usesPin(target)
        override fun assistStatus() = status
        override fun cancelPendingAssist() = assistGate.cancelOwner(this)

        override fun readiness(target: OfficialAssistant): NativeResult {
            if (shortcuts.locked()) return NativeResult.LOCKED
            val route = if (usesAssist(target)) assist.readiness() else shortcuts.readiness(target)
            return when {
                route != NativeResult.READY -> route
                !refresh() -> NativeResult.NEEDS_LISTENER
                startPending || leases.hasRecords -> NativeResult.BUSY
                else -> NativeResult.READY
            }
        }

        private fun requestAssist(): NativeResult {
            status = NativeResult.ASSIST_WAITING
            val token = assistGate.issue(this) { result ->
                status = result
                Log.i(LautwerkCarService.TAG, "control.showAssist result=$result")
                if (result == NativeResult.ASSIST_FAILED) {
                    startPending = false
                    main.removeCallbacks(expire)
                }
                main.post { notifyChanged() }
            }
            return try {
                NativeAssistActivity.launch(app, token)
                main.postDelayed({ assistGate.cancel(token) }, AssistRequestGate.TIMEOUT_MS)
                NativeResult.START_REQUESTED
            } catch (_: Exception) {
                assistGate.cancel(token)
                NativeResult.BLOCKED
            }
        }
        override fun start(target: OfficialAssistant): NativeResult {
            val ready = readiness(target)
            if (ready != NativeResult.READY) return ready
            startPending = true
            status = null
            val result = if (usesAssist(target)) requestAssist() else shortcuts.start(target)
            if (result == NativeResult.START_REQUESTED) main.postDelayed(expire, 15_000) else startPending = false
            Log.i(LautwerkCarService.TAG, "control.start target=${target.name} result=$result")
            notifyChanged()
            return result
        }
        override fun ticket(target: OfficialAssistant): ControlLeaseStore.Ticket? =
            if (refresh()) leases.ticket(target.ordinal) else null

        override fun end(ticket: ControlLeaseStore.Ticket): NativeResult {
            // Re-query current controls and revalidate the rendered lease immediately before send.
            if (!refresh()) return NativeResult.NEEDS_LISTENER
            val action = leases.consume(ticket) ?: return NativeResult.UNAVAILABLE
            val result = try { action.send(); NativeResult.END_REQUESTED }
                catch (_: PendingIntent.CanceledException) { NativeResult.UNAVAILABLE }
                catch (_: Exception) { NativeResult.BLOCKED }
            Log.i(LautwerkCarService.TAG, "control.end target=${ticket.target} result=$result")
            notifyChanged()
            return result
        }
        override fun observe(changed: () -> Unit): Closeable {
            listeners.add(changed)
            return Closeable { listeners.remove(changed) }
        }
    }
}
