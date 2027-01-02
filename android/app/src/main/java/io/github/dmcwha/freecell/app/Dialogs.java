package io.github.dmcwha.freecell.app;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import io.github.dmcwha.freecell.Deals;
import io.github.dmcwha.freecell.Settings;
import io.github.dmcwha.freecell.Statistics;
import java.util.function.IntConsumer;

/** The app's pop-ups. */
final class Dialogs {
    private final Context context;
    private final int theme;

    Dialogs(Context context, boolean dark) {
        this.context = context;
        theme = dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

    private AlertDialog.Builder titled(String title) {
        return new AlertDialog.Builder(context, theme).setTitle(title);
    }

    void confirm(String title, String message, String yes, String no, Runnable action) {
        titled(title).setMessage(message)
                .setPositiveButton(yes, (dialog, which) -> action.run())
                .setNegativeButton(no, null)
                .show();
    }

    void about() {
        titled("FreeCell").setMessage("""
                Play FreeCell, with hints and solutions.

                Copyright 2026 David McWha. Free software under the GNU General Public \
                License, version 3 or later.

                Card pictures, in the public domain: Adrian Kennard (me.uk/cards) and \
                Dmitry Fomin (Wikimedia Commons).""")
                .setPositiveButton("Close", null)
                .show();
    }

    // --- choosing a deal ---

    void chooseDeal(IntConsumer play) {
        AlertDialog.Builder builder = titled("Choose a deal")
                .setMessage("The numbers match Microsoft FreeCell.");
        EditText number = new EditText(builder.getContext());
        number.setInputType(InputType.TYPE_CLASS_NUMBER);
        number.setFilters(new InputFilter[] {new InputFilter.LengthFilter(7)});
        number.setHint("1 to " + Deals.MAX);
        FrameLayout frame = new FrameLayout(builder.getContext());
        frame.setPadding(dp(20), dp(8), dp(20), 0);
        frame.addView(number);
        AlertDialog dialog = builder.setView(frame)
                .setPositiveButton("Play",
                        (shown, which) -> play.accept(dealIn(number.getText())))
                .setNegativeButton("Cancel", null)
                .create();
        dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        number.requestFocus();
        Button ok = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        ok.setEnabled(false);
        number.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable text) {
                ok.setEnabled(dealIn(text) != 0);
            }
        });
    }

    /** The deal number typed, or 0 if there is no such deal. */
    private static int dealIn(CharSequence text) {
        int number = text.length() == 0 ? 0 : Integer.parseInt(text.toString());
        return number <= Deals.MAX ? number : 0;
    }

    // --- statistics ---

    void statistics(Statistics s, Runnable reset) {
        String none = "\u2013";
        AlertDialog dialog = titled("Statistics").setMessage(
                "Games played: " + s.played()
                + "\nGames won: " + s.won()
                + "\nWin rate: " + (s.winRate() < 0 ? none : s.winRate() + "%")
                + "\nCurrent streak: " + s.streak()
                + "\nBest streak: " + s.bestStreak()
                + "\nBest time: " + (s.bestMillis() < 0 ? none
                        : DateUtils.formatElapsedTime(s.bestMillis() / 1000))
                + "\nFewest moves: " + (s.fewestMoves() < 0 ? none : s.fewestMoves())
                + "\n\nGames played with Show solution are left out.")
                .setPositiveButton("Close", null)
                .setNeutralButton("Reset\u2026", (shown, which) -> confirm("Reset statistics?",
                        "This can\u2019t be undone.", "Reset", "Cancel", reset))
                .show();
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setEnabled(s.played() > 0);
    }

    // --- preferences ---

    /** Changes settings as soon as they are touched, then runs changed. */
    void preferences(Settings settings, Runnable changed) {
        AlertDialog.Builder builder = titled("Preferences");
        LinearLayout list = new LinearLayout(builder.getContext());
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(24), dp(8), dp(24), 0);

        Switch autoPlay = new Switch(list.getContext());
        autoPlay.setText("Play safe cards automatically");
        autoPlay.setChecked(settings.autoPlay);
        autoPlay.setOnCheckedChangeListener((view, on) -> {
            settings.autoPlay = on;
            changed.run();
        });
        Switch deadEnds = new Switch(list.getContext());
        deadEnds.setText("Warn about dead ends");
        deadEnds.setChecked(settings.deadEnds);
        deadEnds.setOnCheckedChangeListener((view, on) -> {
            settings.deadEnds = on;
            changed.run();
        });
        for (Switch each : new Switch[] {autoPlay, deadEnds}) {
            each.setTextSize(16);
            each.setMinHeight(dp(48));
            list.addView(each);
        }

        list.addView(heading(list.getContext(), "Cards"));
        list.addView(choices(list.getContext(), new String[] {"Basic", "Kennard", "Fomin"},
                settings.cards.ordinal(), which -> {
                    settings.cards = Settings.Cards.values()[which];
                    changed.run();
                }));
        list.addView(heading(list.getContext(), "Theme"));
        list.addView(choices(list.getContext(), new String[] {"Same as phone", "Light", "Dark"},
                settings.theme.ordinal(), which -> {
                    settings.theme = Settings.Theme.values()[which];
                    changed.run();
                }));

        ScrollView scroll = new ScrollView(list.getContext());
        scroll.addView(list);
        builder.setView(scroll).setPositiveButton("Close", null).show();
    }

    private View heading(Context styled, String text) {
        TextView heading = new TextView(styled);
        heading.setText(text);
        heading.setTextSize(14);
        heading.setAccessibilityHeading(true);
        heading.setPadding(0, dp(16), 0, dp(4));
        return heading;
    }

    private View choices(Context styled, String[] names, int chosen, IntConsumer choose) {
        RadioGroup group = new RadioGroup(styled);
        for (int i = 0; i < names.length; i++) {
            RadioButton button = new RadioButton(styled);
            button.setId(i + 1); // zero would mean none
            button.setText(names[i]);
            button.setTextSize(16);
            button.setMinHeight(dp(44));
            group.addView(button, new RadioGroup.LayoutParams(
                    RadioGroup.LayoutParams.MATCH_PARENT, RadioGroup.LayoutParams.WRAP_CONTENT));
        }
        group.check(chosen + 1);
        group.setOnCheckedChangeListener((view, id) -> choose.accept(id - 1));
        return group;
    }

    private int dp(int size) {
        return Math.round(size * context.getResources().getDisplayMetrics().density);
    }
}
