package com.ether.radar.core;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

/**
 * Сонар эфира: чем плотнее и сильнее сигналы вокруг, тем выше и чаще тон.
 * Звук синтезируется на лету — никаких аудиофайлов.
 */
public final class EtherSonar {

    public interface Feed {
        int count();

        int strongest();
    }

    private volatile boolean running;
    private Thread thread;

    public boolean isRunning() {
        return running;
    }

    public void start(Feed feed) {
        if (running) return;
        running = true;
        thread = new Thread(() -> {
            AudioTrack track = null;
            try {
                int sampleRate = 22050;
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                AudioFormat format = new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build();
                track = new AudioTrack.Builder()
                        .setAudioAttributes(attrs)
                        .setAudioFormat(format)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .setBufferSizeInBytes(sampleRate)
                        .build();
                track.setVolume(0.6f);
                track.play();
                while (running) {
                    int count = feed.count();
                    int strongest = feed.strongest();
                    int freq = 520 + Math.min(1100, count * 24)
                            + Math.max(0, strongest + 95) * 3;
                    short[] tone = tone(sampleRate, freq, 85);
                    track.write(tone, 0, tone.length);
                    long pause = Math.max(650, 1700 - count * 18L);
                    Thread.sleep(pause);
                }
            } catch (Exception ignored) {
                running = false;
            } finally {
                if (track != null) {
                    try {
                        track.stop();
                    } catch (Exception ignored) {
                    }
                    track.release();
                }
            }
        }, "ether-sonar");
        thread.setDaemon(true);
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) thread.interrupt();
        thread = null;
    }

    private static short[] tone(int sampleRate, int freq, int ms) {
        int n = sampleRate * ms / 1000;
        short[] buf = new short[n];
        int fade = Math.max(1, sampleRate / 100);
        for (int i = 0; i < n; i++) {
            double env = 1.0;
            if (i < fade) env = (double) i / fade;
            if (i > n - fade * 2) env = Math.max(0, (double) (n - i) / (fade * 2));
            double wave = Math.sin(2 * Math.PI * freq * i / (double) sampleRate);
            buf[i] = (short) (wave * env * 2600);
        }
        return buf;
    }
}
