// SPDX-License-Identifier: Apache-2.0
package com.azentrius.lautwerk.car.controls

import android.app.Activity
import android.app.KeyguardManager
import android.app.assist.AssistContent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.TextView
import com.azentrius.lautwerk.car.R
import com.azentrius.lautwerk.car.handoff.ExperimentScreenFactory
import com.azentrius.lautwerk.car.handoff.OfficialAssistant
import java.util.UUID

/** A separate, explicit phone opt-in. Never infer consent from Android's assistant choice. */
class NativeAssist(private val app: Context) {
    private val prefs = app.getSharedPreferences("native_control_assist_v1", Context.MODE_PRIVATE)
    var selected: Boolean
        get() = prefs.getBoolean("showAssist", false)
        set(value) { prefs.edit().putBoolean("showAssist", value).apply() }

    @Suppress("DEPRECATION")
    fun chatGptActive(): Boolean = runCatching {
        val pkg = OfficialAssistant.CHATGPT.packageName
        val selector = Intent(VoiceInteractionService.SERVICE_INTERFACE).setPackage(pkg)
        app.packageManager.queryIntentServices(selector, 0).any { match ->
            val info = match.serviceInfo ?: return@any false
            info.enabled && info.packageName == pkg &&
                info.permission == "android.permission.BIND_VOICE_INTERACTION" &&
                VoiceInteractionService.isActiveService(app, ComponentName(pkg, info.name))
        }
    }.getOrDefault(false)

    fun readiness(): NativeResult = when {
        !ExperimentScreenFactory.nativeControlsEnabled(app) || !selected -> NativeResult.BLOCKED
        app.getSystemService(KeyguardManager::class.java).isDeviceLocked -> NativeResult.LOCKED
        !chatGptActive() -> NativeResult.NEEDS_CHATGPT
        // showAssist asks for context. Unknown or unreadable settings must block the request.
        !runCatching {
            Settings.Secure.getInt(app.contentResolver, "assist_structure_enabled", -1) == 0 &&
                Settings.Secure.getInt(app.contentResolver, "assist_screenshot_enabled", -1) == 0
        }.getOrDefault(false) -> NativeResult.NEEDS_PRIVACY
        else -> NativeResult.READY
    }
}

/** Main-thread only. Losing the process, owner, deadline or listener invalidates the launch. */
class AssistRequestGate(private val now: () -> Long = SystemClock::elapsedRealtime) {
    private class Request(val owner: Any, val expires: Long, val report: (NativeResult) -> Unit) {
        val id = UUID.randomUUID().toString()
    }
    private var request: Request? = null

    fun issue(owner: Any, report: (NativeResult) -> Unit): String {
        check(request == null)
        return Request(owner, now() + TIMEOUT_MS, report).also { request = it }.id
    }

    fun pending(id: String): Boolean = request?.let { it.id == id && now() < it.expires } == true

    fun cancelOwner(owner: Any) {
        request?.takeIf { it.owner === owner }?.let { cancel(it.id) }
    }

    fun cancel(id: String? = request?.id) {
        val current = request ?: return
        if (id != current.id) return
        request = null
        current.report(NativeResult.ASSIST_FAILED)
    }

    fun consume(id: String, allowed: () -> Boolean, invoke: () -> Boolean): Boolean {
        val current = request ?: return false
        if (current.id != id) return false
        request = null
        val accepted = runCatching {
            now() < current.expires && allowed() && now() < current.expires && invoke()
        }.getOrDefault(false)
        current.report(if (accepted) NativeResult.ASSIST_ACCEPTED else NativeResult.ASSIST_FAILED)
        return accepted
    }

    companion object { const val TIMEOUT_MS = 6_000L }
}

/** Private, content-free phone window. Only one explicit parked Start can authorize a call. */
class NativeAssistActivity : Activity() {
    private var id: String? = null
    private var resumed = false
    private var dispatched = false
    private var frameReady = false
    private var scheduled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        val token = intent.getStringExtra(EXTRA)
        if (savedInstanceState != null || token == null || !NativeControls.assistPending(token)) {
            finish()
            return
        }
        id = token
        // Never expose even the transient request identifier to the assistant.
        intent.removeExtra(EXTRA)
        val view = TextView(this).apply {
            gravity = android.view.Gravity.CENTER
            setText(R.string.native_assist_window)
            textSize = 20f
        }
        setContentView(view)
        // Android checks actual window visibility as well as focus. Wait for a rendered frame.
        view.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                view.viewTreeObserver.removeOnPreDrawListener(this)
                val rendered = Runnable { frameReady = true; schedule() }
                if (Build.VERSION.SDK_INT >= 29 && view.isHardwareAccelerated) {
                    view.viewTreeObserver.registerFrameCommitCallback(rendered)
                } else view.postOnAnimation(rendered)
                return true
            }
        })
        view.postDelayed({ if (!dispatched) abort() }, AssistRequestGate.TIMEOUT_MS)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (dispatched) finish() else schedule()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && dispatched) finish()
        else if (hasFocus) schedule()
        else if (!dispatched && id != null) abort()
    }

    private fun schedule() {
        val token = id ?: return
        if (dispatched || scheduled || !frameReady || !resumed || !hasWindowFocus() || isFinishing) return
        scheduled = true
        window.decorView.postOnAnimation {
            if (isFinishing || isDestroyed || !resumed || !hasWindowFocus()) {
                abort()
                return@postOnAnimation
            }
            dispatched = true
            val accepted = NativeControls.showAssistOnce(token, applicationContext) { showAssist(Bundle()) }
            if (!accepted) finish()
            // If no overlay takes focus, dismiss the empty window without retrying.
            else window.decorView.postDelayed({ if (resumed && hasWindowFocus() && !isDestroyed) finish() }, 3000)
        }
    }

    private fun abort() {
        id?.let { NativeControls.cancelAssist(it) }
        if (!isFinishing && !isDestroyed) finish()
    }

    override fun onPause() {
        resumed = false
        if (!dispatched) abort()
        super.onPause()
    }

    override fun onProvideAssistData(data: Bundle) = data.clear()
    override fun onProvideAssistContent(content: AssistContent) { content.intent = Intent() }

    companion object {
        private const val EXTRA = "nativeAssistRequest"
        fun launch(app: Context, token: String) {
            app.startActivity(Intent(app, NativeAssistActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                .putExtra(EXTRA, token))
        }
    }
}
