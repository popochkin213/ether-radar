package com.ether.radar;

import android.app.Activity;
import android.graphics.Bitmap;

import com.ether.radar.ui.RadarView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RadarViewTest {

    @Test
    public void snapshotProducesPoster() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        RadarView view = new RadarView(activity);
        view.setBlips(Arrays.asList(
                new RadarView.Blip("AA:BB:CC:DD:EE:01", "ДОМ", -48, 0, false),
                new RadarView.Blip("AA:BB:CC:DD:EE:02", "Coffee", -72, 0, false),
                new RadarView.Blip("11:22:33:44:55:66", "ХВОСТ", -61, 1, true),
                new RadarView.Blip("LTE-1", "LTE", -90, 2, false)));

        Bitmap bitmap = view.snapshot("ТОЧКА 1", 12, 4, 2);
        assertNotNull(bitmap);
        assertEquals(1080, bitmap.getWidth());
        assertEquals(1350, bitmap.getHeight());
        assertTrue(bitmap.getByteCount() > 0);

        try {
            java.io.File dir = new java.io.File("build/preview");
            assertTrue(dir.exists() || dir.mkdirs());
            java.io.File out = new java.io.File(dir, "radar-poster.png");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos));
            fos.close();
            assertTrue(out.length() > 10000);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        bitmap.recycle();
    }
}
