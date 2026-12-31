package io.github.dmcwha.freecell;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where cards are while they glide to their places after a move. The player's cards go first,
 * all together. Automatic ones follow, one at a time. Times are milliseconds from the start.
 */
public final class Glide {
    public static final int MOVE_MS = 160;
    public static final int AUTOMATIC_MS = 320; // slower, as the player isn't expecting these

    private final Map<Integer, Layout.Spot> from;
    private final Map<Integer, Integer> automaticStart = new HashMap<>();
    private final int duration;

    /** From holds only cards that have moved. Automatic ones are in order. */
    public Glide(Map<Integer, Layout.Spot> from, List<Integer> automatic) {
        this.from = Map.copyOf(from);
        List<Integer> late = automatic.stream().filter(from::containsKey).toList();
        int end = from.size() > late.size() ? MOVE_MS : 0;
        for (int card : late) {
            automaticStart.put(card, end);
            end += AUTOMATIC_MS;
        }
        duration = end;
    }

    public int duration() {
        return duration;
    }

    /** Whether a card has yet to set off. */
    public boolean isWaiting(int card, long time) {
        return from.containsKey(card) && time < start(card);
    }

    public boolean isMoving(int card, long time) {
        return from.containsKey(card) && !isWaiting(card, time) && share(card, time) < 1;
    }

    /** When a card sets off. */
    public int start(int card) {
        return automaticStart.getOrDefault(card, 0);
    }

    /** Where a card is, given the place it is going to. */
    public Layout.Spot at(int card, Layout.Spot home, long time) {
        Layout.Spot start = from.get(card);
        float share = share(card, time);
        if (start == null || share >= 1) {
            return home;
        }
        float left = (1 - share) * (1 - share) * (1 - share); // slows down as it arrives
        return new Layout.Spot(home.x() + (start.x() - home.x()) * left,
                home.y() + (start.y() - home.y()) * left);
    }

    private float share(int card, long time) {
        int takes = automaticStart.containsKey(card) ? AUTOMATIC_MS : MOVE_MS;
        return Math.max(0, Math.min(1, (time - start(card)) / (float) takes));
    }
}
