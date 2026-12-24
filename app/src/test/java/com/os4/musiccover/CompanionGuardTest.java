package com.os4.musiccover;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import com.os4.musiccover.aliveapi.AliveCompanion;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

public class CompanionGuardTest {
    @Test
    public void aThrowingCompanionIsReportedOnceAndSwitchedOff() {
        AliveCompanion bad = (AliveCompanion) Proxy.newProxyInstance(
                AliveCompanion.class.getClassLoader(), new Class<?>[]{AliveCompanion.class},
                (p, m, a) -> { throw new AbstractMethodError(m.getName()); });
        List<Throwable> seen = new ArrayList<>();
        AliveCompanion c = CompanionGuard.wrap(bad, seen::add);

        assertFalse(c.enabled());
        assertFalse(c.pageHit(1f, 1f));
        c.invalidate();

        assertEquals(1, seen.size());
    }
}
