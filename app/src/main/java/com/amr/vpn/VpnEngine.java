package com.amr.vpn;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.wireguard.android.backend.GoBackend;
import com.wireguard.android.backend.Tunnel;
import com.wireguard.config.Config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Owns the embedded WireGuard backend for the lifetime of the app process. */
public final class VpnEngine {
    private static volatile VpnEngine instance;

    private final GoBackend backend;
    private final SecureKeyStore keyStore;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AppTunnel tunnel = new AppTunnel();

    private VpnEngine(Context context) {
        Context appContext = context.getApplicationContext();
        keyStore = new SecureKeyStore(appContext);
        backend = new GoBackend(appContext);

        GoBackend.setAlwaysOnCallback(() -> worker.execute(() -> {
            if (!keyStore.isServerPeerRegistered()) {
                return;
            }
            try {
                Config config = ServerConfig.build(keyStore.getClientPrivateKey());
                backend.setState(tunnel, Tunnel.State.UP, config);
            } catch (Exception ignored) {
                // Do not log private configuration or key material.
            }
        }));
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

    public boolean isConnected() {
        return backend.getState(tunnel) == Tunnel.State.UP;
    }

    public void connect(ResultCallback callback) {
        worker.execute(() -> {
            try {
                if (!keyStore.isServerPeerRegistered()) {
                    throw new IllegalStateException("First register this phone's public key on the Mumbai server.");
                }
                Config config = ServerConfig.build(keyStore.getClientPrivateKey());
                backend.setState(tunnel, Tunnel.State.UP, config);
                postResult(callback, true, "VPN tunnel started. Checking server handshake…");
            } catch (Exception exception) {
                postResult(callback, false, safeMessage(exception));
            }
        });
    }

    public void disconnect(ResultCallback callback) {
        worker.execute(() -> {
            try {
                backend.setState(tunnel, Tunnel.State.DOWN, null);
                postResult(callback, true, "Disconnected.");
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

    private static final class AppTunnel implements Tunnel {
        @Override
        public String getName() {
            return "amr-vpn";
        }

        @Override
        public void onStateChange(State newState) {
            // The backend owns the live state; the Activity refreshes it when resumed.
        }
    }
}
