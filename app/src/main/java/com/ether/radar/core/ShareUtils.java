package com.ether.radar.core;

import android.content.Intent;
import android.net.Uri;

import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import java.io.File;

/** Отправка файлов через системное «Поделиться». */
public final class ShareUtils {

    private ShareUtils() {
    }

    public static void shareFile(Fragment fragment, File file, String mime, String title) {
        if (fragment == null || file == null || !file.exists()) return;
        try {
            Uri uri = FileProvider.getUriForFile(fragment.requireContext(),
                    fragment.requireContext().getPackageName() + ".fileprovider", file);
            Intent send = new Intent(Intent.ACTION_SEND)
                    .setType(mime)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            fragment.startActivity(Intent.createChooser(send, title));
        } catch (Exception ignored) {
        }
    }

    public static void shareText(Fragment fragment, String text, String title) {
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text);
        fragment.startActivity(Intent.createChooser(send, title));
    }
}
