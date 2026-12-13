package com.offlineadskip.app.core;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class CountdownParserTest {

    @Test
    public void parsesChineseCountdown() {
        assertEquals(Integer.valueOf(5), CountdownParser.extract("跳过 5s"));
        assertEquals(Integer.valueOf(3), CountdownParser.extract("跳过3秒"));
        assertEquals(Integer.valueOf(8), CountdownParser.extract("8s后跳过"));
        assertEquals(Integer.valueOf(6), CountdownParser.extract("广告 6 秒后关闭"));
    }

    @Test
    public void parsesEnglishAndClockFormats() {
        assertEquals(Integer.valueOf(4), CountdownParser.extract("Skip Ad 4"));
        assertEquals(Integer.valueOf(8), CountdownParser.extract("00:08"));
        assertEquals(Integer.valueOf(90), CountdownParser.extract("01：30"));
    }

    @Test
    public void ignoresTextWithoutCountdown() {
        assertNull(CountdownParser.extract("跳过广告"));
        assertNull(CountdownParser.extract("关闭广告"));
        assertNull(CountdownParser.extract(""));
        assertNull(CountdownParser.extract(null));
    }

    @Test
    public void extractsBestUsesLargestValueAcrossFragments() {
        assertEquals(5, CountdownParser.extractBest("跳过广告", "5s后自动跳过").intValue());
        assertNull(CountdownParser.extractBest("跳过广告", "关闭广告"));
    }
}
