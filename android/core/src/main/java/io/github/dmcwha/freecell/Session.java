package io.github.dmcwha.freecell;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;

/** Everything about playing one deal that doesn't depend on how it is shown. */
public final class Session {
    private static final String SAVE_HEADER = "freecell 1";

    private final int dealNumber;
    private final Game game;
    private final LongSupplier clock; // milliseconds, from any starting point
    private Selection selection;
    private boolean autoPlay;
    private boolean assisted;
    private boolean counted;

    private boolean started;
    private boolean paused;
    private boolean running;
    private long runningSince;
    private long banked; // time played before the clock last started running

    public Session(int dealNumber, LongSupplier clock) {
        this(dealNumber, new Game(Deals.deal(dealNumber)), clock);
    }

    Session(int dealNumber, Game game, LongSupplier clock) {
        this.dealNumber = dealNumber;
        this.game = game;
        this.clock = clock;
    }

    public int dealNumber() {
        return dealNumber;
    }

    public Position position() {
        return game.position();
    }

    public int moveCount() {
        return game.moveCount();
    }

    public List<Integer> automaticCards() {
        return game.automaticCards();
    }

    public Move lastMove() {
        return game.lastMove();
    }

    public boolean canUndo() {
        return game.canUndo();
    }

    public boolean canRedo() {
        return game.canRedo();
    }

    public boolean isWon() {
        return position().isWon();
    }

    /** Whether any move was made, even if it has been undone. */
    public boolean wasPlayed() {
        return canUndo() || canRedo();
    }

    /** Whether leaving it now would count as a loss. */
    public boolean wouldBeLost() {
        return wasPlayed() && !isWon() && !counted && !assisted;
    }

    /** The selected cards, or null. */
    public Selection selection() {
        return selection;
    }

    public void clearSelection() {
        selection = null;
    }

    /** Whether safe cards go home by themselves after each move. */
    public void setAutoPlay(boolean autoPlay) {
        this.autoPlay = autoPlay;
    }

    /** Whether the solution was used to play some of it. */
    public boolean isAssisted() {
        return assisted;
    }

    public void setAssisted(boolean assisted) {
        this.assisted = assisted;
    }

    /** Whether it is already in the statistics. */
    public boolean isCounted() {
        return counted;
    }

    public void setCounted(boolean counted) {
        this.counted = counted;
    }

    // --- moves ---

    public void play(Move move) {
        game.play(move, autoPlay);
        selection = null;
        started = true;
        updateClock();
    }

    /** Selects cards, or moves the selected cards here. True if cards moved. */
    public boolean tap(Place place, int count) {
        Selection tapped = new Selection(place, count);
        Selection previous = selection;
        selection = null;
        if (tapped.equals(previous)) {
            return false;
        }
        if (previous != null) {
            Move move = new Move(previous.place(), place, previous.count());
            if (position().isLegal(move)) {
                play(move);
                return true;
            }
        }
        if (position().cardsToMove(place, count) != null) {
            selection = tapped;
        }
        return false;
    }

    /** Whether the playable card at place can go to its foundation. */
    public boolean canSendHome(Place place) {
        return homeMove(place) != null;
    }

    /** Moves the playable card at place to its foundation, if it can go. */
    public boolean sendHome(Place place) {
        Move move = homeMove(place);
        if (move == null) {
            return false;
        }
        play(move);
        return true;
    }

    private Move homeMove(Place place) {
        int[] cards = position().cardsToMove(place, 1);
        if (cards == null) {
            return null;
        }
        Move move = new Move(place, Place.foundation(Cards.suit(cards[0])));
        return position().isLegal(move) ? move : null;
    }

    /** Everywhere the last count cards at place may go. */
    public List<Place> targets(Place place, int count) {
        List<Place> targets = new ArrayList<>();
        for (Place.Kind kind : Place.Kind.values()) {
            for (int i = 0; i < Position.COLUMNS; i++) {
                Place dest = new Place(kind, i);
                if (position().isLegal(new Move(place, dest, count))) {
                    targets.add(dest);
                }
            }
        }
        return targets;
    }

    public void undo() {
        selection = null;
        if (canUndo()) {
            game.undo();
            updateClock();
        }
    }

    public void redo() {
        selection = null;
        if (canRedo()) {
            game.redo();
            updateClock();
        }
    }

    // --- timer ---

    /** Time played, from the first move until winning, less any pauses. */
    public long elapsedMillis() {
        return running ? banked + clock.getAsLong() - runningSince : banked;
    }

    public void pause() {
        paused = true;
        updateClock();
    }

    public void resume() {
        paused = false;
        updateClock();
    }

    private void updateClock() {
        boolean shouldRun = started && !paused && !isWon();
        if (shouldRun && !running) {
            runningSince = clock.getAsLong();
        } else if (!shouldRun && running) {
            banked = elapsedMillis();
        }
        running = shouldRun;
    }

    // --- saving ---

    /** Everything needed to carry on later. */
    public String save() {
        StringBuilder text = new StringBuilder(SAVE_HEADER);
        text.append("\ndeal ").append(dealNumber).append("\nmoves");
        for (Game.Entry step : game.steps()) {
            // A plus means that safe cards followed.
            text.append(' ').append(step.move());
            text.append(step.automaticCards().isEmpty() ? "" : "+");
        }
        text.append("\ncurrent ").append(game.stepsDone());
        text.append("\nelapsed ").append(elapsedMillis());
        text.append("\nassisted ").append(assisted);
        text.append("\ncounted ").append(counted).append('\n');
        return text.toString();
    }

    /**
     * The game that save() was called on, with its timer paused.
     *
     * @throws IllegalArgumentException if text doesn't describe a possible game
     */
    public static Session load(String text, LongSupplier clock) {
        String[] lines = text.split("\n");
        if (lines.length != 7 || !lines[0].equals(SAVE_HEADER)) {
            throw new IllegalArgumentException("not a saved game");
        }
        Session session = new Session(Integer.parseInt(field(lines[1], "deal")), clock);
        String moves = field(lines[2], "moves");
        for (String move : moves.isEmpty() ? new String[0] : moves.split(" ")) {
            boolean auto = move.endsWith("+");
            session.game.play(
                    Move.parse(auto ? move.substring(0, move.length() - 1) : move), auto);
        }
        int made = session.game.stepsDone();
        int current = Integer.parseInt(field(lines[3], "current"));
        long elapsed = Long.parseLong(field(lines[4], "elapsed"));
        if (current < 0 || current > made || elapsed < 0) {
            throw new IllegalArgumentException("impossible progress");
        }
        for (int i = made; i > current; i--) {
            session.game.undo();
        }
        session.assisted = yesOrNo(field(lines[5], "assisted"));
        session.counted = yesOrNo(field(lines[6], "counted"));
        session.banked = elapsed;
        session.started = made > 0;
        session.paused = true;
        return session;
    }

    private static String field(String line, String name) {
        if (line.equals(name)) {
            return "";
        }
        if (!line.startsWith(name + " ")) {
            throw new IllegalArgumentException("expected " + name + ": " + line);
        }
        return line.substring(name.length() + 1);
    }

    static boolean yesOrNo(String text) {
        return switch (text) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException("not true or false: " + text);
        };
    }
}
