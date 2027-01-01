package com.amr.vpn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int REQUEST_VPN_PERMISSION = 4107;

    private VpnEngine engine;
    private TextView statusText;
    private TextView pairingText;
    private TextView publicKeyText;
    private Button connectButton;
    private Button disconnectButton;
    private Button registerButton;
    private String publicKey;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        engine = VpnEngine.get(this);

        try {
            SecureKeyStore.ClientIdentity identity = engine.getOrCreateIdentity();
            publicKey = identity.publicKey;
        } catch (Exception exception) {
            publicKey = "Device key could not be created. Reopen the app or check Android Keystore.";
        }

        setContentView(createContent());
        refreshStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private View createContent() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Color.rgb(11, 18, 32));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(28));
        scrollView.addView(root);

        TextView brand = text("AMR VPN", 30, Color.WHITE, true);
        root.addView(brand);
        TextView subtitle = text("Secure connection • Mumbai, India", 14, Color.rgb(163, 180, 204), false);
        LinearLayout.LayoutParams subtitleParams = params(-1, -2);
        subtitleParams.topMargin = dp(5);
        root.addView(subtitle, subtitleParams);

        LinearLayout statusCard = card();
        LinearLayout.LayoutParams cardParams = params(-1, -2);
        cardParams.topMargin = dp(24);
        root.addView(statusCard, cardParams);
        statusText = text("Checking connection…", 19, Color.WHITE, true);
        statusCard.addView(statusText);
        TextView serverLine = text("SERVER   " + ServerConfig.SERVER_NAME, 13, Color.rgb(163, 180, 204), true);
        LinearLayout.LayoutParams serverParams = params(-1, -2);
        serverParams.topMargin = dp(12);
        statusCard.addView(serverLine, serverParams);
        TextView endpointLine = text(ServerConfig.SERVER_ENDPOINT, 13, Color.rgb(163, 180, 204), false);
        statusCard.addView(endpointLine);

        LinearLayout pairingCard = card();
        LinearLayout.LayoutParams pairingParams = params(-1, -2);
        pairingParams.topMargin = dp(16);
        root.addView(pairingCard, pairingParams);
        TextView pairingTitle = text("ONE-TIME DEVICE PAIRING", 12, Color.rgb(66, 214, 164), true);
        pairingCard.addView(pairingTitle);
        pairingText = text("This phone creates its own private key. Register the public key on your server once.",
                14, Color.rgb(214, 224, 239), false);
        LinearLayout.LayoutParams pairTextParams = params(-1, -2);
        pairTextParams.topMargin = dp(9);
        pairingCard.addView(pairingText, pairTextParams);
        publicKeyText = text(publicKey == null ? "" : publicKey, 12, Color.rgb(190, 204, 224), false);
        publicKeyText.setTextIsSelectable(true);
        publicKeyText.setPadding(dp(10), dp(10), dp(10), dp(10));
        publicKeyText.setBackground(roundRect(Color.rgb(20, 31, 50), dp(9)));
        LinearLayout.LayoutParams keyParams = params(-1, -2);
        keyParams.topMargin = dp(12);
        pairingCard.addView(publicKeyText, keyParams);

        Button copyButton = button("COPY DEVICE PUBLIC KEY");
        LinearLayout.LayoutParams copyParams = params(-1, -2);
        copyParams.topMargin = dp(10);
        pairingCard.addView(copyButton, copyParams);
        copyButton.setOnClickListener(v -> copyPublicKey());

        Button copyCommandButton = button("COPY ONE-TIME SERVER PAIRING COMMAND");
        LinearLayout.LayoutParams commandParams = params(-1, -2);
        commandParams.topMargin = dp(8);
        pairingCard.addView(copyCommandButton, commandParams);
        copyCommandButton.setOnClickListener(v -> copyServerPairingCommand());

        registerButton = button("SERVER KEY ADDED — CONTINUE");
        LinearLayout.LayoutParams registerParams = params(-1, -2);
        registerParams.topMargin = dp(9);
        pairingCard.addView(registerButton, registerParams);
        registerButton.setOnClickListener(v -> confirmServerRegistration());

        connectButton = button("CONNECT");
        LinearLayout.LayoutParams connectParams = params(-1, -2);
        connectParams.topMargin = dp(24);
        root.addView(connectButton, connectParams);
        connectButton.setOnClickListener(v -> requestVpnPermissionAndConnect());

        disconnectButton = button("DISCONNECT");
        LinearLayout.LayoutParams disconnectParams = params(-1, -2);
        disconnectParams.topMargin = dp(10);
        root.addView(disconnectButton, disconnectParams);
        disconnectButton.setOnClickListener(v -> engine.disconnect((success, message) -> {
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            refreshStatus();
        }));

        Button alwaysOnButton = button("ANDROID ALWAYS-ON VPN SETTINGS");
        LinearLayout.LayoutParams alwaysParams = params(-1, -2);
        alwaysParams.topMargin = dp(10);
        root.addView(alwaysOnButton, alwaysParams);
        alwaysOnButton.setOnClickListener(v -> openAlwaysOnSettings());

        TextView note = text(
                "The first connection requires Android's VPN approval. Android will display its VPN indicator. "
                        + "After pairing, server details are already built into this app.",
                12, Color.rgb(139, 156, 181), false);
        LinearLayout.LayoutParams noteParams = params(-1, -2);
        noteParams.topMargin = dp(20);
        root.addView(note, noteParams);

        return scrollView;
    }

    private void copyPublicKey() {
        if (publicKey == null || publicKey.trim().isEmpty() || publicKey.startsWith("Device key")) {
            Toast.makeText(this, "Device key is not ready.", Toast.LENGTH_LONG).show();
            return;
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("AMR VPN device public key", publicKey));
        Toast.makeText(this, "Public key copied. This is not the private key.", Toast.LENGTH_LONG).show();
    }

    private void copyServerPairingCommand() {
        if (publicKey == null || publicKey.trim().isEmpty() || publicKey.startsWith("Device key")) {
            Toast.makeText(this, "Device key is not ready.", Toast.LENGTH_LONG).show();
            return;
        }
        String command = "sudo wg set wg0 peer '" + publicKey
                + "' allowed-ips 10.66.66.2/32 persistent-keepalive 25 && sudo wg-quick save wg0";
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("AMR VPN one-time server pairing command", command));
        Toast.makeText(this, "One-time command copied. Paste it in the existing SSH terminal.", Toast.LENGTH_LONG).show();
    }

    private void confirmServerRegistration() {
        new AlertDialog.Builder(this)
                .setTitle("Confirm one-time pairing")
                .setMessage("Only continue after this phone's public key has been added to the Mumbai WireGuard server.")
                .setNegativeButton("Not yet", null)
                .setPositiveButton("Server is ready", (dialog, which) -> {
                    engine.setServerPeerRegistered(true);
                    refreshStatus();
                })
                .show();
    }

    private void requestVpnPermissionAndConnect() {
        if (!engine.isServerPeerRegistered()) {
            Toast.makeText(this, "First complete the one-time server pairing.", Toast.LENGTH_LONG).show();
            return;
        }
        Intent prepareIntent = VpnService.prepare(this);
        if (prepareIntent != null) {
            startActivityForResult(prepareIntent, REQUEST_VPN_PERMISSION);
        } else {
            connectNow();
        }
    }

    @Override
    @Deprecated
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_VPN_PERMISSION) {
            if (resultCode == RESULT_OK) {
                connectNow();
            } else {
                Toast.makeText(this, "VPN permission was not granted.", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void connectNow() {
        statusText.setText("Connecting to Mumbai…");
        connectButton.setEnabled(false);
        engine.connect((success, message) -> {
            statusText.setText(success ? "Tunnel started" : "Connection error");
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            refreshStatus();
        });
    }

    private void openAlwaysOnSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
        } catch (Exception exception) {
            Toast.makeText(this, "Open Android Settings → Network & Internet → VPN.", Toast.LENGTH_LONG).show();
        }
    }

    private void refreshStatus() {
        if (statusText == null) return;
        boolean paired = engine.isServerPeerRegistered();
        boolean connected = engine.isConnected();
        if (connected) {
            statusText.setText("VPN tunnel active • Mumbai route");
        } else if (paired) {
            statusText.setText("Ready to connect");
        } else {
            statusText.setText("One-time pairing required");
        }
        pairingText.setText(paired
                ? "This phone is marked as paired. Its private key stays encrypted on this device."
                : "Copy the public key below and add it to your Mumbai server once. The private key stays on this phone.");
        registerButton.setVisibility(paired ? View.GONE : View.VISIBLE);
        connectButton.setEnabled(paired && !connected);
        disconnectButton.setEnabled(connected);
    }

    private TextView text(String value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private LinearLayout card() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(16), dp(16), dp(16));
        layout.setBackground(roundRect(Color.rgb(18, 29, 47), dp(16)));
        return layout;
    }

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(Color.rgb(9, 20, 31));
        button.setBackground(roundRect(Color.rgb(66, 214, 164), dp(12)));
        return button;
    }

    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private LinearLayout.LayoutParams params(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
