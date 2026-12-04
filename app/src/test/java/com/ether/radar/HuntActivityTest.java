package com.ether.radar;

import android.content.Intent;

import com.ether.radar.ui.HuntActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class HuntActivityTest {

    @Test
    public void huntScreenInflates() {
        Intent intent = new Intent(org.robolectric.RuntimeEnvironment.getApplication(),
                HuntActivity.class);
        intent.putExtra(HuntActivity.EXTRA_ADDRESS, "AA:BB:CC:DD:EE:FF");
        intent.putExtra(HuntActivity.EXTRA_NAME, "AirTag");
        intent.putExtra(HuntActivity.EXTRA_TYPE, "TRACKER");
        intent.putExtra(HuntActivity.EXTRA_RISK, 90);
        intent.putExtra(HuntActivity.EXTRA_REASON, "тестовая цель");

        ActivityController<HuntActivity> controller =
                Robolectric.buildActivity(HuntActivity.class, intent).setup();
        HuntActivity activity = controller.get();
        assertNotNull(activity.findViewById(R.id.tv_hunt_risk));
        assertNotNull(activity.findViewById(R.id.hunt_map));
        assertNotNull(activity.findViewById(R.id.tv_hunt_info));
        controller.pause().stop().destroy();
    }
}
