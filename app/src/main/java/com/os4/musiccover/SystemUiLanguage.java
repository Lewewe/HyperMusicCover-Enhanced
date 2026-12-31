// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import android.content.res.Resources;

import java.util.HashMap;
import java.util.Map;

/** System UI follows the device language, independently of the module app's language. */
final class SystemUiLanguage {
    private SystemUiLanguage() {}

    /** Russian and Japanese by the English text, a number in it standing as %s. */
    private static final Map<String, String[]> MORE = new HashMap<>();

    private static void more(String english, String russian, String japanese) {
        MORE.put(english, new String[]{russian, japanese});
    }

    static {
        more("New notification", "Новое уведомление", "新着通知");
        more("New notifications", "Новые уведомления", "新着通知");
        more("%s notifications", "Уведомлений: %s", "通知%s件");
        more("Now playing", "Сейчас играет", "再生中");
        more("Play or pause", "Воспроизвести или пауза", "再生または一時停止");
        more("Lock screen capsule", "Капсула экрана блокировки", "ロック画面カプセル");
        more("Show lyrics", "Показать текст песни", "歌詞を表示");
        more("Hide lyrics", "Скрыть текст песни", "歌詞を隠す");
        more("Show beat companion", "Показать каомодзи в ритм", "ビート顔文字を表示");
        more("Hide beat companion", "Скрыть каомодзи в ритм", "ビート顔文字を隠す");
        more("Not connected", "Не подключено", "未接続");
        more("No alarm", "Нет будильника", "アラームなし");
        more("Open HyperImmersive", "Открыть HyperImmersive", "HyperImmersiveを開く");
    }

    private static String language() {
        return Resources.getSystem().getConfiguration().getLocales().get(0).getLanguage();
    }

    static boolean isChinese() {
        return "zh".equals(language());
    }

    static String text(String chinese, String english, String vietnamese) {
        return forLanguage(language(), chinese, english, vietnamese);
    }

    /** Views with a configuration context (including app previews) can pass its language. */
    static String forLanguage(String language, String chinese, String english, String vietnamese) {
        if ("zh".equals(language)) return chinese;
        if ("vi".equals(language)) return vietnamese;
        boolean russian = "ru".equals(language);
        if (!russian && !"ja".equals(language)) return english;
        String[] found = MORE.get(english.replaceAll("\\d+", "%s"));
        if (found == null) return english;
        return found[russian ? 0 : 1].replace("%s", english.replaceAll("\\D", ""));
    }
}
