package com.amr.vpn;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Statistics;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;
import com.wireguard.crypto.Key;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns the embedded WireGuard backend, traffic sampling and optional reconnect logic. */
public final class VpnEngine {
    private static volatile VpnEngine instance;

    private final Context appContext;
    private final GoBackend backend;
    private final SecureKeyStore keyStore;
    private final UsageStore usageStore;
    private final ConnectivityManager connectivityManager;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AppTunnel tunnel = new AppTunnel();
    private final AtomicBoolean reconnectQueued = new AtomicBoolean(false);

    private final Runnable autoReconnectRunnable = () -> {
        if (!reconnectQueued.compareAndSet(true, false)) return;
        worker.execute(this::tryAutoReconnect);
    };

    private final Runnable usageSampler = new Runnable() {
        @Override
        public void run() {
            worker.execute(VpnEngine.this::sampleUsageIfConnected);
            mainHandler.postDelayed(this, 5000L);
        }
    };

    private final ConnectivityManager.NetworkCallback networkCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
                    if (capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                        return;
                    }
                    scheduleAutoReconnect();
                }
            };

    private VpnEngine(Context context) {
        appContext = context.getApplicationContext();
        keyStore = new SecureKeyStore(appContext);
        usageStore = new UsageStore(appContext);
        backend = new GoBackend(appContext);
        connectivityManager = (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);

        GoBackend.setAlwaysOnCallback(() -> worker.execute(() -> {
            if (!keyStore.isServerPeerRegistered() || !keyStore.isAutoReconnectEnabled()) {
                return;
            }
            try {
                Config config = ServerConfig.build(keyStore.getClientPrivateKey());
                backend.setState(tunnel, Tunnel.State.UP, config);
                keyStore.markConnected();
            } catch (Exception ignored) {
                // Never log private configuration or key material.
            }
        }));

        registerNetworkCallback();
        mainHandler.postDelayed(usageSampler, 5000L);
    }

    public static VpnEngine get(Context context) {
        if (instance == null) {
            synchronized (VpnEngine.class) {
                if (instance == null) {
                    instance = new VpnEngine(context);
                }
            }
        }
        return instance;
    }

    private void registerNetworkCallback() {
        if (connectivityManager == null) return;
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback);
        } catch (RuntimeException ignored) {
            // The app can still use WireGuard's persistent keepalive if callback registration is unavailable.
        }
    }

    private void scheduleAutoReconnect() {
        if (!keyStore.shouldAutoReconnect()) return;
        reconnectQueued.set(true);
        mainHandler.removeCallbacks(autoReconnectRunnable);
        mainHandler.postDelayed(autoReconnectRunnable, 1800L);
    }

    private void tryAutoReconnect() {
        if (!keyStore.shouldAutoReconnect()) return;
        try {
            if (backend.getState(tunnel) == Tunnel.State.UP) return;
            Config config = ServerConfig.build(keyStore.getClientPrivateKey());
            backend.setState(tunnel, Tunnel.State.UP, config);
            keyStore.markConnected();
        } catch (Exception ignored) {
            // A later network availability event or Android Always-on start can retry.
        }
    }

    private void sampleUsageIfConnected() {
        try {
            if (backend.getState(tunnel) != Tunnel.State.UP) return;
            Statistics statistics = backend.getStatistics(tunnel);
            usageStore.record(statistics.totalRx(), statistics.totalTx());
        } catch (Exception ignored) {
            // Keep the last persisted monthly totals if the tunnel is temporarily unavailable.
        }
    }

    public SecureKeyStore.ClientIdentity getOrCreateIdentity() throws Exception {
        return keyStore.getOrCreateIdentity();
    }

    public String getClientPublicKey() {
        return keyStore.getClientPublicKey();
    }

    public boolean isServerPeerRegistered() {
        return keyStore.isServerPeerRegistered();
    }

    public void setServerPeerRegistered(boolean registered) {
        keyStore.setServerPeerRegistered(registered);
    }

    public boolean isAutoReconnectEnabled() {
        return keyStore.isAutoReconnectEnabled();
    }

    public void setAutoReconnectEnabled(boolean enabled) {
        keyStore.setAutoReconnectEnabled(enabled);
        if (enabled) scheduleAutoReconnect();
    }

    public boolean isConnected() {
        return backend.getState(tunnel) == Tunnel.State.UP;
    }

    public void getDashboardSnapshot(DashboardCallback callback) {
        worker.execute(() -> {
            boolean connected = false;
            long handshake = 0L;
            UsageStore.Snapshot usage;
            try {
                connected = backend.getState(tunnel) == Tunnel.State.UP;
                if (connected) {
                    Statistics statistics = backend.getStatistics(tunnel);
                    usage = usageStore.record(statistics.totalRx(), statistics.totalTx());
                    Statistics.PeerStats peer = statistics.peer(Key.fromBase64(ServerConfig.SERVER_PUBLIC_KEY));
                    if (peer != null) handshake = peer.latestHandshakeEpochMillis();
                } else {
                    usage = usageStore.snapshot();
                }
            } catch (Exception exception) {
                usage = usageStore.snapshot();
            }
            DashboardSnapshot snapshot = new DashboardSnapshot(
                    connected, handshake, usage, keyStore.isServerPeerRegistered(),
                    keyStore.isAutoReconnectEnabled());
            if (callback != null) {
                DashboardSnapshot result = snapshot;
                mainHandler.post(() -> callback.onSnapshot(result));
            }
        });
    }

    public void connect(ResultCallback callback) {
        worker.execute(() -> {
            try {
                if (!keyStore.isServerPeerRegistered()) {
                    throw new IllegalStateException("First register this phone's public key on the Mumbai server.");
                }
                Config config = ServerConfig.build(keyStore.getClientPrivateKey());
                backend.setState(tunnel, Tunnel.State.UP, config);
                keyStore.markConnected();
                postResult(callback, true, "VPN tunnel is active. Waiting for server traffic statistics…");
            } catch (Exception exception) {
                postResult(callback, false, safeMessage(exception));
            }
        });
    }

    public void disconnect(ResultCallback callback) {
        keyStore.markManualDisconnect();
        mainHandler.removeCallbacks(autoReconnectRunnable);
        reconnectQueued.set(false);
        worker.execute(() -> {
            try {
                backend.setState(tunnel, Tunnel.State.DOWN, null);
                postResult(callback, true, "Disconnected. Automatic reconnect is paused until you connect again.");
            } catch (Exception exception) {
                postResult(callback, false, safeMessage(exception));
            }
        });
    }

    private void postResult(ResultCallback callback, boolean success, String message) {
        if (callback != null) {
            mainHandler.post(() -> callback.onResult(success, message));
        }
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return "Connection failed. Check the VPN permission and server setup.";
        }
        return message;
    }

    public interface ResultCallback {
        void onResult(boolean success, String message);
    }

    public interface DashboardCallback {
        void onSnapshot(DashboardSnapshot snapshot);
    }

    public static final class DashboardSnapshot {
        public final boolean connected;
        public final long latestHandshakeEpochMillis;
        public final UsageStore.Snapshot usage;
        public final boolean paired;
        public final boolean autoReconnectEnabled;

        DashboardSnapshot(boolean connected, long latestHandshakeEpochMillis,
                          UsageStore.Snapshot usage, boolean paired, boolean autoReconnectEnabled) {
            this.connected = connected;
            this.latestHandshakeEpochMillis = latestHandshakeEpochMillis;
            this.usage = usage;
            this.paired = paired;
            this.autoReconnectEnabled = autoReconnectEnabled;
        }
    }

    private static final class AppTunnel implements Tunnel {
        @Override
        public String getName() {
            return "amr-vpn";
        }

        @Override
        public void onStateChange(State newState) {
            // Dashboard polling reads backend state and statistics.
        }
    }
}
