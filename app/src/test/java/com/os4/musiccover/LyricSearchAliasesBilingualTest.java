// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 puhboo
package com.os4.musiccover;

import org.junit.Test;
import java.util.HashSet;
import java.util.List;
import static org.junit.Assert.*;

public class LyricSearchAliasesBilingualTest {
    private static final String ALBUM = "Neon Genesis Evangelion";
    private static final long DURATION = 245000L;

    @Test public void dashBilingualTitleSearchesBothSides() {
        NcmLyrics.Query q = new NcmLyrics.Query(
                "残酷な天使のテーゼ - A Cruel Angel's Thesis", "高橋洋子", ALBUM, DURATION);
        List<NcmLyrics.Query> aliases = LyricSearchAliases.variants(q);
        assertSame(q, aliases.get(0));
        assertTrue("bounded", aliases.size() <= LyricSearchAliases.MAX_VARIANTS);
        HashSet<String> keys = new HashSet<>();
        boolean cjk = false, latin = false;
        int cjkAt = -1, latinAt = -1;
        for (int i = 0; i < aliases.size(); i++) {
            NcmLyrics.Query alias = aliases.get(i);
            assertTrue("no duplicate queries", keys.add(alias.key()));
            assertEquals(ALBUM, alias.album);
            assertEquals(DURATION, alias.durationMs);
            if ("残酷な天使のテーゼ".equals(alias.title)) {
                cjk = true;
                if (cjkAt < 0) cjkAt = i;
            }
            if ("A Cruel Angel's Thesis".equals(alias.title)) {
                latin = true;
                if (latinAt < 0) latinAt = i;
            }
        }
        assertTrue("CJK title tried", cjk);
        assertTrue("Latin title tried", latin);
        assertTrue("CJK side first", cjkAt < latinAt);
    }

    @Test public void featuredGuestInTitleBecomesASearchRotation() {
        NcmLyrics.Query q = new NcmLyrics.Query("OLD NEWS", "Rachie", "OLD NEWS",
                209663L, null, "OLD NEWS (feat. KIRA)");
        assertEquals("OLD NEWS", q.title);
        boolean guest = false, full = false;
        for (NcmLyrics.Query alias : q.aliases()) {
            if ("KIRA".equals(alias.artist)) guest = true;
            if ("OLD NEWS (feat. KIRA)".equals(alias.title) && "Rachie".equals(alias.artist)) {
                full = true;
            }
        }
        assertTrue("featured artist searched separately", guest);
        assertTrue("full featured title remains a hint", full);
    }

    @Test public void recordingDashAndPlainTitlesAreNotSplit() {
        NcmLyrics.Query live = new NcmLyrics.Query(
                "残酷な天使のテーゼ - Live", "高橋洋子", ALBUM, DURATION);
        for (NcmLyrics.Query alias : LyricSearchAliases.variants(live)) {
            assertFalse(alias.title.equals("残酷な天使のテーゼ"));
        }
        NcmLyrics.Query plain = new NcmLyrics.Query("Prophecy", "San-Z", ALBUM, DURATION);
        assertEquals(1, LyricSearchAliases.variants(plain).size());
    }
}
