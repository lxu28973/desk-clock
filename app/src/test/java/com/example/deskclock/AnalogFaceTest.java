package com.example.deskclock;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.Gravity;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = {28, 35})
public class AnalogFaceTest {
    private final AnalogFace dial = new AnalogFace(RuntimeEnvironment.getApplication());

    private Bitmap draw(int width, int height) {
        dial.layout(0, 0, width, height);
        Bitmap image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        dial.draw(new Canvas(image));
        return image;
    }

    @Test public void dialStaysCenteredAndRoundInBothOrientations() {
        dial.show(15, 0, 0, false);
        for (int width : new int[]{320, 640}) {
            int height = 960 - width;
            Bitmap image = draw(width, height);
            int x = width / 2;
            int y = height / 2;
            assertEquals(0, Color.alpha(image.getPixel(x + 158, y)));
            assertEquals(0, Color.alpha(image.getPixel(x, y - 158)));
            assertEquals(255, Color.alpha(image.getPixel(x + 150, y)));
            assertEquals(255, Color.alpha(image.getPixel(x, y - 150)));
            assertTrue(Color.red(image.getPixel(x + 134, y)) > 180);
            assertTrue(Color.red(image.getPixel(x - 134, y)) > 180);
            // At 3:00 the long hand points up and the short hand to the right.
            assertTrue(Color.red(image.getPixel(x, y - 82)) > 120);
            assertTrue(Color.red(image.getPixel(x + 48, y)) > 120);
            assertTrue(Color.red(image.getPixel(x - 48, y)) < 60);
        }
    }

    @Test public void lunarHandsAreDrawnAtDialScaleAndStayInsideTheRim() {
        var star = new StarDial();
        var image = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888);
        class HandCanvas extends Canvas {
            int fullLengthPaths;

            HandCanvas() {
                super(image);
                translate(180, 180);
            }

            @Override public void drawPath(Path path, Paint paint) {
                // Android 8 hardware rendering can cache a path at its unscaled size.
                if (paint.getColor() == 0xffedf5fa || paint.getColor() == 0xffb8ccde) {
                    // The straight edges give exact vertices as (fraction, x, y) triples.
                    float[] vertices = path.approximate(.25f);
                    float top = Float.POSITIVE_INFINITY, bottom = Float.NEGATIVE_INFINITY;
                    for (int i = 2; i < vertices.length; i += 3) {
                        top = Math.min(top, vertices[i]);
                        bottom = Math.max(bottom, vertices[i]);
                    }
                    assertTrue(bottom - top >= 88);
                    fullLengthPaths++;
                }
                super.drawPath(path, paint);
            }
        }
        for (boolean compact : new boolean[]{false, true}) {
            image.eraseColor(Color.TRANSPARENT);
            var canvas = new HandCanvas();
            star.draw(canvas, 9 * 60 + 45, -1, compact, false);
            assertEquals(2, canvas.fullLengthPaths);
            assertTrue(Color.red(image.getPixel(60, 180)) > 185);
            assertTrue(Color.red(image.getPixel(118, 154)) > 120);
            assertEquals(0, Color.alpha(image.getPixel(20, 180)));
            assertTrue(Color.red(image.getPixel(172, 150)) < 100);
        }
    }

    @Test public void secondsTrackLightsTheCurrentTickAndResetsAtTheMinute() {
        SecondsView view = new SecondsView(RuntimeEnvironment.getApplication(), null);
        view.setLayoutParams(new android.view.ViewGroup.LayoutParams(320, 320));
        view.setGravity(Gravity.CENTER);
        int size = View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY);
        Bitmap image = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        for (int second : new int[]{14, 15, 30, 45, 59, 0}) {
            view.show(second, String.valueOf(second), "");
            view.measure(size, size);
            view.layout(0, 0, 320, 320);
            image.eraseColor(Color.BLACK);
            view.draw(canvas);
            assertTrue(Color.red(image.getPixel(160, 35)) > 150);
            if (second % 15 == 0) {
                // The tip is lit but its glow has faded before reaching a view edge.
                double radians = Math.toRadians(second * 6);
                for (int distance : new int[]{141, 159}) {
                    int x = 160 + (int)Math.round(Math.sin(radians) * distance);
                    int y = 160 - (int)Math.round(Math.cos(radians) * distance);
                    int value = Color.red(image.getPixel(x, y));
                    assertTrue("marker at second " + second, distance == 141 ? value > 200 : value < 20);
                }
            }
            assertEquals(second >= 15, Color.red(image.getPixel(284, 160)) > 150);
            assertEquals(second == 59, Color.red(image.getPixel(146, 30)) > 150);
        }
    }

    @Test public void secondsOnlyAffectDialWhenEnabled() {
        dial.show(0, 0, 0, false);
        Bitmap midnight = draw(320, 320);
        dial.show(12, 0, 45, false);
        assertTrue(midnight.sameAs(draw(320, 320)));
        dial.show(12, 0, 45, true);
        assertTrue(Color.red(draw(320, 320).getPixel(100, 160)) > 120);
        dial.show(12, 0, 45, false);
        assertTrue(midnight.sameAs(draw(320, 320)));
    }

    @Test @Config(qualifiers = "xhdpi")
    public void compactPreviewKeepsHandsAndRestoresFullDialWhenEnlarged() {
        dial.show(3, 0, 0, false);
        Bitmap full = draw(640, 640);
        Bitmap preview = draw(224, 104); // 52 dp high in the face picker.
        assertEquals(0, Color.alpha(preview.getPixel(58, 52)));
        assertTrue(Color.red(preview.getPixel(112, 35)) > 120);
        assertTrue(Color.red(preview.getPixel(127, 52)) > 120);
        assertTrue(full.sameAs(draw(640, 640)));
    }
}
