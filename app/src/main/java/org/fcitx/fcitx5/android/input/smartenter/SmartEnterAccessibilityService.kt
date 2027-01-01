/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.smartenter

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import java.lang.ref.WeakReference
import org.fcitx.fcitx5.android.input.smartenter.ComposerPolicy.Signal
import org.fcitx.fcitx5.android.input.smartenter.SmartEnterMatcher.SlotRect

/**
 * Optional helper for Smart Enter.
 *
 * It does nothing on its own: all accessibility events are ignored (they are only subscribed so that
 * the system node cache stays up to date), it keeps no state and logs nothing.
 * Only when the user presses the Smart Enter key in fcitx5, the IME (same process) asks it to look
 * at the app window once and click the button that looks like "Send" next to the focused input.
 * On X, that button is the composer Reply/Post control above the field, never the post overflow.
 */
class SmartEnterAccessibilityService : AccessibilityService() {

    private class AppRule(
        val ids: List<String> = emptyList(),
        val labels: List<String> = emptyList(),
    )

    companion object {
        @Volatile
        private var instanceRef: WeakReference<SmartEnterAccessibilityService>? = null

        val instance: SmartEnterAccessibilityService?
            get() = instanceRef?.get()

        private const val MAX_NODES = 3000

        private val TIKTOK_RULE = AppRule(
            labels = SmartEnterMatcher.TIKTOK_SEND_LABELS,
        )

        private val RULES = mapOf(
            "com.kakao.talk" to AppRule(
                ids = listOf("send", "send_button"),
                labels = listOf("전송", "send", "发送", "傳送", "送信")
            ),
            // DM send ids sit beside the field. Reply/Post (`tweet_button`) is the toolbar
            // button above the composer; its label is Reply / Post / 回复 / 发布, not "发送".
            SmartEnterMatcher.TWITTER to AppRule(
                ids = SmartEnterMatcher.TWITTER_SEND_IDS,
                labels = SmartEnterMatcher.TWITTER_LABELS,
            ),
            "jp.naver.line.android" to AppRule(
                ids = listOf("chathistory_send_button_image", "chathistory_send_button"),
                labels = listOf("send", "傳送", "发送", "送信", "전송")
            ),
            "com.instagram.android" to AppRule(
                ids = listOf("row_thread_composer_send_button_container", "row_thread_composer_button_send", "layout_comment_thread_post_button_click_area"),
                labels = listOf("send", "发送", "傳送", "送信", "보내기", "post", "发布")
            ),
            "com.google.android.apps.bard" to AppRule(
                labels = listOf("send message", "send prompt", "send", "submit", "发送消息", "发送提示", "发送", "傳送訊息", "傳送", "メッセージを送信", "送信", "메시지 보내기", "보내기")
            ),
            "com.google.android.googlequicksearchbox" to AppRule(
                labels = listOf("send message", "send prompt", "send", "submit", "发送消息", "发送提示", "发送", "傳送")
            ),
            "com.openai.chatgpt" to AppRule(
                labels = listOf("send prompt", "send message", "send", "发送提示", "发送消息", "发送", "傳送")
            ),
            SmartEnterMatcher.TIKTOK to TIKTOK_RULE,
            SmartEnterMatcher.TIKTOK_TRILL to TIKTOK_RULE,
            SmartEnterMatcher.DOUYIN to TIKTOK_RULE,
        )

        internal fun isChatApp(pkg: String) =
            pkg in RULES && pkg != "com.google.android.googlequicksearchbox"

        private fun isImageOrButton(node: AccessibilityNodeInfo): Boolean {
            val cls = node.className?.toString() ?: return false
            // TikTok's send arrow is a TuxIconView. The class name contains "Icon", not "Image".
            return cls.contains("Image") || cls.contains("Button") || cls.contains("Icon")
        }
    }

    sealed class Result {
        data class Clicked(val description: String) : Result()
        data class NotFound(val dump: String?) : Result()
        data object NoWindow : Result()
        data object PlainEnter : Result()
        data object Uncertain : Result()
        data object Aborted : Result()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // intentionally ignored: this service only acts on demand from the input method
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        instanceRef = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instanceRef = null
        super.onDestroy()
    }

    /** State belongs to a single key press. It is never retained by the service. */
    internal class Request(
        val packageName: String,
        val editorHint: String?,
        val chat: Boolean,
        val cursorAfterText: Boolean,
        val current: () -> Boolean
    ) {
        var input: AccessibilityNodeInfo? = null
    }

    private fun focusedRoot(): AccessibilityNodeInfo? {
        val apps = windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val foreground = apps.firstOrNull { it.isFocused } ?: apps.firstOrNull { it.isActive }
        if (foreground != null) return foreground.root
        // A keyboard touch can make the IME the active window.
        val withInput = apps.mapNotNull { it.root }.filter {
            it.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) != null
        }
        return if (withInput.isEmpty()) rootInActiveWindow else withInput.singleOrNull()
    }

    private fun hasClickAction(node: AccessibilityNodeInfo) =
        node.isClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }

    private fun slot(node: AccessibilityNodeInfo): SlotRect {
        val r = Rect().also { node.getBoundsInScreen(it) }
        return SlotRect(r.left, r.top, r.right, r.bottom)
    }

    private class Ctx(
        val request: Request,
        val root: AccessibilityNodeInfo,
        val focused: AccessibilityNodeInfo,
        val field: SlotRect,
        val window: SlotRect,
        val ancestors: Set<AccessibilityNodeInfo>,
        val chat: Boolean,
        val hasDraft: Boolean,
    ) {
        val pkg = request.packageName
        val rule = RULES[pkg]
        val twitter = pkg == SmartEnterMatcher.TWITTER
        val tiktok = SmartEnterMatcher.isTikTokFamily(pkg)

        fun owns(node: AccessibilityNodeInfo) =
            ComposerPolicy.sameWindow(pkg, node.packageName?.toString(), root.windowId, node.windowId)
    }

    private data class Candidate(
        val source: AccessibilityNodeInfo,
        val target: AccessibilityNodeInfo,
        val signal: Signal,
        val enabled: Boolean,
        val gesture: Boolean,
        val bounds: Rect,
    )

    private fun veto(ctx: Ctx, node: AccessibilityNodeInfo): Boolean {
        val id = node.viewIdResourceName
        val known = SmartEnterMatcher.idEntry(id) in ctx.rule?.ids.orEmpty()
        val blocked = if (ctx.twitter) {
            SmartEnterMatcher.isTwitterBlockedEntry(SmartEnterMatcher.idEntry(id)) ||
                SmartEnterMatcher.isGrokAnalyseId(id)
        } else SmartEnterMatcher.isBlocked(ctx.pkg, id)
        return blocked || (!known && ComposerPolicy.unsafeControl(id)) ||
            ComposerPolicy.unsafeControl(node.text) || ComposerPolicy.unsafeControl(node.contentDescription)
    }

    /** Do not mistake an unlabelled clickable wrapper around a mic, stop or + icon for Send. */
    private fun iconOnly(ctx: Ctx, node: AccessibilityNodeInfo, depth: Int = 0): Boolean {
        if (!ctx.owns(node) || node.isEditable || veto(ctx, node) || node.childCount > 4) return false
        val text = SmartEnterMatcher.norm(node.text)
        val desc = SmartEnterMatcher.norm(node.contentDescription)
        if (!SmartEnterMatcher.isRightSideSendLabel(text, desc)) return false
        if (depth >= 3) return node.childCount == 0
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: return false
            if (child.isVisibleToUser && (!child.isEnabled || !iconOnly(ctx, child, depth + 1))) return false
        }
        return true
    }

    private fun signal(ctx: Ctx, node: AccessibilityNodeInfo): Signal {
        val id = SmartEnterMatcher.idEntry(node.viewIdResourceName)
        if (id in ctx.rule?.ids.orEmpty()) return Signal.KNOWN_ID
        val labels = listOf(SmartEnterMatcher.norm(node.text), SmartEnterMatcher.norm(node.contentDescription))
        if (labels.any { SmartEnterMatcher.exactSend(it) }) return Signal.SEND
        // A resource id is useful when localization is missing, but never override an
        // unrelated user-visible label on a recycled send/stop control.
        val icon = labels.all { SmartEnterMatcher.isIgnorableIconDesc(it) || SmartEnterMatcher.isArrowGlyph(it) }
        if (icon && SmartEnterMatcher.isSendId(id)) return Signal.SEND
        if (ctx.chat && labels.any {
                if (ctx.tiktok) SmartEnterMatcher.isTikTokSendLabel(it)
                else it in ctx.rule?.labels.orEmpty() || SmartEnterMatcher.isExactPostLabel(it)
            }) return Signal.REPLY
        if (!icon) return Signal.NONE
        return if (labels.any { it.isNotEmpty() && !SmartEnterMatcher.isUnresolvedResourceDesc(it) })
            Signal.ARROW else Signal.ICON
    }

    /** Evaluate the label, its entire path to the composer, and the actual click target. */
    private fun candidate(ctx: Ctx, node: AccessibilityNodeInfo): Candidate? {
        if (!ctx.owns(node) || !node.isVisibleToUser || node.isEditable || node in ctx.ancestors) return null
        val box = slot(node)
        if (box.isEmpty()) return null
        val beside = ComposerPolicy.inSlot(box, ctx.field, ctx.window, false)
        val xSlot = ctx.twitter && SmartEnterMatcher.isTwitterComposerButton(box, ctx.field, ctx.window)
        val videoSlot = ctx.tiktok && SmartEnterMatcher.isTikTokSendColumn(box, ctx.field)
        if (!beside && !xSlot && !videoSlot) return null
        if (ctx.tiktok && !videoSlot) return null
        if (ctx.twitter && !xSlot) return null
        val kind = signal(ctx, node)
        if (kind == Signal.NONE) return null
        var cur: AccessibilityNodeInfo? = node
        var clickable: AccessibilityNodeInfo? = null
        var enabled = true
        var depth = 0
        while (cur != null && cur !in ctx.ancestors && depth++ < 40) {
            if (!ctx.owns(cur) || cur.isEditable || !cur.isVisibleToUser || veto(ctx, cur)) return null
            if (!cur.isEnabled) enabled = false
            if (clickable == null && hasClickAction(cur)) clickable = cur
            cur = cur.parent
        }
        val shared = cur?.takeIf { it in ctx.ancestors && it != ctx.focused } ?: return null
        val group = slot(shared)
        val local = shared != ctx.root && ComposerPolicy.localContainer(group, ctx.field, ctx.window)
        val area = if (local) group else ctx.window
        val icon = kind == Signal.ICON || kind == Signal.ARROW
        val xReply = ctx.twitter && !icon && xSlot && (kind == Signal.KNOWN_ID ||
            SmartEnterMatcher.isTwitterLocalComposer(group, ctx.field, ctx.window))

        fun eligible(bounds: SlotRect): Boolean {
            if (ctx.tiktok) return SmartEnterMatcher.isTikTokSendColumn(bounds, ctx.field)
            if (ctx.twitter && icon) return SmartEnterMatcher.isRightSideSendControl(bounds, ctx.field, ctx.window)
            if (xReply) return SmartEnterMatcher.isTwitterComposerButton(bounds, ctx.field, ctx.window)
            return ComposerPolicy.inSlot(bounds, ctx.field, area, icon)
        }

        if (!eligible(box)) return null
        val target = clickable?.takeIf { eligible(slot(it)) }
        if (icon) {
            if (!ComposerPolicy.allowArrow(ctx.chat, ctx.hasDraft, local, target != null, ctx.twitter || ctx.tiktok))
                return null
            if (target == null && !isImageOrButton(node) && node.childCount != 0) return null
            if (!iconOnly(ctx, target ?: node)) return null
        } else {
            // An unknown app must expose an actionable Send control near the input.
            // Never turn a random "Post" or "Reply" in a timeline into a submit action.
            if (!local && !xReply && !videoSlot && kind != Signal.KNOWN_ID &&
                (!ctx.chat || kind != Signal.SEND || target == null)) return null
            if (kind == Signal.REPLY && !local && !xReply && !videoSlot) return null
            if (target == null && !(xReply || videoSlot || (local && ctx.chat && isImageOrButton(node))))
                return null
        }
        val control = target ?: node
        val bounds = Rect().also { control.getBoundsInScreen(it) }
        return Candidate(node, control, kind, enabled, target == null, bounds)
    }

    /**
     * Start with the smallest relevant part of the view tree. Merged Compose hierarchies may
     * expose all controls as siblings of the field directly under a window-sized root.
     */
    private fun lookup(ctx: Ctx): Result {
        val choice = ComposerPolicy.Choice<AccessibilityNodeInfo>()
        val byTarget = mutableMapOf<AccessibilityNodeInfo, Candidate>()
        val seen = mutableSetOf<AccessibilityNodeInfo>()
        fun consider(node: AccessibilityNodeInfo) {
            if (!ctx.request.current() || !seen.add(node)) return
            val hit = candidate(ctx, node) ?: return
            choice.offer(hit.target, hit.signal, hit.enabled)
            val previous = byTarget[hit.target]
            if (previous == null || hit.signal > previous.signal) byTarget[hit.target] = hit
        }
        fun scan(start: AccessibilityNodeInfo, limit: Int): Boolean {
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(start)
            var visited = 0
            while (queue.isNotEmpty()) {
                if (visited++ >= limit || !ctx.request.current()) return false
                val node = queue.removeFirst()
                if (node == ctx.focused || node.isEditable) continue
                if (node !in ctx.ancestors) {
                    if (!node.isVisibleToUser) continue
                    val r = slot(node)
                    if (!r.isEmpty() && r.bottom < ctx.field.top && !ctx.twitter) continue
                    consider(node)
                }
                for (i in 0 until node.childCount) {
                    if (visited + queue.size >= limit) return false
                    node.getChild(i)?.let { queue.add(it) }
                }
            }
            return true
        }

        val local = ctx.ancestors.lastOrNull {
            it != ctx.root && it != ctx.focused && ComposerPolicy.localContainer(slot(it), ctx.field, ctx.window)
        }
        if (local != null && !scan(local, 256)) return Result.Uncertain

        // Direct id queries also find X's expanded Reply toolbar outside the local composer.
        for (id in ctx.rule?.ids.orEmpty()) {
            if (!ctx.request.current()) return Result.Aborted
            ctx.root.findAccessibilityNodeInfosByViewId("${ctx.pkg}:id/$id")?.forEach(::consider)
        }
        val first = choice.selected()?.let { byTarget[it] }
        val needOuter = ctx.chat && (local == null || (first == null && !choice.blocked())) ||
            (ctx.twitter && (first?.signal == Signal.ICON || first?.signal == Signal.ARROW))
        if (needOuter && !scan(ctx.root, MAX_NODES)) return Result.Uncertain
        if (ctx.chat && choice.selected() == null && !choice.blocked()) {
            // On some builds direct label queries find nodes omitted from traversal.
            for (label in ctx.rule?.labels.orEmpty()) {
                if (!ctx.request.current()) return Result.Aborted
                ctx.root.findAccessibilityNodeInfosByText(label)?.forEach(::consider)
            }
        }
        if (choice.blocked()) return Result.Uncertain
        val selected = choice.selected() ?: return Result.NotFound(null)
        return act(ctx, byTarget.getValue(selected))
    }

    /** A stale or changed button must not be clicked, even if it occupies the same coordinates. */
    private fun act(ctx: Ctx, hit: Candidate): Result {
        if (!ctx.request.current() || !ctx.focused.refresh() || !hit.source.refresh() ||
            !hit.target.refresh() || !ctx.focused.isFocused || !ctx.focused.isVisibleToUser ||
            ctx.focused.isPassword || !ctx.owns(ctx.focused)) return Result.Aborted
        val currentField = slot(ctx.focused)
        if (currentField.left != ctx.field.left || currentField.top != ctx.field.top ||
            currentField.right != ctx.field.right || currentField.bottom != ctx.field.bottom)
            return Result.Aborted
        val fresh = candidate(ctx, hit.source) ?: return Result.Aborted
        if (fresh != hit || !fresh.enabled || !fresh.target.isEnabled || !fresh.target.isVisibleToUser)
            return Result.Aborted
        val root = focusedRoot() ?: return Result.Aborted
        if (!ctx.owns(root) || root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) != ctx.focused ||
            !ctx.request.current()) return Result.Aborted

        // Exactly one dispatch. Never retry or synthesize Enter after attempting the action.
        val accepted = if (!fresh.gesture) {
            fresh.target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } else {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return Result.Uncertain
            val path = Path().apply {
                val x = fresh.bounds.exactCenterX()
                val y = fresh.bounds.exactCenterY()
                moveTo(x, y)
                lineTo(x + 1f, y)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0, 55)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            if (!ctx.request.current()) return Result.Aborted
            dispatchGesture(gesture, null, null)
        }
        return if (accepted) Result.Clicked(fresh.signal.name) else Result.Aborted
    }

    internal fun clickSendButton(request: Request, diagnostic: Boolean): Result {
        if (!request.current()) return Result.Aborted
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { clearCache() }
        val root = focusedRoot() ?: return Result.NoWindow
        if (!root.refresh()) return Result.NoWindow
        if (root.packageName?.toString() != request.packageName) return Result.Aborted
        val field = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return Result.NoWindow
        if (!field.refresh() || !field.isVisibleToUser || field.isPassword ||
            !ComposerPolicy.sameWindow(request.packageName, field.packageName?.toString(), root.windowId, field.windowId))
            return Result.Aborted
        if (request.input != null && request.input != field) return Result.Aborted
        request.input = field
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) field.hintText else null
        if (ComposerPolicy.excludedField(hint) || ComposerPolicy.excludedField(field.viewIdResourceName))
            return Result.PlainEnter
        val chat = request.chat || ComposerPolicy.chatField(hint) || ComposerPolicy.chatField(field.viewIdResourceName)
        // Some Compose fields omit their text from accessibility. In that case the IME
        // can still confirm that the cursor is past the start without requesting the draft.
        val hasDraft = chat && !(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && field.isShowingHintText) &&
            (field.text?.let { it.isNotBlank() && it.toString() != request.editorHint } ?: request.cursorAfterText)
        val ancestors = linkedSetOf<AccessibilityNodeInfo>()
        var cur: AccessibilityNodeInfo? = field
        while (cur != null && ancestors.size < 40 && ancestors.add(cur)) cur = cur.parent
        val ctx = Ctx(request, root, field, slot(field), slot(root), ancestors, chat, hasDraft)
        if (ctx.field.isEmpty() || ctx.window.isEmpty()) return Result.NoWindow
        val result = lookup(ctx)
        if (!request.current()) return Result.Aborted
        return if (diagnostic && result is Result.NotFound) Result.NotFound(dump(ctx)) else result
    }

    /** Opt-in diagnostics contain structural metadata only, never field text or descriptions. */
    private fun dump(ctx: Ctx): String = buildString {
        appendLine("Smart Enter · ${ctx.pkg} · API ${Build.VERSION.SDK_INT}")
        appendLine("window=${ctx.window.width}x${ctx.window.height} chat=${ctx.chat} draft=${ctx.hasDraft}")
        appendLine("field=${Rect().also { ctx.focused.getBoundsInScreen(it) }.toShortString()}")
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(ctx.root)
        var visited = 0
        while (queue.isNotEmpty() && visited++ < MAX_NODES && ctx.request.current()) {
            val node = queue.removeFirst()
            if (node.isEditable || node == ctx.focused) continue
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            if (!ctx.owns(node) || !node.isVisibleToUser || !(hasClickAction(node) || isImageOrButton(node)))
                continue
            val rect = Rect().also { node.getBoundsInScreen(it) }
            if (rect.isEmpty || rect.bottom < ctx.field.top - ctx.window.width / 4) continue
            append("bounds=${rect.toShortString()} enabled=${node.isEnabled} click=${hasClickAction(node)}")
            appendLine(" signal=${signal(ctx, node)} veto=${veto(ctx, node)}")
        }
    }
}
