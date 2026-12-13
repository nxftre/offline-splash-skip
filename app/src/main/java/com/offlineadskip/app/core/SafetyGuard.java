package com.offlineadskip.app.core;

import com.offlineadskip.app.util.StringUtil;

import java.util.List;
import java.util.regex.Pattern;

/** 误触防护：尺寸、位置、系统栏、屏蔽词、可点击性。 */
public final class SafetyGuard {

    private SafetyGuard() {
    }

    public static boolean selectorMatches(Selector selector, NodeSnapshot node) {
        if (selector == null || node == null) {
            return false;
        }
        boolean anyCondition = !selector.textPatterns.isEmpty()
                || !selector.descPatterns.isEmpty()
                || !selector.idPatterns.isEmpty()
                || !selector.classPatterns.isEmpty();
        if (!anyCondition) {
            return false;
        }
        // 文本 / 内容描述 / 控件 ID 是三种等价的特征来源，任一命中即可；
        // 类名是附加过滤条件，避免只凭类名匹配到任意按钮。
        boolean hasIdentity = !selector.textPatterns.isEmpty()
                || !selector.descPatterns.isEmpty()
                || !selector.idPatterns.isEmpty();
        if (hasIdentity) {
            boolean identityMatched = StringUtil.matchesAnyPattern(selector.textPatterns, node.text)
                    || StringUtil.matchesAnyPattern(selector.descPatterns, node.desc)
                    || StringUtil.matchesAnyPattern(selector.idPatterns, node.resourceId);
            if (!identityMatched) {
                return false;
            }
        }
        if (!selector.classPatterns.isEmpty()) {
            return StringUtil.matchesAnyPattern(selector.classPatterns, node.className);
        }
        return hasIdentity;
    }

    /** 屏蔽词只看控件自身的文本与描述，避免父容器里的广告正文误伤跳过按钮。 */
    public static boolean isTextBlocked(NodeSnapshot node, Globals globals) {
        if (node == null || globals == null) {
            return true;
        }
        String ownText = StringUtil.safe(node.text) + " " + StringUtil.safe(node.desc);
        if (ownText.trim().isEmpty()) {
            return false;
        }
        for (Pattern pattern : globals.blockTextPatterns) {
            if (pattern != null && pattern.matcher(ownText).find()) {
                return true;
            }
        }
        return false;
    }

    public static boolean isSizeAllowed(NodeSnapshot node, Globals globals, Selector selector) {
        if (node == null || globals == null || node.width() <= 0 || node.height() <= 0) {
            return false;
        }
        double maxWidth = globals.maxWidthRatio;
        double maxHeight = globals.maxHeightRatio;
        if (selector != null) {
            maxWidth = Math.min(maxWidth, selector.maxWidthRatio);
            maxHeight = Math.min(maxHeight, selector.maxHeightRatio);
        }
        return node.widthRatio() <= maxWidth
                && node.heightRatio() <= maxHeight
                && node.areaRatio() <= globals.maxAreaRatio;
    }

    public static boolean isRegionAllowed(NodeSnapshot node, List<String> regions) {
        if (node == null) {
            return false;
        }
        if (regions == null || regions.isEmpty() || regions.contains(Selector.REGION_ANY)) {
            return true;
        }
        double x = node.centerXRatio();
        double y = node.centerYRatio();
        for (String region : regions) {
            if (region == null) {
                continue;
            }
            switch (region) {
                case Selector.REGION_TOP_RIGHT:
                    if (x >= 0.55 && y <= 0.42) {
                        return true;
                    }
                    break;
                case Selector.REGION_TOP_LEFT:
                    if (x <= 0.45 && y <= 0.42) {
                        return true;
                    }
                    break;
                case Selector.REGION_BOTTOM_RIGHT:
                    if (x >= 0.55 && y >= 0.55) {
                        return true;
                    }
                    break;
                case Selector.REGION_BOTTOM_LEFT:
                    if (x <= 0.45 && y >= 0.55) {
                        return true;
                    }
                    break;
                case Selector.REGION_CENTER:
                    if (x >= 0.30 && x <= 0.70 && y >= 0.25 && y <= 0.75) {
                        return true;
                    }
                    break;
                default:
                    break;
            }
        }
        return false;
    }

    /** 排除状态栏、导航栏以及明显越界的控件。 */
    public static boolean isGeometryAllowed(NodeSnapshot node) {
        if (node == null || node.screenWidth <= 0 || node.screenHeight <= 0) {
            return false;
        }
        if (node.left < -4 || node.top < -4
                || node.right > node.screenWidth + 4
                || node.bottom > node.screenHeight + 4) {
            return false;
        }
        double y = node.centerYRatio();
        return y >= 0.02 && y <= 0.96;
    }

    public static boolean isClickableEnough(NodeSnapshot node, boolean strictMode) {
        if (node == null) {
            return false;
        }
        if (!strictMode) {
            return true;
        }
        if (node.clickable || node.clickableChain) {
            return true;
        }
        // 有些应用（如微博）的跳过按钮是自绘或纯文本 TextView，自身与祖先都未标记 clickable，
        // 但仍能通过 ACTION_CLICK / 坐标手势响应。文本是强信号时不应被可点击性拦住。
        return isStrongSkipText(node.text) || isStrongSkipText(node.desc)
                || isStrongSkipId(node.resourceId);
    }

    /** 明确表达“跳过/关闭广告”的短文本，作为放宽可点击性检查的强信号。 */
    private static boolean isStrongSkipText(String value) {
        String text = StringUtil.safe(value).trim().toLowerCase();
        if (text.isEmpty() || text.length() > 12) {
            return false;
        }
        return text.equals("跳过") || text.equals("跳过广告")
                || text.equals("关闭") || text.equals("关闭广告")
                || text.equals("skip") || text.equals("skip ad")
                || text.matches("跳过\\s*\\d+\\s*[s秒]")
                || text.matches("\\d+\\s*[s秒]\\s*跳过");
    }

    private static boolean isStrongSkipId(String value) {
        String id = StringUtil.safe(value).toLowerCase();
        return id.contains("skip") || id.contains("jump") || id.contains("close_ad");
    }
}
