package io.github.dmcwha.freecell.app;

import android.app.Activity;
import android.os.Bundle;

public final class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setNavigationBarContrastEnforced(false); // the table shows behind it
        setContentView(new TableView(this));
    }
}
