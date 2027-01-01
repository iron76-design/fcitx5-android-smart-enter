/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.smartenter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartEnterMatcherTest {

    @Test
    fun twitterComposerIdsAreSendButtons() {
        listOf(
            "tweet_button",
            "button_tweet",
            "composer_post",
            "dm_composer_send_button",
            "dm_send_button",
            "send_button",
            "composer_send_button",
        ).forEach { id ->
            val full = "com.twitter.android:id/$id"
            assertTrue(id, SmartEnterMatcher.isKnownSendId(SmartEnterMatcher.TWITTER, full))
            assertFalse(id, SmartEnterMatcher.isBlocked(SmartEnterMatcher.TWITTER, full))
        }
    }

    @Test
    fun twitterOverflowAndEngagementIdsAreBlocked() {
        listOf(
            "tweet_curation_action",
            "inline_reply",
            "inline_retweet",
            "inline_like",
            "inline_bookmark",
            "inline_twitter_share",
            "inline_view_count",
            "tweet_grok_analyse_post",
            "tweet_reply_context",
            "persistent_reply",
        ).forEach { id ->
            assertTrue(id, SmartEnterMatcher.isBlocked(SmartEnterMatcher.TWITTER, "com.twitter.android:id/$id"))
            assertFalse(id, SmartEnterMatcher.isKnownSendId(SmartEnterMatcher.TWITTER, id))
        }
    }

    @Test
    fun curationTokenIsBlockedInAnyPackage() {
        assertTrue(SmartEnterMatcher.isBlocked("com.example.chat", "com.example.chat:id/tweet_curation_action"))
        assertFalse(SmartEnterMatcher.isBlocked("com.instagram.android", "com.instagram.android:id/inline_reply"))
        assertFalse(SmartEnterMatcher.isKnownSendId("com.instagram.android", "com.instagram.android:id/tweet_button"))
    }

    @Test
    fun replyAndPostLabelsAreExact() {
        listOf(
            "reply", "post", "tweet", "回复", "发布", "發布", "回覆", "post comment",
            "reply button", "回复按钮",
        ).forEach {
            assertTrue(it, SmartEnterMatcher.isExactPostLabel(it))
        }
        assertTrue(SmartEnterMatcher.TWITTER_LABELS.contains("回复"))
        assertTrue(SmartEnterMatcher.TWITTER_LABELS.contains("reply"))
        assertTrue(SmartEnterMatcher.TWITTER_LABELS.contains("post"))
    }

    @Test
    fun sentencesThatMentionPostAreNotSendLabels() {
        listOf(
            "more options for this post",
            "share post",
            "save a post to read later",
            "32 replies. reply",
            "2条回复",
            "32条回复",
            "更多",
            "更多选项",
            "post your reply",
            "发布你的回复",
        ).forEach {
            assertFalse(it, SmartEnterMatcher.isExactPostLabel(SmartEnterMatcher.norm(it)))
        }
    }

    @Test
    fun sendPhrasesStillMatch() {
        assertTrue(SmartEnterMatcher.matchesSendPhrase("send"))
        assertTrue(SmartEnterMatcher.matchesSendPhrase("tap to send"))
        assertTrue(SmartEnterMatcher.matchesSendPhrase("send message"))
        assertTrue(SmartEnterMatcher.matchesSendPhrase("发送"))
        assertTrue(SmartEnterMatcher.matchesSendPhrase("发送消息"))
        assertFalse(SmartEnterMatcher.matchesSendPhrase("more options for this post"))
        assertFalse(SmartEnterMatcher.matchesSendPhrase("回复"))
    }

    @Test
    fun idTokensSplitCamelCaseAndSymbols() {
        assertEquals(setOf("tweet", "button"), SmartEnterMatcher.idTokens("tweet_button"))
        assertEquals(setOf("tweet", "button"), SmartEnterMatcher.idTokens("tweetButton"))
        assertEquals(
            setOf("tweet", "curation", "action"),
            SmartEnterMatcher.idTokens("tweet_curation_action")
        )
    }

    @Test
    fun tiktokCommentLabelsAreSendLabels() {
        listOf(
            "send", "post", "post comment", "send comment",
            "发送", "发布", "发布评论", "发送评论", "發表評論",
        ).forEach {
            assertTrue(it, SmartEnterMatcher.isTikTokSendLabel(SmartEnterMatcher.norm(it)))
        }
        listOf(
            "read or add comments. 4,182 comments",
            "2条回复",
            "评论 12",
            "more options for this post",
            "回复",
            "评论",
        ).forEach {
            assertFalse(it, SmartEnterMatcher.isTikTokSendLabel(SmartEnterMatcher.norm(it)))
        }
    }

    @Test
    fun unresolvedResourceDescriptionIsNotAMention() {
        assertTrue(SmartEnterMatcher.isUnresolvedResourceDesc("@2131953937"))
        assertFalse(SmartEnterMatcher.isUnresolvedResourceDesc("@user"))
        assertFalse(SmartEnterMatcher.isUnresolvedResourceDesc("post comment"))
        assertFalse(SmartEnterMatcher.isUnresolvedResourceDesc("@"))
    }

    @Test
    fun legacyPackageListGainsTikTokAndDouyin() {
        val legacy = SmartEnterMatcher.LEGACY_V21_PACKAGES
        val current = SmartEnterMatcher.DEFAULT_PACKAGES
        assertEquals(current, SmartEnterMatcher.upgradePackageList(legacy, legacy, current))
        val withExtra = "$legacy, com.example.chat"
        val upgraded = SmartEnterMatcher.upgradePackageList(withExtra, legacy, current)
        val packages = SmartEnterMatcher.parsePackageList(upgraded).toSet()
        assertTrue(packages.containsAll(SmartEnterMatcher.TIKTOK_PACKAGES))
        assertTrue(packages.contains("com.example.chat"))
        assertTrue(packages.contains("com.twitter.android"))
        // a custom list that dropped one stock app is not rewritten
        val custom = "com.twitter.android, com.instagram.android"
        assertEquals(custom, SmartEnterMatcher.upgradePackageList(custom, legacy, current))
        assertEquals(current, SmartEnterMatcher.upgradePackageList(current, legacy, current))
    }

    @Test
    fun tiktokSendArrowSitsOnTheRightOfTheCommentField() {
        val field = SmartEnterMatcher.SlotRect(0, 1800, 1080, 1960)
        val overlaidArrow = SmartEnterMatcher.SlotRect(960, 1810, 1040, 1950)
        val emojiFurtherLeft = SmartEnterMatcher.SlotRect(800, 1810, 880, 1950)
        val uploadHeader = SmartEnterMatcher.SlotRect(900, 80, 1040, 200)
        val oneRowBelow = SmartEnterMatcher.SlotRect(960, 2080, 1040, 2160)
        val farBelow = SmartEnterMatcher.SlotRect(960, 2800, 1040, 2880)
        val addButton = SmartEnterMatcher.SlotRect(48, 1400, 160, 1560)
        val takoArrow = SmartEnterMatcher.SlotRect(820, 1400, 980, 1560)
        val takoText = SmartEnterMatcher.SlotRect(48, 900, 900, 1000)
        assertTrue(SmartEnterMatcher.isBesideSendSlot(overlaidArrow, field))
        assertTrue(SmartEnterMatcher.isBesideSendSlot(oneRowBelow, field))
        assertTrue(SmartEnterMatcher.isTikTokSendColumn(takoArrow, takoText))
        assertFalse(SmartEnterMatcher.isTikTokSendColumn(addButton, takoText))
        assertFalse(SmartEnterMatcher.isBesideSendSlot(emojiFurtherLeft, field))
        assertFalse(SmartEnterMatcher.isBesideSendSlot(uploadHeader, field))
        assertFalse(SmartEnterMatcher.isBesideSendSlot(farBelow, field))
        assertTrue(SmartEnterMatcher.isVerticallyNear(overlaidArrow, field))
        assertFalse(SmartEnterMatcher.isVerticallyNear(uploadHeader, field))
        assertTrue(SmartEnterMatcher.isIgnorableIconDesc(""))
        assertTrue(SmartEnterMatcher.isIgnorableIconDesc("@2131953937"))
        assertTrue(SmartEnterMatcher.isIgnorableIconDesc("向上箭头"))
        assertFalse(SmartEnterMatcher.isIgnorableIconDesc("发送"))
    }

    @Test
    fun captionHintDoesNotUseTheUnlabeledArrow() {
        assertTrue(SmartEnterMatcher.allowUnlabeledSend("Add comment..."))
        assertTrue(SmartEnterMatcher.allowUnlabeledSend("添加评论..."))
        assertTrue(SmartEnterMatcher.allowUnlabeledSend("善语结善缘，恶言伤人心"))
        assertTrue(SmartEnterMatcher.allowUnlabeledSend(null))
        assertFalse(SmartEnterMatcher.allowUnlabeledSend("Describe your video"))
        assertFalse(SmartEnterMatcher.allowUnlabeledSend("添加作品描述"))
        assertFalse(SmartEnterMatcher.allowUnlabeledSend("搜索"))
    }


    @Test
    fun grokChatSendArrowIsRecognisedOnlyAtTheRightOfTheComposer() {
        // bounds approximated from the Grok chat screenshot (window about 690 px wide)
        val window = SmartEnterMatcher.SlotRect(0, 0, 690, 1500)
        val field = SmartEnterMatcher.SlotRect(60, 690, 640, 800)
        val sendArrow = SmartEnterMatcher.SlotRect(598, 838, 662, 902)
        val mic = SmartEnterMatcher.SlotRect(520, 840, 575, 900)
        val plus = SmartEnterMatcher.SlotRect(40, 840, 100, 900)
        val history = SmartEnterMatcher.SlotRect(520, 110, 575, 165)
        assertTrue(SmartEnterMatcher.isGrokSendArrow(sendArrow, field, window))
        assertFalse(SmartEnterMatcher.isGrokSendArrow(mic, field, window))
        assertFalse(SmartEnterMatcher.isGrokSendArrow(plus, field, window))
        assertFalse(SmartEnterMatcher.isGrokSendArrow(history, field, window))
        // the whole composer card is not a send button
        assertFalse(SmartEnterMatcher.isGrokSendArrow(
            SmartEnterMatcher.SlotRect(20, 670, 675, 920), field, window))
    }

    @Test
    fun grokScreenNeedsTheCenteredTopBarTitle() {
        val window = SmartEnterMatcher.SlotRect(0, 0, 690, 1500)
        assertTrue(SmartEnterMatcher.isGrokScreenTitle("Grok", null))
        assertTrue(SmartEnterMatcher.isGrokScreenTitle(null, "Grok"))
        assertFalse(SmartEnterMatcher.isGrokScreenTitle("试用 Grok Bot", null))
        assertFalse(SmartEnterMatcher.isGrokScreenTitle("回复", null))
        assertTrue(SmartEnterMatcher.isGrokTitlePosition(
            SmartEnterMatcher.SlotRect(310, 115, 380, 160), window))
        // a "Grok" label on a post action row or off to one side is not the screen title
        assertFalse(SmartEnterMatcher.isGrokTitlePosition(
            SmartEnterMatcher.SlotRect(310, 900, 380, 945), window))
        assertFalse(SmartEnterMatcher.isGrokTitlePosition(
            SmartEnterMatcher.SlotRect(40, 115, 110, 160), window))
    }

    @Test
    fun grokSendArrowLabelsRejectMicrophoneAndModeControls() {
        assertTrue(SmartEnterMatcher.isGrokSendArrowLabel(null, null))
        assertTrue(SmartEnterMatcher.isGrokSendArrowLabel(null, "Send"))
        assertTrue(SmartEnterMatcher.isGrokSendArrowLabel(null, "发送"))
        assertFalse(SmartEnterMatcher.isGrokSendArrowLabel(null, "Voice input"))
        assertFalse(SmartEnterMatcher.isGrokSendArrowLabel("自动", null))
        assertFalse(SmartEnterMatcher.isGrokSendArrowLabel(null, "Stop"))
        assertTrue(SmartEnterMatcher.isGrokAnalyseId("com.twitter.android:id/tweet_grok_analyse_post"))
        assertFalse(SmartEnterMatcher.isGrokAnalyseId("com.twitter.android:id/grok_send_button"))
    }

    @Test
    fun twitterInlineReplyFooterAndExpandedToolbarAreSupported() {
        val window = SmartEnterMatcher.SlotRect(0, 0, 690, 970)
        val field = SmartEnterMatcher.SlotRect(107, 790, 620, 831)
        val footer = SmartEnterMatcher.SlotRect(542, 868, 660, 937)
        val composer = SmartEnterMatcher.SlotRect(16, 753, 675, 954)
        assertTrue(SmartEnterMatcher.isTwitterComposerButton(footer, field, window))
        assertTrue(SmartEnterMatcher.isTwitterLocalComposer(composer, field, window))
        val expanded = SmartEnterMatcher.SlotRect(50, 220, 650, 800)
        val toolbar = SmartEnterMatcher.SlotRect(540, 100, 660, 160)
        assertTrue(SmartEnterMatcher.isTwitterComposerButton(toolbar, expanded, window))
        assertFalse(SmartEnterMatcher.isTwitterComposerButton(
            SmartEnterMatcher.SlotRect(20, 868, 100, 936), field, window))
        assertFalse(SmartEnterMatcher.isTwitterComposerButton(
            SmartEnterMatcher.SlotRect(0, 750, 690, 954), field, window))
        assertFalse(SmartEnterMatcher.isTwitterLocalComposer(window, field, window))
        assertFalse(SmartEnterMatcher.isTwitterComposerButton(
            SmartEnterMatcher.SlotRect(540, 180, 660, 260), field, window))
    }

    @Test
    fun tiktokVerticalBandStaysOnTheInputRow() {
        assertEquals(240, SmartEnterMatcher.verticalBand(SmartEnterMatcher.TIKTOK, 800))
        assertEquals(120, SmartEnterMatcher.verticalBand(SmartEnterMatcher.DOUYIN, 120))
        assertEquals(400, SmartEnterMatcher.verticalBand(SmartEnterMatcher.TWITTER, 400))
        assertEquals(160, SmartEnterMatcher.verticalBand(SmartEnterMatcher.TWITTER, 40))
    }
}
