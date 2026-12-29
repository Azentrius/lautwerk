// SPDX-License-Identifier: Apache-2.0
package com.azentrius.lautwerk.car.controls

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.azentrius.lautwerk.car.LautwerkCarService
import com.azentrius.lautwerk.car.R
import com.azentrius.lautwerk.car.handoff.ExperimentScreenFactory
import com.azentrius.lautwerk.car.handoff.OfficialAssistant

/** Temporary framework UI, opened deliberately on the phone. No automatic permission requests. */
class NativeControlSetupActivity : Activity() {
    private val shortcuts by lazy { NativeShortcuts(applicationContext) }
    private val assist by lazy { NativeAssist(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!ExperimentScreenFactory.nativeControlsEnabled(this)) { finish(); return }
        title = getString(R.string.native_control_title)
    }

    override fun onResume() {
        super.onResume()
        if (!ExperimentScreenFactory.nativeControlsEnabled(this)) return
        render()
    }

    private fun render() {
        NativeControls.setupChanged()
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val gap = (12 * resources.displayMetrics.density).toInt()
        fun text(id: Int) {
            layout.addView(TextView(this).apply { setText(id); setPadding(0, gap, 0, gap) })
        }
        fun button(label: String, action: () -> Unit) {
            layout.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        }
        text(R.string.native_setup_disclosure)
        text(R.string.native_assist_guide)
        if (shortcuts.hasAccess()) {
            button(getString(R.string.native_pin_claude)) {
                choose(OfficialAssistant.CLAUDE) { choice ->
                    confirm(R.string.native_pin_details, R.string.native_pin_action) {
                        if (shortcuts.pinClaude(choice)) {
                            render()
                            message(R.string.native_pin_saved)
                        } else message(R.string.native_blocked)
                    }
                }
            }
        }
        if (shortcuts.pinSaved) {
            button(getString(R.string.native_unpin_claude)) {
                when {
                    !shortcuts.hasAccess() -> message(R.string.native_needs_role)
                    shortcuts.unpinClaude() -> { render(); message(R.string.native_pin_removed) }
                    else -> message(R.string.native_blocked)
                }
            }
        }
        if (assist.selected) {
            button(getString(R.string.native_assist_disable)) { assist.selected = false; render() }
        } else {
            button(getString(R.string.native_assist_enable)) {
                confirm(R.string.native_assist_details, R.string.native_enable) {
                    assist.selected = true
                    render()
                }
            }
        }
        button(getString(R.string.native_role_settings)) {
            confirm(R.string.native_role_disclosure) { openSettings(Settings.ACTION_VOICE_INPUT_SETTINGS) }
        }
        button(getString(R.string.native_check_setup)) { checkSetup() }
        button(getString(R.string.native_listener_settings)) {
            confirm(R.string.native_listener_disclosure) { openSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
        }
        if (!assist.selected && shortcuts.hasAccess()) OfficialAssistant.entries.forEach { target ->
            button(getString(R.string.native_choose_shortcut, target.displayName())) {
                choose(target) { choice ->
                    shortcuts.select(target, choice)
                    render()
                    message(R.string.native_shortcut_saved)
                }
            }
        }
        setContentView(ScrollView(this).apply {
            setPadding(gap, gap, gap, gap)
            if (Build.VERSION.SDK_INT >= 30) setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(gap + bars.left, gap + bars.top, gap + bars.right, gap + bars.bottom)
                insets
            }
            addView(layout)
        })
    }

    private fun checkSetup() {
        val controls = NativeControls.port(this)
        val report = OfficialAssistant.entries.joinToString("\n") { target ->
            val result = controls.readiness(target)
            val status = when {
                result != NativeResult.READY -> result.message()
                controls.usesAssist(target) -> R.string.native_assist_ready
                controls.usesPin(target) -> R.string.native_pin_ready
                else -> result.message()
            }
            Log.i(LautwerkCarService.TAG, "control.setup target=${target.name} result=$result " +
                "assist=${controls.usesAssist(target)} pin=${controls.usesPin(target)} host=${shortcuts.hasAccess()}")
            "${target.displayName()}: ${getString(status)}"
        }
        AlertDialog.Builder(this).setMessage(report).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun choose(target: OfficialAssistant, save: (ShortcutInfo) -> Unit) {
        try {
            if (!shortcuts.hasAccess()) return message(R.string.native_needs_role)
            val choices = shortcuts.choices(target)
            if (choices.isEmpty()) return message(R.string.native_no_shortcuts)
            AlertDialog.Builder(this).setTitle(getString(R.string.native_choose_shortcut, target.displayName()))
                .setItems(choices.map { it.shortLabel.toString() }.toTypedArray()) { _, index ->
                    try { save(choices[index]) } catch (_: Exception) { message(R.string.native_blocked) }
                }.setNegativeButton(android.R.string.cancel, null).show()
        } catch (_: Exception) { message(R.string.native_blocked) }
    }

    private fun confirm(text: Int, positive: Int = R.string.native_continue, action: () -> Unit) {
        AlertDialog.Builder(this).setMessage(text).setPositiveButton(positive) { _, _ -> action() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }
    private fun openSettings(action: String) {
        try { startActivity(Intent(action)) } catch (_: Exception) { message(R.string.native_blocked) }
    }
    private fun message(text: Int) { AlertDialog.Builder(this).setMessage(text).setPositiveButton(android.R.string.ok, null).show() }
}
