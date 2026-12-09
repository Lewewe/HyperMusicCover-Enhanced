// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Lewewe (HyperMusicCover-Enhanced, https://github.com/Lewewe/HyperMusicCover-Enhanced)
package com.os4.musiccover.updater

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class GithubRateLimitTest {
    private val now = Instant.parse("2026-12-09T01:10:00Z").toEpochMilli()
    private val date = "Wed, 09 Dec 2026 01:10:00 GMT"
    private val reset = (now / 1000 + 674).toString()

    @Test fun revisitingAllThreeExtensionsCannotOpenConnectionsWhileBlocked() {
        var connections = 0
        val persistedDeadline = now + 674_000
        repeat(6) {
            try {
                githubUnlessLimited(persistedDeadline, now + it * 1000) { connections++ }
                fail("Expected a local cooldown")
            } catch (e: GithubRateLimited) {
                assertEquals(persistedDeadline, e.retryAt)
            }
        }
        assertEquals(0, connections)
        githubUnlessLimited(persistedDeadline, persistedDeadline) { connections++ }
        assertEquals(1, connections)
    }

    @Test fun primaryLimitUsesGitHubReset() {
        assertEquals(now + 674_000, githubRetryAt(403, "0", reset, null, date, "", now))
    }

    @Test fun resetUsesServerClockWhenDeviceClockIsWrong() {
        val deviceNow = now + 3_600_000
        assertEquals(deviceNow + 674_000, githubRetryAt(403, "0", reset, null, date, "", deviceNow))
    }

    @Test fun retryAfterAndResetBothMustHavePassed() {
        assertEquals(now + 900_000, githubRetryAt(429, "0", reset, "900", date, "", now))
        assertEquals(now + 674_000, githubRetryAt(403, "0", reset, "60", date, "", now))
    }

    @Test fun secondaryLimitUsesRetryAfterEvenWithRemainingQuota() {
        assertEquals(now + 120_000, githubRetryAt(403, "42", reset, "120", date, "", now))
        assertEquals(now + 120_000, githubRetryAt(429, null, null,
            "Wed, 09 Dec 2026 01:12:00 GMT", date, "", now))
    }

    @Test fun secondaryLimitWithoutHeadersWaitsAtLeastOneMinute() {
        assertEquals(now + 60_000, githubRetryAt(403, "42", null, null, date,
            "You have exceeded a secondary rate limit", now))
        assertEquals(now + 60_000, githubRetryAt(429, null, null, "invalid", null, "", now))
    }

    @Test fun ordinaryForbiddenAndSuccessfulRequestsAreNotLimits() {
        assertNull(githubRetryAt(403, "42", reset, null, date, "Resource not accessible", now))
        assertNull(githubRetryAt(200, "42", reset, null, date, "", now))
    }

    @Test fun finalSuccessfulRequestBlocksTheNextRequestUntilReset() {
        assertEquals(now + 674_000, githubRetryAt(200, "0", reset, null, date, "", now))
    }

    @Test fun staleOrBrokenHeadersCannotCreateImmediateRetryLoop() {
        assertEquals(now + 1000, githubRetryAt(403, "0", "1", null, date, "", now))
        assertEquals(now + 60_000, githubRetryAt(403, "0", "broken", "-1", "broken", "", now))
    }
}
