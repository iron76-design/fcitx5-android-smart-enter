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
import kotlin.math.abs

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

    /**
     * Known send buttons of some apps. Resource ids are matched by their entry name (after ":id/"),
     * descriptions are matched against contentDescription / short text, case-insensitively.
     * These come from public automation scripts and may change with app updates;
     * the generic heuristic runs afterwards anyway.
     */
    private class AppRule(
        val ids: List<String> = emptyList(),
        val labels: List<String> = emptyList(),
        // click the rightmost unlabeled image button in the input row (eg. TikTok's send arrow)
        val unlabeledRightmost: Boolean = false
    )

    companion object {
        @Volatile
        private var instanceRef: WeakReference<SmartEnterAccessibilityService>? = null

        val instance: SmartEnterAccessibilityService?
            get() = instanceRef?.get()

        private const val MAX_NODES = 3000

        private val TIKTOK_RULE = AppRule(
            labels = SmartEnterMatcher.TIKTOK_SEND_LABELS,
            // the arrow at the right of the comment field often has no text
            unlabeledRightmost = true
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

        // view id tokens, eg. "send_button", "btnSend", "chat_send"; but not "sender_name"
        private val SEND_ID_TOKENS = setOf("send", "submit")
        private val POST_ID_TOKENS = setOf("post", "reply", "tweet", "comment")
        private val BUTTON_ID_TOKENS = setOf("button", "btn")

        // never click these even if they also match.
        // "更多" / "more options" are the post overflow (···), whose description often also
        // contains "post" ("More options for this post").
        private val NEGATIVE_PARTS = listOf(
            "voice", "audio", "record", "mic", "sticker", "emoji", "gif", "camera", "photo",
            "gallery", "attach", "heart", "語音", "语音", "录音", "貼圖", "贴图",
            "表情", "相机", "相機", "照片", "图片", "圖片", "음성", "스티커", "이모티콘", "사진", "スタンプ",
            "音声", "写真", "schedule", "定时", "later", "@", "mention", "提及",
            "更多", "more options", "overflow"
        )
        private val NEGATIVE_ID_TOKENS = setOf(
            "voice", "audio", "record", "mic", "sticker", "emoji", "emoticon", "gif", "camera",
            "gallery", "attach", "media", "plus", "more", "at", "mention", "like", "keyboard",
            "overflow", "curation", "caret", "bookmark", "retweet", "grok"
        )

        private fun idEntry(node: AccessibilityNodeInfo) =
            SmartEnterMatcher.idEntry(node.viewIdResourceName)

        private fun idTokens(rawId: String) = SmartEnterMatcher.idTokens(rawId)

        private fun containsAny(s: String, parts: List<String>) = parts.any { s.contains(it) }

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

    /**
     * The window to search in. While the user is touching the keyboard, "active window" may be the
     * input method window, so look for the application window of [packageName] that holds input focus.
     */
    private fun findAppRoot(packageName: String): AccessibilityNodeInfo? {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        runCatching {
            windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.forEach { w ->
                val r = w.root ?: return@forEach
                if (r.packageName?.toString() == packageName) {
                    if (w.isFocused || w.isActive) roots.add(0, r) else roots.add(r)
                }
            }
        }
        rootInActiveWindow?.let { r ->
            if (r.packageName?.toString() == packageName) roots.add(r)
        }
        // prefer the window that contains the focused input
        return roots.firstOrNull { it.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) != null }
            ?: roots.firstOrNull()
    }

    private fun isAncestorOrSelf(node: AccessibilityNodeInfo, of: AccessibilityNodeInfo?): Boolean {
        of ?: return false
        var cur: AccessibilityNodeInfo? = of
        var depth = 0
        while (cur != null && depth < 50) {
            if (cur == node) return true
            cur = cur.parent
            depth++
        }
        return false
    }

    private fun hasClickAction(node: AccessibilityNodeInfo) =
        node.isClickable || node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }

    /**
     * the node itself if it's clickable, otherwise its nearest clickable ancestor (up to 4 levels)
     */
    private fun clickableTarget(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 5) {
            if (hasClickAction(cur)) return cur
            cur = cur.parent
            depth++
        }
        return null
    }

    private class Ctx(
        val packageName: String,
        val root: AccessibilityNodeInfo,
        val focused: AccessibilityNodeInfo?,
        val focusRect: Rect,
        val editorHint: String?,
    ) {
        val hasFocus = focused != null && !focusRect.isEmpty
        val band = SmartEnterMatcher.verticalBand(packageName, focusRect.height())
    }

    /**
     * true when the node we matched, or the clickable control we would actually press, is a post
     * overflow or an engagement button. The walk stops at [target], so a Reply button that merely
     * sits inside a larger composer container is still accepted.
     */
    private fun rejectBlocked(
        packageName: String,
        node: AccessibilityNodeInfo,
        target: AccessibilityNodeInfo
    ): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth < 8) {
            if (SmartEnterMatcher.isBlocked(packageName, cur.viewIdResourceName)) return true
            if (cur == target) return false
            cur = cur.parent
            depth++
        }
        return true
    }

    /**
     * validate a candidate and return (clickable target, geometry bonus), or null if unusable.
     * @param strong a known composer send id, or an exact Reply/Post/Send label. X puts that
     * button in the toolbar above the field; weak matches still have to sit beside the input.
     */
    private fun checkCandidate(
        ctx: Ctx,
        node: AccessibilityNodeInfo,
        strong: Boolean
    ): Pair<AccessibilityNodeInfo, Int>? {
        val target = clickableTarget(node) ?: return null
        if (rejectBlocked(ctx.packageName, node, target)) return null
        target.refresh()
        if (!target.isVisibleToUser || !target.isEnabled || target.isEditable) return null
        // a container that holds the input box itself is not a button
        if (isAncestorOrSelf(target, ctx.focused)) return null
        val r = Rect().also { target.getBoundsInScreen(it) }
        if (r.isEmpty) return null
        if (ctx.hasFocus && SmartEnterMatcher.isTikTokFamily(ctx.packageName)) {
            // Comment send and Tako's up-arrow are at the right of the composer, never the
            // upload "Post" / "发布" header. A clickable parent the size of the whole composer
            // fails this test; the icon itself is tapped with a gesture instead.
            val near = SmartEnterMatcher.isTikTokSendColumn(
                SmartEnterMatcher.SlotRect(r.left, r.top, r.right, r.bottom),
                fieldSlot(ctx)
            )
            if (!near) return null
        }
        var bonus = 0
        if (ctx.hasFocus) {
            val fr = ctx.focusRect
            // weak matches must sit in the input row or below it. anything well above is
            // timeline chrome. strong matches (X's Reply/Post button) may be in the toolbar.
            if (!strong && r.centerY() < fr.top - ctx.band) return null
            val dy = abs(r.centerY() - fr.centerY())
            if (dy <= ctx.band || Rect.intersects(r, fr)) bonus += 30
            if (r.left >= fr.centerX()) bonus += 20
            bonus -= minOf(dy / 40, 60)
        }
        return target to bonus
    }

    private fun describe(node: AccessibilityNodeInfo): String {
        val id = idEntry(node)
        val desc = node.contentDescription?.toString()?.take(30) ?: ""
        return listOf(id, desc).filter { it.isNotEmpty() }.joinToString(" / ").ifEmpty {
            node.className?.toString()?.substringAfterLast('.') ?: "?"
        }
    }

    private fun click(target: AccessibilityNodeInfo): Result? =
        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) Result.Clicked(describe(target)) else null

    /**
     * Tap the center of [node]. Used when the send icon is not itself clickable and its clickable
     * parent also contains the text field (TikTok Tako's round up-arrow).
     */
    private fun gestureClick(node: AccessibilityNodeInfo): Result? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return null
        val r = Rect().also { node.getBoundsInScreen(it) }
        if (r.isEmpty) return null
        val x = r.centerX().toFloat()
        val y = r.centerY().toFloat()
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x + 1f, y)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 60)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return if (dispatchGesture(gesture, null, null)) Result.Clicked(describe(node)) else null
    }

    private class Aim {
        var node: AccessibilityNodeInfo? = null
        var right: Int = Int.MIN_VALUE
    }

    private fun fieldSlot(ctx: Ctx) = SmartEnterMatcher.SlotRect(
        ctx.focusRect.left, ctx.focusRect.top, ctx.focusRect.right, ctx.focusRect.bottom
    )

    /**
     * Tako's up-arrow is often not clickable itself; its clickable parent is the composer,
     * which also contains the text field, so [checkCandidate] rejects it. Remember the icon
     * and tap its center.
     */
    private fun noteTikTokGesture(ctx: Ctx, aim: Aim, node: AccessibilityNodeInfo) {
        if (!SmartEnterMatcher.isTikTokFamily(ctx.packageName) || !ctx.hasFocus) return
        val r = Rect().also { node.getBoundsInScreen(it) }
        val button = SmartEnterMatcher.SlotRect(r.left, r.top, r.right, r.bottom)
        if (!SmartEnterMatcher.isTikTokSendColumn(button, fieldSlot(ctx))) return
        if (r.right > aim.right) {
            aim.right = r.right
            aim.node = node
        }
    }

    private fun slot(node: AccessibilityNodeInfo): SmartEnterMatcher.SlotRect {
        val r = Rect().also { node.getBoundsInScreen(it) }
        return SmartEnterMatcher.SlotRect(r.left, r.top, r.right, r.bottom)
    }

    /**
     * X's inline Reply button can expose its label as a non-clickable child of the
     * composer. Do not click that parent (it also owns the text field). Instead,
     * use only a compact, exact-labelled/known button beside the focused composer.
     * Never use an unlabeled coordinate guess or an engagement-row control.
     */
    private fun tryTwitter(ctx: Ctx): Result? {
        if (!ctx.hasFocus) return null
        val window = slot(ctx.root)
        val field = fieldSlot(ctx)
        data class Candidate(val node: AccessibilityNodeInfo, val target: AccessibilityNodeInfo?, val score: Int)
        val candidates = mutableListOf<Candidate>()
        val seen = mutableSetOf<AccessibilityNodeInfo>()

        fun consider(node: AccessibilityNodeInfo) {
            if (!seen.add(node)) return
            if (!node.refresh() || !node.isVisibleToUser || !node.isEnabled || node.isEditable ||
                isAncestorOrSelf(node, ctx.focused)) return
            val known = SmartEnterMatcher.isKnownSendId(ctx.packageName, node.viewIdResourceName)
            val text = SmartEnterMatcher.norm(node.text)
            val desc = SmartEnterMatcher.norm(node.contentDescription)
            if (!known && text !in SmartEnterMatcher.TWITTER_LABELS &&
                desc !in SmartEnterMatcher.TWITTER_LABELS) return
            if (containsAny(text, NEGATIVE_PARTS) ||
                (!SmartEnterMatcher.isUnresolvedResourceDesc(desc) && containsAny(desc, NEGATIVE_PARTS))) return

            // Inspect the whole ancestry up to the shared composer, not just the nearest
            // clickable target. In particular, inline_reply must never submit a message.
            var cur: AccessibilityNodeInfo? = node
            var shared: AccessibilityNodeInfo? = null
            var depth = 0
            while (cur != null && depth++ < 50) {
                if (isAncestorOrSelf(cur, ctx.focused)) {
                    shared = cur
                    break
                }
                if (SmartEnterMatcher.isBlocked(ctx.packageName, cur.viewIdResourceName)) return
                cur = cur.parent
            }
            if (shared == null) return
            val local = SmartEnterMatcher.isTwitterLocalComposer(slot(shared), field, window)
            if (!known && !local) return

            val bounds = slot(node)
            if (!SmartEnterMatcher.isTwitterComposerButton(bounds, field, window)) return
            val target = clickableTarget(node)?.takeIf {
                it.refresh() && it.isVisibleToUser && it.isEnabled && !it.isEditable &&
                    !isAncestorOrSelf(it, ctx.focused) && !rejectBlocked(ctx.packageName, node, it) &&
                    SmartEnterMatcher.isTwitterComposerButton(slot(it), field, window)
            }
            // A label can be nested inside a non-clickable button. Only tap the exact
            // label/known id once we have verified the shared composer; no blind tapping.
            if (target == null && !local) return
            val distance = abs(bounds.centerY - field.centerY)
            val score = (if (known) 1000 else 0) + (if (local) 100 else 0) - distance * 100 / window.width
            candidates.add(Candidate(node, target, score))
        }

        val rule = RULES[ctx.packageName] ?: return null
        rule.ids.forEach { id ->
            runCatching { ctx.root.findAccessibilityNodeInfosByViewId("${ctx.packageName}:id/$id") }
                .getOrNull()?.forEach(::consider)
        }
        // One traversal finds localized exact labels and avoids dozens of direct queries
        // for every key press. Some versions expose labels only via the direct query.
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(ctx.root)
        var visited = 0
        while (queue.isNotEmpty() && visited++ < MAX_NODES) {
            val node = queue.removeFirst()
            if (SmartEnterMatcher.isKnownSendId(ctx.packageName, node.viewIdResourceName) ||
                SmartEnterMatcher.norm(node.text) in SmartEnterMatcher.TWITTER_LABELS ||
                SmartEnterMatcher.norm(node.contentDescription) in SmartEnterMatcher.TWITTER_LABELS) {
                consider(node)
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }

        if (candidates.isEmpty()) {
            rule.labels.forEach { label ->
                runCatching { ctx.root.findAccessibilityNodeInfosByText(label) }
                    .getOrNull()?.forEach(::consider)
            }
        }
        val best = candidates.maxByOrNull { it.score } ?: return null
        // Do not click a stale candidate after the user changes focus or app windows.
        if (findAppRoot(ctx.packageName)?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) != ctx.focused) return null
        best.target?.let { target ->
            if (target.refresh() && target.isVisibleToUser && target.isEnabled &&
                SmartEnterMatcher.isTwitterComposerButton(slot(target), field, window)) {
                click(target)?.let { return it }
            }
        }
        // An ACTION_CLICK may be unavailable on the node; a single gesture on the
        // verified label is the same action as tapping Reply manually.
        if (!best.node.refresh() || !best.node.isEnabled || !best.node.isVisibleToUser ||
            !SmartEnterMatcher.isTwitterComposerButton(slot(best.node), field, window)) return null
        return gestureClick(best.node)
    }


    /**
     * X, after the v2.3 Reply/Post match found nothing: look for a compact send or arrow control
     * at the right of the focused input, including Grok chat's unlabeled round up-arrow at the
     * right end of the composer footer.
     *
     * v2.4 ran this only when the centered top-bar title "Grok" was visible, so it stopped
     * working as soon as the conversation was scrolled and the title left the screen. The title
     * is no longer checked. The inline reply composer stays safe because [tryTwitter] runs first
     * and clicks its Reply button when that button is present, and because this lookup only
     * accepts an unlabeled arrow, an arrow description, or send wording. A control labeled
     * Reply / 回复, the overflow menu, the microphone, the mode chip, plus and attachments are
     * rejected, and so is the post's "analyse with Grok" action.
     */
    private fun tryRightSideSend(ctx: Ctx): Result? {
        if (!ctx.hasFocus) return null
        val window = slot(ctx.root)
        val field = fieldSlot(ctx)
        var best: AccessibilityNodeInfo? = null
        var bestRight = Int.MIN_VALUE
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(ctx.root)
        var visited = 0
        while (queue.isNotEmpty() && visited++ < MAX_NODES) {
            val node = queue.removeFirst()
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            if (!node.isVisibleToUser) continue
            if (node.isEditable || !node.isEnabled || isAncestorOrSelf(node, ctx.focused)) continue
            // Compose may expose the arrow as a plain View that is not clickable itself.
            // Accept it when it is clickable, looks like an icon/button, or is a leaf view.
            if (!(hasClickAction(node) || isImageOrButton(node) || node.childCount == 0)) continue
            if (blockedForRightSideSend(node)) continue
            if (!SmartEnterMatcher.isRightSideSendLabel(node.text, node.contentDescription)) continue
            val b = slot(node)
            if (!SmartEnterMatcher.isRightSideSendControl(b, field, window)) continue
            if (b.right > bestRight) {
                bestRight = b.right
                best = node
            }
        }
        val node = best ?: return null
        if (findAppRoot(ctx.packageName)?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) != ctx.focused) return null
        // Prefer ACTION_CLICK on the arrow or a compact clickable parent that does not own the
        // text field. Otherwise tap the arrow's center, as for Tako's up-arrow.
        val target = clickableTarget(node)?.takeIf {
            it.refresh() && it.isVisibleToUser && it.isEnabled && !it.isEditable &&
                !isAncestorOrSelf(it, ctx.focused) &&
                !blockedForRightSideSend(it) &&
                SmartEnterMatcher.isRightSideSendControl(slot(it), field, window)
        }
        target?.let { click(it)?.let { r -> return r } }
        if (!node.refresh() || !node.isEnabled || !node.isVisibleToUser) return null
        return gestureClick(node)
    }

    /**
     * The node, or an ancestor up to the focused composer, is an overflow, engagement,
     * inline-reply starter, attachment or voice control, or the post's Grok analyse action.
     * A "grok" token alone is allowed, because the Grok composer may use it in its own ids.
     */
    private fun blockedForRightSideSend(node: AccessibilityNodeInfo): Boolean {
        var cur: AccessibilityNodeInfo? = node
        var depth = 0
        while (cur != null && depth++ < 6) {
            val id = cur.viewIdResourceName
            if (SmartEnterMatcher.isGrokAnalyseId(id)) return true
            val entry = idEntry(cur)
            if (SmartEnterMatcher.isTwitterBlockedEntry(entry)) return true
            if (idTokens(entry).any { it in NEGATIVE_ID_TOKENS && it != "grok" }) return true
            if (cur.isEditable) break
            cur = cur.parent
        }
        return false
    }

    /** step 1: per-app rules, using direct (uncached) queries on the app side */
    private fun tryRule(ctx: Ctx, rule: AppRule, packageName: String, aim: Aim): Result? {
        var best: AccessibilityNodeInfo? = null
        var bestScore = Int.MIN_VALUE
        fun consider(node: AccessibilityNodeInfo, base: Int, strong: Boolean) {
            val checked = checkCandidate(ctx, node, strong)
            if (checked == null) {
                noteTikTokGesture(ctx, aim, node)
                return
            }
            val (target, bonus) = checked
            if (base + bonus > bestScore) {
                bestScore = base + bonus
                best = target
            }
        }
        // explicit ids outrank a nearby label. base 400 stays ahead of a label (150) even
        // after the maximum distance penalty, so X's toolbar Reply button beats tweet chrome.
        rule.ids.forEach { id ->
            runCatching { ctx.root.findAccessibilityNodeInfosByViewId("$packageName:id/$id") }
                .getOrNull()?.forEach { consider(it, 400, strong = true) }
        }
        // X's Reply/Post button is in the toolbar above the field, so that label is a strong
        // match. TikTok's "Post" / "发布" must stay on the comment row: the same word is the
        // video-upload button, and a strong match would publish the video from the caption field.
        val labelIsStrong = !SmartEnterMatcher.isTikTokFamily(packageName)
        rule.labels.forEach { label ->
            runCatching { ctx.root.findAccessibilityNodeInfosByText(label) }.getOrNull()?.forEach { n ->
                if (n.isEditable) return@forEach
                val rawDesc = SmartEnterMatcher.norm(n.contentDescription)
                val desc = if (SmartEnterMatcher.isUnresolvedResourceDesc(rawDesc)) "" else rawDesc
                val textFull = SmartEnterMatcher.norm(n.text)
                if (containsAny(desc, NEGATIVE_PARTS) || containsAny(textFull, NEGATIVE_PARTS)) return@forEach
                val text = textFull.takeIf { it.length <= 16 } ?: ""
                if (desc == label || text == label) {
                    consider(n, 150, strong = labelIsStrong)
                }
            }
        }
        return best?.let { click(it) }
    }

    /** step 2: generic heuristic over the whole window */
    private fun tryGeneric(ctx: Ctx, rule: AppRule?, aim: Aim): Result? {
        var best: AccessibilityNodeInfo? = null
        var bestScore = 0
        // for apps with unlabeled send icons: rightmost image button in the input row
        var rightmost: AccessibilityNodeInfo? = null
        var rightmostX = Int.MIN_VALUE
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(ctx.root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
            if (!node.isVisibleToUser || node.isEditable) continue
            if (SmartEnterMatcher.isBlocked(ctx.packageName, node.viewIdResourceName)) continue
            val text = SmartEnterMatcher.norm(node.text)
            val rawDesc = SmartEnterMatcher.norm(node.contentDescription)
            // "@2131953937" is an unresolved resource id on the send arrow, not the @ button.
            val desc = if (SmartEnterMatcher.isUnresolvedResourceDesc(rawDesc)) "" else rawDesc
            val tokens = idTokens(idEntry(node))
            if (containsAny(text, NEGATIVE_PARTS) || containsAny(desc, NEGATIVE_PARTS)) continue
            if (tokens.any { it in NEGATIVE_ID_TOKENS }) continue
            // button labels are short; long texts are most likely chat messages
            val label = if (text.length <= 16) text else ""
            val tiktok = SmartEnterMatcher.isTikTokFamily(ctx.packageName)
            val known = SmartEnterMatcher.isKnownSendId(ctx.packageName, node.viewIdResourceName)
            // "回复" / "评论" are exact post labels in other apps (X's Reply button). On TikTok
            // those words are the comment row, not the control that posts the comment.
            val exactPost = if (tiktok) {
                SmartEnterMatcher.isTikTokSendLabel(label) || SmartEnterMatcher.isTikTokSendLabel(desc)
            } else {
                SmartEnterMatcher.isExactPostLabel(label) || SmartEnterMatcher.isExactPostLabel(desc)
            }
            val sendPhrase = SmartEnterMatcher.matchesSendPhrase(label) ||
                SmartEnterMatcher.matchesSendPhrase(desc)
            var score = 0
            if (known) score += 400
            if (sendPhrase) score += 100
            if (tokens.any { it in SEND_ID_TOKENS }) score += 80
            else if (tokens.any { it in POST_ID_TOKENS } && tokens.any { it in BUTTON_ID_TOKENS }) score += 60
            // exact "Reply" / "回复" / "Post" only. a description that merely contains those
            // words ("More options for this post", "2条回复") is not a send button.
            if (score == 0 && exactPost) score += 40
            if (score == 0) {
                val iconDesc = SmartEnterMatcher.isIgnorableIconDesc(desc)
                if (rule?.unlabeledRightmost == true &&
                    SmartEnterMatcher.allowUnlabeledSend(ctx.editorHint) &&
                    ctx.hasFocus && text.isEmpty() && iconDesc && node.isEnabled &&
                    !SmartEnterMatcher.isBlocked(ctx.packageName, node.viewIdResourceName)
                ) {
                    val icon = Rect().also { node.getBoundsInScreen(it) }
                    val slot = SmartEnterMatcher.SlotRect(icon.left, icon.top, icon.right, icon.bottom)
                    if (SmartEnterMatcher.isBesideSendSlot(slot, fieldSlot(ctx)) &&
                        icon.right > rightmostX && !isAncestorOrSelf(node, ctx.focused)
                    ) {
                        noteTikTokGesture(ctx, aim, node)
                        val clickable = clickableTarget(node)
                        if (clickable != null && !isAncestorOrSelf(clickable, ctx.focused) &&
                            clickable.isEnabled
                        ) {
                            rightmostX = icon.right
                            rightmost = clickable
                        }
                    }
                }
                continue
            }
            // TikTok matches have to sit on the composer row (see checkCandidate). A strong match
            // would be allowed to sit in a toolbar and would hit the video-upload button.
            val checked = checkCandidate(
                ctx, node, strong = !tiktok && (known || exactPost || sendPhrase)
            )
            if (checked == null) {
                noteTikTokGesture(ctx, aim, node)
                continue
            }
            val (target, bonus) = checked
            score += bonus
            if (score > bestScore) {
                bestScore = score
                best = target
            }
        }
        best?.let { if (bestScore >= 60) click(it)?.let { r -> return r } }
        rightmost?.let { click(it)?.let { r -> return r } }
        return null
    }

    /**
     * Find and click the most likely "send" button in the window of [packageName].
     * @param diagnostic whether to build a dump of button-like nodes when nothing is found
     */
    fun clickSendButton(
        packageName: String,
        diagnostic: Boolean = false,
        editorHint: CharSequence? = null
    ): Result {
        // make sure we don't look at a stale node cache (eg. a send button that was disabled
        // before the user typed, or didn't exist yet)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { clearCache() }
        }
        val root = findAppRoot(packageName) ?: return Result.NoWindow
        root.refresh()
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.also { it.refresh() }
        val focusRect = Rect().also { r -> focused?.getBoundsInScreen(r) }
        val ctx = Ctx(packageName, root, focused, focusRect, editorHint?.toString())
        if (packageName == SmartEnterMatcher.TWITTER) {
            // v2.3 Reply/Post matching first. Only when that finds nothing, look for a compact
            // send or arrow control at the right of the focused input (Grok chat's up-arrow).
            tryTwitter(ctx)?.let { return it }
            tryRightSideSend(ctx)?.let { return it }
            return Result.NotFound(if (diagnostic) dump(ctx, packageName) else null)
        }
        val aim = Aim()
        val rule = RULES[packageName]
        rule?.let { tryRule(ctx, it, packageName, aim) }?.let { return it }
        tryGeneric(ctx, rule, aim)?.let { return it }
        aim.node?.let { gestureClick(it) }?.let { return it }
        return Result.NotFound(if (diagnostic) dump(ctx, packageName) else null)
    }

    /**
     * Diagnostic dump: ONLY clickable / image / button-like nodes in the bottom half of the window.
     * Never includes text of editable fields; other text only if it's at most 12 characters.
     */
    private fun dump(ctx: Ctx, packageName: String): String {
        val sb = StringBuilder()
        val rootRect = Rect().also { ctx.root.getBoundsInScreen(it) }
        val midY = rootRect.centerY()
        sb.append("fcitx5 Smart Enter diagnostic dump\n")
        sb.append("package=").append(packageName)
            .append(" sdk=").append(Build.VERSION.SDK_INT)
            .append(" window=").append(rootRect.toShortString()).append('\n')
        ctx.focused?.let {
            sb.append("focusedInput class=").append(it.className)
                .append(" id=").append(it.viewIdResourceName ?: "")
                .append(" bounds=").append(ctx.focusRect.toShortString()).append('\n')
        } ?: sb.append("focusedInput=none\n")
        sb.append("--- nodes (bottom half, clickable/image/button only) ---\n")
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(ctx.root)
        var visited = 0
        var count = 0
        while (queue.isNotEmpty() && visited < MAX_NODES && count < 300) {
            val node = queue.removeFirst()
            visited++
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
            if (node.isEditable) continue
            if (!(hasClickAction(node) || isImageOrButton(node))) continue
            val r = Rect().also { node.getBoundsInScreen(it) }
            if (r.isEmpty || r.bottom < midY) continue
            count++
            // labels are recorded only for button-like nodes or nodes in the input row,
            // so that chat bubbles (clickable, but above the input) never leak message content
            val inRow = ctx.hasFocus && abs(r.centerY() - ctx.focusRect.centerY()) <= ctx.band
            val labelOk = isImageOrButton(node) || inRow
            val text = if (labelOk) node.text?.toString()?.takeIf { it.length <= 12 } ?: "" else "(omitted)"
            val desc = if (labelOk) node.contentDescription?.toString()?.take(40) ?: "" else "(omitted)"
            sb.append("class=").append(node.className?.toString()?.substringAfterLast('.') ?: "")
                .append(" id=").append(node.viewIdResourceName ?: "")
                .append(" desc=").append(desc.replace('\n', ' '))
                .append(" text=").append(text.replace('\n', ' '))
                .append(" bounds=").append(r.toShortString())
                .append(" clickable=").append(hasClickAction(node))
                .append(" enabled=").append(node.isEnabled)
                .append(" visible=").append(node.isVisibleToUser)
                .append('\n')
        }
        return sb.toString()
    }
}
