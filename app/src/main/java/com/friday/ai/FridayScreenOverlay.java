package com.friday.ai;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.Color;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/** Local accessibility-based screen annotations and a visual target cursor. */
final class FridayScreenOverlay {
    private static View layer;
    private static WindowManager manager;
    private static final List<Item> items = new ArrayList<>();
    private static float cursorX = -1, cursorY = -1;
    private static boolean cursorVisible;

    private static final class Item {
        final Rect bounds;
        final String label;
        Item(Rect b, String s) { bounds = b; label = s; }
    }

    static void showAnnotations(AccessibilityService service) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return;
        synchronized (items) {
            items.clear();
            collect(root, 0);
        }
        ensureLayer(service);
        if (layer != null) layer.invalidate();
    }

    private static void collect(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 30 || items.size() >= 80) return;
        if (node.isVisibleToUser() && node.isEnabled() && (node.isClickable() || node.isEditable())) {
            Rect b = new Rect();
            node.getBoundsInScreen(b);
            CharSequence t = node.getText();
            if (t == null || t.length() == 0) t = node.getContentDescription();
            String label = t == null ? (node.isEditable() ? "Input" : "Control") : t.toString().trim();
            if (!b.isEmpty() && label.length() <= 48) items.add(new Item(b, label));
        }
        for (int i = 0; i < node.getChildCount(); i++) collect(node.getChild(i), depth + 1);
    }

    static boolean moveCursorTo(AccessibilityService service, String target) {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null) return false;
        String wanted = normalize(target);
        List<AccessibilityNodeInfo> found = new ArrayList<>();
        find(root, wanted, found, 0);
        if (found.size() != 1) return false;
        Rect b = new Rect();
        found.get(0).getBoundsInScreen(b);
        if (b.isEmpty()) return false;
        synchronized (items) { cursorX = b.exactCenterX(); cursorY = b.exactCenterY(); cursorVisible = true; }
        ensureLayer(service);
        if (layer != null) layer.invalidate();
        return true;
    }

    private static void find(AccessibilityNodeInfo n, String wanted, List<AccessibilityNodeInfo> out, int depth) {
        if (n == null || depth > 30 || out.size() > 1) return;
        CharSequence a = n.getText(), b = n.getContentDescription();
        if (n.isVisibleToUser() && n.isEnabled() &&
            (normalize(a == null ? "" : a.toString()).equals(wanted) ||
             normalize(b == null ? "" : b.toString()).equals(wanted))) out.add(n);
        for (int i = 0; i < n.getChildCount(); i++) find(n.getChild(i), wanted, out, depth + 1);
    }

    static void hide() {
        if (manager != null && layer != null) {
            try { manager.removeView(layer); } catch (Exception ignored) { }
        }
        layer = null;
        manager = null;
        synchronized (items) { items.clear(); cursorVisible = false; cursorX = -1; cursorY = -1; }
    }

    private static void ensureLayer(AccessibilityService service) {
        if (layer != null) return;
        manager = (WindowManager) service.getSystemService(AccessibilityService.WINDOW_SERVICE);
        layer = new View(service) {
            final Paint p = new Paint(3);
            protected void onDraw(Canvas c) {
                super.onDraw(c);
                synchronized (items) {
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); p.setColor(Color.CYAN);
                    for (Item item : items) {
                        c.drawRect(item.bounds, p);
                        p.setStyle(Paint.Style.FILL); p.setTextSize(26); p.setTypeface(Typeface.DEFAULT_BOLD);
                        float y = Math.max(28, item.bounds.top - 8);
                        c.drawText(item.label, item.bounds.left, y, p);
                        p.setStyle(Paint.Style.STROKE);
                    }
                    if (cursorVisible) {
                        p.setColor(Color.YELLOW); p.setStrokeWidth(5);
                        c.drawCircle(cursorX, cursorY, 25, p);
                        c.drawLine(cursorX - 38, cursorY, cursorX + 38, cursorY, p);
                        c.drawLine(cursorX, cursorY - 38, cursorX, cursorY + 38, p);
                    }
                }
            }
        };
        layer.setWillNotDraw(false);
        int type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE |
                 WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE |
                 WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN |
                 WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            android.graphics.PixelFormat.TRANSLUCENT);
        try { manager.addView(layer, lp); } catch (Exception e) { layer = null; manager = null; }
    }

    private static String normalize(String s) {
        return s == null ? "" : s.toLowerCase(java.util.Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{M}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }
}
