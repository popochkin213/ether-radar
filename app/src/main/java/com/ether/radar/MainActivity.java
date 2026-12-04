package com.ether.radar;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.ether.radar.core.EtherEngine;
import com.ether.radar.core.EtherService;
import com.ether.radar.core.Radios;
import com.ether.radar.ui.BleFragment;
import com.ether.radar.ui.LogFragment;
import com.ether.radar.ui.NearbyFragment;
import com.ether.radar.ui.NetFragment;
import com.ether.radar.ui.RadarFragment;
import com.ether.radar.ui.WifiFragment;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_TAB = "ether_tab";

    private EtherEngine engine;
    private BottomNavigationView bottomNav;
    private ActivityResultLauncher<String[]> permissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        View root = findViewById(R.id.root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });

        engine = EtherEngine.get(this);
        permissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                    if (hasCorePermissions(this)) {
                        engine.start();
                        if (hasAllPermissions(this)) {
                            toast("Эфир включён. Смотри, сколько вокруг сетей.");
                        } else {
                            toast("Wi-Fi работает. Bluetooth-разрешение не выдано.");
                        }
                    } else {
                        toast("Без точной геолокации телефон не отдаст Wi-Fi-сети.");
                    }
                });

        bottomNav = findViewById(R.id.bottom_nav);
        int surface = ContextCompat.getColor(this, R.color.surface);
        bottomNav.setBackgroundColor(surface);
        bottomNav.setBackgroundTintList(ColorStateList.valueOf(surface));
        bottomNav.setOnItemSelectedListener(item -> {
            show(item.getItemId());
            return true;
        });

        if (savedInstanceState == null) {
            int tab = getIntent().getIntExtra(EXTRA_TAB, R.id.nav_radar);
            bottomNav.setSelectedItemId(tab);
        }

        SharedPreferences prefs = getSharedPreferences("ether", MODE_PRIVATE);
        if (!prefs.getBoolean("intro_shown", false)) {
            prefs.edit().putBoolean("intro_shown", true).apply();
            new MaterialAlertDialogBuilder(this)
                    .setTitle("ЭФИР · радар невидимого мира")
                    .setMessage("Телефон видит десятки сетей, которых нет в глазах. Wi-Fi, "
                            + "Bluetooth, соты — ЭФИР превращает их в живой радар.\n\n"
                            + "Всё пассивно: без подключений, без атак, без отправки данных. "
                            + "Выйди на улицу и включи.")
                    .setPositiveButton("ВКЛЮЧИТЬ РАДАР", (d, w) -> requestScanPermissions())
                    .setNegativeButton("ПОЗЖЕ", null)
                    .show();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (hasCorePermissions(this)) engine.start();
    }

    @Override
    protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        int tab = intent.getIntExtra(EXTRA_TAB, 0);
        if (tab != 0) bottomNav.setSelectedItemId(tab);
    }

    @Override
    protected void onStop() {
        if (!EtherService.isRunning()) engine.stop();
        super.onStop();
    }

    public void selectTab(int itemId) {
        bottomNav.setSelectedItemId(itemId);
    }

    public void openNearby() {
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.container, new NearbyFragment())
                .addToBackStack("nearby")
                .commit();
    }

    public void requestScanPermissions() {
        String[] missing = missingPermissions(this);
        if (missing.length == 0) {
            engine.start();
            toast("Доступ уже есть");
            return;
        }
        permissionLauncher.launch(missing);
    }

    private void show(int itemId) {
        getSupportFragmentManager().popBackStackImmediate(null,
                FragmentManager.POP_BACK_STACK_INCLUSIVE);
        Fragment fragment;
        if (itemId == R.id.nav_wifi) {
            fragment = new WifiFragment();
        } else if (itemId == R.id.nav_ble) {
            fragment = new BleFragment();
        } else if (itemId == R.id.nav_net) {
            fragment = new NetFragment();
        } else if (itemId == R.id.nav_log) {
            fragment = new LogFragment();
        } else {
            fragment = new RadarFragment();
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.container, fragment)
                .commit();
    }

    /** Минимум для Wi-Fi и GPS: без этого радар не имеет смысла. */
    public static boolean hasCorePermissions(Context context) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && hasWifi(context)
                && ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return true;
    }

    /** Всё, включая Bluetooth. Если BT нет или не разрешён — радар всё равно живёт. */
    public static boolean hasAllPermissions(Context context) {
        if (!hasCorePermissions(context)) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && Radios.bluetoothSupported(context)) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN)
                    != PackageManager.PERMISSION_GRANTED) return false;
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT)
                    != PackageManager.PERMISSION_GRANTED) return false;
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE)
                    != PackageManager.PERMISSION_GRANTED) return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    public static String[] missingPermissions(Context context) {
        List<String> missing = new ArrayList<>();
        for (String p : requiredPermissions(context)) {
            if (ContextCompat.checkSelfPermission(context, p)
                    != PackageManager.PERMISSION_GRANTED) {
                missing.add(p);
            }
        }
        return missing.toArray(new String[0]);
    }

    public static String[] requiredPermissions(Context context) {
        List<String> list = new ArrayList<>();
        list.add(Manifest.permission.ACCESS_FINE_LOCATION);
        list.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS);
            if (hasWifi(context)) {
                list.add(Manifest.permission.NEARBY_WIFI_DEVICES);
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && Radios.bluetoothSupported(context)) {
            list.add(Manifest.permission.BLUETOOTH_SCAN);
            list.add(Manifest.permission.BLUETOOTH_CONNECT);
            list.add(Manifest.permission.BLUETOOTH_ADVERTISE);
        }
        return list.toArray(new String[0]);
    }

    private static boolean hasWifi(Context context) {
        return context.getPackageManager()
                .hasSystemFeature(PackageManager.FEATURE_WIFI);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }
}
