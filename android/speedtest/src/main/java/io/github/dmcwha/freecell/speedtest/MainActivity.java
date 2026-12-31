package io.github.dmcwha.freecell.speedtest;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Bundle;
import android.util.Log;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ScrollView;
import android.widget.TextView;
import io.github.dmcwha.freecell.SpeedTest;
import java.util.concurrent.CancellationException;

/** Times the solver as soon as it opens, and shows the results. */
public final class MainActivity extends Activity {
    private TextView text;
    private volatile boolean closed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        text = new TextView(this);
        text.setTextSize(18);
        text.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        int margin = Math.round(16 * getResources().getDisplayMetrics().density);
        scroll.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left + margin, bars.top + margin,
                    bars.right + margin, bars.bottom + margin);
            return WindowInsets.CONSUMED;
        });
        setContentView(scroll);
        show("Starting");
        new Thread(this::measure, "solver").start();
    }

    @Override
    protected void onDestroy() {
        closed = true;
        super.onDestroy();
    }

    private void measure() {
        int[] done = {0};
        try {
            String report = SpeedTest.run(SpeedTest.DEALS, count -> {
                done[0] = count;
                if (count % 50 == 0 || count >= 1000) {
                    show("Solved " + count + " of " + SpeedTest.DEALS.size());
                }
            }, () -> closed).toString();
            Log.i("FreeCellSpeed", report);
            show(report);
        } catch (CancellationException e) {
            // The app was closed.
        } catch (OutOfMemoryError e) {
            show("Ran out of memory on deal " + SpeedTest.DEALS.get(done[0]));
        }
    }

    private void show(String message) {
        runOnUiThread(() -> text.setText(message));
    }
}
