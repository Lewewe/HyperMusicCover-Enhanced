// SPDX-License-Identifier: AGPL-3.0-only
package com.os4.musiccover;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SystemUiLanguageTest {
    @Test
    public void selectsVietnameseAndPreservesExistingFallbacks() {
        assertEquals("Đang phát", SystemUiLanguage.forLanguage("vi", "正在播放", "Now playing", "Đang phát"));
        assertEquals("正在播放", SystemUiLanguage.forLanguage("zh", "正在播放", "Now playing", "Đang phát"));
        assertEquals("Now playing", SystemUiLanguage.forLanguage("en", "正在播放", "Now playing", "Đang phát"));
        assertEquals("Now playing", SystemUiLanguage.forLanguage("fr", "正在播放", "Now playing", "Đang phát"));
    }

    @Test
    public void putsTheCountIntoRussianAndJapanese() {
        assertEquals("通知12件", SystemUiLanguage.forLanguage("ja", "12 条通知", "12 notifications", "12 thông báo"));
        assertEquals("Уведомлений: 3", SystemUiLanguage.forLanguage("ru", "3 条通知", "3 notifications", "3 thông báo"));
    }
}
