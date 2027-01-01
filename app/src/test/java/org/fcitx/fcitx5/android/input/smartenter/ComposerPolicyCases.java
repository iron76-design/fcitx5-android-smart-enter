/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2027 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.smartenter;

import static org.fcitx.fcitx5.android.input.smartenter.ComposerPolicy.*;

/** Shared by the Gradle/JUnit suite and a JDK-only smoke test. */
public final class ComposerPolicyCases {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void layout() {
        // Measured from a scrolled AI conversation, without the app title. Test offsets and scale.
        for (int scale : new int[]{1, 2, 3, 4}) {
            int x = 75, y = 100;
            Box win = new Box(x, y, x + 690 * scale, y + 970 * scale);
            Box composer = new Box(x + 15 * scale, y + 767 * scale, x + 675 * scale, y + 953 * scale);
            Box field = new Box(x + 46 * scale, y + 793 * scale, x + 650 * scale, y + 830 * scale);
            Box send = new Box(x + 591 * scale, y + 872 * scale, x + 660 * scale, y + 941 * scale);
            Box mic = new Box(x + 513 * scale, y + 872 * scale, x + 580 * scale, y + 941 * scale);
            Box plus = new Box(x + 33 * scale, y + 872 * scale, x + 100 * scale, y + 941 * scale);
            Box scroll = new Box(x + 580 * scale, y + 658 * scale, x + 670 * scale, y + 748 * scale);
            check(localContainer(composer, field, win), "compact composer");
            check(!localContainer(win, field, win), "window is not the composer");
            check(inSlot(send, field, composer, true), "send arrow");
            check(inSlot(send, field, composer, false), "send label");
            check(!inSlot(mic, field, composer, true), "mic");
            check(!inSlot(plus, field, composer, true), "plus");
            check(!inSlot(scroll, field, win, true), "floating scroll arrow");
            check(!inSlot(composer, field, composer, true), "entire input panel");
        }
        Box row = new Box(8, 800, 680, 910);
        Box field = new Box(30, 810, 550, 880);
        check(inSlot(new Box(580, 810, 660, 890), field, row, true), "inline chat");
        check(inSlot(new Box(12, 810, 95, 890), new Box(110, 810, 665, 890), row, false), "RTL send");
        check(!inSlot(new Box(675, 810, 730, 890), field, row, true), "outside panel");
        check(!inSlot(new Box(140, 880, 140, 880), field, row, false), "empty box");
    }

    public static void controls() {
        for (String s : new String[]{"Send feedback", "voice_input", "stopGenerating", "send_money",
                "发送验证码", "发送红包", "停止生成", "麦克风", "附件", "更多选项", "录音", "转账",
                "reply_menu", "addPhoto", "app:id/btnScheduleSend", "向下滚动", "表情", "sendOTP"}) {
            check(unsafeControl(s), "unsafe control " + s);
        }
        for (String s : new String[]{"send", "Send message", "发送", "回复", "Send prompt", "↑",
                "com.example.camera:id/send_button", "app:id/btnSend", "Grok", null}) {
            check(!unsafeControl(s), "valid control " + s);
        }
        for (String s : new String[]{"Search messages", "搜索消息", "作品描述", "发送验证码", "Password",
                "转账金额", "noteTitle", "app:id/search_input", "Email address", "document_editor"}) {
            check(excludedField(s) && !chatField(s), "preserve input " + s);
        }
        for (String s : new String[]{"Type a message…", "发送消息", "Add comment", "Reply", "留言",
                "com.example:id/chatInput", "ask anything", "メッセージ", "댓글"}) {
            check(chatField(s), "chat context " + s);
        }
        check(!chatField(null) && !chatField(""), "no evidence");
    }

    public static void selection() {
        Choice<String> choice = new Choice<>();
        choice.offer("emoji", Signal.NONE, true);
        check(choice.selected() == null && !choice.blocked(), "irrelevant icon");
        choice.offer("arrow", Signal.ICON, true);
        choice.offer("arrow", Signal.ICON, true);
        check("arrow".equals(choice.selected()), "nested icon with one target");
        choice.offer("other", Signal.ICON, true);
        check(choice.blocked(), "two anonymous buttons");
        choice.offer("send", Signal.SEND, true);
        check("send".equals(choice.selected()), "label outranks ambiguous icons");
        choice.offer("second", Signal.SEND, true);
        check(choice.blocked(), "two send buttons");
        choice.offer("x_reply", Signal.KNOWN_ID, true);
        check("x_reply".equals(choice.selected()), "exact app id outranks generic match");
        Choice<String> disabled = new Choice<>();
        disabled.offer("send", Signal.SEND, false);
        disabled.offer("arrow", Signal.ARROW, true);
        check(disabled.blocked(), "disabled Send must block weaker matches");
        check(allowArrow(true, true, true, true, false), "ordinary chat");
        check(!allowArrow(false, true, true, true, false), "unknown editor");
        check(!allowArrow(true, false, true, true, true), "no draft");
        check(!allowArrow(true, true, false, true, false), "not in composer");
        check(!allowArrow(true, true, true, false, false), "decorative icon");
        check(allowArrow(true, true, false, false, true), "known non-clickable arrow");
        check(sameWindow("com.twitter.android", "com.twitter.android", 13, 13), "same window");
        check(!sameWindow("com.twitter.android", "com.openai.chatgpt", 13, 13), "different app");
        check(!sameWindow("com.twitter.android", "com.twitter.android", 13, 25), "same app, different window");
        check(!sameWindow("com.twitter.android", null, 13, 13), "unknown window");
    }

    public static void main(String[] args) {
        layout();
        controls();
        selection();
        System.out.println("ComposerPolicy: layout, controls and selection passed");
    }
}
