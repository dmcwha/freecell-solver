package io.github.dmcwha.freecell;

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

    /** The distance between cards in a column, squeezed if it is a long one. */
    private float fan(int size) {
        float room = height - gap - cardHeight - columnsY;
        return size < 2 ? 0 : Math.min(cardHeight * FAN, room / (size - 1));
    }
}
