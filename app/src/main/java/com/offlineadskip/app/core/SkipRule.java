package com.offlineadskip.app.core;

import java.util.List;

/** 单个应用（或通用）规则。 */
public final class SkipRule {

    public final String id;
    public final String name;
    public final boolean enabled;
    public final boolean generic;
    public final int priority;
    public final int minDwellMs;
    public final int maxClicks;
    public final List<String> packages;
    public final List<String> activities;
    public final List<Selector> selectors;

    public SkipRule(String id,
                    String name,
                    boolean enabled,
                    boolean generic,
                    int priority,
                    int minDwellMs,
                    int maxClicks,
                    List<String> packages,
                    List<String> activities,
                    List<Selector> selectors) {
        this.id = id;
        this.name = name;
        this.enabled = enabled;
        this.generic = generic;
        this.priority = priority;
        this.minDwellMs = minDwellMs;
        this.maxClicks = maxClicks;
        this.packages = packages;
        this.activities = activities;
        this.selectors = selectors;
    }

    public String displayName() {
        return (name == null || name.trim().isEmpty()) ? id : name;
    }
}
