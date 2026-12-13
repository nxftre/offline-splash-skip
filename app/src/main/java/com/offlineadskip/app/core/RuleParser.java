package com.offlineadskip.app.core;

import com.offlineadskip.app.util.JsonUtil;
import com.offlineadskip.app.util.StringUtil;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** 本地规则 JSON 的解析与序列化。schemaVersion=1。 */
public final class RuleParser {

    public static final int SCHEMA_VERSION = 1;

    private static final double DEFAULT_MAX_WIDTH = 0.55;
    private static final double DEFAULT_MAX_HEIGHT = 0.30;
    private static final double DEFAULT_MAX_AREA = 0.10;
    private static final int DEFAULT_MIN_INTERVAL = 700;

    private RuleParser() {
    }

    public static RuleSet parse(String json) {
        JSONObject root;
        try {
            root = new JSONObject(json);
        } catch (JSONException e) {
            throw new IllegalArgumentException("JSON 解析失败: " + e.getMessage(), e);
        }
        int schema = JsonUtil.optInt(root, "schemaVersion", SCHEMA_VERSION);
        if (schema != SCHEMA_VERSION) {
            throw new IllegalArgumentException("不支持的 schemaVersion: " + schema);
        }

        List<String> warnings = new ArrayList<String>();
        Globals globals = parseGlobals(root.optJSONObject("globals"), warnings);
        List<SkipRule> rules = new ArrayList<SkipRule>();

        JSONArray array = root.optJSONArray("rules");
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    warnings.add("第 " + (i + 1) + " 条规则不是对象，已跳过");
                    continue;
                }
                SkipRule rule = parseRule(item, warnings);
                if (rule != null) {
                    rules.add(rule);
                }
            }
        }
        return new RuleSet(globals, rules, warnings);
    }

    private static Globals parseGlobals(JSONObject object, List<String> warnings) {
        List<String> raw = JsonUtil.stringList(object, "blockTextPatterns");
        List<Pattern> compiled = compilePatterns(raw, warnings, "globals.blockTextPatterns");
        return new Globals(
                raw,
                compiled,
                JsonUtil.optDouble(object, "maxWidthRatio", DEFAULT_MAX_WIDTH),
                JsonUtil.optDouble(object, "maxHeightRatio", DEFAULT_MAX_HEIGHT),
                JsonUtil.optDouble(object, "maxAreaRatio", DEFAULT_MAX_AREA),
                JsonUtil.optInt(object, "minIntervalMs", DEFAULT_MIN_INTERVAL));
    }

    private static SkipRule parseRule(JSONObject object, List<String> warnings) {
        String id = JsonUtil.optString(object, "id", "").trim();
        if (id.isEmpty()) {
            warnings.add("发现缺少 id 的规则，已跳过");
            return null;
        }
        List<String> packages = JsonUtil.stringList(object, "packages");
        if (packages.isEmpty()) {
            warnings.add("规则 " + id + " 没有 packages，已跳过");
            return null;
        }

        String name = JsonUtil.optString(object, "name", id);
        boolean enabled = JsonUtil.optBoolean(object, "enabled", true);
        boolean generic = JsonUtil.optBoolean(object, "generic", false);
        int priority = JsonUtil.optInt(object, "priority", 50);
        int dwell = Math.max(0, JsonUtil.optInt(object, "minDwellMs", 1200));
        int clicks = Math.max(1, JsonUtil.optInt(object, "maxClicks", 2));
        List<String> activities = JsonUtil.stringList(object, "activities");

        List<Selector> selectors = new ArrayList<Selector>();
        JSONArray array = object.optJSONArray("selectors");
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                String selectorId = JsonUtil.optString(item, "id", "selector-" + i);
                List<String> texts = JsonUtil.stringList(item, "textPatterns");
                List<String> descs = JsonUtil.stringList(item, "descPatterns");
                List<String> ids = JsonUtil.stringList(item, "resourceIdPatterns");
                List<String> classes = JsonUtil.stringList(item, "classPatterns");
                String prefix = "规则 " + id + " 的选择器 " + selectorId;
                List<Pattern> textPatterns = compilePatterns(texts, warnings, prefix + ".textPatterns");
                List<Pattern> descPatterns = compilePatterns(descs, warnings, prefix + ".descPatterns");
                List<Pattern> idPatterns = compilePatterns(ids, warnings, prefix + ".resourceIdPatterns");
                List<Pattern> classPatterns = compilePatterns(classes, warnings, prefix + ".classPatterns");
                List<String> regions = JsonUtil.stringList(item, "regions");
                if (regions.isEmpty()) {
                    regions.add(Selector.REGION_ANY);
                }
                double maxWidth = JsonUtil.optDouble(item, "maxWidthRatio", DEFAULT_MAX_WIDTH);
                double maxHeight = JsonUtil.optDouble(item, "maxHeightRatio", DEFAULT_MAX_HEIGHT);
                int score = JsonUtil.optInt(item, "score", 50);
                selectors.add(new Selector(selectorId, texts, descs, ids, classes,
                        textPatterns, descPatterns, idPatterns, classPatterns,
                        regions, maxWidth, maxHeight, score));
            }
        }
        if (selectors.isEmpty()) {
            warnings.add("规则 " + id + " 没有可用选择器，已跳过");
            return null;
        }
        return new SkipRule(id, name, enabled, generic, priority, dwell, clicks,
                packages, activities, selectors);
    }

    private static List<Pattern> compilePatterns(List<String> raw,
                                                 List<String> warnings,
                                                 String context) {
        List<Pattern> compiled = new ArrayList<Pattern>();
        for (String value : raw) {
            try {
                compiled.add(StringUtil.compileRuleRegex(value));
            } catch (PatternSyntaxException e) {
                warnings.add(context + " 存在非法正则 [" + value + "]：" + e.getDescription());
            }
        }
        return compiled;
    }

    /** 供界面新增/编辑规则使用；非法正则直接抛错，不静默丢弃。 */
    public static SkipRule createRule(String id,
                                      String name,
                                      List<String> packages,
                                      List<String> activities,
                                      List<String> textPatterns,
                                      List<String> descPatterns,
                                      List<String> idPatterns,
                                      String region,
                                      int priority,
                                      int dwellMs,
                                      int maxClicks) {
        if (id == null || id.trim().isEmpty() || packages == null || packages.isEmpty()) {
            throw new IllegalArgumentException("规则 ID 与包名不能为空");
        }
        List<Pattern> texts = compileStrict(textPatterns);
        List<Pattern> descs = compileStrict(descPatterns);
        List<Pattern> ids = compileStrict(idPatterns);
        List<String> regions = new ArrayList<String>();
        String safeRegion = region == null || region.trim().isEmpty()
                ? Selector.REGION_ANY : region.trim().toUpperCase();
        regions.add(safeRegion);

        Selector selector = new Selector("user-skip",
                textPatterns, descPatterns, idPatterns, Collections.<String>emptyList(),
                texts, descs, ids, Collections.<Pattern>emptyList(),
                regions, 0.45, 0.22, 100);
        return new SkipRule(id.trim(), name == null ? id : name.trim(), true, false,
                priority, Math.max(0, dwellMs), Math.max(1, maxClicks),
                packages, activities == null ? Collections.<String>emptyList() : activities,
                Collections.singletonList(selector));
    }

    private static List<Pattern> compileStrict(List<String> raw) {
        List<Pattern> compiled = new ArrayList<Pattern>();
        if (raw == null) {
            return compiled;
        }
        for (String value : raw) {
            compiled.add(StringUtil.compileRuleRegex(value));
        }
        return compiled;
    }

    /** 在用户层覆盖内置规则的开关状态，不修改内置数据本身。 */
    public static SkipRule withEnabled(SkipRule source, boolean enabled) {
        if (source == null) {
            return null;
        }
        return new SkipRule(source.id, source.name, enabled, source.generic,
                source.priority, source.minDwellMs, source.maxClicks,
                source.packages, source.activities, source.selectors);
    }

    /** 序列化全部规则，供导出与本地保存使用。 */
    public static JSONObject serialize(RuleSet ruleSet) {
        JSONObject root = new JSONObject();
        try {
            root.put("schemaVersion", SCHEMA_VERSION);
            root.put("generatedAt", "");
            root.put("note", "本地导出，仅保存在设备本地");

            Globals globals = ruleSet.globals;
            JSONObject globalObject = new JSONObject();
            globalObject.put("blockTextPatterns", new JSONArray(globals.blockPatternStrings));
            globalObject.put("maxWidthRatio", globals.maxWidthRatio);
            globalObject.put("maxHeightRatio", globals.maxHeightRatio);
            globalObject.put("maxAreaRatio", globals.maxAreaRatio);
            globalObject.put("minIntervalMs", globals.minIntervalMs);
            root.put("globals", globalObject);

            JSONArray rules = new JSONArray();
            for (SkipRule rule : ruleSet.rules) {
                JSONObject item = new JSONObject();
                item.put("id", rule.id);
                item.put("name", rule.name);
                item.put("enabled", rule.enabled);
                item.put("generic", rule.generic);
                item.put("priority", rule.priority);
                item.put("minDwellMs", rule.minDwellMs);
                item.put("maxClicks", rule.maxClicks);
                item.put("packages", new JSONArray(rule.packages));
                item.put("activities", new JSONArray(rule.activities));

                JSONArray selectors = new JSONArray();
                for (Selector selector : rule.selectors) {
                    JSONObject s = new JSONObject();
                    s.put("id", selector.id);
                    s.put("textPatterns", new JSONArray(selector.textPatternStrings));
                    s.put("descPatterns", new JSONArray(selector.descPatternStrings));
                    s.put("resourceIdPatterns", new JSONArray(selector.idPatternStrings));
                    s.put("classPatterns", new JSONArray(selector.classPatternStrings));
                    s.put("regions", new JSONArray(selector.regions));
                    s.put("maxWidthRatio", selector.maxWidthRatio);
                    s.put("maxHeightRatio", selector.maxHeightRatio);
                    s.put("score", selector.score);
                    selectors.put(s);
                }
                item.put("selectors", selectors);
                rules.put(item);
            }
            root.put("rules", rules);
        } catch (JSONException e) {
            throw new IllegalStateException("序列化规则失败", e);
        }
        return root;
    }
}
