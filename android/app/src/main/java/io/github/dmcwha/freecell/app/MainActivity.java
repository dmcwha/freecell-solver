package io.github.dmcwha.freecell.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import io.github.dmcwha.freecell.Deals;
import io.github.dmcwha.freecell.SavedGame;
import io.github.dmcwha.freecell.Session;
import java.io.IOException;
import java.util.concurrent.ThreadLocalRandom;

/** The one screen: the table, with a row of buttons under it. */
public final class MainActivity extends Activity implements TableView.Listener {
    private static final String TAG = "FreeCell";
    private static final int BAR_DP = 56;
    private static final int TICK_MS = 500;

    private final Runnable ticker = this::tick;
    private SavedGame saved;
    private Session session;
    private TableView table;
    private TextView status;
    private Button undo;
    private Button redo;
    private boolean winShown;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        saved = new SavedGame(getFilesDir().toPath());
        session = open();
        table = new TableView(this, session, this);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(button("New", this::chooseNew));
        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setGravity(Gravity.CENTER);
        status.setMaxLines(2);
        status.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_UNIFORM);
        bar.addView(status, new LinearLayout.LayoutParams(0, dp(44), 1));
        undo = button("Undo", table::undo);
        redo = button("Redo", table::redo);
        bar.addView(undo);
        bar.addView(redo);

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setClipChildren(false); // so that a dragged card can pass the table's edge
        screen.setClipToPadding(false);
        screen.addView(table, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));
        screen.addView(bar, new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, dp(BAR_DP)));
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets edges = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(edges.left, edges.top, edges.right, edges.bottom);
            return WindowInsets.CONSUMED;
        });
        setContentView(screen);
        showStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        session.resume();
        tick();
    }

    @Override
    protected void onPause() {
        table.removeCallbacks(ticker);
        session.pause();
        save();
        super.onPause();
    }

    // --- games ---

    /** The game in progress when the app was last used, or else a new one. */
    private Session open() {
        try {
            Session last = saved.load(SystemClock::elapsedRealtime);
            if (last != null && !last.isWon()) {
                last.setAutoPlay(true);
                return last;
            }
        } catch (IOException e) {
            Log.w(TAG, "can't read the saved game", e);
        }
        return deal(randomNumber());
    }

    private static Session deal(int number) {
        Session session = new Session(number, SystemClock::elapsedRealtime);
        session.setAutoPlay(true);
        return session;
    }

    private static int randomNumber() {
        return Deals.randomNumber(() -> ThreadLocalRandom.current().nextInt(Deals.MAX) + 1);
    }

    private void start(int number) {
        session = deal(number);
        winShown = false;
        table.show(session);
    }

    private void save() {
        try {
            saved.save(session);
        } catch (IOException e) {
            Log.w(TAG, "can't save the game", e);
            Toast.makeText(this, "Couldn't save the game", Toast.LENGTH_SHORT).show();
        }
    }

    // --- following the table ---

    @Override
    public void changed() {
        save(); // every time, as Android can close the app without warning
        showStatus();
    }

    @Override
    public void settled() {
        if (!session.isWon()) {
            winShown = false; // so that undoing and winning again counts
        } else if (!winShown && !isFinishing()) {
            winShown = true;
            new AlertDialog.Builder(this)
                    .setTitle("You won!")
                    .setMessage("Deal " + session.dealNumber() + " in " + session.moveCount()
                            + " moves and " + time() + ".")
                    .setPositiveButton("New deal", (dialog, which) -> start(randomNumber()))
                    .setNegativeButton("Close", null)
                    .show();
        }
    }

    private void tick() {
        showStatus();
        table.postDelayed(ticker, TICK_MS);
    }

    private void showStatus() {
        String text = "Deal " + session.dealNumber() + "\n" + session.moveCount()
                + (session.moveCount() == 1 ? " move   " : " moves   ") + time();
        if (!text.contentEquals(status.getText())) {
            status.setText(text);
        }
        enable(undo, session.canUndo());
        enable(redo, session.canRedo());
    }

    private String time() {
        return DateUtils.formatElapsedTime(session.elapsedMillis() / 1000);
    }

    // --- buttons and dialogs ---

    private Button button(String text, Runnable action) {
        Button button = new Button(this, null, android.R.attr.borderlessButtonStyle);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(16);
        button.setMinWidth(dp(64));
        button.setMinimumWidth(dp(64));
        button.setOnClickListener(view -> action.run());
        button.setLayoutParams(new LinearLayout.LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT));
        return button;
    }

    private static void enable(View button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1 : 0.4f);
    }

    private void chooseNew() {
        boolean losing = session.wasPlayed() && !session.isWon();
        new AlertDialog.Builder(this)
                .setTitle(losing ? "Give up this game?" : "New game")
                .setItems(new String[] {"Random deal", "Choose a deal\u2026", "Restart this deal"},
                        (dialog, which) -> {
                            switch (which) {
                                case 0 -> start(randomNumber());
                                case 1 -> chooseNumber();
                                default -> start(session.dealNumber());
                            }
                        })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void chooseNumber() {
        EditText number = new EditText(this);
        number.setInputType(InputType.TYPE_CLASS_NUMBER);
        number.setFilters(new InputFilter[] {new InputFilter.LengthFilter(7)});
        number.setHint("1 to " + Deals.MAX);
        FrameLayout frame = new FrameLayout(this);
        frame.setPadding(dp(20), dp(8), dp(20), 0);
        frame.addView(number);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Choose a deal")
                .setView(frame)
                .setPositiveButton("Play", (shown, which) -> start(dealIn(number.getText())))
                .setNegativeButton("Cancel", null)
                .create();
        dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        number.requestFocus();
        Button play = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        play.setEnabled(false);
        number.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                play.setEnabled(dealIn(text) != 0);
            }
        });
    }

    /** The deal number typed, or 0 if there is no such deal. */
    private static int dealIn(CharSequence text) {
        int number = text.length() == 0 ? 0 : Integer.parseInt(text.toString());
        return number <= Deals.MAX ? number : 0;
    }

    private int dp(int size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }
}
