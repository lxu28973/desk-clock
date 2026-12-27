package com.example.deskclock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = {26, 35})
public class MatrixDigitsTest {
    private final MatrixDigits face = new MatrixDigits();

    private Bitmap draw(int width, int height, String seconds, String period, boolean protect) {
        Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image) {
            @Override public void drawText(String text, float x, float y, Paint paint) {
                // A label measured in tiny matrix units can have overlapping characters.
                assertTrue(paint.getTextSize() > 12f);
                super.drawText(text, x, y, paint);
            }
        };
        face.draw(canvas, width, height, "10", "08", seconds, period, height > width, protect);
        return image;
    }

    @Test public void allDigitsRemainDistinctInThePickerAndSupportLocalNumerals() {
        Bitmap[] frames = new Bitmap[10];
        for (int i = 0; i < 10; i++) {
            frames[i] = draw(144, 90, "0" + i, "", false);
            assertTrue(frames[i].sameAs(draw(144, 90, "٠" + (char) ('٠' + i), "", false)));
            for (int j = 0; j < i; j++) assertFalse(frames[i].sameAs(frames[j]));
        }
    }

    @Test public void protectionSuppressesOnlySecondsAndKeepsThePeriodLegible() {
        for (int[] size : new int[][]{{740, 206}, {360, 580}}) {
            int w = size[0], h = size[1];
            Bitmap morning = draw(w, h, "38", "上午", false);
            assertFalse(morning.sameAs(draw(w, h, "38", "下午", false)));
            Bitmap protectedFace = draw(w, h, "", "AM", true);
            assertTrue(protectedFace.sameAs(draw(w, h, "39", "AM", true)));
            assertFalse(protectedFace.sameAs(draw(w, h, "", "PM", true)));
            assertTrue(morning.sameAs(draw(w, h, "38", "上午", false)));
        }
    }
}
