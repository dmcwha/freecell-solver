package io.github.dmcwha.freecell;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Where cards sit on a table of a given size.
 *
 * <p>Upright, the free cells and foundations are a row above the columns. Sideways, where
 * height is short, they are stacked to the left and right so that columns get all of it.
 */
public final class Layout {
    /** Card height as a share of its width. */
    public static final float ASPECT = 1.4f;
    /** How much of a covered card shows, as a share of its height, if there is room. */
    public static final float FAN = 0.42f;

    private static final float GAP = 0.05f; // as a share of card width
    private static final float WIDE_GAP = 0.3f; // between the columns and the other places

    /** The top left corner of a card. */
    public record Spot(float x, float y) {}

    private static final List<Place> PLACES = Stream.of(Place.Kind.values())
            .flatMap(kind -> IntStream.range(0, kind == Place.Kind.COLUMN ? Position.COLUMNS : 4)
                    .mapToObj(i -> new Place(kind, i)))
            .toList();

    private final boolean sideways;
    private final float height;
    private final float cardWidth;
    private final float cardHeight;
    private final float gap;
    private final float left;
    private final float columnsX;
    private final float columnsY;

    public Layout(float width, float height) {
        this.height = height;
        sideways = width > height;
        float across = sideways
                ? Position.COLUMNS + 2 + GAP * (Position.COLUMNS + 1) + WIDE_GAP * 2
                : Position.COLUMNS + GAP * (Position.COLUMNS + 1);
        // Room for four stacked cards, or for the top row and a squeezed column.
        float down = sideways ? 4 * ASPECT + 5 * GAP : 3 * ASPECT;
        cardWidth = Math.min(width / across, height / down);
        cardHeight = cardWidth * ASPECT;
        gap = cardWidth * GAP;
        left = (width - cardWidth * across) / 2 + gap;
        columnsX = sideways ? left + cardWidth * (1 + WIDE_GAP) : left;
        columnsY = sideways ? gap : gap + cardHeight + gap * 3;
    }

    public float cardWidth() {
        return cardWidth;
    }

    public float cardHeight() {
        return cardHeight;
    }

    /** The card that has count - 1 cards on top of it, or the empty place. */
    public Spot spot(Position position, Place place, int count) {
        float step = cardWidth + gap;
        if (place.kind() == Place.Kind.COLUMN) {
            int size = position.columnSize(place.index());
            return new Spot(columnsX + place.index() * step,
                    columnsY + Math.max(0, size - count) * fan(size));
        }
        boolean cell = place.kind() == Place.Kind.CELL;
        if (sideways) {
            float right = columnsX + (Position.COLUMNS - 1) * step + cardWidth * (1 + WIDE_GAP);
            return new Spot(cell ? left : right, gap + place.index() * (cardHeight + gap));
        }
        int slot = place.index() + (cell ? 0 : Position.CELLS);
        return new Spot(left + slot * step, gap);
    }

    /** The cards at a point, from the one touched to the last on top of it, or null. */
    public Selection hit(Position position, float x, float y) {
        for (Place place : PLACES) {
            Spot last = spot(position, place, 1);
            // Up to half way to the next column counts too, as fingers are wide.
            if (x < last.x - gap / 2 || x >= last.x + cardWidth + gap / 2
                    || y >= last.y + cardHeight) {
                continue;
            }
            int size = place.kind() == Place.Kind.COLUMN ? position.columnSize(place.index()) : 1;
            for (int count = 1; count <= Math.max(1, size); count++) {
                if (y >= spot(position, place, count).y) {
                    return new Selection(place, count);
                }
            }
        }
        return null;
    }

    /** The allowed place that a card dragged to x, y covers most, or null. */
    public Place drop(float x, float y, List<Place> allowed) {
        Place best = null;
        float most = 0;
        for (Place place : allowed) {
            boolean column = place.kind() == Place.Kind.COLUMN;
            Spot spot = column ? new Spot(columnsX + place.index() * (cardWidth + gap), columnsY)
                    : spot(null, place, 1);
            float bottom = column ? height : spot.y + cardHeight; // anywhere down a column
            float wide = cardWidth - Math.abs(x - spot.x);
            float high = Math.min(y + cardHeight, bottom) - Math.max(y, spot.y);
            float covered = Math.max(0, wide) * Math.max(0, high);
            if (covered > most) {
                best = place;
                most = covered;
            }
        }
        return best;
    }

    /** The distance between cards in a column, squeezed if it is a long one. */
    private float fan(int size) {
        float room = height - gap - cardHeight - columnsY;
        return size < 2 ? 0 : Math.min(cardHeight * FAN, room / (size - 1));
    }
}
