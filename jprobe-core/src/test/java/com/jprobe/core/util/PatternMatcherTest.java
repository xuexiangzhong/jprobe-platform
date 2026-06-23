package com.jprobe.core.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PatternMatcherTest {

    @Test
    void matchesWildcard() {
        assertTrue(PatternMatcher.matches("com.example.FooService", "com.example.*"));
        assertFalse(PatternMatcher.matches("com.other.Bar", "com.example.*"));
    }

    @Test
    void matchesStar() {
        assertTrue(PatternMatcher.matches("anything", "*"));
    }

    @Test
    void matchesExactOrSuffix() {
        assertTrue(PatternMatcher.matches("com.example.Foo", "Foo"));
        assertTrue(PatternMatcher.matches("Foo", "Foo"));
    }
}
