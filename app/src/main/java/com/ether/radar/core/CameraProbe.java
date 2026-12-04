package com.ether.radar.core;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Проверка отклика камеры в СВОЕЙ сети: типовые порты + RTSP OPTIONS.
 * Никаких паролей, эксплойтов и обращений к чужим адресам.
 */
public final class CameraProbe {

    public static final int[] PORTS = {554, 8554, 80, 8000, 8080, 2020, 37777, 34567, 9000};
    private static final int CONNECT_TIMEOUT_MS = 280;
    private static final int READ_TIMEOUT_MS = 500;

    public static final class Result {
        public final String host;
        public final List<Integer> ports;
        public final boolean rtsp;
        public final int rtspPort;

        Result(String host, List<Integer> ports, boolean rtsp, int rtspPort) {
            this.host = host;
            this.ports = Collections.unmodifiableList(ports);
            this.rtsp = rtsp;
            this.rtspPort = rtspPort;
        }

        public boolean cameraLikely() {
            return rtsp || ports.contains(554) || ports.contains(8554)
                    || ports.contains(37777) || ports.contains(34567);
        }

        public String state() {
            if (rtsp) {
                return "РАБОТАЕТ · RTSP ОТВЕЧАЕТ" + (rtspPort > 0 ? " · " + rtspPort : "");
            }
            if (ports.contains(554) || ports.contains(8554)) {
                return "RTSP-ПОРТ ОТКРЫТ · ОТВЕТА НЕТ";
            }
            if (!ports.isEmpty()) {
                return "ОТВЕЧАЕТ · " + portsText();
            }
            return "НЕ ОТВЕЧАЕТ";
        }

        public String portsText() {
            if (ports.isEmpty()) return "ПОРТЫ ЗАКРЫТЫ";
            StringBuilder sb = new StringBuilder("ПОРТЫ ");
            for (int i = 0; i < ports.size(); i++) {
                if (i > 0) sb.append(" · ");
                sb.append(ports.get(i));
            }
            return sb.toString();
        }
    }

    private CameraProbe() {
    }

    public static Result probe(String host) {
        List<Integer> open = new ArrayList<>();
        if (host == null || host.isEmpty()) {
            return new Result("", open, false, 0);
        }
        for (int port : PORTS) {
            if (connect(host, port)) open.add(port);
        }
        int rtspPort = 0;
        boolean rtsp = false;
        for (int port : open) {
            if (port == 554 || port == 8554) {
                if (rtspOptions(host, port)) {
                    rtsp = true;
                    rtspPort = port;
                    break;
                }
            }
        }
        return new Result(host, open, rtsp, rtspPort);
    }

    public static boolean connect(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Отправляет RTSP OPTIONS и ждёт любую строку "RTSP/1.0 ...".
     * Даже 401/403 означают, что RTSP-сервер жив.
     */
    public static boolean rtspOptions(String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(READ_TIMEOUT_MS);
            OutputStream out = socket.getOutputStream();
            String request = "OPTIONS rtsp://" + host + ":" + port + "/ RTSP/1.0\r\n"
                    + "CSeq: 1\r\n"
                    + "User-Agent: EtherRadar\r\n\r\n";
            out.write(request.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            String line = reader.readLine();
            return isRtspResponse(line);
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isRtspResponse(String line) {
        if (line == null) return false;
        return line.trim().toUpperCase(Locale.ROOT).startsWith("RTSP/1.0");
    }

    public static boolean cameraVendor(String vendor) {
        return CameraStatus.isCameraVendor(vendor);
    }
}
