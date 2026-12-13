package com.offlineadskip.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import com.offlineadskip.app.core.RuleParser;
import com.offlineadskip.app.core.Selector;
import com.offlineadskip.app.core.SkipRule;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 只读扫描本机用户应用与有启动入口的系统应用，生成 dev_ 前缀的跳过规则。
 * 不申请任何权限，不访问网络；结果仅保存在应用私有目录。
 * 通过 Manifest 中的 MAIN/LAUNCHER 查询声明获取可见启动应用，不申请 QUERY_ALL_PACKAGES。
 */
public final class DeviceAppScanner {

    private static final String[] TEXT_PATTERNS = {
            "^\\s*跳过(\\s*\\d+\\s*[sS秒])?\\s*$",
            "^\\s*跳过广告\\s*$",
            "跳过\\s*\\d+\\s*[sS秒]",
            "^\\s*关闭广告\\s*$",
            "^\\s*[sS]kip\\s*(ad|ads)?\\s*\\d*\\s*$",
            "\\d+\\s*[sS秒]\\s*后跳过"
    };
    private static final String[] DESC_PATTERNS = {
            "跳过广告", "关闭广告", "skip ad", "跳过"
    };
    private static final String[] ID_PATTERNS = {
        "skip", "btn_skip", "close_ad", "ad_close", "jump"
    };

    private DeviceAppScanner() {
    }

    public static List<SkipRule> scan(Context context) {
        PackageManager pm = context.getPackageManager();
        Map<String, String> packages = new LinkedHashMap<String, String>();

        List<PackageInfo> installed = pm.getInstalledPackages(0);
        if (installed != null) {
            for (PackageInfo info : installed) {
                if (info == null || info.applicationInfo == null || info.packageName == null) {
                    continue;
                }
                ApplicationInfo app = info.applicationInfo;
                boolean system = (app.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        || (app.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
                if (system || info.packageName.equals(context.getPackageName())) {
                    continue;
                }
                String label = app.loadLabel(pm).toString();
                packages.put(info.packageName, label == null ? info.packageName : label);
            }
        }

        // 部分应用在包可见性限制下不会出现在 getInstalledPackages 中，
        // 通过桌面启动意图再补一次，尽量扩大本地覆盖范围。
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(launcher, 0);
        if (resolved != null) {
            for (ResolveInfo item : resolved) {
                if (item == null || item.activityInfo == null) {
                    continue;
                }
                String pkg = item.activityInfo.packageName;
                if (pkg == null || pkg.equals(context.getPackageName())) {
                    continue;
                }
                if (!packages.containsKey(pkg)) {
                    String label = item.loadLabel(pm).toString();
                    packages.put(pkg, label == null ? pkg : label);
                }
            }
        }

        List<SkipRule> rules = new ArrayList<SkipRule>();
        for (Map.Entry<String, String> entry : packages.entrySet()) {
            String pkg = entry.getKey();
            String id = "dev_" + pkg.replaceAll("[^A-Za-z0-9]", "_");
            SkipRule rule = RuleParser.createRule(
                    id,
                    entry.getValue(),
                    Collections.singletonList(pkg),
                    Collections.<String>emptyList(),
                    Arrays.asList(TEXT_PATTERNS),
                    Arrays.asList(DESC_PATTERNS),
                    Arrays.asList(ID_PATTERNS),
                    Selector.REGION_ANY,
                    90,
                    0,
                    2);
            rules.add(rule);
        }
        return rules;
    }

}
