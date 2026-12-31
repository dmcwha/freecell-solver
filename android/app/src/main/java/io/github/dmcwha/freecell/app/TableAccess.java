package io.github.dmcwha.freecell.app;

import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;
import android.view.accessibility.AccessibilityNodeProvider;
import io.github.dmcwha.freecell.Place;
import io.github.dmcwha.freecell.Position;
import io.github.dmcwha.freecell.Selection;
import io.github.dmcwha.freecell.Speech;
import java.util.ArrayList;
import java.util.List;

/** Presents each card and empty place to screen readers as if it were a button. */
final class TableAccess extends AccessibilityNodeProvider {
    private static final int NONE = -2; // -1 is the table itself
    private static final int MOST_CARDS = 32; // more than fit in a column

    private final TableView table;
    private int focused = NONE;
    private int hovered = NONE;

    TableAccess(TableView table) {
        this.table = table;
    }

    private AccessibilityManager manager() {
        return table.getContext().getSystemService(AccessibilityManager.class);
    }

    @SuppressWarnings("deprecation") // the replacements only suit text that stays on screen
    void say(String text) {
        if (manager().isEnabled()) {
            table.announceForAccessibility(text);
        }
    }

    void contentChanged() {
        if (manager().isEnabled() && table.getParent() != null) {
            AccessibilityEvent event =
                    new AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
            event.setPackageName(table.getContext().getPackageName());
            event.setSource(table);
            event.setContentChangeTypes(AccessibilityEvent.CONTENT_CHANGE_TYPE_SUBTREE);
            table.getParent().requestSendAccessibilityEvent(table, event);
        }
    }

    // --- numbering ---

    private static int id(Selection at) {
        return (at.place().kind().ordinal() * Position.COLUMNS + at.place().index()) * MOST_CARDS
                + at.count();
    }

    /** What a number stands for, or null if there is no such card now. */
    private Selection at(int id) {
        int slot = id / MOST_CARDS;
        int kind = slot / Position.COLUMNS;
        if (id < 0 || kind >= Place.Kind.values().length) {
            return null;
        }
        Selection at = new Selection(new Place(Place.Kind.values()[kind],
                slot % Position.COLUMNS), id % MOST_CARDS);
        return all().contains(at) ? at : null;
    }

    private List<Selection> all() {
        List<Selection> all = new ArrayList<>();
        for (int i = 0; i < Position.CELLS; i++) {
            all.add(new Selection(Place.cell(i), 1));
        }
        for (int i = 0; i < Position.SUITS; i++) {
            all.add(new Selection(Place.foundation(i), 1));
        }
        for (int i = 0; i < Position.COLUMNS; i++) {
            int size = table.session().position().columnSize(i);
            for (int count = Math.max(1, size); count >= 1; count--) {
                all.add(new Selection(Place.column(i), count));
            }
        }
        return all;
    }

    // --- what screen readers ask ---

    @Override
    public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
        if (id == View.NO_ID) {
            AccessibilityNodeInfo info = new AccessibilityNodeInfo(table);
            table.onInitializeAccessibilityNodeInfo(info);
            for (Selection at : all()) {
                info.addChild(table, id(at));
            }
            return info;
        }
        Selection at = at(id);
        RectF part = at == null ? null : table.uncovered(at);
        if (part == null) {
            return null;
        }
        AccessibilityNodeInfo info = new AccessibilityNodeInfo(table, id);
        info.setParent(table);
        info.setPackageName(table.getContext().getPackageName());
        info.setClassName("android.widget.Button");
        info.setContentDescription(Speech.describe(table.session().position(), at));
        int[] corner = new int[2];
        table.getLocationOnScreen(corner);
        Rect bounds = new Rect();
        part.round(bounds);
        bounds.offset(corner[0], corner[1]);
        info.setBoundsInScreen(bounds);
        info.setVisibleToUser(table.isShown());
        info.setEnabled(true);
        info.setClickable(true);
        info.addAction(AccessibilityAction.ACTION_CLICK);
        Selection selected = table.session().selection();
        info.setSelected(selected != null && selected.place().equals(at.place())
                && at.count() <= selected.count());
        if (at.count() == 1 && table.session().canSendHome(at.place())) {
            info.addAction(new AccessibilityAction(R.id.send_home, "Send to foundation"));
        }
        info.setAccessibilityFocused(focused == id);
        info.addAction(focused == id ? AccessibilityAction.ACTION_CLEAR_ACCESSIBILITY_FOCUS
                : AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS);
        return info;
    }

    @Override
    public boolean performAction(int id, int action, Bundle arguments) {
        if (id == View.NO_ID) {
            return table.performAccessibilityAction(action, arguments);
        }
        Selection at = at(id);
        if (action == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) {
            if (focused != id) {
                return false;
            }
            focused = NONE;
            send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED);
            return true;
        }
        if (at == null) {
            return false;
        }
        if (action == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) {
            if (focused == id) {
                return false;
            }
            focused = id;
            send(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED);
            return true;
        }
        if (action == AccessibilityNodeInfo.ACTION_CLICK) {
            table.touchedByReader();
            table.selectOrMove(at);
            send(id, AccessibilityEvent.TYPE_VIEW_CLICKED);
            return true;
        }
        if (action == R.id.send_home && at.count() == 1
                && table.session().canSendHome(at.place())) {
            table.touchedByReader();
            table.sendHome(at.place());
            return true;
        }
        return false;
    }

    /** Follows a finger exploring the table. True if a screen reader is doing that. */
    boolean hover(MotionEvent event) {
        if (!manager().isTouchExplorationEnabled()) {
            return false;
        }
        Selection at = event.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT ? null
                : table.hit(event.getX(), event.getY());
        int now = at == null ? NONE : id(at);
        if (now != hovered) {
            int before = hovered;
            hovered = now;
            send(now, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER);
            send(before, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT);
        }
        return true;
    }

    private void send(int id, int type) {
        if (id == NONE || !manager().isEnabled() || table.getParent() == null) {
            return;
        }
        AccessibilityEvent event = new AccessibilityEvent(type);
        event.setPackageName(table.getContext().getPackageName());
        event.setClassName("android.widget.Button");
        event.setSource(table, id);
        Selection at = at(id);
        if (at != null) {
            event.setContentDescription(Speech.describe(table.session().position(), at));
        }
        table.getParent().requestSendAccessibilityEvent(table, event);
    }
}
