package com.offlineadskip.app.core;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 一个可点击目标的匹配条件。各类条件为 AND 关系；
 * 同一条件列表内部为 OR 关系；空列表视为不参与判断。
 */
public final class Selector {

    public static final String REGION_ANY = "ANY";
    public static final String REGION_TOP_RIGHT = "TOP_RIGHT";
    public static final String REGION_TOP_LEFT = "TOP_LEFT";
    public static final String REGION_BOTTOM_RIGHT = "BOTTOM_RIGHT";
    public static final String REGION_BOTTOM_LEFT = "BOTTOM_LEFT";
    public static final String REGION_CENTER = "CENTER";

    public final String id;
    public final List<String> textPatternStrings;
    public final List<String> descPatternStrings;
    public final List<String> idPatternStrings;
    public final List<String> classPatternStrings;
    public final List<Pattern> textPatterns;
    public final List<Pattern> descPatterns;
    public final List<Pattern> idPatterns;
    public final List<Pattern> classPatterns;
    public final List<String> regions;
    public final double maxWidthRatio;
    public final double maxHeightRatio;
    public final int score;

    public Selector(String id,
                    List<String> textPatternStrings,
                    List<String> descPatternStrings,
                    List<String> idPatternStrings,
                    List<String> classPatternStrings,
                    List<Pattern> textPatterns,
                    List<Pattern> descPatterns,
                    List<Pattern> idPatterns,
                    List<Pattern> classPatterns,
                    List<String> regions,
                    double maxWidthRatio,
                    double maxHeightRatio,
                    int score) {
        this.id = id;
        this.textPatternStrings = textPatternStrings;
        this.descPatternStrings = descPatternStrings;
        this.idPatternStrings = idPatternStrings;
        this.classPatternStrings = classPatternStrings;
        this.textPatterns = textPatterns;
        this.descPatterns = descPatterns;
        this.idPatterns = idPatterns;
        this.classPatterns = classPatterns;
        this.regions = regions;
        this.maxWidthRatio = maxWidthRatio;
        this.maxHeightRatio = maxHeightRatio;
        this.score = score;
    }
}
