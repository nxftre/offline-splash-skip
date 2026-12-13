package com.offlineadskip.app.core;

import com.offlineadskip.app.util.StringUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * 规则决策：应用规则 -> 通用回退 -> 延迟复检 -> 安全不操作。
 * 本类只使用纯 Java 数据结构，可在 JVM 上完整单测。
 */
public final class RuleEngine {

    private RuleEngine() {
    }

    public static Decision decide(RuleSet ruleSet,
                                  EngineOptions options,
                                  SessionState session,
                                  String packageName,
                                  String activityName,
                                  List<NodeSnapshot> nodes,
                                  long now) {
        if (ruleSet == null || options == null || session == null) {
            return Decision.idle("引擎未初始化");
        }
        if (!options.masterEnabled) {
            return Decision.idle("总开关已关闭");
        }
        if (session.isPaused(now)) {
            return Decision.idle("连续失败，安全暂停中");
        }
        if (StringUtil.safe(packageName).isEmpty()) {
            return Decision.idle("未获取前台包名");
        }
        if (nodes == null || nodes.isEmpty()) {
            return Decision.idle("无可分析节点");
        }
        if (session.rechecks >= options.maxRechecks) {
            return Decision.idle("复检次数已用尽，保持不操作");
        }

        // 先按包名/Activity 过滤再排序：221 条规则里同一次事件通常只有少数适用，
        // 避免滑动时反复对全量规则排序与遍历。
        List<SkipRule> ordered = new ArrayList<SkipRule>();
        for (SkipRule rule : ruleSet.rules) {
            if (!StringUtil.matchAnyWildcard(rule.packages, packageName)) {
                continue;
            }
            if (!rule.activities.isEmpty()
                    && !StringUtil.matchAnyWildcard(rule.activities, activityName)) {
                continue;
            }
            ordered.add(rule);
        }
        Collections.sort(ordered, new Comparator<SkipRule>() {
            @Override
            public int compare(SkipRule a, SkipRule b) {
                return Integer.compare(b.priority, a.priority);
            }
        });

        List<Candidate> candidates = new ArrayList<Candidate>();
        boolean sawSkipLike = false;
        boolean sawCountdown = false;
        int maxCountdown = Integer.MIN_VALUE;
        String lastReason = "未命中任何规则";

        int minInterval = options.effectiveMinInterval(ruleSet.globals);

        for (SkipRule rule : ordered) {
            if (!rule.enabled) {
                continue;
            }
            if (rule.generic && !options.genericEnabled) {
                continue;
            }
            if (!StringUtil.matchAnyWildcard(rule.packages, packageName)) {
                continue;
            }
            if (!rule.activities.isEmpty()
                    && !StringUtil.matchAnyWildcard(rule.activities, activityName)) {
                continue;
            }

            int dwell = Math.max(rule.minDwellMs, options.minDwellMs);
            int clickLimit = Math.max(1, rule.maxClicks);

            for (Selector selector : rule.selectors) {
                String key = rule.id + "/" + selector.id;
                if (session.failedSelectors.contains(key)) {
                    lastReason = "该选择器本次会话已判定失败，尝试回退";
                    continue;
                }
                Long firstSeen = session.selectorFirstSeen.get(key);
                if (firstSeen == null) {
                    session.selectorFirstSeen.put(key, Long.valueOf(now));
                    firstSeen = Long.valueOf(now);
                }
                // 发现即点模式下不再驻留等待；仅在用户显式关闭时才按驻留时间守门。
                boolean dwellReached = options.instantMode
                        || now - firstSeen.longValue() >= dwell;

                for (NodeSnapshot node : nodes) {
                    if (!SafetyGuard.selectorMatches(selector, node)) {
                        continue;
                    }
                    sawSkipLike = true;

                    Integer countdown = CountdownParser.extractBest(
                            node.text, node.desc, node.contextText);
                    if (countdown != null) {
                        if (countdown > maxCountdown) {
                            maxCountdown = countdown.intValue();
                        }
                        if (countdown.intValue() > options.countdownThresholdSec) {
                            // 倒计时是非广告的正向信号，不再是“等待读秒结束”的阻断条件。
                            sawCountdown = true;
                            if (!options.instantMode) {
                                lastReason = "倒计时未结束（剩余 " + countdown + "s）";
                                continue;
                            }
                        }
                    }

                    if (!dwellReached) {
                        lastReason = "驻留时间不足，等待倒计时";
                        continue;
                    }

                    if (SafetyGuard.isTextBlocked(node, ruleSet.globals)) {
                        lastReason = "命中屏蔽词，拒绝点击";
                        continue;
                    }
                    if (!SafetyGuard.isSizeAllowed(node, ruleSet.globals, selector)) {
                        lastReason = "控件尺寸异常，疑似整屏广告";
                        continue;
                    }
                    if (!SafetyGuard.isRegionAllowed(node, selector.regions)) {
                        lastReason = "控件位置不在允许区域";
                        continue;
                    }
                    if (!SafetyGuard.isGeometryAllowed(node)) {
                        lastReason = "控件位于系统栏或越界";
                        continue;
                    }
                    if (!SafetyGuard.isClickableEnough(node, options.strictMode)) {
                        lastReason = "控件不可点击";
                        continue;
                    }
                    if (now - session.lastActionAt < minInterval) {
                        lastReason = "点击间隔过短";
                        continue;
                    }
                    if (session.clicks >= clickLimit) {
                        lastReason = "达到该规则点击上限";
                        continue;
                    }

                    int score = selector.score + rule.priority / 10;
                    if (countdown != null) {
                        score += 5;
                    }
                    score -= Math.min(20, Math.max(0, node.depth));
                    candidates.add(new Candidate(rule, selector, node, score, key));
                }
            }
        }

        if (!candidates.isEmpty()) {
            Collections.sort(candidates, new Comparator<Candidate>() {
                @Override
                public int compare(Candidate a, Candidate b) {
                    return Integer.compare(b.score, a.score);
                }
            });
            Candidate best = candidates.get(0);
            return Decision.click(best, "命中 " + best.rule.id + "/" + best.selector.id);
        }

        if (sawSkipLike || sawCountdown) {
            long delay = options.recheckDelayMs;
            if (!options.instantMode && maxCountdown != Integer.MIN_VALUE
                    && maxCountdown > options.countdownThresholdSec) {
                long seconds = Math.max(0, maxCountdown - options.countdownThresholdSec);
                delay = Math.max(delay, Math.min(2000L, seconds * 1000L));
            }
            return Decision.recheck(delay, lastReason);
        }

        return Decision.idle(lastReason);
    }
}
