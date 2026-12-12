package com.spark.douyin;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.PendingIntent;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 通过无障碍服务操作抖音：
 * - 打开指定会话
 * - 校验顶部标题，避免发错人
 * - 输入并发送文本/表情
 */
public class DouyinAccessibilityService extends AccessibilityService {
    public static final String DOUYIN_PKG = "com.ss.android.ugc.aweme";

    private static volatile DouyinAccessibilityService instance;

    public static DouyinAccessibilityService getInstance() {
        return instance;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        Util.log(this, "无障碍服务已连接");
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // 主动式操作，不依赖事件回调
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        instance = null;
        super.onDestroy();
    }

    /**
     * 打开与 names 中任意一个名字匹配的单聊。
     * 先尝试点通知，失败再启动抖音 -> 消息页 -> 点会话。
     */
    public boolean openChat(List<String> names, PendingIntent notificationIntent) {
        if (names == null || names.isEmpty()) return false;

        if (notificationIntent != null) {
            try {
                notificationIntent.send();
                sleep(2200);
                if (isDouyinForeground() && findMessageInput() != null && isChatWith(names)) {
                    return true;
                }
            } catch (Exception e) {
                Util.log(this, "点通知失败：" + e.getMessage());
            }
        }

        if (!launchDouyin()) return false;
        sleep(3000);

        AccessibilityNodeInfo root = getAppRoot();
        AccessibilityNodeInfo tab = findAnyText(root, new String[]{"消息", "聊天"}, true);
        if (tab == null) tab = findAnyDesc(root, new String[]{"消息", "聊天"}, true);
        if (tab == null) {
            back();
            sleep(1000);
            root = getAppRoot();
            tab = findAnyText(root, new String[]{"消息", "聊天"}, true);
            if (tab == null) tab = findAnyDesc(root, new String[]{"消息", "聊天"}, true);
        }
        if (tab != null) {
            clickNode(tab);
            sleep(1600);
        }

        for (String name : names) {
            if (name == null || name.trim().isEmpty()) continue;
            root = getAppRoot();
            AccessibilityNodeInfo item = findByText(root, name, true);
            if (item == null) item = findByText(root, name, false);
            if (item == null) continue;

            clickNode(item);
            sleep(2000);

            if (findMessageInput() != null && isChatWith(names)) return true;

            back();
            sleep(1000);
        }

        Util.log(this, "未能打开目标会话");
        return false;
    }

    /**
     * 在当前会话输入并发送一条文本（Unicode 表情也可以）。
     */
    public boolean sendText(String text) {
        AccessibilityNodeInfo input = findMessageInput();
        if (input == null) {
            Util.log(this, "找不到输入框");
            return false;
        }

        input.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        clickNode(input);
        sleep(400);

        Bundle args = new Bundle();
        args.putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        boolean set = input.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        if (!set) {
            Util.log(this, "输入文字失败");
            return false;
        }
        sleep(700);

        AccessibilityNodeInfo root = getAppRoot();
        AccessibilityNodeInfo send = findAnyText(root, new String[]{"发送", "发送消息"}, true);
        if (send == null) send = findAnyDesc(root, new String[]{"发送", "发送消息"}, true);
        if (send == null) {
            Util.log(this, "找不到发送按钮");
            return false;
        }

        clickNode(send);
        sleep(900);
        return true;
    }

    // ================= 内部工具 =================

    /**
     * 优先返回抖音窗口的根节点。
     * 键盘弹出时 getRootInActiveWindow() 可能返回输入法窗口，直接用它找不到“发送”。
     */
    private AccessibilityNodeInfo getAppRoot() {
        AccessibilityNodeInfo active = getRootInActiveWindow();
        if (isDouyinRoot(active)) return active;

        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo window : windows) {
                    AccessibilityNodeInfo root = window.getRoot();
                    if (isDouyinRoot(root)) return root;
                }
            }
        } catch (Exception ignored) {
        }
        return active;
    }

    private boolean isDouyinRoot(AccessibilityNodeInfo root) {
        if (root == null) return false;
        CharSequence pkg = root.getPackageName();
        return pkg != null && DOUYIN_PKG.equals(pkg.toString());
    }

    private boolean isDouyinForeground() {
        return isDouyinRoot(getAppRoot());
    }

    private boolean launchDouyin() {
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(DOUYIN_PKG);
            if (intent == null) {
                Util.log(this, "手机上未安装标准版抖音");
                return false;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            return true;
        } catch (Exception e) {
            Util.log(this, "启动抖音失败：" + e.getMessage());
            return false;
        }
    }

    private AccessibilityNodeInfo findMessageInput() {
        AccessibilityNodeInfo root = getAppRoot();
        AccessibilityNodeInfo input = findByClass(root, "android.widget.EditText", true);
        if (input != null) return input;

        AccessibilityNodeInfo entry = findAnyText(
                root, new String[]{"发消息", "发送消息"}, true);
        if (entry == null) entry = findAnyDesc(
                root, new String[]{"发消息", "发送消息"}, true);
        if (entry != null) {
            clickNode(entry);
            sleep(700);
            root = getAppRoot();
            return findByClass(root, "android.widget.EditText", true);
        }
        return null;
    }

    /**
     * 只认屏幕上方 18% 区域内的标题，避免把消息内容里的名字当成会话标题。
     */
    private boolean isChatWith(List<String> names) {
        AccessibilityNodeInfo root = getAppRoot();
        if (root == null) return false;

        int limit = (int) (getResources().getDisplayMetrics().heightPixels * 0.18f);

        for (AccessibilityNodeInfo node : allNodes(root)) {
            Rect rect = new Rect();
            node.getBoundsInScreen(rect);
            if (rect.top >= limit) continue;

            String text = str(node.getText());
            String desc = str(node.getContentDescription());

            for (String name : names) {
                if (name == null || name.trim().isEmpty()) continue;
                String n = name.trim();
                if (text.equals(n) || desc.equals(n)) return true;
                if (!text.isEmpty() && text.contains(n) && text.length() <= n.length() + 8) {
                    return true;
                }
                if (!desc.isEmpty() && desc.contains(n) && desc.length() <= n.length() + 8) {
                    return true;
                }
            }
        }
        return false;
    }

    private List<AccessibilityNodeInfo> allNodes(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        if (root == null) return out;
        ArrayDeque<AccessibilityNodeInfo> queue = new ArrayDeque<>();
        queue.add(root);
        while (!queue.isEmpty()) {
            AccessibilityNodeInfo node = queue.poll();
            if (node == null) continue;
            out.add(node);
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) queue.add(child);
            }
        }
        return out;
    }

    private AccessibilityNodeInfo findByText(
            AccessibilityNodeInfo root, String text, boolean exact) {
        if (root == null || text == null) return null;
        for (AccessibilityNodeInfo node : allNodes(root)) {
            String t = str(node.getText());
            if (exact ? t.equals(text) : t.contains(text)) return node;
        }
        return null;
    }

    private AccessibilityNodeInfo findByDesc(
            AccessibilityNodeInfo root, String desc, boolean exact) {
        if (root == null || desc == null) return null;
        for (AccessibilityNodeInfo node : allNodes(root)) {
            String d = str(node.getContentDescription());
            if (exact ? d.equals(desc) : d.contains(desc)) return node;
        }
        return null;
    }

    private AccessibilityNodeInfo findAnyText(
            AccessibilityNodeInfo root, String[] values, boolean exact) {
        if (values == null) return null;
        for (String value : values) {
            AccessibilityNodeInfo node = findByText(root, value, exact);
            if (node != null) return node;
        }
        return null;
    }

    private AccessibilityNodeInfo findAnyDesc(
            AccessibilityNodeInfo root, String[] values, boolean exact) {
        if (values == null) return null;
        for (String value : values) {
            AccessibilityNodeInfo node = findByDesc(root, value, exact);
            if (node != null) return node;
        }
        return null;
    }

    private AccessibilityNodeInfo findByClass(
            AccessibilityNodeInfo root, String cls, boolean skipSearch) {
        if (root == null) return null;
        for (AccessibilityNodeInfo node : allNodes(root)) {
            CharSequence cn = node.getClassName();
            if (cn == null || !cls.equals(cn.toString())) continue;
            if (skipSearch && isSearchBox(node)) continue;
            return node;
        }
        return null;
    }

    private boolean isSearchBox(AccessibilityNodeInfo node) {
        String s = str(node.getText()) + " " + str(node.getContentDescription());
        return s.contains("搜索");
    }

    private boolean clickNode(AccessibilityNodeInfo node) {
        if (node == null) return false;

        if (node.isClickable() && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true;
        }

        AccessibilityNodeInfo parent = node;
        for (int i = 0; i < 4 && parent != null; i++) {
            parent = parent.getParent();
            if (parent != null && parent.isClickable()
                    && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true;
            }
        }

        Rect rect = new Rect();
        node.getBoundsInScreen(rect);
        return tap(rect.centerX(), rect.centerY());
    }

    private boolean tap(int x, int y) {
        if (x <= 0 || y <= 0) return false;
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 60);
        GestureDescription gesture =
                new GestureDescription.Builder().addStroke(stroke).build();

        final CountDownLatch latch = new CountDownLatch(1);
        boolean dispatched = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                latch.countDown();
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                latch.countDown();
            }
        }, null);

        if (!dispatched) return false;
        try {
            latch.await(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return true;
    }

    private void back() {
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    private String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
