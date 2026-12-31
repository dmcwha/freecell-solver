package io.github.dmcwha.freecell.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.view.View;
import android.view.WindowInsets;
import io.github.dmcwha.freecell.Layout;
import io.github.dmcwha.freecell.Place;
import io.github.dmcwha.freecell.Position;
import java.util.List;

/** Draws the table. For now it shows samples, and a tap moves on to the next. */
final class TableView extends View {
    private static final int TABLE = 0xff26654b;
    private static final float BAR = 56; // room for buttons later, in dp

    private final List<Position> samples = Samples.positions();
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private int shown;
    private Insets bars = Insets.NONE;
    private Layout layout;
    private CardArt art;

    TableView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        label.setColor(0xffffffff);
        label.setTextSize(18 * density);
        label.setTextAlign(Paint.Align.CENTER);
        setOnClickListener(view -> {
            shown = (shown + 1) % samples.size();
            describe();
            invalidate();
        });
        describe();
    }

    private void describe() {
        setContentDescription(Samples.NAMES.get(shown));
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        bars = insets.getInsets(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        arrange(getWidth(), getHeight());
        return WindowInsets.CONSUMED;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        arrange(width, height);
    }

    private void arrange(int width, int height) {
        float wide = width - bars.left - bars.right;
        float high = height - bars.top - bars.bottom - BAR * density;
        if (wide > 0 && high > 0) {
            layout = new Layout(wide, high);
            art = new CardArt(layout.cardWidth(), layout.cardHeight());
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(TABLE);
        if (layout == null) {
            return;
        }
        canvas.drawText(Samples.NAMES.get(shown) + ". Tap for the next.",
                (bars.left + getWidth() - bars.right) / 2f,
                getHeight() - bars.bottom - BAR * density / 2 + label.getTextSize() / 3, label);

        canvas.translate(bars.left, bars.top);
        Position position = samples.get(shown);
        for (int i = 0; i < Position.CELLS; i++) {
            draw(canvas, position, Place.cell(i), position.cell(i));
        }
        for (int suit = 0; suit < Position.SUITS; suit++) {
            int top = position.top(suit);
            draw(canvas, position, Place.foundation(suit),
                    top == 0 ? Position.EMPTY : (top - 1) * 4 + suit);
        }
        for (int i = 0; i < Position.COLUMNS; i++) {
            int size = position.columnSize(i);
            if (size == 0) {
                draw(canvas, position, Place.column(i), Position.EMPTY);
            }
            for (int at = 0; at < size; at++) {
                Layout.Spot spot = layout.spot(position, Place.column(i), size - at);
                float shown = at == size - 1 ? layout.cardHeight()
                        : layout.spot(position, Place.column(i), size - at - 1).y() - spot.y();
                art.drawCard(canvas, position.cardAt(i, at), spot.x(), spot.y(), shown);
            }
        }
    }

    private void draw(Canvas canvas, Position position, Place place, int card) {
        Layout.Spot spot = layout.spot(position, place, 1);
        if (card != Position.EMPTY) {
            art.drawCard(canvas, card, spot.x(), spot.y(), layout.cardHeight());
        } else {
            art.drawEmpty(canvas, spot.x(), spot.y(),
                    place.kind() == Place.Kind.FOUNDATION ? place.index() : -1);
        }
    }
}
