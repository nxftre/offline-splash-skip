package com.offlineadskip.app.core;

import com.offlineadskip.app.util.StringUtil;

/**
 * 无障碍节点的纯 Java 快照。引擎只依赖本对象，
 * 因此规则匹配、倒计时与安全判断都可以在 JVM 上单测。
 */
public final class NodeSnapshot {

    public String text = "";
    public String desc = "";
    public String resourceId = "";
    public String className = "";
    /** 父节点与子节点文本的有限拼接，用于从容器上读取倒计时。 */
    public String contextText = "";
    public boolean clickable;
    public boolean clickableChain;
    public boolean visible = true;
    public boolean enabled = true;
    public int left;
    public int top;
    public int right;
    public int bottom;
    public int screenWidth;
    public int screenHeight;
    public int depth;
    /** 由 Android 层写入 AccessibilityNodeInfo，引擎不读取该字段。 */
    public Object tag;

    public int width() {
        return Math.max(0, right - left);
    }

    public int height() {
        return Math.max(0, bottom - top);
    }

    public double widthRatio() {
        return screenWidth <= 0 ? 0 : width() / (double) screenWidth;
    }

    public double heightRatio() {
        return screenHeight <= 0 ? 0 : height() / (double) screenHeight;
    }

    public double areaRatio() {
        return widthRatio() * heightRatio();
    }

    public double centerXRatio() {
        return screenWidth <= 0 ? 0 : ((left + right) / 2.0) / screenWidth;
    }

    public double centerYRatio() {
        return screenHeight <= 0 ? 0 : ((top + bottom) / 2.0) / screenHeight;
    }

    public String allText() {
        return StringUtil.safe(text) + " " + StringUtil.safe(desc) + " " + StringUtil.safe(contextText);
    }

    public String fingerprint() {
        return StringUtil.safe(text) + "|" + StringUtil.safe(desc) + "|"
                + StringUtil.safe(resourceId) + "|" + left + "," + top + "," + right + "," + bottom;
    }
}
