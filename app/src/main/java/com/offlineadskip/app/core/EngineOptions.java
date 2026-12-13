package com.offlineadskip.app.core;

import java.util.ArrayList;
import java.util.List;

/** 用户可在界面上调整的运行参数。 */
public final class EngineOptions {

    public boolean masterEnabled = true;
    public boolean genericEnabled = true;
    public boolean strictMode = true;
    public boolean debugLogEnabled = false;
    /** 发现即点：识别到跳过/关闭控件后立刻点击，不等待读秒结束。 */
    public boolean instantMode = true;
    public int countdownThresholdSec = 1;
    public int minDwellMs = 0;
    public int globalMinIntervalMs = 180;
    public int recheckDelayMs = 250;
    public int maxRechecks = 12;
    public int failurePauseSec = 45;
    public final List<String> excludedPackages = new ArrayList<String>();

    /** 取全局间隔与规则库全局间隔中更严格（更大）的值。 */
    public int effectiveMinInterval(Globals globals) {
        return Math.max(globalMinIntervalMs, globals == null ? 0 : globals.minIntervalMs);
    }
}
