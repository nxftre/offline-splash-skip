package com.offlineadskip.app.core;

import android.content.res.Resources;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** 把 AccessibilityNodeInfo 树转换为纯 Java 快照，限制深度与节点数。 */
public final class NodeInspector {

    private static final int MAX_DEPTH = 12;
    private static final int CONTEXT_CHAR_LIMIT = 180;

    private NodeInspector() {
    }

    public static List<NodeSnapshot> collect(AccessibilityNodeInfo root, int limit) {
        List<NodeSnapshot> result = new ArrayList<NodeSnapshot>();
        if (root == null || limit <= 0) {
            return result;
        }
        DisplayMetrics metrics = Resources.getSystem().getDisplayMetrics();
        int screenWidth = metrics.widthPixels;
        int screenHeight = metrics.heightPixels;

        Deque<Item> queue = new ArrayDeque<Item>();
        queue.addLast(new Item(root, 0));
        while (!queue.isEmpty() && result.size() < limit) {
            Item item = queue.removeFirst();
            AccessibilityNodeInfo node = item.node;
            if (node == null) {
                continue;
            }
            result.add(toSnapshot(node, item.depth, screenWidth, screenHeight));
            if (item.depth >= MAX_DEPTH) {
                continue;
            }
            int children = node.getChildCount();
            for (int i = 0; i < children && result.size() + queue.size() < limit * 2; i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) {
                    queue.addLast(new Item(child, item.depth + 1));
                }
            }
        }
        return result;
    }

    private static NodeSnapshot toSnapshot(AccessibilityNodeInfo node,
                                           int depth,
                                           int screenWidth,
                                           int screenHeight) {
        NodeSnapshot snapshot = new NodeSnapshot();
        snapshot.text = textOf(node.getText());
        snapshot.desc = textOf(node.getContentDescription());
        snapshot.resourceId = textOf(node.getViewIdResourceName());
        snapshot.className = textOf(node.getClassName());
        snapshot.clickable = node.isClickable();
        snapshot.visible = node.isVisibleToUser();
        snapshot.enabled = node.isEnabled();
        snapshot.screenWidth = screenWidth;
        snapshot.screenHeight = screenHeight;
        snapshot.depth = depth;
        snapshot.tag = node;

        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        snapshot.left = bounds.left;
        snapshot.top = bounds.top;
        snapshot.right = bounds.right;
        snapshot.bottom = bounds.bottom;

        // 只有疑似跳过/关闭控件才采集上下文与祖先链；
        // 滑动列表时绝大多数节点被排除，避免逐节点遍历父子层级造成卡顿。
        if (isSkipLike(snapshot)) {
            snapshot.clickableChain = hasClickableAncestor(node, 3);
            snapshot.contextText = buildContext(node);
        }
        return snapshot;
    }

    /** 轻量预筛：只看控件自身的文本、描述与资源 ID，不访问父/子节点。 */
    public static boolean isSkipLike(NodeSnapshot snapshot) {
        if (snapshot == null) {
            return false;
        }
        String own = (snapshot.text + " " + snapshot.desc + " " + snapshot.resourceId)
                .toLowerCase();
        if (own.isEmpty()) {
            return false;
        }
        return own.contains("跳过") || own.contains("关闭")
                || own.contains("skip") || own.contains("close")
                || own.contains("jump") || own.contains("广告");
    }

    private static String buildContext(AccessibilityNodeInfo node) {
        StringBuilder builder = new StringBuilder();
        AccessibilityNodeInfo parent = node.getParent();
        if (parent != null) {
            appendText(builder, parent.getText());
            appendText(builder, parent.getContentDescription());
        }
        int children = node.getChildCount();
        for (int i = 0; i < children && builder.length() < CONTEXT_CHAR_LIMIT; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) {
                continue;
            }
            appendText(builder, child.getText());
            appendText(builder, child.getContentDescription());
        }
        if (builder.length() > CONTEXT_CHAR_LIMIT) {
            builder.setLength(CONTEXT_CHAR_LIMIT);
        }
        return builder.toString();
    }

    private static void appendText(StringBuilder builder, CharSequence value) {
        if (value == null || builder.length() >= CONTEXT_CHAR_LIMIT) {
            return;
        }
        String text = value.toString().trim();
        if (text.isEmpty()) {
            return;
        }
        builder.append(text).append(' ');
    }

    private static boolean hasClickableAncestor(AccessibilityNodeInfo node, int levels) {
        AccessibilityNodeInfo parent = node.getParent();
        for (int i = 0; i < levels && parent != null; i++) {
            if (parent.isClickable()) {
                return true;
            }
            parent = parent.getParent();
        }
        return false;
    }

    private static String textOf(CharSequence value) {
        return value == null ? "" : value.toString();
    }

    private static final class Item {
        final AccessibilityNodeInfo node;
        final int depth;

        Item(AccessibilityNodeInfo node, int depth) {
            this.node = node;
            this.depth = depth;
        }
    }
}
