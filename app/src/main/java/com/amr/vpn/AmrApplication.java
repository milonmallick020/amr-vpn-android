package com.amr.vpn;

import android.app.Application;

/** Initializes the embedded WireGuard backend early, including for Android Always-on starts. */
public final class AmrApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        VpnEngine.get(this);
    }
}
