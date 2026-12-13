package com.offlineadskip.app.core;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 规则仓库：内置资产 + 应用私有目录中的用户规则。
 * 同 ID 用户规则覆盖内置规则，全部为本地文件，不访问外部存储或网络。
 */
public class RuleRepository {

    private static final String ASSET_PATH = "rules/builtin_rules.json";
    /** 从本机已安装应用扫描生成的设备规则快照，随 APK 内置，纯本地数据。 */
    private static final String DEVICE_ASSET_PATH = "rules/device_rules.json";
    public static final String DEVICE_PREFIX = "dev_";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final Context context;
    private final File userFile;
    private final File tempFile;

    public RuleRepository(Context context) {
        this.context = context.getApplicationContext();
        File directory = new File(this.context.getFilesDir(), "rules");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IllegalStateException("无法创建本地规则目录");
        }
        this.userFile = new File(directory, "user_rules.json");
        this.tempFile = new File(directory, "user_rules.tmp");
    }

    /** 合并后的规则集：内置规则 + 设备应用规则 + 用户覆盖。 */
    public RuleSet load() {
        RuleSet base = RuleParser.parse(readAsset(ASSET_PATH));
        RuleSet device = loadDeviceQuietly();
        RuleSet user = loadUserQuietly();
        Map<String, SkipRule> merged = new LinkedHashMap<String, SkipRule>();
        for (SkipRule rule : base.rules) {
            merged.put(rule.id, rule);
        }
        List<String> warnings = new ArrayList<String>(base.warnings);
        if (device != null) {
            warnings.addAll(device.warnings);
            for (SkipRule rule : device.rules) {
                merged.put(rule.id, rule);
            }
        }
        if (user != null) {
            warnings.addAll(user.warnings);
            for (SkipRule rule : user.rules) {
                merged.put(rule.id, rule);
            }
        }
        return new RuleSet(base.globals, new ArrayList<SkipRule>(merged.values()), warnings);
    }

    /** 将本机扫描结果写入用户规则层，替换旧的 dev_ 规则，不影响手工规则。 */
    public int syncDeviceRules(List<SkipRule> scanned) {
        List<SkipRule> current = new ArrayList<SkipRule>(userRules());
        java.util.Iterator<SkipRule> iterator = current.iterator();
        while (iterator.hasNext()) {
            SkipRule rule = iterator.next();
            if (rule.id.startsWith(DEVICE_PREFIX)) {
                iterator.remove();
            }
        }
        int count = 0;
        if (scanned != null) {
            for (SkipRule rule : scanned) {
                if (rule != null && rule.id.startsWith(DEVICE_PREFIX)) {
                    current.add(rule);
                    count++;
                }
            }
        }
        saveUserRules(current);
        return count;
    }

    public List<SkipRule> userRules() {
        RuleSet user = loadUserQuietly();
        return user == null ? new ArrayList<SkipRule>() : user.rules;
    }

    public void saveUserRules(List<SkipRule> rules) {
        Globals globals = load().globals;
        RuleSet wrapper = new RuleSet(globals,
                rules == null ? new ArrayList<SkipRule>() : rules,
                new ArrayList<String>());
        String json = toPrettyJson(RuleParser.serialize(wrapper));
        writeAtomic(json.getBytes(UTF8));
    }

    public void importRules(String json) {
        RuleSet parsed = RuleParser.parse(json);
        if (parsed.rules.isEmpty()) {
            throw new IllegalArgumentException("导入文件中没有有效规则");
        }
        saveUserRules(parsed.rules);
    }

    public String exportJson() {
        return toPrettyJson(RuleParser.serialize(load()));
    }

    public void restoreBuiltin() {
        if (tempFile.exists()) {
            tempFile.delete();
        }
        if (userFile.exists() && !userFile.delete()) {
            throw new IllegalStateException("无法删除用户规则文件");
        }
    }

    public File getUserRuleFile() {
        return userFile;
    }

    private RuleSet loadUserQuietly() {
        if (!userFile.exists()) {
            return null;
        }
        try {
            return RuleParser.parse(readFile(userFile));
        } catch (RuntimeException e) {
            File broken = new File(userFile.getParentFile(), "user_rules.corrupt.json");
            if (userFile.renameTo(broken)) {
                return null;
            }
            return null;
        }
    }

    private RuleSet loadDeviceQuietly() {
        try {
            return RuleParser.parse(readAsset(DEVICE_ASSET_PATH));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String readAsset(String path) {
        InputStream input = null;
        try {
            input = context.getAssets().open(path);
            return readAll(input);
        } catch (IOException e) {
            throw new IllegalStateException("无法读取内置规则资产", e);
        } finally {
            closeQuietly(input);
        }
    }

    private String readFile(File file) {
        FileInputStream input = null;
        try {
            input = new FileInputStream(file);
            return readAll(input);
        } catch (IOException e) {
            throw new IllegalStateException("无法读取本地规则文件", e);
        } finally {
            closeQuietly(input);
        }
    }

    private String readAll(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            output.write(buffer, 0, count);
        }
        return new String(output.toByteArray(), UTF8);
    }

    private void writeAtomic(byte[] data) {
        FileOutputStream output = null;
        try {
            output = new FileOutputStream(tempFile);
            output.write(data);
            output.flush();
        } catch (IOException e) {
            throw new IllegalStateException("写入本地规则失败", e);
        } finally {
            closeQuietly(output);
        }
        if (userFile.exists() && !userFile.delete()) {
            throw new IllegalStateException("无法替换旧的用户规则文件");
        }
        if (!tempFile.renameTo(userFile)) {
            throw new IllegalStateException("无法提交用户规则文件");
        }
    }

    private static String toPrettyJson(JSONObject object) {
        try {
            return object.toString(2);
        } catch (JSONException e) {
            throw new IllegalStateException("格式化规则 JSON 失败", e);
        }
    }

    private static void closeQuietly(java.io.Closeable closeable) {
        if (closeable == null) {
            return;
        }
        try {
            closeable.close();
        } catch (IOException ignored) {
            // 关闭失败不影响主体流程
        }
    }
}
