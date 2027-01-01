/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2027 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.smartenter;

import java.util.Locale;
import java.util.regex.Pattern;

/** Android-independent decisions shared by the key, the accessibility adapter and JVM tests. */
public final class ComposerPolicy {
    private ComposerPolicy() {}

    private static final Pattern NON_CHAT = Pattern.compile(
        "\\b(search|find|filter|password|passcode|verification|otp|code|address|email|url|title|"
        + "subject|caption|bio|nickname|description|rename|document|notes?|amount|payment|transfer|"
        + "recipient|username|filename|signature)\\b|"
        + "搜索|搜尋|查找|查詢|查询|验证码|驗證碼|密码|密碼|口令|金额|金額|收款|转账|轉賬|"
        + "地址|邮箱|郵箱|标题|標題|主题|主旨|描述|简介|簡介|昵称|暱稱|笔记|筆記|文档|文件名|签名|"
        + "検索|パスワード|검색|비밀번호");
    private static final Pattern CHAT = Pattern.compile(
        "\\b(chat|message|messaging|comment|reply|respond|prompt|conversation|ask|dm|im|"
        + "send a message|say something)\\b|"
        + "消息|訊息|信息|聊天|评论|評論|回复|回覆|留言|提问|提問|问问|说点什么|說點什麼|"
        + "メッセージ|コメント|返信|메시지|댓글|답글");
    private static final Pattern NON_SEND = Pattern.compile(
        "\\b(mic|microphone|dictation|voice|audio|record|recording|call|stop|pause|cancel|close|"
        + "clear|delete|remove|edit|done|next|back|new|scroll|down|expand|collapse|attach|attachment|"
        + "add|plus|photo|gallery|camera|image|media|video|upload|share|forward|feedback|report|"
        + "like|heart|emoji|sticker|gif|schedule|later|mention|at|menu|more|overflow|options|"
        + "settings|model|mode|search|payment|money|transfer|verification|code|otp|gift|buy|pay)\\b|"
        + "麦克风|麥克風|话筒|语音|語音|录音|錄音|通话|停止|暂停|取消|关闭|清空|删除|编辑|下一步|"
        + "向下|滚动|展开|收起|附件|添加|相机|相機|照片|图片|圖片|视频|上传|分享|转发|反馈|举报|"
        + "点赞|表情|贴图|定时|提及|更多|菜单|自动|模式|设置|搜索|红包|转账|汇款|付款|验证码|驗證碼|"
        + "音声|写真|スタンプ|음성|스티커|사진");
    private static final Pattern CAMEL = Pattern.compile("([a-z0-9])([A-Z])");

    // Split resource names before lowercasing. Only the entry, never the package, identifies a control.
    private static String words(CharSequence value) {
        if (value == null) return "";
        String s = value.toString();
        int split = s.indexOf(":id/");
        if (split >= 0) s = s.substring(split + 4);
        return CAMEL.matcher(s).replaceAll("$1 $2").replace('_', ' ').toLowerCase(Locale.ROOT);
    }

    public static boolean excludedField(CharSequence hint) {
        return NON_CHAT.matcher(words(hint)).find();
    }

    public static boolean chatField(CharSequence hint) {
        String s = words(hint);
        return !NON_CHAT.matcher(s).find() && CHAT.matcher(s).find();
    }

    public static boolean unsafeControl(CharSequence label) {
        return NON_SEND.matcher(words(label)).find();
    }

    public static boolean sameWindow(String editor, String owner, int startWindow, int currentWindow) {
        return editor != null && editor.equals(owner) && startWindow == currentWindow;
    }

    /** Bounds in window coordinates. Only ratios are used, including on split-screen displays. */
    public static class Box {
        public final int left, top, right, bottom, width, height, centerX, centerY;

        public Box(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            width = right - left;
            height = bottom - top;
            centerX = left + width / 2;
            centerY = top + height / 2;
        }

        public final boolean isEmpty() { return width <= 0 || height <= 0; }

        private boolean contains(Box other) {
            return !other.isEmpty() && left <= other.left && right >= other.right
                && top <= other.top && bottom >= other.bottom;
        }
    }

    public static boolean localContainer(Box group, Box field, Box window) {
        return window.contains(group) && group.contains(field) && group.height < window.height
            && group.height <= field.height + Math.min(window.width, window.height) * 2 / 5;
    }

    /** Labelled buttons may be beside either edge (including RTL). Unlabelled controls need more evidence. */
    public static boolean inSlot(Box button, Box field, Box area, boolean icon) {
        if (!area.contains(button) || !area.contains(field)) return false;
        int width = area.width;
        if (button.width > width * 2 / 5 || button.height > width / 4) return false;
        if (button.centerY < field.top || button.top > field.bottom + width / 3) return false;
        boolean right = button.centerX > field.centerX && button.centerX >= area.left + width * 3 / 5;
        boolean left = button.centerX < field.centerX && button.centerX <= area.left + width / 3;
        if (!icon) return right || left;
        return right && button.right >= area.right - width / 10
            && button.width >= width / 40 && button.height >= width / 40
            && button.width <= width / 5 && button.height <= width / 5
            && button.width <= 2 * button.height && button.height <= 2 * button.width;
    }

    public enum Signal { NONE, ICON, ARROW, REPLY, SEND, KNOWN_ID }

    /** A disabled or ambiguous send control must not fall through to a weaker guess. */
    public static final class Choice<T> {
        private T best;
        private Signal strongest = Signal.NONE;
        private boolean ambiguous;

        public void offer(T target, Signal signal, boolean enabled) {
            if (signal == Signal.NONE || signal.ordinal() < strongest.ordinal()) return;
            if (signal == strongest) {
                if (best == null || !best.equals(target) || !enabled) ambiguous = true;
                return;
            }
            strongest = signal;
            best = enabled ? target : null;
            ambiguous = false;
        }

        public T selected() { return ambiguous ? null : best; }
        public boolean blocked() { return strongest != Signal.NONE && selected() == null; }
    }

    public static boolean allowArrow(boolean chat, boolean draft, boolean local,
                                     boolean clickable, boolean dedicatedRule) {
        return chat && draft && (dedicatedRule || (local && clickable));
    }
}
