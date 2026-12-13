package com.offlineadskip.app.core;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RuleParserTest {

    private static final String MINIMAL = "{"
            + "\"schemaVersion\":1,"
            + "\"globals\":{\"blockTextPatterns\":[\"支付\"],\"maxWidthRatio\":0.5,"
            + "\"maxHeightRatio\":0.2,\"maxAreaRatio\":0.08,\"minIntervalMs\":800},"
            + "\"rules\":[{"
            + "\"id\":\"demo\",\"name\":\"示例\",\"enabled\":true,\"priority\":90,"
            + "\"minDwellMs\":1000,\"maxClicks\":2,"
            + "\"packages\":[\"com.demo.*\"],\"activities\":[],"
            + "\"selectors\":[{\"id\":\"s1\",\"textPatterns\":[\"^跳过\"],"
            + "\"regions\":[\"TOP_RIGHT\"],\"score\":100,\"maxWidthRatio\":0.4,"
            + "\"maxHeightRatio\":0.2}]"
            + "}]}";

    @Test
    public void parsesMinimalRuleSet() {
        RuleSet set = RuleParser.parse(MINIMAL);
        assertEquals(1, set.rules.size());
        assertEquals("demo", set.rules.get(0).id);
        assertEquals(800, set.globals.minIntervalMs);
        assertEquals(0.08, set.globals.maxAreaRatio, 0.0001);
        assertTrue(set.warnings.isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnsupportedSchema() {
        RuleParser.parse("{\"schemaVersion\":99,\"rules\":[]}");
    }

    @Test
    public void invalidRegexIsReportedInsteadOfCrashing() {
        RuleSet set = RuleParser.parse(MINIMAL.replace("^跳过", "["));
        assertFalse(set.warnings.isEmpty());
        assertTrue(set.warnings.get(0).contains("非法正则"));
    }

    @Test
    public void serializeThenParseKeepsRules() {
        RuleSet first = RuleParser.parse(MINIMAL);
        JSONObject json = RuleParser.serialize(first);
        RuleSet second = RuleParser.parse(json.toString());
        assertEquals(first.rules.size(), second.rules.size());
        assertEquals("demo", second.rules.get(0).id);
        assertEquals("支付", second.globals.blockPatternStrings.get(0));
    }

    @Test
    public void createRuleRejectsEmptyIdentity() {
        try {
            RuleParser.createRule("", "空", java.util.Arrays.asList("com.a"),
                    java.util.Collections.<String>emptyList(),
                    java.util.Arrays.asList("跳过"),
                    java.util.Collections.<String>emptyList(),
                    java.util.Collections.<String>emptyList(),
                    "ANY", 80, 1200, 2);
            org.junit.Assert.fail("应当抛出异常");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("不能为空"));
        }
    }
}
