package app.glasses.voice;

import android.net.wifi.WpsInfo;
import android.net.wifi.p2p.WifiP2pConfig;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.Handler;
import java.util.Locale;
import java.util.function.Consumer;

/** 파일 전송 중 선택한 BLE 기기와 일치하는 피어만 연결한다. */
final class FilePeers implements AutoCloseable {
    private final WifiP2pManager manager;
    private final WifiP2pManager.Channel channel;
    private final Handler main;
    private final String suffix;
    private final Consumer<String> status;
    private final Runnable connected;
    private final Runnable poll = this::query;
    private String peer;
    private boolean closed, joined;
    private long nextSearch;

    FilePeers(WifiP2pManager manager, WifiP2pManager.Channel channel, Handler main,
              String address, Consumer<String> status, Runnable connected) {
        this.manager = manager;
        this.channel = channel;
        this.main = main;
        this.suffix = address.replace(":", "").toUpperCase(Locale.ROOT);
        this.status = status;
        this.connected = connected;
    }

    void start() { main.post(poll); }

    private void discover() {
        nextSearch = android.os.SystemClock.elapsedRealtime() + 8000;
        manager.discoverPeers(channel, new WifiP2pManager.ActionListener() {
            public void onSuccess() {}
            public void onFailure(int code) {
                if (closed) return;
                nextSearch = android.os.SystemClock.elapsedRealtime() + 1500;
                status.accept("파일 전송 피어 검색 실패 · " + code);
            }
        });
    }

    private void query() {
        if (closed || joined) return;
        try {
            if (peer == null && android.os.SystemClock.elapsedRealtime() >= nextSearch) discover();
            if (peer == null) manager.requestPeers(channel, list -> {
                if (closed || peer != null || suffix.isEmpty()) return;
                for (var d : list.getDeviceList()) {
                    if (d.deviceName == null || !d.deviceName.toUpperCase(Locale.ROOT).endsWith(suffix)) continue;
                    peer = d.deviceAddress;
                    WifiP2pConfig config = new WifiP2pConfig();
                    config.deviceAddress = peer;
                    config.groupOwnerIntent = 15;
                    config.wps.setup = WpsInfo.PBC;
                    try {
                        manager.connect(channel, config, new WifiP2pManager.ActionListener() {
                            public void onSuccess() {
                                if (!closed) status.accept("파일 전송 피어 연결 요청");
                            }
                            public void onFailure(int code) {
                                if (closed) return;
                                peer = null;
                                status.accept("파일 전송 피어 연결 실패 · " + code);
                            }
                        });
                    } catch (RuntimeException e) {
                        peer = null;
                        status.accept("파일 전송 피어 연결 오류 · " + e.getClass().getSimpleName());
                    }
                    return;
                }
            });
            else manager.requestGroupInfo(channel, group -> {
                if (closed || joined || group == null || peer == null) return;
                boolean match = group.isGroupOwner()
                    ? group.getClientList().stream().anyMatch(d -> peer.equalsIgnoreCase(d.deviceAddress))
                    : group.getOwner() != null && peer.equalsIgnoreCase(group.getOwner().deviceAddress);
                if (!match) return;
                joined = true;
                main.removeCallbacks(poll);
                status.accept("파일 전송 Wi-Fi Direct 연결됨");
                connected.run();
            });
            main.postDelayed(poll, 700);
        } catch (RuntimeException e) {
            status.accept("파일 전송 피어 조회 오류 · " + e.getClass().getSimpleName());
            main.postDelayed(poll, 1500);
        }
    }

    public void close() {
        closed = true;
        main.removeCallbacks(poll);
        try {
            if (joined) manager.removeGroup(channel, null);
            else if (peer != null) manager.cancelConnect(channel, null);
        } catch (RuntimeException ignored) {}
    }
}
