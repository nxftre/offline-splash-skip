package com.offlineadskip.app.core;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;

public class RuleEngineTest {

    private static final String PKG = "com.demo.app";
    private static final String JSON = "{"
            + "\"schemaVersion\":1,"
            + "\"globals\":{\"blockTextPatterns\":[\"立即下载\"],\"maxWidthRatio\":0.55,"
            + "\"maxHeightRatio\":0.30,\"maxAreaRatio\":0.10,\"minIntervalMs\":0},"
            + "\"rules\":["
            + "{\"id\":\"demo\",\"name\":\"示例\",\"enabled\":true,\"priority\":100,"
            + "\"minDwellMs\":100,\"maxClicks\":2,\"packages\":[\"com.demo.*\"],\"activities\":[],"
            + "\"selectors\":["
            + "{\"id\":\"s1\",\"textPatterns\":[\"^跳过\"],\"regions\":[\"TOP_RIGHT\"],"
            + "\"maxWidthRatio\":0.45,\"maxHeightRatio\":0.22,\"score\":100},"
            + "{\"id\":\"s2\",\"textPatterns\":[\"^关闭广告\"],\"regions\":[\"TOP_RIGHT\"],"
            + "\"maxWidthRatio\":0.45,\"maxHeightRatio\":0.22,\"score\":90}"
            + "]},"
            + "{\"id\":\"generic\",\"name\":\"通用\",\"enabled\":true,\"priority\":1,"
            + "\"minDwellMs\":100,\"maxClicks\":1,\"packages\":[\"*\"],\"activities\":[],"
            + "\"generic\":true,\"selectors\":["
            + "{\"id\":\"g1\",\"textPatterns\":[\"^跳过\"],\"regions\":[\"TOP_RIGHT\"],"
            + "\"maxWidthRatio\":0.45,\"maxHeightRatio\":0.22,\"score\":1}"
            + "]}]}";

    private static RuleSet set() {
        return RuleParser.parse(JSON);
    }

    private static EngineOptions options() {
        EngineOptions options = new EngineOptions();
        options.instantMode = true;
        options.countdownThresholdSec = 1;
        options.minDwellMs = 0;
        options.globalMinIntervalMs = 0;
        options.strictMode = true;
        return options;
    }

    private static NodeSnapshot node(String text, String context, String desc) {
        NodeSnapshot node = new NodeSnapshot();
        node.text = text;
        node.contextText = context;
        node.desc = desc;
        node.className = "android.widget.Button";
        node.clickable = true;
        node.visible = true;
        node.enabled = true;
        node.screenWidth = 1080;
        node.screenHeight = 1920;
        node.left = 900;
        node.top = 60;
        node.right = 1040;
        node.bottom = 120;
        node.depth = 4;
        return node;
    }

    private static SessionState session(long now) {
        SessionState session = new SessionState();
        session.switchTo(PKG, "SplashActivity", now);
        return session;
    }

    @Test
    public void clicksImmediatelyEvenWhenCountdownRunning() {
        SessionState state = session(1000L);
        Decision decision = RuleEngine.decide(set(), options(), state, PKG, "SplashActivity",
                Collections.singletonList(node("跳过 8s", "8s后自动跳过", "")), 1100L);
        assertEquals(Decision.Type.CLICK, decision.type);
        assertEquals("s1", decision.candidate.selector.id);
    }

    @Test
    public void respectsMinimumDwellTimeWhenInstantModeOff() {
        EngineOptions waiting = options();
        waiting.instantMode = false;
        waiting.minDwellMs = 100;
        SessionState state = session(0L);
        Decision decision = RuleEngine.decide(set(), waiting, state, PKG, "SplashActivity",
                Collections.singletonList(node("跳过广告", "", "")), 50L);
        // 关闭发现即点后，驻留期内仍只安排复检。
        org.junit.Assert.assertNotEquals(Decision.Type.CLICK, decision.type);
    }

    @Test
    public void refusesBlockedTextEvenIfItMatchesSkipPattern() {
        SessionState state = session(0L);
        state.selectorFirstSeen.put("demo/s1", 0L);
        EngineOptions noGeneric = options();
        noGeneric.genericEnabled = false;
        Decision decision = RuleEngine.decide(set(), noGeneric, state, PKG, "SplashActivity",
                Collections.singletonList(node("跳过 1s", "", "立即下载")), 1000L);
        org.junit.Assert.assertNotEquals(Decision.Type.CLICK, decision.type);
    }

    @Test
    public void fallsBackToSecondSelectorWhenFirstFailed() {
        SessionState state = session(0L);
        state.failedSelectors.add("demo/s1");
        state.selectorFirstSeen.put("demo/s2", 0L);
        Decision decision = RuleEngine.decide(set(), options(), state, PKG, "SplashActivity",
                Collections.singletonList(node("关闭广告", "", "")), 1000L);
        assertEquals(Decision.Type.CLICK, decision.type);
        assertEquals("s2", decision.candidate.selector.id);
    }

    @Test
    public void genericRuleCanBeDisabled() {
        EngineOptions enabled = options();
        SessionState stateA = session(0L);
        stateA.switchTo("com.other.app", "Activity", 0L);
        stateA.selectorFirstSeen.put("generic/g1", 0L);
        Decision withGeneric = RuleEngine.decide(set(), enabled, stateA, "com.other.app", "Activity",
                Collections.singletonList(node("跳过广告", "", "")), 1000L);
        assertEquals(Decision.Type.CLICK, withGeneric.type);

        EngineOptions disabled = options();
        disabled.genericEnabled = false;
        SessionState stateB = session(0L);
        stateB.switchTo("com.other.app", "Activity", 0L);
        stateB.selectorFirstSeen.put("generic/g1", 0L);
        Decision withoutGeneric = RuleEngine.decide(set(), disabled, stateB, "com.other.app", "Activity",
                Collections.singletonList(node("跳过广告", "", "")), 1000L);
        assertEquals(Decision.Type.IDLE, withoutGeneric.type);
    }

    @Test
    public void stopsAfterSafetyPause() {
        SessionState state = session(0L);
        state.noteFailure(1000L, 1, 30);
        Decision decision = RuleEngine.decide(set(), options(), state, PKG, "SplashActivity",
                Collections.singletonList(node("跳过广告", "", "")), 2000L);
        assertEquals(Decision.Type.IDLE, decision.type);
    }
}
