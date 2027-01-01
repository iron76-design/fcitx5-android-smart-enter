/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.smartenter

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.fcitx.fcitx5.android.data.prefs.AppPrefs
import org.fcitx.fcitx5.android.input.keyboard.SmartEnterMode

/** Chooses a route without examining any text the user has typed. */
object SmartEnter {

    private val prefs by lazy { AppPrefs.getInstance().keyboard }

    private var cachedRaw: String? = null
    private var cachedSet: Set<String> = emptySet()

    private fun packageSet(): Set<String> {
        val raw = prefs.smartEnterPackages.getValue()
        if (raw != cachedRaw) {
            cachedRaw = raw
            cachedSet = SmartEnterMatcher.parsePackageList(raw).toSet()
        }
        return cachedSet
    }

    /**
     * v2.1 persisted the default list without TikTok or Douyin. Upgrade that saved list once,
     * so Enter in those comment boxes is handled without asking the user to edit the list.
     */
    private fun ensurePackageList() {
        val stored = prefs.smartEnterPackages.getValue()
        val upgraded = SmartEnterMatcher.upgradePackageList(
            stored,
            SmartEnterMatcher.LEGACY_V21_PACKAGES,
            SmartEnterMode.DEFAULT_PACKAGES
        )
        if (upgraded != stored) {
            prefs.smartEnterPackages.setValue(upgraded)
            cachedRaw = null
        }
    }

    enum class Route { DEFAULT, SEND, CHAT, PROBE }

    // PROBE can identify a Send control on demand in a previously unknown app. Keep the
    // ordinary return icon in an unclassified editor, including notes and documents.
    fun isActive(info: EditorInfo?): Boolean = when (route(info)) {
        Route.CHAT, Route.SEND -> true
        else -> false
    }

    fun route(info: EditorInfo?): Route {
        val pkg = info?.packageName ?: return Route.DEFAULT
        val mode = prefs.smartEnterMode.getValue()
        if (mode == SmartEnterMode.Off) return Route.DEFAULT
        if (mode == SmartEnterMode.ListedApps) {
            ensurePackageList()
            if (pkg !in packageSet()) return Route.DEFAULT
        }
        val type = info.inputType
        if (type and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return Route.DEFAULT
        val variation = type and InputType.TYPE_MASK_VARIATION
        when (variation) {
            InputType.TYPE_TEXT_VARIATION_NORMAL, InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
            InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE, InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT -> Unit
            else -> return Route.DEFAULT
        }
        if (ComposerPolicy.excludedField(info.hintText) || ComposerPolicy.excludedField(info.fieldName)) {
            return Route.DEFAULT
        }
        val action = info.imeOptions and EditorInfo.IME_MASK_ACTION
        // A custom action takes precedence over the standard action. Preserve Search, Next,
        // Go, Done and other editor-defined actions, even if NO_ENTER_ACTION is set.
        if (!info.actionLabel.isNullOrBlank() && info.actionId != EditorInfo.IME_ACTION_UNSPECIFIED) {
            return if (SmartEnterMatcher.exactSend(info.actionLabel)) Route.SEND else Route.DEFAULT
        }
        when (action) {
            EditorInfo.IME_ACTION_SEND -> return Route.SEND
            EditorInfo.IME_ACTION_NONE, EditorInfo.IME_ACTION_UNSPECIFIED -> Unit
            else -> return Route.DEFAULT
        }
        val chat = variation == InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE ||
            variation == InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE ||
            ComposerPolicy.chatField(info.hintText) || ComposerPolicy.chatField(info.fieldName) ||
            SmartEnterAccessibilityService.isChatApp(pkg) || mode == SmartEnterMode.ListedApps
        return if (chat) Route.CHAT else Route.PROBE
    }
}
