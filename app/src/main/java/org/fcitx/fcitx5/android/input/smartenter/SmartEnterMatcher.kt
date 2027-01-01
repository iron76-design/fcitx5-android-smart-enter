/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.smartenter

import java.util.Locale

/**
 * Pure label / view-id policy for [SmartEnterAccessibilityService].
 *
 * The official X app's reply composer does not use the DM send button. The control that posts a
 * reply is [TWITTER_SEND_IDS] (`tweet_button` and friends), labeled Reply / Post / 回复 / 发布, and
 * it sits in the toolbar above the text field. The comment being replied to stays on screen, and
 * its three-dot overflow (`tweet_curation_action`) is the button that opens the follow / hide /
 * block / report sheet. Matching any nearby text that merely contains "post", "reply", or "回复"
 * clicks that overflow instead of sending.
 */
internal object SmartEnterMatcher {

    const val TWITTER = "com.twitter.android"

    val TWITTER_SEND_IDS = listOf(
        // reply / post composer (toolbar button above the field)
        "tweet_button",
        "button_tweet",
        "composer_post",
        // direct messages, beside the field
        "dm_composer_send_button",
        "dm_send_button",
        "send_button",
        "composer_send_button",
    )

    /**
     * Exact button labels for the X composer and DM box. Compared after [norm], so Latin entries
     * are lowercase. The whole label must equal one of these; a sentence that merely contains the
     * word is not a send button.
     */
    val TWITTER_LABELS = listOf(
        "send", "send message",
        "reply", "post", "tweet",
        "发送", "傳送", "送信", "보내기", "전송",
        "回复", "回覆", "发布", "發佈", "發布", "发帖", "發帖", "发布回复", "發布回覆",
        "回复按钮", "发布按钮", "reply button", "post button",
        "返信", "ポスト", "投稿", "게시", "답글",
        "responder", "répondre", "antworten", "publicar",
    )

    /**
     * Opens the post overflow sheet, or is an engagement control (reply count, like, share).
     * `inline_reply` only starts a reply; it does not send one.
     */
    private val TWITTER_BLOCK_IDS = setOf(
        "tweet_curation_action",
        "inline_reply",
        "inline_retweet",
        "inline_like",
        "inline_bookmark",
        "inline_twitter_share",
        "inline_view_count",
        "inline_action_item_icon",
        "tweet_grok_analyse_post",
        "tweet_reply_context",
        "tweet_profile_image",
        "tweet_profile_image_container",
        "persistent_reply",
        "tweet_box",
    )

    /**
     * Official TikTok and Douyin packages. `musically` and `trill` are TikTok; `aweme` is Douyin.
     * All three open a multiline comment field under a video, so Android sets
     * [android.view.inputmethod.EditorInfo.IME_FLAG_NO_ENTER_ACTION] and Enter inserts a newline.
     * The comment is posted by a separate control: "Post comment" / "发送" / "发布评论", or an
     * unlabeled arrow at the right of the field. Resource ids are obfuscated and change every
     * release, so they are not listed here.
     */
    const val TIKTOK = "com.zhiliaoapp.musically"
    const val TIKTOK_TRILL = "com.ss.android.ugc.trill"
    const val DOUYIN = "com.ss.android.ugc.aweme"

    val TIKTOK_PACKAGES = listOf(TIKTOK, TIKTOK_TRILL, DOUYIN)

    /** Package list shipped with smart-enter-v2.1, before TikTok and Douyin were added. */
    const val LEGACY_V21_PACKAGES =
        "com.twitter.android, com.instagram.android, jp.naver.line.android, com.kakao.talk"

    const val DEFAULT_PACKAGES =
        LEGACY_V21_PACKAGES + ", " + TIKTOK + ", " + TIKTOK_TRILL + ", " + DOUYIN

    /**
     * The whole label of the control that posts a video comment, after [norm].
     * The video's comment button ("Read or add comments", "评论 12") is not a send control.
     */
    val TIKTOK_SEND_LABELS = listOf(
        "send", "post", "post comment", "send comment",
        "发送", "发布", "傳送", "發佈", "发送评论", "发布评论", "發送評論", "發布評論",
        "发表", "發表", "发表评论", "發表評論",
        "送信", "投稿", "コメントを送信",
        "전송", "게시", "댓글 게시",
    )

    private val BLOCK_ID_TOKENS = setOf(
        "overflow", "curation", "caret", "bookmark", "retweet", "grok"
    )

    // strong "send" wording. whole-word for Latin, substring for CJK ("发送消息")
    private val SEND_WORDS = listOf(
        "send", "send message", "send prompt", "submit", "发送", "發送", "傳送", "送出", "送信", "送る",
        "전송", "보내기", "enviar", "envoyer", "senden", "invia", "отправить", "kirim", "gửi", "ส่ง", "gönder"
    )

    // the entire label must equal one of these. "more options for this post" and "2条回复" do not.
    private val POST_LABELS = listOf(
        "post", "reply", "tweet", "comment", "post comment",
        "发布", "發佈", "發布", "发帖", "發帖", "回复", "回覆", "发布回复", "發布回覆",
        "回复按钮", "发布按钮", "reply button", "post button",
        "评论", "留言", "投稿", "返信", "ポスト", "게시", "답글", "댓글", "publicar", "responder"
    )

    fun norm(s: CharSequence?): String =
        s?.toString()?.trim()?.lowercase(Locale.ROOT) ?: ""

    fun idEntry(viewIdResourceName: String?): String =
        viewIdResourceName?.substringAfter(":id/") ?: ""

    fun idTokens(rawId: String): Set<String> =
        rawId.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2")
            .lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9]+"))
            .filter { it.isNotEmpty() }
            .toSet()

    fun isKnownSendId(packageName: String, viewIdResourceName: String?): Boolean {
        if (packageName != TWITTER) return false
        val entry = idEntry(viewIdResourceName)
        return entry.isNotEmpty() && entry in TWITTER_SEND_IDS
    }

    fun isBlocked(packageName: String, viewIdResourceName: String?): Boolean {
        val entry = idEntry(viewIdResourceName)
        if (entry.isEmpty()) return false
        if (idTokens(entry).any { it in BLOCK_ID_TOKENS }) return true
        return packageName == TWITTER && entry in TWITTER_BLOCK_IDS
    }

    /** the whole label is a Post/Reply style button, not a sentence that mentions one */
    fun isExactPostLabel(normalized: String): Boolean =
        normalized.isNotEmpty() && normalized.length <= 24 && normalized in POST_LABELS

    /**
     * "send", "send message", "tap to send", "发送消息".
     * Send wording is specific enough for a whole-word / CJK-substring match.
     */
    fun matchesSendPhrase(normalized: String): Boolean {
        if (normalized.isEmpty() || normalized.length > 40) return false
        return SEND_WORDS.any { w ->
            if (normalized == w) return@any true
            if (w.all { it.code < 128 }) {
                Regex("(^|[^\\p{L}])${Regex.escape(w)}([^\\p{L}]|$)").containsMatchIn(normalized)
            } else {
                normalized.contains(w)
            }
        }
    }

    // Whole controls only. A sentence in a chat, Send feedback, or Send money is not Send.
    private val sendLabels = (SEND_WORDS - "submit").toSet() + setOf(
        "send message", "send a message", "send prompt", "send button", "tap to send", "send now",
        "send comment", "send reply", "发送消息", "发送信息", "发送提示", "发送提示词", "发送评论",
        "发送回复", "发送按钮", "傳送訊息", "發送訊息", "傳送消息", "メッセージを送信", "메시지 보내기"
    )

    fun exactSend(value: CharSequence?): Boolean = norm(value) in sendLabels

    fun isSendId(entry: String): Boolean {
        val tokens = idTokens(entry)
        return "send" in tokens && tokens.all {
            it in setOf("action", "btn", "button", "send", "image", "iv", "tv", "icon", "view",
                "chat", "composer", "message", "msg", "prompt", "comment", "reply", "text", "dm")
        }
    }

    fun isTikTokFamily(packageName: String): Boolean = packageName in TIKTOK_PACKAGES

    fun isTikTokSendLabel(normalized: String): Boolean =
        normalized.isNotEmpty() && normalized.length <= 24 && normalized in TIKTOK_SEND_LABELS

    /**
     * Some TikTok builds expose the send arrow's content description as an unresolved
     * resource id, for example "@2131953937". That is not a mention button.
     */
    fun isUnresolvedResourceDesc(normalized: String): Boolean =
        normalized.length > 1 && normalized[0] == '@' && normalized.drop(1).all { it.isDigit() }

    fun parsePackageList(raw: String): List<String> =
        raw.split(',', ';', ' ', '\n', '\t', '，')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

    /**
     * Upgrade a saved package list from smart-enter-v2.1.
     * The v2.1 default, and a list that still contains every v2.1 default package, gains
     * TikTok and Douyin. A list that dropped one of those packages is left alone.
     */
    fun upgradePackageList(raw: String, legacyDefault: String, currentDefault: String): String {
        val stored = parsePackageList(raw)
        val legacy = parsePackageList(legacyDefault)
        if (stored.size == legacy.size && stored.toSet() == legacy.toSet()) return currentDefault
        val additions = TIKTOK_PACKAGES.filter { it !in stored }
        if (legacy.isNotEmpty() && legacy.all { it in stored } && additions.isNotEmpty()) {
            return (stored + additions).joinToString(", ")
        }
        return raw
    }

    /**
     * How far from the focused field a weak match may sit.
     * TikTok's comment send control is on the input row. A tall caption field must not treat
     * the video-upload Post button, which is far above that field, as nearby.
     */
    fun verticalBand(packageName: String, fieldHeight: Int): Int {
        val height = fieldHeight.coerceAtLeast(0)
        return if (isTikTokFamily(packageName)) minOf(maxOf(height, 48), 240)
        else maxOf(height, 160)
    }

    class SlotRect(left: Int, top: Int, right: Int, bottom: Int) :
        ComposerPolicy.Box(left, top, right, bottom)

    /**
     * True when [button] overlaps [field] vertically, or sits within [margin] px of it.
     */
    fun isVerticallyNear(button: SlotRect, field: SlotRect, margin: Int = 140): Boolean {
        if (button.isEmpty() || field.isEmpty()) return false
        return button.bottom >= field.top - margin && button.top <= field.bottom + margin
    }

    /**
     * TikTok / Douyin send control at the right of a composer.
     *
     * A video comment button sits on the input row, often overlapping the field's right edge.
     * TikTok Tako's round up-arrow sits in the footer *under* the text, so it can be well below
     * a short EditText. Anything above the field (the video-upload Post button) is rejected.
     * The add (+) button is on the left and is rejected by the right-edge test.
     */
    fun isTikTokSendColumn(button: SlotRect, field: SlotRect): Boolean {
        if (button.isEmpty() || field.isEmpty()) return false
        val w = button.width
        val h = button.height
        if (w !in 32..400 || h !in 32..240) return false
        // a short "发送" label is wider than it is tall; a full-width bar is not
        if (w > h * 6) return false
        if (button.centerX <= field.centerX) return false
        if (button.bottom < field.top - 48) return false
        if (button.top > field.bottom + 720) return false
        return button.left >= field.right - maxOf(w * 2, 180)
    }

    /**
     * X has both a top composer toolbar and a Reply button in the footer below the input.
     * Scale bounds to the app window width rather than assuming a specific screen density.
     * Keep the target compact and on the right; the timeline engagement row is not a send button.
     */
    fun isTwitterComposerButton(button: SlotRect, field: SlotRect, window: SlotRect): Boolean {
        if (button.isEmpty() || field.isEmpty() || window.isEmpty()) return false
        val w = window.width
        if (button.left < window.left || button.right > window.right ||
            button.top < window.top || button.bottom > window.bottom) return false
        if (button.width > w / 2 || button.height > w / 4) return false
        if (button.centerX <= window.left + w * 3 / 5) return false
        return button.bottom >= field.top - w * 3 / 5 &&
            button.top <= field.bottom + w * 2 / 5
    }

    /** Label-only detection must stay inside the focused composer, not the post timeline. */
    fun isTwitterLocalComposer(container: SlotRect, field: SlotRect, window: SlotRect): Boolean =
        !container.isEmpty() && !field.isEmpty() && !window.isEmpty() &&
            container.height <= field.height + window.width * 3 / 4


    /** Exact id entry (after ":id/") of an X overflow, engagement or inline-reply starter. */
    fun isTwitterBlockedEntry(entry: String): Boolean = entry.isNotEmpty() && entry in TWITTER_BLOCK_IDS

    /**
     * A compact send or arrow control at the right of the focused input, such as the round
     * up-arrow at the right end of the Grok composer footer, under the text.
     * It must be compact, hug the right edge of the window, and sit on, beside, or just below the
     * focused field. It does not depend on any screen title.
     * The microphone is one slot to the left, the "+" and mode chip are on the left, and the
     * history / settings icons are in the top bar.
     */
    fun isRightSideSendControl(button: SlotRect, field: SlotRect, window: SlotRect): Boolean {
        if (button.isEmpty() || field.isEmpty() || window.isEmpty()) return false
        val w = window.width
        if (button.left < window.left || button.right > window.right ||
            button.top < window.top || button.bottom > window.bottom) return false
        val bw = button.width
        val bh = button.height
        if (bw < 32 || bh < 32 || bw > w / 6 || bh > w / 6) return false
        if (bw > bh * 2 || bh > bw * 2) return false
        if (button.right < window.right - w / 10) return false
        if (button.centerX <= field.centerX) return false
        // not above the text, and not far below the composer footer
        if (button.centerY < field.top) return false
        if (button.top > field.bottom + maxOf(field.height, w / 4)) return false
        return true
    }

    private val GROK_NON_SEND_WORDS = listOf(
        "mic", "voice", "audio", "dictat", "record", "attach", "photo", "camera", "image",
        "mode", "model", "auto", "think", "history", "setting", "menu", "more", "new chat",
        "stop", "close", "back",
        "麦克风", "话筒", "语音", "錄音", "录音", "附件", "图片", "照片", "相机", "自动", "模式",
        "历史", "设置", "更多", "停止", "关闭", "返回",
    )

    private val RIGHT_SIDE_NON_SEND_WORDS = GROK_NON_SEND_WORDS + listOf(
        "reply", "回复", "回覆", "返信", "답글", "post", "发布", "發佈",
        "overflow", "options", "scroll", "expand", "collapse", "向下", "展开", "收起",
        "plus", "add", "添加", "新增", "share", "分享", "like", "喜欢",
    )

    /**
     * Labels accepted for the send / arrow control at the right of the input: none, an arrow
     * glyph, or send wording. The microphone, attachment, plus, mode, stop, Reply / 回复 and
     * overflow controls are rejected by their labels, so the inline reply composer never
     * reaches this fallback with its own Reply button or the post overflow.
     */
    fun isRightSideSendLabel(text: CharSequence?, desc: CharSequence?): Boolean {
        val t = norm(text)
        val d = norm(desc)
        if (RIGHT_SIDE_NON_SEND_WORDS.any { t.contains(it) || d.contains(it) }) return false
        if (t.isNotEmpty() && !(isIgnorableIconDesc(t) || isArrowGlyph(t) || matchesSendPhrase(t))) return false
        if (d.isNotEmpty() && !(isIgnorableIconDesc(d) || isArrowGlyph(d) || matchesSendPhrase(d))) return false
        return true
    }

    private val ARROW_GLYPHS = setOf("↑", "⬆", "⇧", "▲", "➤", "➢", "▶", "►", "➔", "➜", "→", "↑︎")

    /** The button's own text is just an arrow character. */
    fun isArrowGlyph(normalized: String): Boolean = normalized in ARROW_GLYPHS

    /** The post action "analyse with Grok" and similar Grok entry points are never a send button. */
    fun isGrokAnalyseId(viewIdResourceName: String?): Boolean {
        val entry = idEntry(viewIdResourceName).lowercase(Locale.ROOT)
        return entry == "tweet_grok_analyse_post" ||
            (entry.contains("grok") && (entry.contains("analy") || entry.contains("post")))
    }

    /** @see isTikTokSendColumn */
    fun isBesideSendSlot(button: SlotRect, field: SlotRect): Boolean =
        isTikTokSendColumn(button, field)

    private val ARROW_ONLY_DESCS = listOf(
        "up", "arrow", "arrow up", "up arrow", "send arrow",
        "向上", "上箭头", "向上箭头", "箭头",
    )

    /** Empty, an unresolved "@2131…" id, or a description that only names the arrow glyph. */
    fun isIgnorableIconDesc(normalized: String): Boolean =
        normalized.isEmpty() ||
            isUnresolvedResourceDesc(normalized) ||
            normalized in ARROW_ONLY_DESCS

    private val UNLABELED_HINT_BLOCK = listOf(
        "search", "搜索", "搜尋",
        "describe", "description", "caption",
        "描述", "标题", "標題", "简介", "簡介",
        "bio", "nickname", "昵称", "暱稱",
        "password", "密码", "密碼", "email", "邮箱", "郵箱",
    )

    /**
     * The unlabeled arrow is only for a comment or chat field. Search, caption, and bio hints
     * keep a normal newline, because those screens also have icons on the right of the field.
     */
    fun allowUnlabeledSend(hint: CharSequence?): Boolean {
        val h = norm(hint)
        if (h.isEmpty()) return true
        return UNLABELED_HINT_BLOCK.none { h.contains(it) }
    }
}
