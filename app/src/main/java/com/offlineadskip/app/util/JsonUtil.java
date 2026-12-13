package com.offlineadskip.app.util;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** org.json 的小工具，避免在各处重复处理 null 与类型。 */
public final class JsonUtil {

    private JsonUtil() {
    }

    public static List<String> stringList(JSONObject object, String key) {
        List<String> result = new ArrayList<String>();
        if (object == null) {
            return result;
        }
        JSONArray array = object.optJSONArray(key);
        if (array == null) {
            return result;
        }
        for (int i = 0; i < array.length(); i++) {
            Object value = array.opt(i);
            if (value instanceof String) {
                result.add((String) value);
            }
        }
        return result;
    }

    public static double optDouble(JSONObject object, String key, double fallback) {
        if (object == null) {
            return fallback;
        }
        Object value = object.opt(key);
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        return fallback;
    }

    public static int optInt(JSONObject object, String key, int fallback) {
        if (object == null) {
            return fallback;
        }
        Object value = object.opt(key);
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        return fallback;
    }

    public static boolean optBoolean(JSONObject object, String key, boolean fallback) {
        if (object == null) {
            return fallback;
        }
        Object value = object.opt(key);
        if (value instanceof Boolean) {
            return ((Boolean) value).booleanValue();
        }
        return fallback;
    }

    public static String optString(JSONObject object, String key, String fallback) {
        if (object == null) {
            return fallback;
        }
        Object value = object.opt(key);
        if (value instanceof String) {
            return (String) value;
        }
        return fallback;
    }
}
