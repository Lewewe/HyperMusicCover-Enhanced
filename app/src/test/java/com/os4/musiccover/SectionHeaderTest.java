// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover;

import org.junit.Test;
import static org.junit.Assert.*;

public class SectionHeaderTest {
    @Test public void marksLabelsInBracketsOrBeforeAColon() {
        for (String s : new String[] {"(VERSE1)", "[Chorus]", "{Verse 1 }", "（前奏）", "【副歌】", "Chorus:", "副歌："})
            assertTrue(s, SectionHeader.isHeader(s));
    }
    @Test public void keepsSungLines() {
        for (String s : new String[] {"Music", "Silence", "Drop", "Solo", "高潮到来", "纯音乐",
                "(We've heard all about you baby)", "", null})
            assertFalse(s, SectionHeader.isHeader(s));
    }
}