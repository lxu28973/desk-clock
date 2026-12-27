package com.example.deskclock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = {26, 35})
public class PearlDigitsTest {
    private final PearlDigits face = new PearlDigits(RuntimeEnvironment.getApplication().getResources());

    private Bitmap render(int width, int height, String hours, String seconds, String period, boolean saving) {
        int margin = 12;
        Bitmap image = Bitmap.createBitmap(width + 2 * margin, height + 2 * margin, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.translate(margin, margin);
        face.draw(canvas, width, height, hours, "54", seconds, period, height > width, saving);

        // The tabular 5 has the highest ascender and the 4 the widest right extent.
        // The shadow can extend past the face; the actual ink must not.
        int[] row = new int[image.getWidth()];
        int visible = 0;
        for (int y = 0; y < image.getHeight(); y++) {
            image.getPixels(row, 0, row.length, 0, y, row.length, 1);
            for (int x = 0; x < row.length; x++) {
                if (Color.red(row[x]) < 120 || Color.alpha(row[x]) < 100) continue;
                assertTrue(x >= margin && x < width + margin && y >= margin && y < height + margin);
                visible++;
            }
        }
        assertTrue(visible > width * height / 40);
        return image;
    }

    @Test public void secondsChangeOnlyTheCentreAndResizingRestoresTheFace() {
        for (int[] size : new int[][]{{720, 208}, {324, 548}}) {
            int w = size[0], h = size[1];
            Bitmap before = render(w, h, "20", "08", "", false);
            Bitmap after = render(w, h, "20", "09", "", false);
            assertFalse(before.sameAs(after));
            assertTrue(before.sameAs(render(w, h, "٢٠", "٠٨", "", false)));
            assertTrue(Bitmap.createBitmap(before, 12, 12, w / 3, h / 3)
                    .sameAs(Bitmap.createBitmap(after, 12, 12, w / 3, h / 3)));
            render(124, 82, "10", "36", "", false);
            Bitmap dim = render(w, h, "8", "", "下午", true);
            assertTrue(dim.sameAs(render(w, h, "8", "29", "下午", true)));
            Bitmap am = render(w, h, "8", "18", "AM", false);
            assertFalse(am.sameAs(render(w, h, "8", "18", "PM", false)));
            assertTrue(before.sameAs(render(w, h, "20", "08", "", false)));
        }
    }
}
