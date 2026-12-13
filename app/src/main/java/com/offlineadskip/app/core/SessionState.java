package com.offlineadskip.app.core;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 一次开屏会话的状态：防止同一广告被重复点击，并支持失败回退。 */
public final class SessionState {

    public String packageName = "";
    public String activity = "";
    public int clicks = 0;
    public int rechecks = 0;
    public int consecutiveFailures = 0;
    public long firstSeenAt = 0L;
    public long lastActionAt = 0L;
    public long pendingAt = 0L;
    public long pausedUntil = 0L;
    public String pendingKey = "";
    public String pendingFingerprint = "";
    public final Map<String, Long> selectorFirstSeen = new HashMap<String, Long>();
    public final Set<String> failedSelectors = new HashSet<String>();

    public void switchTo(String pkg, String act, long now) {
        String safePkg = pkg == null ? "" : pkg;
        String safeAct = act == null ? "" : act;
        // AccessibilityEvent 的 className 在同一页面内可能抖动，会话只按包名切换。
        if (!safePkg.equals(packageName)) {
            reset();
            packageName = safePkg;
            firstSeenAt = now;
        }
        activity = safeAct;
    }

    public boolean isPaused(long now) {
        return now < pausedUntil;
    }

    public void noteFailure(long now, int threshold, int pauseSeconds) {
        consecutiveFailures++;
        if (consecutiveFailures >= threshold) {
            pausedUntil = now + Math.max(1, pauseSeconds) * 1000L;
            consecutiveFailures = 0;
        }
    }

    public void noteSuccess() {
        consecutiveFailures = 0;
    }

    public void reset() {
        clicks = 0;
        rechecks = 0;
        firstSeenAt = 0L;
        lastActionAt = 0L;
        pendingAt = 0L;
        pendingKey = "";
        pendingFingerprint = "";
        selectorFirstSeen.clear();
        failedSelectors.clear();
        // 连续失败计数与暂停时间跨会话保留，作为全局熔断。
    }
}
