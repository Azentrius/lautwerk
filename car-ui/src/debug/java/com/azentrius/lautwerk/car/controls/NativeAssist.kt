// SPDX-License-Identifier: Apache-2.0
package com.azentrius.lautwerk.car.controls

import android.app.Activity
import android.app.KeyguardManager
import android.app.assist.AssistContent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.voice.VoiceInteractionService
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.TextView
import com.azentrius.lautwerk.car.LautwerkCarService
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

/** A committed frame alone can precede Android's server-side visibility decision. */
class AssistWindowGate(private val now: () -> Long = SystemClock::uptimeMillis) {
    enum class Step { WAIT, CALL, CANCEL }

    private var visibleSince: Long? = null
    private var finished = false

    fun check(pending: Boolean, visible: Boolean, entered: Boolean): Step {
        if (finished) return Step.CANCEL
        if (!pending || (!visible && visibleSince != null)) {
            finished = true
            return Step.CANCEL
        }
        if (!visible) return Step.WAIT
        val time = now()
        val start = visibleSince ?: time.also { visibleSince = it }
        // A window without an enter animation may never deliver the completion callback.
        val delay = if (entered) STABLE_MS else WITHOUT_CALLBACK_MS
        if (time - start < delay) return Step.WAIT
        finished = true
        return Step.CALL
    }

    companion object {
        const val STABLE_MS = 600L
        const val WITHOUT_CALLBACK_MS = 1_200L
    }
}

/** Private, content-free phone window. Only one explicit parked Start can authorize a call. */
class NativeAssistActivity : Activity() {
    private var id: String? = null
    private var resumed = false
    private var topResumed = Build.VERSION.SDK_INT < 29
    private var dispatched = false
    private var entered = false
    private val gate = AssistWindowGate()
    private val visibleArea = Rect()
    private val main = Handler(Looper.getMainLooper())
    private val timeout = Runnable { if (!dispatched) abort() }
    private val checkFrame = Runnable { checkWindow() }
    private val createdAt = SystemClock.uptimeMillis()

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
                val rendered = Runnable { checkWindow() }
                if (Build.VERSION.SDK_INT >= 29 && view.isHardwareAccelerated) {
                    view.viewTreeObserver.registerFrameCommitCallback(rendered)
                } else view.postOnAnimation(rendered)
                return true
            }
        })
        main.postDelayed(timeout, AssistRequestGate.TIMEOUT_MS)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        if (dispatched) finish()
    }

    @androidx.annotation.RequiresApi(29)
    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        if (topResumed && !isTopResumedActivity && !dispatched) abort()
        topResumed = isTopResumedActivity
    }

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        entered = true
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && dispatched) finish()
        else if (!hasFocus && !dispatched && id != null) abort()
    }

    private fun visibleNow(): Boolean {
        val decor = window.decorView
        return resumed && topResumed && !isFinishing && !isDestroyed && hasWindowFocus() &&
            decor.isAttachedToWindow && decor.windowVisibility == View.VISIBLE && decor.isShown &&
            decor.isLaidOut && decor.alpha > 0f && decor.getGlobalVisibleRect(visibleArea) &&
            !visibleArea.isEmpty
    }

    private fun checkWindow() {
        val token = id ?: return
        if (dispatched || isFinishing || isDestroyed) return
        when (gate.check(NativeControls.assistPending(token), visibleNow(), entered)) {
            AssistWindowGate.Step.WAIT -> {
                window.decorView.postOnAnimation(checkFrame)
                return
            }
            AssistWindowGate.Step.CANCEL -> return abort()
            AssistWindowGate.Step.CALL -> dispatched = true
        }
        main.removeCallbacks(timeout)
        val accepted = NativeControls.showAssistOnce(token, applicationContext) {
            // The final role, privacy and notification checks may themselves take time.
            if (!visibleNow()) return@showAssistOnce false
            Log.i(LautwerkCarService.TAG, "control.assistWindow callMs=${SystemClock.uptimeMillis() - createdAt} entered=$entered")
            showAssist(Bundle())
        }
        if (!accepted) finish()
        // If no overlay takes focus, dismiss the empty window without retrying.
        else window.decorView.postDelayed({ if (resumed && hasWindowFocus() && !isDestroyed) finish() }, 3000)
    }

    private fun abort() {
        val token = id
        id = null
        main.removeCallbacks(timeout)
        window.decorView.removeCallbacks(checkFrame)
        if (token != null) {
            Log.i(LautwerkCarService.TAG, "control.assistWindow cancelMs=${SystemClock.uptimeMillis() - createdAt} entered=$entered")
            NativeControls.cancelAssist(token)
        }
        if (!isFinishing && !isDestroyed) finish()
    }

    override fun onPause() {
        resumed = false
        if (!dispatched) abort()
        super.onPause()
    }

    override fun onDestroy() {
        main.removeCallbacks(timeout)
        window.decorView.removeCallbacks(checkFrame)
        if (!dispatched) id?.let { NativeControls.cancelAssist(it) }
        super.onDestroy()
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
