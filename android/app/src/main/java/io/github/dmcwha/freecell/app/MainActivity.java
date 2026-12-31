package io.github.dmcwha.freecell.app;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import io.github.dmcwha.freecell.Assist;
import io.github.dmcwha.freecell.BackgroundSolver;
import io.github.dmcwha.freecell.Deals;
import io.github.dmcwha.freecell.Guide;
import io.github.dmcwha.freecell.Move;
import io.github.dmcwha.freecell.Session;
import io.github.dmcwha.freecell.Settings;
import io.github.dmcwha.freecell.Statistics;
import io.github.dmcwha.freecell.Store;
import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;

/** The one screen: the table, with a row of buttons under it. */
public final class MainActivity extends Activity implements TableView.Listener, Assist.Table {
    private static final String TAG = "FreeCell";
    private static final int TABLE = 0xff26654b;
    private static final int DARK_TABLE = 0xff173d2e;
    private static final int BAR_DP = 56;
    private static final int CLOCK_MS = 500;
    private static final int BUSY_MS = 40; // while solving or playing the solution
    /** One for the whole app, so that only one search ever runs. */
    private static final BackgroundSolver SOLVER = new BackgroundSolver();

    private final Runnable ticker = this::tick;
    private boolean ticking;
    private Store store;
    private Settings settings;
    private Statistics statistics;
    private Session session;
    private Assist assist;

    private LinearLayout screen;
    private TableView table;
    private View mainBar;
    private View solutionBar;
    private TextView status;
    private Button menu;
    private Button hint;
    private Button undo;
    private Button redo;
    private Button playPause;
    private Button next;
    private Button speed;

    private boolean wasDeadEnd;
    private boolean wasWon;
    private String winToShow; // a heading, until the cards land

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new Store(getFilesDir().toPath());
        settings = load("settings", Settings::load, new Settings());
        statistics = load("statistics", Statistics::load, Statistics.NONE);
        session = firstSession();
        assist = new Assist(this, new Guide(SOLVER::start), SystemClock::elapsedRealtime);
        assist.setSpeed(settings.speed);
        assist.setNotices(settings.deadEnds);

        table = new TableView(this, session, this);
        mainBar = makeMainBar();
        solutionBar = makeSolutionBar();
        screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setClipChildren(false); // so that a dragged card can pass the table's edge
        screen.setClipToPadding(false);
        screen.addView(table, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        for (View bar : new View[] {mainBar, solutionBar}) {
            screen.addView(bar,
                    new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(BAR_DP)));
        }
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets edges = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(edges.left, edges.top, edges.right, edges.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(screen);
        applyLook();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        session.resume();
        ticking = true;
        tick();
    }

    @Override
    protected void onPause() {
        ticking = false;
        table.removeCallbacks(ticker);
        assist.pause();
        session.pause();
        saveGame();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        assist.close();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        applyLook(); // the phone may have changed between light and dark
    }

    // --- keeping things between runs ---

    private <T> T load(String name, Function<String, T> reader, T otherwise) {
        try {
            T saved = store.load(name, reader);
            return saved == null ? otherwise : saved;
        } catch (IOException e) {
            Log.w(TAG, "can't read " + name, e);
            return otherwise;
        }
    }

    private void save(String name, String text) {
        try {
            store.save(name, text);
        } catch (IOException e) {
            Log.w(TAG, "can't save " + name, e);
            Toast.makeText(this, "Couldn\u2019t save", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveGame() {
        save("game", session.save());
    }

    private void setStatistics(Statistics latest) {
        if (!latest.equals(statistics)) {
            statistics = latest;
            save("statistics", statistics.save());
        }
    }

    // --- games ---

    /** The game in progress when the app was last used, or else a new one. */
    private Session firstSession() {
        Session last = load("game", text -> Session.load(text, SystemClock::elapsedRealtime),
                null);
        if (last == null || last.isWon()) {
            return deal(randomNumber());
        }
        last.setAutoPlay(settings.autoPlay);
        return last;
    }

    private Session deal(int number) {
        Session session = new Session(number, SystemClock::elapsedRealtime);
        session.setAutoPlay(settings.autoPlay);
        return session;
    }

    private static int randomNumber() {
        return Deals.randomNumber(() -> ThreadLocalRandom.current().nextInt(Deals.MAX) + 1);
    }

    /** Starts a deal, first checking with the player if there is a game to lose. */
    private void ask(int number) {
        boolean same = number == session.dealNumber();
        if (!session.wasPlayed() || session.isWon()) {
            start(number);
        } else {
            dialogs().confirm(same ? "Start this deal again?" : "Give up this game?",
                    session.wouldBeLost() && !same ? "It will count as a loss."
                            : "You will lose your place.",
                    same ? "Start again" : "Give up", "Keep playing", () -> start(number));
        }
    }

    private void start(int number) {
        if (number != session.dealNumber()) {
            setStatistics(statistics.leaving(session));
        }
        assist.stopSolution();
        session = deal(number);
        table.show(session);
    }

    // --- following the table ---

    @Override
    public void changed() {
        setStatistics(statistics.after(session));
        boolean won = session.isWon();
        if (won && !wasWon) {
            winToShow = assist.isStepping() ? "Solution finished" : "You won!";
        } else if (!won) {
            winToShow = null;
        }
        wasWon = won;
        assist.changed();
        saveGame(); // every time, as Android can close the app without warning
        refresh();
        tickSoon();
    }

    @Override
    public void touched() {
        assist.pause();
        refresh();
    }

    @Override
    public void settled() {
        if (winToShow != null && !isFinishing()) {
            String heading = winToShow;
            winToShow = null;
            dialogs().confirm(heading, "Deal " + session.dealNumber() + " in " + moves()
                    + " and " + time() + ".", "New game", "Close", () -> start(randomNumber()));
        }
    }

    // --- for the solution and hints ---

    @Override
    public Session session() {
        return session;
    }

    @Override
    public void play(Move move) {
        table.play(move);
    }

    @Override
    public boolean isGliding() {
        return table.isGliding();
    }

    @Override
    public void showHint(Move move) {
        table.showHint(move);
    }

    @Override
    public void tell(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void tick() {
        assist.tick();
        refresh();
        tickSoon();
    }

    private void tickSoon() {
        table.removeCallbacks(ticker);
        if (ticking) {
            table.postDelayed(ticker, assist.needsTicks() ? BUSY_MS : CLOCK_MS);
        }
    }

    // --- keeping the screen up to date ---

    private boolean isDark() {
        return switch (settings.theme) {
            case LIGHT -> false;
            case DARK -> true;
            case SYSTEM -> (getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        };
    }

    private void applyLook() {
        screen.setBackgroundColor(isDark() ? DARK_TABLE : TABLE);
        table.setLook(isDark(), settings.cards);
    }

    private void applySettings() {
        save("settings", settings.save());
        session.setAutoPlay(settings.autoPlay);
        assist.setNotices(settings.deadEnds);
        applyLook();
        refresh();
        tickSoon();
    }

    private void refresh() {
        boolean deadEnd = assist.isDeadEnd();
        if (deadEnd && !wasDeadEnd) {
            table.say("You can\u2019t win from here");
        }
        wasDeadEnd = deadEnd;
        boolean solving = assist.isSearching();
        setText(status, solving ? "Looking for\na solution\u2026"
                : deadEnd ? "You can\u2019t win\nfrom here"
                : "Deal " + session.dealNumber() + "\n" + moves() + "   " + time());
        status.setTextColor(deadEnd && !solving ? CardArt.SELECTED : Color.WHITE);
        enable(hint, !session.isWon());
        enable(undo, session.canUndo());
        enable(redo, session.canRedo());

        // While it is being worked out, the usual buttons stay, along with the message.
        boolean solution = assist.canStep();
        mainBar.setVisibility(solution ? View.GONE : View.VISIBLE);
        solutionBar.setVisibility(solution ? View.VISIBLE : View.GONE);
        setText(playPause, assist.isPlaying() ? "Pause" : "Play");
        setText(speed, switch (settings.speed) {
            case SLOW -> "Slow";
            case NORMAL -> "Normal";
            case FAST -> "Fast";
        });
    }

    private String moves() {
        return session.moveCount() + (session.moveCount() == 1 ? " move" : " moves");
    }

    private String time() {
        return DateUtils.formatElapsedTime(session.elapsedMillis() / 1000);
    }

    private static void setText(TextView view, String text) {
        if (!text.contentEquals(view.getText())) {
            view.setText(text);
        }
    }

    private static void enable(View button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1 : 0.4f);
    }

    // --- buttons ---

    private View makeMainBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        menu = button(bar, "Menu", 0, this::showMenu);
        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);
        status.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_UNIFORM);
        bar.addView(status, new LinearLayout.LayoutParams(0, dp(44), 1));
        hint = button(bar, "Hint", 0, () -> {
            assist.hint();
            tick();
        });
        undo = button(bar, "Undo", 0, table::undo);
        redo = button(bar, "Redo", 0, table::redo);
        return bar;
    }

    private View makeSolutionBar() {
        LinearLayout bar = new LinearLayout(this);
        playPause = button(bar, "Pause", 1, () -> {
            assist.playOrPause();
            tick();
        });
        next = button(bar, "Next", 1, () -> {
            assist.pause();
            assist.step();
            refresh();
        });
        next.setContentDescription("Next move");
        speed = button(bar, "Normal", 1, () -> {
            Settings.Speed[] all = Settings.Speed.values();
            settings.speed = all[(settings.speed.ordinal() + 1) % all.length];
            assist.setSpeed(settings.speed);
            save("settings", settings.save());
            refresh();
        });
        speed.setStateDescription("Speed");
        button(bar, "Take over", 1.4f, () -> {
            assist.stopSolution();
            refresh();
        });
        return bar;
    }

    /** Adds a button. Without a weight, it is as wide as its text. */
    private Button button(LinearLayout bar, String text, float weight, Runnable action) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setAllCaps(false);
        button.setMaxLines(1);
        button.setTextColor(Color.WHITE);
        button.setTextSize(16);
        button.setMinWidth(dp(56));
        button.setMinimumWidth(dp(56));
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setOnClickListener(view -> action.run());
        bar.addView(button, new LinearLayout.LayoutParams(
                weight == 0 ? LayoutParams.WRAP_CONTENT : 0, LayoutParams.MATCH_PARENT, weight));
        return button;
    }

    private void showMenu() {
        PopupMenu popup = new PopupMenu(new ContextThemeWrapper(this,
                isDark() ? android.R.style.Theme_DeviceDefault
                        : android.R.style.Theme_DeviceDefault_Light), menu);
        add(popup, "New game", () -> ask(randomNumber()));
        add(popup, "Choose a deal\u2026", () -> dialogs().chooseDeal(this::ask));
        add(popup, "Restart this deal", () -> ask(session.dealNumber()));
        if (!session.isWon()) {
            add(popup, "Show solution", () -> {
                assist.showSolution();
                tick();
            });
        }
        add(popup, "Statistics", () -> dialogs().statistics(statistics,
                () -> setStatistics(Statistics.NONE)));
        add(popup, "Preferences", () -> dialogs().preferences(settings, this::applySettings));
        add(popup, "About", () -> dialogs().about());
        popup.show();
    }

    private static void add(PopupMenu popup, String text, Runnable action) {
        popup.getMenu().add(text).setOnMenuItemClickListener(item -> {
            action.run();
            return true;
        });
    }

    private Dialogs dialogs() {
        return new Dialogs(this, isDark());
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }
}
