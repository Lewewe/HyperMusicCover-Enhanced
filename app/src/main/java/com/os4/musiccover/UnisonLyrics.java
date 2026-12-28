// SPDX-License-Identifier: AGPL-3.0-only
package com.os4.musiccover;

import java.net.URLEncoder;
import java.util.List;
import java.util.Locale;
import org.json.JSONObject;

/**
 * Unison, the community lyric database behind Better Lyrics (unison.betterlyrics.org, #56).
 *
 * Reading needs no key. Its licence asks every app to credit Unison and the submitter next to the
 * lyrics, so the credit is written into the lyric itself as its last line and travels with the
 * disk cache.
 */
final class UnisonLyrics {

    private UnisonLyrics() {
    }

    private static final String LOOKUP = "https://unison.betterlyrics.org/lyrics?";

    static final class Found {
        final String id;
        final String body;
        final boolean words;

        Found(String id, String body, boolean words) {
            this.id = id;
            this.body = body;
            this.words = words;
        }
    }

    /** One lookup. Blocking; the caller is already on a worker. Null on a miss. */
    static Found load(NcmLyrics.Query q) {
        if (q == null) return null;
        String track = q.title == null ? "" : q.title.trim();
        String artist = q.artist == null ? "" : q.artist.trim();
        if (track.isEmpty() || artist.isEmpty()) return null;
        try {
            StringBuilder url = new StringBuilder(LOOKUP);
            url.append("song=").append(URLEncoder.encode(track, "UTF-8"));
            url.append("&artist=").append(URLEncoder.encode(artist, "UTF-8"));
            // Unison matches the length within two seconds, which keeps out other edits.
            if (q.durationMs > 0) url.append("&duration=").append(Math.round(q.durationMs / 1000.0));
            Http.Reply reply = Http.get(url.toString(), "MCUnison");
            if (!reply.ok()) return null;
            JSONObject data = new JSONObject(reply.body).optJSONObject("data");
            if (data == null) return null;
            String format = data.optString("format", "");
            // Plain text has no timing, and this view follows the singing.
            if (!format.equals("ttml") && !format.equals("lrc")) return null;
            JSONObject who = data.optJSONObject("submitter");
            String body = withCredit(data.optString("lyrics", ""), format,
                    who == null ? "" : who.optString("displayName", ""), q.durationMs);
            if (body == null) return null;
            boolean words = "richsync".equals(data.optString("syncType"));
            String id = String.valueOf(data.optLong("id"));
            Xp.log("[MCUnison] " + id + " -> " + (words ? "word " : "line ") + format);
            return new Found(id, body, words);
        } catch (Throwable t) {
            Xp.w("[MCUnison] lookup failed: " + t);
            return null;
        }
    }

    /** The lyric with "Lyrics from Unison" after its last line; null when it has no timed line. */
    static String withCredit(String body, String format, String submitter, long durationMs) {
        List<LyricLine> lines = LyricParse.parse(body, null, null);
        if (lines.isEmpty()) return null;
        long last = lines.get(lines.size() - 1).start;
        long at = durationMs - 5000L > last + 3000L ? durationMs - 5000L : last + 5000L;
        String name = submitter.replaceAll("[<>&\\[\\]\\r\\n]", "").trim();
        String text = "Lyrics from Unison" + (name.isEmpty() ? "" : " \u00b7 by " + name);
        if (format.equals("lrc")) {
            return body + "\n[" + String.format(Locale.ROOT, "%02d:%02d.%02d",
                    at / 60000, at / 1000 % 60, at / 10 % 100) + "]" + text;
        }
        int end = body.lastIndexOf("</div>");
        if (end < 0) return null;
        return body.substring(0, end) + "<p begin=\"" + clock(at) + "\" end=\"" + clock(at + 4000L)
                + "\">" + text + "</p>" + body.substring(end);
    }

    private static String clock(long ms) {
        return String.format(Locale.ROOT, "%d:%02d.%03d", ms / 60000, ms / 1000 % 60, ms % 1000);
    }
}
