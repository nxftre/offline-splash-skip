package com.offlineadskip.app.core;

import java.util.List;
import java.util.regex.Pattern;

/** 全局安全约束：来源于内置规则 JSON，用户规则不覆盖，避免放宽防护。 */
public final class Globals {

    public final List<String> blockPatternStrings;
    public final List<Pattern> blockTextPatterns;
    public final double maxWidthRatio;
    public final double maxHeightRatio;
    public final double maxAreaRatio;
    public final int minIntervalMs;

    public Globals(List<String> blockPatternStrings,
                   List<Pattern> blockTextPatterns,
                   double maxWidthRatio,
                   double maxHeightRatio,
                   double maxAreaRatio,
                   int minIntervalMs) {
        this.blockPatternStrings = blockPatternStrings;
        this.blockTextPatterns = blockTextPatterns;
        this.maxWidthRatio = maxWidthRatio;
        this.maxHeightRatio = maxHeightRatio;
        this.maxAreaRatio = maxAreaRatio;
        this.minIntervalMs = minIntervalMs;
    }
}
