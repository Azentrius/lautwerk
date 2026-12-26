// SPDX-License-Identifier: Apache-2.0
package com.azentrius.lautwerk.car.controls

import android.app.KeyguardManager
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import android.os.Build
import com.azentrius.lautwerk.car.handoff.ExperimentScreenFactory
import com.azentrius.lautwerk.car.handoff.OfficialAssistant

/** Public voice entries observed on this Pixel; no intents, extras or conversation shortcut use. */
class NativeShortcuts(private val context: Context) {
    private val launcher = context.getSystemService(LauncherApps::class.java)
    private val preferences = context.getSharedPreferences("native_control_shortcuts_v1", Context.MODE_PRIVATE)
    private val claude = OfficialAssistant.CLAUDE
    private val assist = NativeAssist(context)
    fun hasAccess(): Boolean = ExperimentScreenFactory.nativeControlsEnabled(context) &&
        runCatching { launcher.hasShortcutHostPermission() }.getOrDefault(false)
    fun locked(): Boolean = context.getSystemService(KeyguardManager::class.java).isDeviceLocked

    fun choices(assistant: OfficialAssistant): List<ShortcutInfo> {
        if (Build.VERSION.SDK_INT < 30 || !hasAccess() || locked()) return emptyList()
        return launcher.getShortcuts(LauncherApps.ShortcutQuery().setPackage(assistant.packageName)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC), Process.myUserHandle())
            .orEmpty().filter { it.`package` == assistant.packageName && it.userHandle == Process.myUserHandle() &&
                (it.isDeclaredInManifest || it.isDynamic) && it.isEnabled && it.locusId == null &&
                it.categories?.contains(ShortcutInfo.SHORTCUT_CATEGORY_CONVERSATION) != true &&
                allowedLabel(assistant, it.shortLabel?.toString().orEmpty()) }
    }

    @Suppress("DEPRECATION")
    private fun version(assistant: OfficialAssistant): Long =
        context.packageManager.getPackageInfo(assistant.packageName, 0).longVersionCode

    fun select(assistant: OfficialAssistant, choice: ShortcutInfo) {
        require(choices(assistant).any { it.id == choice.id })
        preferences.edit().putString(assistant.name, choice.id)
            .putLong("${assistant.name}.version", version(assistant)).apply()
    }

    fun configured(assistant: OfficialAssistant): Boolean = runCatching {
        preferences.contains(assistant.name) &&
            preferences.getLong("${assistant.name}.version", -1) == version(assistant)
    }.getOrDefault(false)

    val pinSaved: Boolean get() = preferences.contains(PIN)

    @Suppress("DEPRECATION")
    private fun lastUpdate(): Long = context.packageManager.getPackageInfo(claude.packageName, 0).lastUpdateTime

    // This query is limited to this host's own pins. pinShortcuts replaces the entire set.
    private fun pins(): List<String> = checkNotNull(launcher.getShortcuts(
        LauncherApps.ShortcutQuery().setPackage(claude.packageName)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED),
        Process.myUserHandle()
    )).filter { it.`package` == claude.packageName && it.userHandle == Process.myUserHandle() && it.isPinned }
        .map { it.id }

    /** User-confirmed pin only. No PendingIntent is obtained or transferred across roles. */
    fun pinClaude(choice: ShortcutInfo): Boolean = runCatching {
        val version = version(claude)
        val updated = lastUpdate()
        require(choices(claude).any { it.id == choice.id && it.`package` == choice.`package` })
        val old = preferences.getString(PIN, null)
        val ids = pins().filterNot { it == old || it == choice.id } + choice.id
        launcher.pinShortcuts(claude.packageName, ids, Process.myUserHandle())
        require(choice.id in pins())
        preferences.edit().putString(claude.name, choice.id)
            .putLong("${claude.name}.version", version)
            .putString(PIN, choice.id).putLong(PIN_UPDATED, updated).apply()
        true
    }.getOrDefault(false)

    fun unpinClaude(): Boolean = runCatching {
        require(hasAccess() && !locked())
        val id = requireNotNull(preferences.getString(PIN, null))
        val current = pins()
        if (id in current) launcher.pinShortcuts(claude.packageName, current - id, Process.myUserHandle())
        require(id !in pins())
        preferences.edit().remove(PIN).remove(PIN_UPDATED).apply()
        true
    }.getOrDefault(false)

    private fun validPin(): Boolean = runCatching {
        configured(claude) && pinMatches(preferences.getString(PIN, null),
            preferences.getString(claude.name, null), preferences.getLong(PIN_UPDATED, -1), lastUpdate())
    }.getOrDefault(false)

    fun usesPin(target: OfficialAssistant): Boolean =
        target == claude && assist.selected && assist.chatGptActive()

    fun readiness(target: OfficialAssistant): NativeResult = when {
        !ExperimentScreenFactory.nativeControlsEnabled(context) -> NativeResult.BLOCKED
        locked() -> NativeResult.LOCKED
        usesPin(target) -> if (validPin()) NativeResult.READY else NativeResult.NEEDS_PIN
        !hasAccess() -> NativeResult.NEEDS_ROLE
        !configured(target) -> NativeResult.NEEDS_SHORTCUT
        else -> NativeResult.READY
    }

    fun start(assistant: OfficialAssistant): NativeResult = try {
        val ready = readiness(assistant)
        when {
            ready != NativeResult.READY -> ready
            usesPin(assistant) -> {
                // Ask Android to enforce pin ownership. No shortcut enumeration under the new role.
                val id = requireNotNull(preferences.getString(PIN, null))
                check(validPin())
                launcher.startShortcut(claude.packageName, id, null, null, Process.myUserHandle())
                NativeResult.START_REQUESTED
            }
            else -> {
                val id = preferences.getString(assistant.name, null)
                val choice = choices(assistant).singleOrNull { it.id == id }
                if (choice == null) NativeResult.NEEDS_SHORTCUT else {
                    launcher.startShortcut(choice, null, null)
                    NativeResult.START_REQUESTED
                }
            }
        }
    } catch (_: Exception) { NativeResult.BLOCKED }

    companion object {
        private const val PIN = "claude.userConfirmedPin"
        private const val PIN_UPDATED = "claude.pinUpdated"
        fun pinMatches(pin: String?, selected: String?, pinnedAtUpdate: Long, lastUpdate: Long) =
            !pin.isNullOrBlank() && pin == selected && pinnedAtUpdate > 0 && pinnedAtUpdate == lastUpdate
        // Observed public launcher labels, not private IDs or undocumented component names.
        // Other localizations/labels require a new explicit compatibility observation.
        fun allowedLabel(assistant: OfficialAssistant, label: String): Boolean = when (assistant) {
            OfficialAssistant.CHATGPT -> label == "Audio"
            OfficialAssistant.CLAUDE -> label == "Sprachmodus starten"
        }
    }
}
