package com.example.deskclock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = {28, 35})
public class OrbitDialTest {
    private final OrbitDial dial = new OrbitDial();
    private final Bitmap image = Bitmap.createBitmap(340, 340, Bitmap.Config.ARGB_8888);

    private void draw(int minutes, int seconds, boolean compact, boolean protect) {
        image.eraseColor(Color.TRANSPARENT);
        Canvas canvas = new Canvas(image);
        canvas.translate(170, 170);
        dial.draw(canvas, minutes, seconds, compact, protect);
    }

    private int pixel(int x, int y) {
        return image.getPixel(170 + x, 170 + y);
    }

    @Test public void threeDifferentRadiiRemainReadableAtMidnight() {
        for (boolean compact : new boolean[]{false, true}) {
            draw(0, 0, compact, false);
            assertTrue(Color.blue(pixel(-9, -76)) > 160);
            assertTrue(Color.blue(pixel(-5, -114)) > 165);
            assertTrue(Color.red(pixel(0, -151)) > 190);
            assertEquals(0, Color.alpha(pixel(0, -161)));
        }
    }

    @Test public void hidingSecondsClearsBothHandAndTrail() {
        draw(180, 30, false, false);
        assertTrue(Color.red(pixel(0, 151)) > 180);
        assertTrue(Color.red(pixel(75, 130)) > 65);
        draw(180, -1, false, false);
        assertTrue(Color.red(pixel(0, 151)) < 50);
        assertTrue(Color.red(pixel(75, 130)) < 50);
        assertTrue(Color.blue(pixel(76, 8)) > 150);
        assertTrue(Color.red(pixel(0, -114)) > 180);
        draw(180, -1, false, true);
        assertEquals(0, Color.alpha(pixel(0, 151)));
        assertEquals(0, Color.alpha(pixel(0, 114)));
    }
}
