package com.os4.musiccover;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import kotlin.collections.CollectionsKt;
import org.junit.Test;

public class StrongCopyTest {
    /** A weak set whose only element is collected right after its size was read. */
    private static <T> Set<T> collected() {
        return new AbstractSet<>() {
            @Override public int size() { return 1; }
            @Override public Iterator<T> iterator() { return Collections.emptyIterator(); }
        };
    }

    @Test public void elementCollectedAfterSizeIsJustMissing() {
        assertThrows(NoSuchElementException.class, () -> CollectionsKt.toList(collected()));
        assertTrue(StrongCopyKt.strongCopy(StrongCopyTest.<Object>collected()).isEmpty());
        Map<Object, Object> map = new AbstractMap<>() {
            @Override public Set<Entry<Object, Object>> entrySet() { return collected(); }
        };
        assertTrue(StrongCopyKt.strongCopy(map).isEmpty());
    }

    @Test public void copiesWhatIsThere() {
        assertEquals(List.of("a", "b"), StrongCopyKt.strongCopy(List.of("a", "b")));
        assertEquals(Map.of("a", 1), StrongCopyKt.strongCopy(Map.of("a", 1)));
    }
}