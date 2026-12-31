package io.github.dmcwha.freecell.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityNodeProvider;
import io.github.dmcwha.freecell.Glide;
import io.github.dmcwha.freecell.Layout;
import io.github.dmcwha.freecell.Move;
import io.github.dmcwha.freecell.Place;
import io.github.dmcwha.freecell.Position;
import io.github.dmcwha.freecell.Selection;
import io.github.dmcwha.freecell.Session;
import io.github.dmcwha.freecell.Settings;
import io.github.dmcwha.freecell.Speech;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The card table: draws a game, and turns taps and drags into moves. */
final class TableView extends View {
    interface Listener {
        /** The game has changed, though cards may still be on their way. */
        void changed();

        /** The player has touched the table. */
        void touched();

        /** Every card has reached its place after a change. */
        void settled();
    }

    private static final Glide STILL = new Glide(Map.of(), List.of());
    private static final int NUDGE_MS = 240;

    private final Listener listener;
    private final TableAccess access = new TableAccess(this);
    private final float slop; // how far a finger moves before a tap becomes a drag
    private Session session;
    private Layout layout;
    private CardArt art;
    private boolean dark;
    private Settings.Cards cards = Settings.Cards.BASIC;
    private Move hint;

    private Glide glide = STILL;
    private long glideStart;
    private boolean unsettled;
    private Selection nudged; // cards shaking, as they were tapped but can't move
    private long nudgeStart;

    private Selection touched;
    private boolean outsideSlop;
    private boolean dragging;
    private long downTime;
    private Selection lastTapped; // unless that tap moved something
    private long lastTapTime;
    private float downX;
    private float downY;
    private float dragX;
    private float dragY;

    TableView(Context context, Session session, Listener listener) {
        super(context);
        this.session = session;
        this.listener = listener;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    // --- changing the game ---

    Session session() {
        return session;
    }

    void show(Session next) {
        change(() -> session = next);
        access.say("Deal " + next.dealNumber());
    }

    void play(Move move) {
        changeAloud(() -> session.play(move));
    }

    void undo() {
        change(session::undo);
        access.say("Undone");
    }

    void redo() {
        change(session::redo);
        access.say("Redone");
    }

    void showHint(Move move) {
        hint = move;
        access.say("Hint: " + Speech.describe(session.position(), move));
        invalidate();
    }

    void setLook(boolean dark, Settings.Cards cards) {
        this.dark = dark;
        this.cards = cards;
        makeArt();
        invalidate();
    }

    void say(String text) {
        access.say(text);
    }

    boolean isGliding() {
        return SystemClock.uptimeMillis() - glideStart < glide.duration();
    }

    /** Makes a change, then says what moved. */
    private void changeAloud(Runnable action) {
        Position before = session.position();
        change(action);
        if (!session.position().equals(before)) {
            int automatic = session.automaticCards().size();
            access.say(Speech.describe(before, session.lastMove()) + (automatic == 0 ? ""
                    : ", then " + automatic + (automatic == 1 ? " card" : " cards")
                            + " to foundations"));
        }
    }

    /** Does something to the game, then glides cards from wherever they were. */
    private void change(Runnable action) {
        long now = SystemClock.uptimeMillis();
        Map<Integer, Layout.Spot> from = new HashMap<>();
        if (layout != null) {
            for (int card = 0; card < 52; card++) {
                Selection home = Selection.of(session.position(), card);
                if (home != null) {
                    from.put(card, spot(card, home, now));
                }
            }
        }
        forgetTouch();
        nudged = null;
        lastTapped = null;
        hint = null;
        action.run();
        from.entrySet().removeIf(entry -> {
            Selection home = Selection.of(session.position(), entry.getKey());
            return home == null || entry.getValue().equals(
                    layout.spot(session.position(), home.place(), home.count()));
        });
        boolean animate = ValueAnimator.areAnimatorsEnabled();
        glide = animate ? new Glide(from, session.automaticCards()) : STILL;
        glideStart = now;
        unsettled = true;
        invalidate();
        access.contentChanged();
        listener.changed();
    }

    // --- touch ---

    @Override
    public boolean dispatchHoverEvent(MotionEvent event) {
        return access.hover(event) || super.dispatchHoverEvent(event);
    }

    @Override
    public AccessibilityNodeProvider getAccessibilityNodeProvider() {
        return access;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (layout == null) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                forgetTouch();
                listener.touched();
                downTime = SystemClock.uptimeMillis();
                downX = event.getX();
                downY = event.getY();
                touched = layout.hit(session.position(), downX, downY);
            }
            case MotionEvent.ACTION_MOVE -> follow(event);
            case MotionEvent.ACTION_UP -> {
                follow(event);
                lift();
            }
            case MotionEvent.ACTION_CANCEL -> cancelDrag();
            default -> { } // other fingers
        }
        return true;
    }

    private void follow(MotionEvent event) {
        dragX = event.getX() - downX;
        dragY = event.getY() - downY;
        if (!outsideSlop && Math.hypot(dragX, dragY) > slop) {
            outsideSlop = true;
            dragging = touched != null && canPickUp(touched);
            if (dragging) {
                session.clearSelection();
            }
        }
        if (dragging) {
            invalidate();
        }
    }

    private void lift() {
        Selection cards = touched;
        if (dragging) {
            Place target = dropTarget();
            if (target != null) {
                play(new Move(cards.place(), target, cards.count()));
            } else {
                cancelDrag();
            }
        } else if (!outsideSlop && cards != null) {
            tap(cards);
        } else if (!outsideSlop) {
            session.clearSelection(); // the bare table was tapped
            invalidate();
        }
        forgetTouch();
    }

    /**
     * Selects cards, or moves the selected ones here. Two quick taps on a card send it home,
     * whether or not it was selected before them.
     */
    private void tap(Selection cards) {
        boolean twice = cards.equals(lastTapped)
                && downTime - lastTapTime <= ViewConfiguration.getDoubleTapTimeout();
        lastTapped = null;
        if (twice) {
            session.clearSelection();
            if (cards.count() == 1 && session.canSendHome(cards.place())) {
                sendHome(cards.place());
            } else {
                shake(cards);
            }
        } else if (!selectOrMove(cards)) {
            lastTapped = cards;
            lastTapTime = SystemClock.uptimeMillis();
            if (!canPickUp(cards)) {
                shake(cards);
            }
        }
        invalidate();
    }

    void touchedByReader() {
        listener.touched();
    }

    void sendHome(Place place) {
        changeAloud(() -> session.sendHome(place));
    }

    /** Selects cards, or moves the selected ones here. True if they moved. */
    boolean selectOrMove(Selection cards) {
        Selection selected = session.selection();
        if (selected != null && session.position().isLegal(
                new Move(selected.place(), cards.place(), selected.count()))) {
            changeAloud(() -> session.tap(cards.place(), cards.count()));
            return true;
        }
        session.tap(cards.place(), cards.count());
        access.say(session.selection() != null
                ? "Selected " + Speech.describe(session.position(), cards) : "Nothing selected");
        access.contentChanged();
        invalidate();
        return false;
    }

    private void shake(Selection cards) {
        long now = SystemClock.uptimeMillis();
        if (now - glideStart >= glide.duration()) {
            nudged = cards;
            nudgeStart = now;
        }
    }

    private void cancelDrag() {
        if (dragging) {
            change(() -> { }); // glide back
        }
        forgetTouch();
    }

    private void forgetTouch() {
        touched = null;
        dragging = false;
        outsideSlop = false;
    }

    private boolean canPickUp(Selection cards) {
        return session.position().cardsToMove(cards.place(), cards.count()) != null;
    }

    private Place dropTarget() {
        Layout.Spot home = layout.spot(session.position(), touched.place(), touched.count());
        return layout.drop(home.x() + dragX, home.y() + dragY,
                session.targets(touched.place(), touched.count()));
    }

    // --- where cards are ---

    /** The cards at a point, or null. */
    Selection hit(float x, float y) {
        return layout == null ? null : layout.hit(session.position(), x, y);
    }

    /** The part of a card that isn't covered, or null before the table has a size. */
    RectF uncovered(Selection at) {
        if (layout == null) {
            return null;
        }
        Layout.Spot spot = layout.spot(session.position(), at.place(), at.count());
        return new RectF(spot.x(), spot.y(), spot.x() + layout.cardWidth(),
                spot.y() + shown(at));
    }

    private float shown(Selection at) {
        return at.count() == 1 ? layout.cardHeight()
                : layout.spot(session.position(), at.place(), at.count() - 1).y()
                        - layout.spot(session.position(), at.place(), at.count()).y();
    }

    /** Where a card is drawn at a given time. Home is where it rests. */
    private Layout.Spot spot(int card, Selection home, long now) {
        Layout.Spot rest = layout.spot(session.position(), home.place(), home.count());
        if (dragging && isPartOf(touched, home)) {
            return new Layout.Spot(rest.x() + dragX, rest.y() + dragY);
        }
        if (nudged != null && isPartOf(nudged, home)) {
            double share = (now - nudgeStart) / (double) NUDGE_MS;
            double swing = Math.sin(share * Math.PI * 4) * (1 - share) * layout.cardWidth() * 0.07;
            return new Layout.Spot(rest.x() + (float) swing, rest.y());
        }
        return glide.at(card, rest, now - glideStart);
    }

    private static boolean isPartOf(Selection cards, Selection home) {
        return home.place().equals(cards.place()) && home.count() <= cards.count();
    }

    // --- drawing ---

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        if (width > 0 && height > 0) {
            layout = new Layout(width, height);
            makeArt();
            glide = STILL; // go straight to the new places
            forgetTouch();
        }
    }

    private void makeArt() {
        if (layout != null) {
            art = new CardArt(getResources(), layout.cardWidth(), layout.cardHeight(), dark, cards);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (layout == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        long time = now - glideStart;
        if (nudged != null && now - nudgeStart >= NUDGE_MS) {
            nudged = null;
        }
        Position position = session.position();
        drawPlaces(canvas, position);

        List<Integer> still = new ArrayList<>();
        List<Integer> waiting = new ArrayList<>();
        List<Integer> moving = new ArrayList<>();
        for (int card : cardsToDraw(position, time)) {
            if (dragging && isPartOf(touched, Selection.of(position, card))
                    || glide.isMoving(card, time)) {
                moving.add(card);
            } else if (glide.isWaiting(card, time)) {
                waiting.add(card);
            } else {
                still.add(card);
            }
        }
        // Of cards waiting in one column, the next to go is on top.
        waiting.sort(Comparator.comparingInt(glide::start).reversed());
        drawCards(canvas, still, now);
        drawCards(canvas, waiting, now);
        if (hint != null) {
            drawMark(canvas, CardArt.HINT, new Selection(hint.source(), hint.count()));
            drawMark(canvas, CardArt.HINT, new Selection(hint.dest(), 1));
        }
        if (session.selection() != null) {
            drawMark(canvas, CardArt.SELECTED, session.selection());
        }
        if (dragging) {
            Place target = dropTarget();
            if (target != null) {
                drawMark(canvas, CardArt.SELECTED, new Selection(target, 1));
            }
        }
        drawCards(canvas, moving, now);

        if (time < glide.duration() || nudged != null) {
            postInvalidateOnAnimation();
        }
        if (unsettled && time >= glide.duration()) {
            unsettled = false;
            post(listener::settled);
        }
    }

    private void drawPlaces(Canvas canvas, Position position) {
        for (Place.Kind kind : Place.Kind.values()) {
            boolean column = kind == Place.Kind.COLUMN;
            for (int i = 0; i < (column ? Position.COLUMNS : Position.CELLS); i++) {
                if (!column || position.columnSize(i) == 0) {
                    Layout.Spot spot = layout.spot(position, new Place(kind, i), 1);
                    art.drawEmpty(canvas, spot.x(), spot.y(),
                            kind == Place.Kind.FOUNDATION ? i : -1);
                }
            }
        }
    }

    /** Every card that may show, with covered ones before those that cover them. */
    private List<Integer> cardsToDraw(Position position, long time) {
        List<Integer> cards = new ArrayList<>();
        for (int suit = 0; suit < Position.SUITS; suit++) {
            // Cards still arriving show, and so does the one they will cover.
            int lowest = position.top(suit);
            for (int rank = 1; rank <= position.top(suit); rank++) {
                int card = (rank - 1) * 4 + suit;
                if (glide.isWaiting(card, time) || glide.isMoving(card, time)) {
                    lowest = Math.max(1, rank - 1);
                    break;
                }
            }
            for (int rank = Math.max(1, lowest); rank <= position.top(suit); rank++) {
                cards.add((rank - 1) * 4 + suit);
            }
        }
        for (int i = 0; i < Position.CELLS; i++) {
            if (position.cell(i) != Position.EMPTY) {
                cards.add(position.cell(i));
            }
        }
        for (int i = 0; i < Position.COLUMNS; i++) {
            for (int at = 0; at < position.columnSize(i); at++) {
                cards.add(position.cardAt(i, at));
            }
        }
        return cards;
    }

    private void drawCards(Canvas canvas, List<Integer> cards, long now) {
        Position position = session.position();
        for (int card : cards) {
            Selection home = Selection.of(position, card);
            Layout.Spot spot = spot(card, home, now);
            art.drawCard(canvas, card, spot.x(), spot.y(), shown(home));
        }
    }

    /** Outlines the last cards at a place. */
    private void drawMark(Canvas canvas, int colour, Selection at) {
        Layout.Spot first = layout.spot(session.position(), at.place(), at.count());
        Layout.Spot last = layout.spot(session.position(), at.place(), 1);
        art.drawMark(canvas, colour, first.x(), first.y(), last.y());
    }
}
