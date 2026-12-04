package com.ether.radar;

import androidx.fragment.app.Fragment;

import com.ether.radar.ui.BleFragment;
import com.ether.radar.ui.LogFragment;
import com.ether.radar.ui.NetFragment;
import com.ether.radar.ui.RadarFragment;
import com.ether.radar.ui.WifiFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;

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
public class MainActivityTest {

    @Test
    public void allTabsInflateWithoutCrash() {
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();
        activity.getSupportFragmentManager().executePendingTransactions();

        assertTrue(activity.getSupportFragmentManager()
                .findFragmentById(R.id.container) instanceof RadarFragment);
        assertNotNull(activity.findViewById(R.id.radar));

        activity.openNearby();
        activity.getSupportFragmentManager().executePendingTransactions();
        assertTrue(activity.getSupportFragmentManager()
                .findFragmentById(R.id.container) instanceof com.ether.radar.ui.NearbyFragment);
        assertNotNull(activity.findViewById(R.id.tv_nearby_phone_count));
        activity.getSupportFragmentManager().popBackStackImmediate();
        activity.getSupportFragmentManager().executePendingTransactions();

        BottomNavigationView nav = activity.findViewById(R.id.bottom_nav);
        nav.setSelectedItemId(R.id.nav_wifi);
        activity.getSupportFragmentManager().executePendingTransactions();
        assertTrue(activity.getSupportFragmentManager()
                .findFragmentById(R.id.container) instanceof WifiFragment);
        assertNotNull(activity.findViewById(R.id.tv_count));

        nav.setSelectedItemId(R.id.nav_ble);
        activity.getSupportFragmentManager().executePendingTransactions();
        assertTrue(activity.getSupportFragmentManager()
                .findFragmentById(R.id.container) instanceof BleFragment);
        assertNotNull(activity.findViewById(R.id.list_ble));

        nav.setSelectedItemId(R.id.nav_net);
        activity.getSupportFragmentManager().executePendingTransactions();
        assertTrue(activity.getSupportFragmentManager()
                .findFragmentById(R.id.container) instanceof NetFragment);
        assertNotNull(activity.findViewById(R.id.btn_lan_scan));

        nav.setSelectedItemId(R.id.nav_log);
        activity.getSupportFragmentManager().executePendingTransactions();
        assertTrue(activity.getSupportFragmentManager()
                .findFragmentById(R.id.container) instanceof LogFragment);
        assertNotNull(activity.findViewById(R.id.tv_duration));

        controller.pause().stop().destroy();
    }
}
