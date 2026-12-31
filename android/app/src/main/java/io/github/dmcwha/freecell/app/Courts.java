package io.github.dmcwha.freecell.app;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import io.github.dmcwha.freecell.Settings;
import java.util.Map;

/** Pictures of the jacks, queens and kings at one size, made by android/make_courts.py. */
final class Courts {
    private static final Map<Settings.Cards, int[]> PICTURES = Map.of(
            Settings.Cards.KENNARD, new int[] {
                R.drawable.kennard_jc, R.drawable.kennard_jd,
                R.drawable.kennard_jh, R.drawable.kennard_js,
                R.drawable.kennard_qc, R.drawable.kennard_qd,
                R.drawable.kennard_qh, R.drawable.kennard_qs,
                R.drawable.kennard_kc, R.drawable.kennard_kd,
                R.drawable.kennard_kh, R.drawable.kennard_ks,
            },
            Settings.Cards.FOMIN, new int[] {
                R.drawable.fomin_jc, R.drawable.fomin_jd,
                R.drawable.fomin_jh, R.drawable.fomin_js,
                R.drawable.fomin_qc, R.drawable.fomin_qd,
                R.drawable.fomin_qh, R.drawable.fomin_qs,
                R.drawable.fomin_kc, R.drawable.fomin_kd,
                R.drawable.fomin_kh, R.drawable.fomin_ks,
            });
    private static final int FIRST = 40; // the jack of clubs

    private final Bitmap[] pictures = new Bitmap[12];

    private Courts(Resources resources, int[] ids, float width, float height) {
        BitmapFactory.Options whole = new BitmapFactory.Options();
        whole.inScaled = false;
        for (int i = 0; i < ids.length; i++) {
            pictures[i] = fit(BitmapFactory.decodeResource(resources, ids[i], whole),
                    width, height);
        }
    }

    /** Pictures that fit in a given space, or null if these cards have none. */
    static Courts load(Resources resources, Settings.Cards cards, float width, float height) {
        int[] ids = PICTURES.get(cards);
        return ids == null ? null : new Courts(resources, ids, width, height);
    }

    Bitmap of(int card) {
        return pictures[card - FIRST];
    }

    /** Scales a picture down in steps, as shrinking it a lot at once loses fine lines. */
    private static Bitmap fit(Bitmap picture, float width, float height) {
        float scale = Math.min(width / picture.getWidth(), height / picture.getHeight());
        int wide = Math.max(1, Math.round(picture.getWidth() * scale));
        int high = Math.max(1, Math.round(picture.getHeight() * scale));
        Bitmap fitted = picture;
        while (fitted.getWidth() >= wide * 2 && fitted.getHeight() >= high * 2) {
            fitted = Bitmap.createScaledBitmap(
                    fitted, fitted.getWidth() / 2, fitted.getHeight() / 2, true);
        }
        return Bitmap.createScaledBitmap(fitted, wide, high, true);
    }
}
