package io.github.dmcwha.freecell.app;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import io.github.dmcwha.freecell.Cards;
import io.github.dmcwha.freecell.Layout;
import io.github.dmcwha.freecell.Settings;

/** Draws cards as simple shapes, with the rank and suit as big as the uncovered strip allows. */
final class CardArt {
    private static final int RED = 0xffc01c28;
    private static final int BLACK = 0xff241f31;
    private static final int PAPER = 0xffffffff;
    private static final int DARK_PAPER = 0xffdedcd8;
    private static final int COURT = 0xfff6f0dc;
    private static final int DARK_COURT = 0xffcfc7ac;
    private static final int SHADE = 0x21000000; // over pictures, in the dark theme
    private static final int EDGE = 0x73000000;
    private static final int MARK = 0x48ffffff;
    static final int SELECTED = 0xfff8e45c;
    static final int HINT = 0xffff7800;
    private static final float CORNER = 0.07f; // these are all shares of card width
    private static final float RANK_SIZE = 0.6f;
    private static final float RANK_WIDTH = 0.46f; // the most that fits beside the suit
    private static final float SUIT_SIZE = 0.38f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect bounds = new Rect();
    private final Path[] suits = {club(), diamond(), heart(), spade()};
    private final float width;
    private final float height;

    private final boolean dark;
    private final Courts courts;

    CardArt(Resources resources, float width, float height, boolean dark, Settings.Cards cards) {
        this.width = width;
        this.height = height;
        this.dark = dark;
        courts = Courts.load(resources, cards, width * 0.9f,
                height * (1 - Layout.FAN) - width * 0.06f);
        paint.setFilterBitmap(true);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    }

    /** Shown is how much of the card is uncovered. The corner shrinks to fit a thin strip. */
    void drawCard(Canvas canvas, int card, float x, float y, float shown) {
        box(canvas, x, y, dark ? DARK_PAPER : PAPER, Paint.Style.FILL);
        int ink = Cards.isRed(card) ? RED : BLACK;
        float strip = height * Layout.FAN;
        boolean pictured = Cards.rank(card) > 10 && courts != null;
        if (pictured) {
            drawCourt(canvas, courts.of(card), x, y + strip);
        } else if (Cards.rank(card) > 10) {
            paint.setColor(dark ? DARK_COURT : COURT);
            canvas.drawRect(x + width * 0.1f, y + strip, x + width * 0.9f,
                    y + height - width * 0.1f, paint);
        }
        box(canvas, x, y, EDGE, Paint.Style.STROKE);

        // Rank and suit share the strip that shows when the card is covered.
        float share = Math.min(1, shown / strip);
        float middle = y + strip * share / 2;
        drawRank(canvas, Cards.rank(card), x + width * 0.05f, middle, share, ink);
        float small = width * SUIT_SIZE * share;
        drawSuit(canvas, Cards.suit(card), x + width * 0.96f - small, middle - small / 2, small,
                ink);
        if (pictured) {
            return;
        }
        float big = width * 0.56f;
        drawSuit(canvas, Cards.suit(card), x + (width - big) / 2,
                y + (strip + height - width * 0.1f - big) / 2, big, ink);
    }

    private void drawCourt(Canvas canvas, Bitmap picture, float x, float top) {
        // On whole pixels, as fine lines blur otherwise.
        int left = Math.round(x + (width - picture.getWidth()) / 2);
        int down = Math.round(top + (height * (1 - Layout.FAN) - picture.getHeight()) / 2);
        paint.setColor(0xff000000);
        canvas.drawBitmap(picture, left, down, paint);
        if (dark) {
            paint.setColor(SHADE);
            canvas.drawRect(left, down, left + picture.getWidth(), down + picture.getHeight(),
                    paint);
        }
    }

    /** An empty place, with its suit if it is a foundation, or -1. */
    void drawEmpty(Canvas canvas, float x, float y, int suit) {
        box(canvas, x, y, MARK, Paint.Style.STROKE);
        if (suit >= 0) {
            float size = width * 0.56f;
            drawSuit(canvas, suit, x + (width - size) / 2, y + (height - size) / 2, size, MARK);
        }
    }

    /** Outlines cards from the top of one to the bottom of another below it. */
    void drawMark(Canvas canvas, int colour, float x, float top, float lastTop) {
        float thick = width * 0.06f;
        paint.setColor(colour);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(thick);
        canvas.drawRoundRect(x, top, x + width, lastTop + height, width * CORNER, width * CORNER,
                paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void box(Canvas canvas, float x, float y, int colour, Paint.Style style) {
        float inset = style == Paint.Style.STROKE ? width * 0.01f : 0;
        paint.setColor(colour);
        paint.setStyle(style);
        paint.setStrokeWidth(inset * 2);
        canvas.drawRoundRect(x + inset, y + inset, x + width - inset, y + height - inset,
                width * CORNER, width * CORNER, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawRank(Canvas canvas, int rank, float x, float middle, float share, int ink) {
        String text = switch (rank) {
            case 1 -> "A";
            case 11 -> "J";
            case 12 -> "Q";
            case 13 -> "K";
            default -> Integer.toString(rank);
        };
        paint.setColor(ink);
        paint.setTextSize(width * RANK_SIZE * share);
        paint.setTextScaleX(1);
        paint.getTextBounds(text, 0, text.length(), bounds);
        float squeeze = Math.min(1, width * RANK_WIDTH / bounds.width());
        paint.setTextScaleX(squeeze);
        canvas.drawText(text, x - bounds.left * squeeze, middle - bounds.exactCenterY(), paint);
    }

    private void drawSuit(Canvas canvas, int suit, float x, float y, float size, int ink) {
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(size / 100, size / 100);
        paint.setColor(ink);
        canvas.drawPath(suits[suit], paint);
        canvas.restore();
    }

    // --- suit shapes in a 100 x 100 box ---

    private static Path club() {
        Path path = new Path();
        path.addCircle(50, 25, 21, Path.Direction.CW);
        path.addCircle(27, 58, 21, Path.Direction.CW);
        path.addCircle(73, 58, 21, Path.Direction.CW);
        path.moveTo(44, 38);
        path.lineTo(56, 38);
        path.cubicTo(54, 74, 58, 88, 67, 95);
        path.lineTo(33, 95);
        path.cubicTo(42, 88, 46, 74, 44, 38);
        path.close();
        return path;
    }

    private static Path diamond() {
        Path path = new Path();
        path.moveTo(50, 3);
        path.lineTo(86, 50);
        path.lineTo(50, 97);
        path.lineTo(14, 50);
        path.close();
        return path;
    }

    private static Path heart() {
        Path path = new Path();
        path.moveTo(50, 94);
        path.cubicTo(20, 66, 5, 48, 5, 29);
        path.cubicTo(5, 14, 16, 6, 28, 6);
        path.cubicTo(38, 6, 46, 12, 50, 21);
        path.cubicTo(54, 12, 62, 6, 72, 6);
        path.cubicTo(84, 6, 95, 14, 95, 29);
        path.cubicTo(95, 48, 80, 66, 50, 94);
        path.close();
        return path;
    }

    private static Path spade() {
        Path path = new Path();
        path.moveTo(50, 5);
        path.cubicTo(75, 30, 95, 44, 95, 61);
        path.cubicTo(95, 74, 85, 81, 75, 81);
        path.cubicTo(66, 81, 58, 77, 54, 70);
        path.cubicTo(55, 82, 59, 90, 67, 95);
        path.lineTo(33, 95);
        path.cubicTo(41, 90, 45, 82, 46, 70);
        path.cubicTo(42, 77, 34, 81, 25, 81);
        path.cubicTo(15, 81, 5, 74, 5, 61);
        path.cubicTo(5, 44, 25, 30, 50, 5);
        path.close();
        return path;
    }
}
