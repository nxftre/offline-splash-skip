package com.offlineadskip.app.util;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** 纯 Java 字符串与正则工具，便于 JVM 单元测试。 */
public final class StringUtil {

    private StringUtil() {
    }

    public static String safe(String value) {
        return value == null ? "" : value;
    }

    /** 按英文逗号切分并去空、去重前不做额外处理，保持用户顺序。 */
    public static List<String> splitComma(String value) {
        List<String> out = new ArrayList<String>();
        if (value == null) {
            return out;
        }
        for (String part : value.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
        }
        return out;
    }

    /** 仅支持 * 通配符的包名/类名匹配，忽略大小写。 */
    public static boolean matchWildcard(String pattern, String value) {
        if (pattern == null || value == null) {
            return false;
        }
        if ("*".equals(pattern.trim())) {
            return true;
        }
        StringBuilder regex = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '*') {
                regex.append(".*");
            } else {
                regex.append(Pattern.quote(String.valueOf(c)));
            }
        }
        try {
            return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE).matcher(value).matches();
        } catch (PatternSyntaxException e) {
            return false;
        }
    }

    public static boolean matchAnyWildcard(List<String> patterns, String value) {
        if (patterns == null || value == null) {
            return false;
        }
        for (String pattern : patterns) {
            if (matchWildcard(pattern, value)) {
                return true;
            }
        }
        return false;
    }

    /** 统一编译规则正则：忽略大小写、支持 Unicode。 */
    public static Pattern compileRuleRegex(String regex) throws PatternSyntaxException {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    public static boolean matchesAnyPattern(List<Pattern> patterns, String value) {
        if (patterns == null || value == null) {
            return false;
        }
        for (Pattern pattern : patterns) {
            if (pattern != null && pattern.matcher(value).find()) {
                return true;
            }
        }
        return false;
    }
}
