package com.offlineadskip.app.service;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.Intent;
import android.graphics.Path;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.offlineadskip.app.core.AppPreferences;
import com.offlineadskip.app.core.Candidate;
import com.offlineadskip.app.core.Decision;
import com.offlineadskip.app.core.EngineOptions;
import com.offlineadskip.app.core.LocalLogger;
import com.offlineadskip.app.core.NodeInspector;
import com.offlineadskip.app.core.NodeSnapshot;
import com.offlineadskip.app.core.RuleEngine;
import com.offlineadskip.app.core.RuleRepository;
import com.offlineadskip.app.core.RuleSet;
import com.offlineadskip.app.core.SessionState;

import java.util.List;

/**
 * 本地无障碍服务：采集窗口节点 -> 规则引擎决策 -> 点击跳过。
 * 不申请网络权限，不发起任何联网请求。
 */
public class AdSkipAccessibilityService extends AccessibilityService {

    private static final String TAG = "OfflineAdSkip";
    private static final int MIN_SCAN_INTERVAL_MS = 120;
    /** 内容变化事件高频出现；滑动时限频，避免反复遍历无障碍树拖慢前台应用。 */
    private static final int CONTENT_SCAN_INTERVAL_MS = 450;
    private static final int VERIFY_DELAY_MS = 1200;
    private static final int MAX_NODES = 200;
    /** 设置不再每次事件都读磁盘，定期刷新即可。 */
    private static final long OPTIONS_REFRESH_MS = 10000L;

    /** 系统界面不参与跳广告，避免误触系统按钮。 */
    private static final String[] IGNORED_PACKAGES = {
            "com.android.systemui",
            "com.android.launcher3",
            "com.android.settings",
            "com.android.dialer",
            "com.android.incallui",
            "com.miui.home",
            "com.miui.aod",
            "com.miui.securitycenter",
            "android",
            "com.huawei.android.launcher",
            "com.samsung.android.launcher"
    };

    private static AdSkipAccessibilityService instance;

    private AppPreferences preferences;
    private RuleRepository repository;
    private LocalLogger logger;
    private RuleSet ruleSet;
    private EngineOptions options;
    private SessionState session;
    private Handler handler;
    private KeyguardManager keyguardManager;
    private Runnable recheckRunnable;
    private long recheckToken;
    private long lastScanAt;
    private long lastOptionsRefreshAt;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        if (ensureInitialized()) {
            logger.i("无障碍服务已连接（离线模式）");
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        ensureInitialized();
        return START_STICKY;
    }

    private boolean ensureInitialized() {
        if (preferences != null) {
            return true;
        }
        try {
            preferences = new AppPreferences(this);
            repository = new RuleRepository(this);
            logger = new LocalLogger(this);
            ruleSet = repository.load();
            options = preferences.options();
            session = new SessionState();
            handler = new Handler(Looper.getMainLooper());
            keyguardManager = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "初始化失败", e);
            return false;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!ensureInitialized() || event == null) {
            return;
        }
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            return;
        }
        long now = System.currentTimeMillis();
        long interval = type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                ? CONTENT_SCAN_INTERVAL_MS : MIN_SCAN_INTERVAL_MS;
        if (now - lastScanAt < interval) {
            return;
        }
        lastScanAt = now;

        String packageName = event.getPackageName() == null
                ? "" : event.getPackageName().toString();
        String className = event.getClassName() == null
                ? "" : event.getClassName().toString();
        if (packageName.isEmpty()) {
            return;
        }
        if (isSelfButNotDemo(packageName, className)) {
            return;
        }
        if (isIgnoredPackage(packageName)) {
            return;
        }
        if (keyguardManager != null && keyguardManager.isKeyguardLocked()) {
            return;
        }

        if (options == null || now - lastOptionsRefreshAt >= OPTIONS_REFRESH_MS) {
            options = preferences.options();
            lastOptionsRefreshAt = now;
        }
        boolean packageChanged = !packageName.equals(session.packageName);
        if (packageChanged) {
            cancelRecheck();
            logger.i("进入应用 pkg=" + packageName);
        }

        PendingCheck pending = capturePending();
        session.switchTo(packageName, className, now);

        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            if (packageChanged) {
                scheduleRecheck(120L);
            }
            return;
        }
        List<NodeSnapshot> nodes = NodeInspector.collect(root, MAX_NODES);
        if (nodes.isEmpty()) {
            if (packageChanged) {
                scheduleRecheck(120L);
            }
            return;
        }
        // 没有疑似跳过控件时不进入规则引擎、也不写日志，避免滑动列表时高频 IO。
        if (!containsSkipLike(nodes) && session.pendingAt <= 0) {
            return;
        }
        verifyPreviousClick(pending, nodes, now, packageName, className);
        if (session.pendingAt > 0 || recheckRunnable != null) {
            // 等待上次点击结果或已有复检在排队时不再重复扫描，避免重复点击与事件刷屏。
            return;
        }
        runEngine(packageName, className, nodes, now);
    }

    private void runEngine(String packageName, String className,
                           List<NodeSnapshot> nodes, long now) {
        Decision decision = RuleEngine.decide(ruleSet, options, session,
                packageName, className, nodes, now);
        switch (decision.type) {
            case CLICK:
                logger.i("决策 CLICK：" + decision.reason);
                performSkip(decision.candidate, packageName);
                break;
            case RECHECK:
                logger.d("决策 RECHECK：" + decision.reason + " 延迟=" + decision.delayMs + "ms");
                scheduleRecheck(decision.delayMs);
                break;
            case IDLE:
            default:
                if (options.debugLogEnabled) {
                    logger.d("决策 IDLE：" + decision.reason + " pkg=" + packageName);
                }
                break;
        }
    }

    private void performSkip(Candidate candidate, String packageName) {
        if (candidate == null || candidate.node == null
                || !(candidate.node.tag instanceof AccessibilityNodeInfo)) {
            logger.w("无法定位候选控件，跳过本次点击");
            return;
        }
        AccessibilityNodeInfo target = (AccessibilityNodeInfo) candidate.node.tag;
        // 先尝试节点自身。微博等应用的跳过按钮常是纯文本 TextView，自身不可点击，
        // 但 performAction 仍可能被接受；失败时再找可点击祖先，最后用坐标手势兜底。
        boolean clicked = target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        if (!clicked) {
            AccessibilityNodeInfo clickable = target;
            for (int i = 0; i < 4 && clickable != null && !clickable.isClickable(); i++) {
                AccessibilityNodeInfo parent = clickable.getParent();
                if (parent == null) {
                    break;
                }
                clickable = parent;
            }
            if (clickable != null && clickable.isClickable()) {
                clicked = clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            }
        }
        if (!clicked) {
            clicked = clickByGesture(candidate.node);
            if (clicked) {
                logger.i("ACTION_CLICK 未接受，已改用坐标点击 pkg=" + packageName);
            }
        }
        long now = System.currentTimeMillis();
        if (clicked) {
            session.clicks++;
            session.lastActionAt = now;
            session.pendingAt = now;
            session.pendingKey = candidate.key;
            session.pendingFingerprint = candidate.node.fingerprint();
            logger.i("已点击跳过 pkg=" + packageName
                    + " rule=" + candidate.rule.id
                    + " selector=" + candidate.selector.id);
        } else {
            session.failedSelectors.add(candidate.key);
            session.noteFailure(now, 4, options.failurePauseSec);
            logger.w("点击未被接受，已回退到其它选择器");
        }
    }

    /** 对不可点击的跳过控件，用无障碍手势在中心坐标点击（API 24+，无需任何权限）。 */
    private boolean clickByGesture(com.offlineadskip.app.core.NodeSnapshot node) {
        if (node == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return false;
        }
        int x = (node.left + node.right) / 2;
        int y = (node.top + node.bottom) / 2;
        if (x <= 0 || y <= 0 || x >= node.screenWidth || y >= node.screenHeight) {
            return false;
        }
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0L, 80L);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();
        try {
            return dispatchGesture(gesture, null, null);
        } catch (RuntimeException e) {
            logger.w("坐标点击失败：" + e.getMessage());
            return false;
        }
    }

    private PendingCheck capturePending() {
        if (session.pendingAt <= 0) {
            return null;
        }
        return new PendingCheck(session.pendingKey, session.pendingFingerprint,
                session.pendingAt, session.packageName, session.activity);
    }

    private void verifyPreviousClick(PendingCheck pending,
                                     List<NodeSnapshot> nodes,
                                     long now,
                                     String packageName,
                                     String className) {
        if (pending == null) {
            return;
        }
        // className 会随窗口内容变化而抖动，页面切换只以包名为准。
        boolean pageChanged = !pending.packageName.equals(packageName);
        if (pageChanged) {
            session.noteSuccess();
            logger.i("跳过成功：页面已切换");
            clearPending();
            return;
        }
        if (now - pending.at < VERIFY_DELAY_MS) {
            return;
        }
        boolean stillVisible = false;
        for (NodeSnapshot node : nodes) {
            if (pending.fingerprint.equals(node.fingerprint())) {
                stillVisible = true;
                break;
            }
        }
        clearPending();
        if (stillVisible) {
            session.failedSelectors.add(pending.key);
            session.noteFailure(now, 4, options.failurePauseSec);
            logger.w("点击后控件仍在，判定本次识别失败并尝试回退");
        } else {
            session.noteSuccess();
            logger.i("跳过成功：跳过控件已消失");
        }
    }

    private void clearPending() {
        session.pendingAt = 0L;
        session.pendingKey = "";
        session.pendingFingerprint = "";
    }

    private void scheduleRecheck(long delayMillis) {
        cancelRecheck();
        session.rechecks++;
        final long token = ++recheckToken;
        recheckRunnable = new Runnable() {
            @Override
            public void run() {
                if (token != recheckToken) {
                    return;
                }
                recheckRunnable = null;
                recheckOnce();
            }
        };
        handler.postDelayed(recheckRunnable, Math.max(100L, delayMillis));
    }

    private void cancelRecheck() {
        recheckToken++;
        if (handler != null && recheckRunnable != null) {
            handler.removeCallbacks(recheckRunnable);
        }
        recheckRunnable = null;
    }

    private void recheckOnce() {
        if (!ensureInitialized() || keyguardManager == null || keyguardManager.isKeyguardLocked()) {
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            return;
        }
        List<NodeSnapshot> nodes = NodeInspector.collect(root, MAX_NODES);
        if (nodes.isEmpty() || !containsSkipLike(nodes)) {
            return;
        }
        long now = System.currentTimeMillis();
        runEngine(session.packageName, session.activity, nodes, now);
    }

    private static boolean containsSkipLike(List<NodeSnapshot> nodes) {
        for (NodeSnapshot node : nodes) {
            if (NodeInspector.isSkipLike(node)) {
                return true;
            }
        }
        return false;
    }

    private boolean isSelfButNotDemo(String packageName, String className) {
        // AccessibilityEvent.className 是产生事件的视图类，并非 Activity 名，
        // 不能用来判断是否处于自检页。本应用的事件同样交给规则引擎，
        // 由文本/区域/屏蔽词等条件保证不会误触设置或规则编辑界面。
        return false;
    }

    private static boolean isIgnoredPackage(String packageName) {
        for (String ignored : IGNORED_PACKAGES) {
            if (ignored.equals(packageName)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onInterrupt() {
        cancelRecheck();
    }

    @Override
    public void onDestroy() {
        cancelRecheck();
        if (instance == this) {
            instance = null;
        }
        super.onDestroy();
    }

    /** 供界面调用：规则变更后立即生效。 */
    public static void reloadRules() {
        if (instance != null) {
            instance.reloadInternal();
        }
    }

    public static boolean isServiceRunning() {
        return instance != null;
    }

    private void reloadInternal() {
        if (!ensureInitialized()) {
            return;
        }
        ruleSet = repository.load();
        options = preferences.options();
        logger.i("本地规则已重新加载，规则数=" + ruleSet.rules.size());
    }

    private static final class PendingCheck {
        final String key;
        final String fingerprint;
        final long at;
        final String packageName;
        final String activity;

        PendingCheck(String key, String fingerprint, long at,
                     String packageName, String activity) {
            this.key = key;
            this.fingerprint = fingerprint;
            this.at = at;
            this.packageName = packageName;
            this.activity = activity;
        }
    }
}
