package com.os4.musiccover;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;
import org.junit.Test;

public class UnisonCreditTest {

    @Test
    public void creditIsTheLastLineOfLrc() {
        String body = UnisonLyrics.withCredit("[00:01.00]one\n[00:03.00]two", "lrc", "a[b]", 200000L);
        List<LyricLine> lines = LyricParse.parse(body, null, null);
        assertEquals("Lyrics from Unison \u00b7 by ab", lines.get(lines.size() - 1).text);
        assertEquals(195000, lines.get(lines.size() - 1).start);
    }

    @Test
    public void creditIsTheLastLineOfTtml() {
        String ttml = "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div>"
                + "<p begin=\"0:01.000\" end=\"0:02.000\"><span begin=\"0:01.000\" end=\"0:02.000\">one</span></p>"
                + "</div></body></tt>";
        List<LyricLine> lines = LyricParse.parse(
                UnisonLyrics.withCredit(ttml, "ttml", "", 0L), null, null);
        assertEquals("Lyrics from Unison", lines.get(lines.size() - 1).text);
        assertEquals(6000, lines.get(lines.size() - 1).start);
    }

    @Test
    public void nothingTimedIsAMiss() {
        assertNull(UnisonLyrics.withCredit("just words", "lrc", "x", 1000L));
    }
}
