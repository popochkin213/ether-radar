package com.ether.radar;

import com.ether.radar.ui.CameraFinderActivity;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertNotNull;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class CameraFinderActivityTest {

    @Test
    public void cameraFinderInflates() {
        ActivityController<CameraFinderActivity> controller =
                Robolectric.buildActivity(CameraFinderActivity.class).setup();
        CameraFinderActivity activity = controller.get();
        assertNotNull(activity.findViewById(R.id.tv_cam_air_count));
        assertNotNull(activity.findViewById(R.id.list_cam_air));
        assertNotNull(activity.findViewById(R.id.tv_cam_net_status));
        assertNotNull(activity.findViewById(R.id.btn_cam_scan));
        controller.pause().stop().destroy();
    }
}
