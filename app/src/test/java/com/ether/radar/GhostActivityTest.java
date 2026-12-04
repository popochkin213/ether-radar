package com.ether.radar;

import android.content.Intent;

import com.ether.radar.ui.GhostActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertNotNull;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class GhostActivityTest {

    @Test
    public void ghostScreenInflatesWithoutCamera() {
        Intent intent = new Intent(org.robolectric.RuntimeEnvironment.getApplication(),
                GhostActivity.class);
        intent.putExtra(GhostActivity.EXTRA_ID, "ble:AA:BB:CC:DD:EE:FF");

        ActivityController<GhostActivity> controller =
                Robolectric.buildActivity(GhostActivity.class, intent).setup();
        GhostActivity activity = controller.get();
        assertNotNull(activity.findViewById(R.id.ghost_view));
        assertNotNull(activity.findViewById(R.id.tv_ghost_selected));
        assertNotNull(activity.findViewById(R.id.tv_ghost_heading));
        assertNotNull(activity.findViewById(R.id.ghost_targets));
        controller.pause().stop().destroy();
    }
}
