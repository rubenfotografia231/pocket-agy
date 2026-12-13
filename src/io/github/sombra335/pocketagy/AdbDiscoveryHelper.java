package io.github.sombra335.pocketagy;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;

/**
 * Discovers local Android Wireless Debugging mDNS ports (_adb-tls-pairing and _adb-tls-connect)
 * so users do not need to manually type ports when pairing in Split Screen or DeX.
 */
public class AdbDiscoveryHelper {

    public interface Listener {
        void onPairingPortFound(int port);
        void onConnectPortFound(int port);
    }

    private static final String TYPE_PAIRING = "_adb-tls-pairing._tcp.";
    private static final String TYPE_CONNECT = "_adb-tls-connect._tcp.";

    private final NsdManager nsdManager;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private NsdManager.DiscoveryListener pairingListener;
    private NsdManager.DiscoveryListener connectListener;
    private boolean started = false;

    public AdbDiscoveryHelper(Context ctx, Listener listener) {
        this.nsdManager = (NsdManager) ctx.getSystemService(Context.NSD_SERVICE);
        this.listener = listener;
    }

    public void start() {
        if (started || nsdManager == null) return;
        started = true;
        pairingListener = makeDiscoveryListener(true);
        connectListener = makeDiscoveryListener(false);
        try {
            nsdManager.discoverServices(TYPE_PAIRING, NsdManager.PROTOCOL_DNS_SD, pairingListener);
        } catch (Exception ignored) {}
        try {
            nsdManager.discoverServices(TYPE_CONNECT, NsdManager.PROTOCOL_DNS_SD, connectListener);
        } catch (Exception ignored) {}
    }

    public void stop() {
        if (!started || nsdManager == null) return;
        started = false;
        try {
            if (pairingListener != null) nsdManager.stopServiceDiscovery(pairingListener);
        } catch (Exception ignored) {}
        try {
            if (connectListener != null) nsdManager.stopServiceDiscovery(connectListener);
        } catch (Exception ignored) {}
        pairingListener = null;
        connectListener = null;
    }

    private NsdManager.DiscoveryListener makeDiscoveryListener(final boolean isPairing) {
        return new NsdManager.DiscoveryListener() {
            @Override
            public void onDiscoveryStarted(String regType) {}

            @Override
            public void onServiceFound(NsdServiceInfo serviceInfo) {
                try {
                    nsdManager.resolveService(serviceInfo, new NsdManager.ResolveListener() {
                        @Override
                        public void onResolveFailed(NsdServiceInfo info, int errorCode) {}

                        @Override
                        public void onServiceResolved(NsdServiceInfo info) {
                            int port = info.getPort();
                            if (port > 0 && listener != null) {
                                mainHandler.post(() -> {
                                    if (isPairing) listener.onPairingPortFound(port);
                                    else listener.onConnectPortFound(port);
                                });
                            }
                        }
                    });
                } catch (Exception ignored) {}
            }

            @Override
            public void onServiceLost(NsdServiceInfo serviceInfo) {}

            @Override
            public void onDiscoveryStopped(String serviceType) {}

            @Override
            public void onStartDiscoveryFailed(String serviceType, int errorCode) {}

            @Override
            public void onStopDiscoveryFailed(String serviceType, int errorCode) {}
        };
    }
}
