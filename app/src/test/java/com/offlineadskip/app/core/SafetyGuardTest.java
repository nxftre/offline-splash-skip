package com.offlineadskip.app.core;

import com.offlineadskip.app.util.StringUtil;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SafetyGuardTest {

    private static Globals globals() {
        List<String> raw = Arrays.asList("立即下载", "支付", "开通会员");
        List<Pattern> patterns = Arrays.asList(
                StringUtil.compileRuleRegex("立即下载"),
                StringUtil.compileRuleRegex("支付"),
                StringUtil.compileRuleRegex("开通会员"));
        return new Globals(raw, patterns, 0.55, 0.30, 0.10, 700);
    }

    private static NodeSnapshot topRightButton() {
        NodeSnapshot node = new NodeSnapshot();
        node.text = "跳过 5s";
        node.resourceId = "btn_skip";
        node.className = "android.widget.Button";
        node.clickable = true;
        node.screenWidth = 1080;
        node.screenHeight = 1920;
        node.left = 900;
        node.top = 60;
        node.right = 1040;
        node.bottom = 120;
        node.depth = 4;
        return node;
    }

    private static Selector selector() {
        return new Selector("skip",
                Arrays.asList("^跳过"),
                Collections.<String>emptyList(),
                Collections.<String>emptyList(),
                Collections.<String>emptyList(),
                Arrays.asList(StringUtil.compileRuleRegex("^跳过")),
                Collections.<Pattern>emptyList(),
                Collections.<Pattern>emptyList(),
                Collections.<Pattern>emptyList(),
                Arrays.asList(Selector.REGION_TOP_RIGHT),
                0.45, 0.22, 100);
    }

    @Test
    public void acceptsSmallTopRightSkipButton() {
        NodeSnapshot node = topRightButton();
        assertTrue(SafetyGuard.selectorMatches(selector(), node));
        assertTrue(SafetyGuard.isSizeAllowed(node, globals(), selector()));
        assertTrue(SafetyGuard.isRegionAllowed(node, selector().regions));
        assertTrue(SafetyGuard.isGeometryAllowed(node));
        assertTrue(SafetyGuard.isClickableEnough(node, true));
        assertFalse(SafetyGuard.isTextBlocked(node, globals()));
    }

    @Test
    public void rejectsFullScreenAdNode() {
        NodeSnapshot node = topRightButton();
        node.left = 0;
        node.top = 0;
        node.right = 1080;
        node.bottom = 1920;
        assertFalse(SafetyGuard.isSizeAllowed(node, globals(), selector()));
    }

    @Test
    public void rejectsBlockedText() {
        NodeSnapshot node = topRightButton();
        node.text = "立即下载";
        assertTrue(SafetyGuard.isTextBlocked(node, globals()));
    }

    @Test
    public void rejectsWrongRegionAndSystemBar() {
        NodeSnapshot node = topRightButton();
        node.left = 20;
        node.right = 160;
        assertFalse(SafetyGuard.isRegionAllowed(node, selector().regions));

        NodeSnapshot statusBar = topRightButton();
        statusBar.top = 0;
        statusBar.bottom = 30;
        assertFalse(SafetyGuard.isGeometryAllowed(statusBar));
    }

    @Test
    public void strictModeRequiresClickable() {
        NodeSnapshot node = topRightButton();
        node.text = "查看详情";
        node.clickable = false;
        node.resourceId = "btn_area";
        assertFalse(SafetyGuard.isClickableEnough(node, true));
        assertTrue(SafetyGuard.isClickableEnough(node, false));
    }

    @Test
    public void strictModeAllowsStrongSkipTextWithoutClickable() {
        // 微博开屏广告：纯文本“跳过”，自身与祖先均不可点击。
        NodeSnapshot node = topRightButton();
        node.text = "跳过";
        node.desc = "";
        node.resourceId = "";
        node.clickable = false;
        node.clickableChain = false;
        assertTrue(SafetyGuard.isClickableEnough(node, true));

        node.text = "跳过 5s";
        assertTrue(SafetyGuard.isClickableEnough(node, true));

        node.text = "查看详情";
        assertFalse(SafetyGuard.isClickableEnough(node, true));
    }

    @Test
    public void textAloneMatchesWhenDescAndIdAreAlsoConfigured() {
        NodeSnapshot node = topRightButton();
        node.text = "跳过广告";
        node.desc = "";
        node.resourceId = "com.example:id/custom_close";
        Selector generic = new Selector("generic",
                Arrays.asList("^跳过广告$"),
                Arrays.asList("跳过广告", "skip ad"),
                Arrays.asList("btn_skip"),
                Arrays.asList("android.widget.Button"),
                Arrays.asList(StringUtil.compileRuleRegex("^跳过广告$")),
                Arrays.asList(StringUtil.compileRuleRegex("跳过广告")),
                Arrays.asList(StringUtil.compileRuleRegex("btn_skip")),
                Arrays.asList(StringUtil.compileRuleRegex("android.widget.Button")),
                Arrays.asList(Selector.REGION_TOP_RIGHT), 0.45, 0.22, 60);
        assertTrue(SafetyGuard.selectorMatches(generic, node));
    }
}
