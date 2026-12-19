// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
// Modifications Copyright (C) 2026 puhboo
package com.os4.musiccover;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * BiniLyrics, the catalogue behind lyrics-api.binimum.org (also used by am-lyrics).
 *
 * The API searches by track/artist/album/duration and answers with candidates pointing at TTML
 * files. That TTML carries syllable timing, so it is a word-timed answer for every player - which
 * is what makes it useful for YouTube Music and the other non-Chinese players the catalogues
 * here have thin coverage for.
 *
 * Candidates are ranked with the same LyricMatch rule as every other by-name source before the
 * TTML is fetched: a search result is still a search result.
 */
final class BiniLyrics {

    private BiniLyrics() {
    }

    private static final String SEARCH = "https://lyrics-api.binimum.org/?";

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
            StringBuilder url = new StringBuilder(SEARCH);
            url.append("track=").append(enc(track));
            url.append("&artist=").append(enc(artist));
            if (q.album != null && !q.album.isEmpty()) {
                url.append("&album=").append(enc(q.album.trim()));
            }
            if (q.durationMs > 0) {
                url.append("&duration=").append(Math.round(q.durationMs / 1000.0));
            }
            Http.Reply reply = Http.get(url.toString(), "MCBini");
            if (!reply.ok()) return null;
            JSONObject root = new JSONObject(reply.body);
            JSONArray results = root.optJSONArray("results");
            if (results == null || results.length() == 0) return null;

            List<LyricMatch.Candidate> candidates = new ArrayList<>();
            for (int i = 0; i < results.length(); i++) {
                JSONObject r = results.optJSONObject(i);
                if (r == null) continue;
                String trackName = NcmLyrics.str(r, "track_name");
                if (trackName == null || trackName.isEmpty()) continue;
                candidates.add(new LyricMatch.Candidate(String.valueOf(i), trackName,
                        NcmLyrics.str(r, "artist_name"), NcmLyrics.str(r, "album_name"),
                        millis(r.optLong("duration", 0L)), null));
            }
            LyricMatch.Pick pick = LyricMatch.best(candidates, new LyricMatch.Wanted(q));
            if (!pick.passes()) {
                Xp.log("[MCBini] no match (best " + pick.score + " " + pick.candidate + ")");
                return null;
            }
            int index;
            try {
                index = Integer.parseInt(pick.candidate.id);
            } catch (Throwable t) {
                return null;
            }
            JSONObject best = results.optJSONObject(index);
            if (best == null) return null;
            String lyricsUrl = NcmLyrics.str(best, "lyricsUrl");
            if (lyricsUrl == null || lyricsUrl.isEmpty()) return null;
            Http.Reply body = Http.get(lyricsUrl, "MCBini");
            if (!body.ok() || body.body == null || body.body.trim().isEmpty()) return null;
            String id = NcmLyrics.str(best, "isrc");
            if (id == null || id.isEmpty()) id = NcmLyrics.str(best, "id");
            if (id == null || id.isEmpty()) id = lyricsUrl;
            String timing = NcmLyrics.str(best, "timing_type");
            boolean words = timing != null && timing.toLowerCase(Locale.ROOT).contains("word");
            Xp.log("[MCBini] " + id + " -> " + (words ? "word" : "line")
                    + " ttml " + body.body.length() + " chars");
            return new Found(id, body.body, words);
        } catch (Throwable t) {
            Xp.w("[MCBini] lookup failed: " + t);
            return null;
        }
    }

    private static long millis(long value) {
        return value <= 0L ? 0L : value * 1000L;
    }

    private static String enc(String value) throws Exception {
        return URLEncoder.encode(value, "UTF-8");
    }
}
