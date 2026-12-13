package com.offlineadskip.app.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从按钮文本及其上下文提取「剩余秒数」。
 * 返回 null 表示文本中没有可识别的倒计时；返回 0 表示倒计时已结束。
 * 完全本地计算，不涉及任何网络或时间服务。
 */
public final class CountdownParser {

    private static final int MAX_SECONDS = 600;

    /** 5s后跳过 / 5秒后关闭 / Skip Ad in 5s */
    private static final Pattern BEFORE_VERB = Pattern.compile(
            "(\\d{1,3})\\s*(?:秒|s|S)\\s*(?:(?:后|之后|in)\\D{0,6})?(?:跳过|关闭|skip)",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** 跳过 5s / 广告 05 / skip ad 3 / 关闭广告(8) */
    private static final Pattern AFTER_VERB = Pattern.compile(
            "(?:跳过|关闭|广告|skip|ad)\\D{0,8}(\\d{1,3})\\s*(?:秒|s|S)?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    /** 纯数字或数字+单位：5 / 05秒 */
    private static final Pattern PURE_NUMBER = Pattern.compile("^\\s*(\\d{1,3})\\s*(?:秒|s|S)?\\s*$",
            Pattern.CASE_INSENSITIVE);

    /** 00:08 / 01：30 */
    private static final Pattern CLOCK = Pattern.compile("(?:^|\\D)(\\d{1,2})\\s*[:：]\\s*(\\d{2})(?:$|\\D)");

    private CountdownParser() {
    }

    /** 取所有匹配中的最大值：宁可晚点点击，也不提前误触。 */
    public static Integer extract(String text) {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        List<Integer> found = new ArrayList<Integer>();
        collect(BEFORE_VERB, text, 1, found);
        collect(AFTER_VERB, text, 1, found);
        collect(PURE_NUMBER, text, 1, found);

        Matcher clock = CLOCK.matcher(text);
        while (clock.find()) {
            try {
                int minutes = Integer.parseInt(clock.group(1));
                int seconds = Integer.parseInt(clock.group(2));
                if (seconds < 60) {
                    found.add(minutes * 60 + seconds);
                }
            } catch (NumberFormatException ignored) {
                // 忽略异常片段，继续其它模式
            }
        }

        if (found.isEmpty()) {
            return null;
        }
        int max = 0;
        for (Integer value : found) {
            if (value != null && value > max) {
                max = value;
            }
        }
        return Math.min(max, MAX_SECONDS);
    }

    /** 对多段文本分别提取后取最大值，避免跨文本拼接产生伪匹配。 */
    public static Integer extractBest(String... texts) {
        if (texts == null) {
            return null;
        }
        Integer best = null;
        for (String text : texts) {
            Integer value = extract(text);
            if (value != null && (best == null || value > best)) {
                best = value;
            }
        }
        return best;
    }

    private static void collect(Pattern pattern, String text, int group, List<Integer> out) {
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            try {
                int value = Integer.parseInt(matcher.group(group));
                if (value >= 0 && value <= MAX_SECONDS) {
                    out.add(value);
                }
            } catch (NumberFormatException ignored) {
                // 忽略异常片段
            }
        }
    }
}
