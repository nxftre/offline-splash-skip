package com.offlineadskip.app.core;

import com.offlineadskip.app.util.StringUtil;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StringUtilTest {

    @Test
    public void wildcardSupportsStarAndIsCaseInsensitive() {
        assertTrue(StringUtil.matchWildcard("*", "com.example.app"));
        assertTrue(StringUtil.matchWildcard("com.*.app", "COM.EXAMPLE.APP"));
        assertTrue(StringUtil.matchWildcard("com.ss.android.*", "com.ss.android.ugc.aweme"));
        assertFalse(StringUtil.matchWildcard("com.*.app", "com.example.activity"));
    }

    @Test
    public void matchAnyWildcardHandlesEmptyAndNull() {
        List<String> patterns = Arrays.asList("com.a.*", "com.b.*");
        assertTrue(StringUtil.matchAnyWildcard(patterns, "com.b.app"));
        assertFalse(StringUtil.matchAnyWildcard(patterns, "com.c.app"));
        assertFalse(StringUtil.matchAnyWildcard(null, "com.a.app"));
    }

    @Test
    public void compiledRegexIsCaseInsensitiveAndUsesFind() {
        Pattern pattern = StringUtil.compileRuleRegex("^skip\\s*ad$");
        assertTrue(StringUtil.matchesAnyPattern(Arrays.asList(pattern), "SKIP AD"));
        assertFalse(StringUtil.matchesAnyPattern(Arrays.asList(pattern), "skip ads"));
    }
}
