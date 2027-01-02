package com.amr.vpn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.DecimalFormat;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int REQUEST_VPN_PERMISSION = 4107;
    private static final long DASHBOARD_REFRESH_MS = 3000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private VpnEngine engine;
    private TextView statusText;
    private TextView statusDetailText;
    private TextView handshakeText;
    private TextView monthText;
    private TextView totalUsageText;
    private TextView downloadText;
    private TextView uploadText;
    private TextView billingText;
    private TextView billingNoteText;
    private TextView pairingText;
    private TextView publicKeyText;
    private Button actionButton;
    private Button registerButton;
    private LinearLayout pairingCard;
    private Switch autoReconnectSwitch;
    private String publicKey;
    private boolean renderingControls;
    private boolean actionInProgress;
    private String pendingActionText = "CONNECTING…";

    private final Runnable refreshRunnable = new Runnable() {
        @Override
        public void run() {
            refreshDashboard();
            handler.postDelayed(this, DASHBOARD_REFRESH_MS);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        engine = VpnEngine.get(this);
        try {
            SecureKeyStore.ClientIdentity identity = engine.getOrCreateIdentity();
            publicKey = identity.publicKey;
        } catch (Exception exception) {
            publicKey = "Device key could not be opened. Do not clear app data; contact support before reinstalling.";
        }
        setContentView(createContent());
        refreshDashboard();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(refreshRunnable);
        handler.post(refreshRunnable);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refreshRunnable);
        super.onPause();
    }

    private View createContent() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(Color.rgb(8, 14, 27));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(26), dp(20), dp(30));
        scrollView.addView(root);

        TextView brand = text("AMR VPN", 30, Color.WHITE, true);
        root.addView(brand);
        TextView subtitle = text("PRIVATE CONNECTION  •  MUMBAI, INDIA", 11,
                Color.rgb(131, 153, 184), true);
        LinearLayout.LayoutParams subtitleParams = params(-1, -2);
        subtitleParams.topMargin = dp(5);
        root.addView(subtitle, subtitleParams);

        LinearLayout statusCard = card();
        addTopMargin(root, statusCard, 22);
        statusText = text("CHECKING CONNECTION…", 20, Color.WHITE, true);
        statusCard.addView(statusText);
        statusDetailText = text("Reading the WireGuard tunnel state", 13,
                Color.rgb(160, 179, 207), false);
        addTopMargin(statusCard, statusDetailText, 8);
        TextView serverName = text(ServerConfig.SERVER_NAME, 15, Color.WHITE, true);
        addTopMargin(statusCard, serverName, 18);
        TextView endpoint = text(ServerConfig.SERVER_ENDPOINT + "  •  UDP", 12,
                Color.rgb(160, 179, 207), false);
        addTopMargin(statusCard, endpoint, 4);

        actionButton = button("CONNECT");
        addTopMargin(root, actionButton, 14);
        actionButton.setOnClickListener(v -> toggleConnection());

        LinearLayout dataCard = card();
        addTopMargin(root, dataCard, 18);
        dataCard.addView(text("MONTHLY DATA USAGE", 12, Color.rgb(66, 214, 164), true));
        monthText = text("THIS MONTH", 11, Color.rgb(141, 160, 190), true);
        addTopMargin(dataCard, monthText, 8);
        totalUsageText = text("0 B", 29, Color.WHITE, true);
        addTopMargin(dataCard, totalUsageText, 3);
        dataCard.addView(text("Download received by this phone + upload sent through the tunnel",
                11, Color.rgb(141, 160, 190), false));
        LinearLayout trafficRows = new LinearLayout(this);
        trafficRows.setOrientation(LinearLayout.HORIZONTAL);
        addTopMargin(dataCard, trafficRows, 16);
        LinearLayout downloadColumn = smallMetric("DOWNLOAD", "0 B");
        LinearLayout uploadColumn = smallMetric("UPLOAD", "0 B");
        trafficRows.addView(downloadColumn, new LinearLayout.LayoutParams(0, -2, 1f));
        trafficRows.addView(uploadColumn, new LinearLayout.LayoutParams(0, -2, 1f));
        downloadText = (TextView) downloadColumn.getChildAt(1);
        uploadText = (TextView) uploadColumn.getChildAt(1);

        LinearLayout billingCard = card();
        addTopMargin(root, billingCard, 14);
        billingCard.addView(text("GOOGLE CLOUD COST ESTIMATE", 12, Color.rgb(66, 214, 164), true));
        billingText = text("$0.00 USD", 25, Color.WHITE, true);
        addTopMargin(billingCard, billingText, 9);
        billingNoteText = text(
                "Indicative Premium-Tier UAE/Middle East egress estimate only. Assumes all billed egress is to the Middle East excluding Saudi Arabia, the shared first 1 GiB/account allowance is unused, then $0.15/GiB. Actual billing varies by destination and account usage; VM, disk, IP, tax and protocol overhead are excluded.",
                11, Color.rgb(150, 169, 197), false);
        addTopMargin(billingCard, billingNoteText, 7);
        Button billingButton = secondaryButton("OPEN GOOGLE CLOUD BILLING");
        addTopMargin(billingCard, billingButton, 11);
        billingButton.setOnClickListener(v -> openCloudBilling());

        LinearLayout serverCard = card();
        addTopMargin(root, serverCard, 14);
        serverCard.addView(text("SERVER STATUS", 12, Color.rgb(66, 214, 164), true));
        handshakeText = text("Last handshake: not available yet", 13,
                Color.rgb(214, 224, 239), false);
        addTopMargin(serverCard, handshakeText, 9);
        TextView serverData = text("Tunnel IP  10.66.66.2     •     Server  34.14.198.118",
                11, Color.rgb(150, 169, 197), false);
        addTopMargin(serverCard, serverData, 6);

        LinearLayout autoCard = card();
        addTopMargin(root, autoCard, 14);
        LinearLayout autoHeader = new LinearLayout(this);
        autoHeader.setOrientation(LinearLayout.HORIZONTAL);
        autoHeader.setGravity(android.view.Gravity.CENTER_VERTICAL);
        autoHeader.addView(text("AUTO RECONNECT", 12, Color.rgb(66, 214, 164), true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        autoReconnectSwitch = new Switch(this);
        autoReconnectSwitch.setText("ON");
        autoReconnectSwitch.setTextColor(Color.WHITE);
        autoHeader.addView(autoReconnectSwitch);
        autoCard.addView(autoHeader);
        TextView autoNote = text(
                "Retries the tunnel when a network becomes available again. For recovery after a phone reboot, also enable Android Always-on VPN below.",
                11, Color.rgb(150, 169, 197), false);
        addTopMargin(autoCard, autoNote, 6);
        autoReconnectSwitch.setChecked(engine.isAutoReconnectEnabled());
        autoReconnectSwitch.setOnCheckedChangeListener((buttonView, checked) -> {
            if (renderingControls) return;
            engine.setAutoReconnectEnabled(checked);
            Toast.makeText(this, checked ? "Automatic reconnect enabled" : "Automatic reconnect paused",
                    Toast.LENGTH_SHORT).show();
        });

        Button alwaysOnButton = secondaryButton("ANDROID ALWAYS-ON VPN SETTINGS");
        addTopMargin(root, alwaysOnButton, 12);
        alwaysOnButton.setOnClickListener(v -> openAlwaysOnSettings());

        pairingCard = card();
        addTopMargin(root, pairingCard, 18);
        pairingCard.addView(text("ONE-TIME DEVICE PAIRING", 12, Color.rgb(255, 195, 90), true));
        pairingText = text("This phone creates its own key. Register only its public key on your Mumbai server once.",
                13, Color.rgb(214, 224, 239), false);
        addTopMargin(pairingCard, pairingText, 8);
        publicKeyText = text(publicKey == null ? "" : publicKey, 11,
                Color.rgb(190, 204, 224), false);
        publicKeyText.setTextIsSelectable(true);
        publicKeyText.setPadding(dp(10), dp(10), dp(10), dp(10));
        publicKeyText.setBackground(roundRect(Color.rgb(20, 31, 50), dp(9)));
        addTopMargin(pairingCard, publicKeyText, 10);

        Button copyButton = secondaryButton("COPY DEVICE PUBLIC KEY");
        addTopMargin(pairingCard, copyButton, 8);
        copyButton.setOnClickListener(v -> copyPublicKey());

        Button copyCommandButton = secondaryButton("COPY ONE-TIME SERVER PAIRING COMMAND");
        addTopMargin(pairingCard, copyCommandButton, 7);
        copyCommandButton.setOnClickListener(v -> copyServerPairingCommand());

        registerButton = button("SERVER KEY ADDED — CONTINUE");
        addTopMargin(pairingCard, registerButton, 8);
        registerButton.setOnClickListener(v -> confirmServerRegistration());

        TextView footer = text(
                "Monthly counters are stored on this device and preserved by an in-place app update. The cost figure is an estimate, not a live Google Cloud invoice. Android's VPN indicator remains visible.",
                10, Color.rgb(116, 135, 164), false);
        addTopMargin(root, footer, 18);

        return scrollView;
    }

    private LinearLayout smallMetric(String label, String value) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.addView(text(label, 10, Color.rgb(141, 160, 190), true));
        TextView valueView = text(value, 17, Color.WHITE, true);
        addTopMargin(column, valueView, 5);
        return column;
    }

    private void toggleConnection() {
        if (engine.isConnected()) {
            actionInProgress = true;
            pendingActionText = "DISCONNECTING…";
            actionButton.setEnabled(false);
            actionButton.setText(pendingActionText);
            engine.disconnect((success, message) -> {
                actionInProgress = false;
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                refreshDashboard();
            });
        } else {
            requestVpnPermissionAndConnect();
        }
    }

    private void copyPublicKey() {
        if (!isPublicKeyReady()) return;
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("AMR VPN device public key", publicKey));
        Toast.makeText(this, "Public key copied. This is not the private key.", Toast.LENGTH_LONG).show();
    }

    private void copyServerPairingCommand() {
        if (!isPublicKeyReady()) return;
        String command = "sudo wg set wg0 peer '" + publicKey
                + "' allowed-ips 10.66.66.2/32 persistent-keepalive 25 && sudo wg-quick save wg0";
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("AMR VPN one-time server pairing command", command));
        Toast.makeText(this, "One-time command copied. Paste it in your existing SSH terminal.",
                Toast.LENGTH_LONG).show();
    }

    private boolean isPublicKeyReady() {
        if (publicKey == null || publicKey.trim().isEmpty() || publicKey.startsWith("Device key")) {
            Toast.makeText(this, "Device key is not ready. Do not clear app data.", Toast.LENGTH_LONG).show();
            return false;
        }
        return true;
    }

    private void confirmServerRegistration() {
        new AlertDialog.Builder(this)
                .setTitle("Confirm one-time pairing")
                .setMessage("Continue only after this phone's public key has been added to the Mumbai server.")
                .setNegativeButton("Not yet", null)
                .setPositiveButton("Server is ready", (dialog, which) -> {
                    engine.setServerPeerRegistered(true);
                    refreshDashboard();
                })
                .show();
    }

    private void requestVpnPermissionAndConnect() {
        if (!engine.isServerPeerRegistered()) {
            Toast.makeText(this, "Complete the one-time server pairing first.", Toast.LENGTH_LONG).show();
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
                actionInProgress = false;
                Toast.makeText(this, "VPN permission was not granted.", Toast.LENGTH_LONG).show();
                refreshDashboard();
            }
        }
    }

    private void connectNow() {
        actionInProgress = true;
        pendingActionText = "CONNECTING…";
        actionButton.setEnabled(false);
        actionButton.setText(pendingActionText);
        statusText.setText("CONNECTING TO MUMBAI…");
        engine.connect((success, message) -> {
            actionInProgress = false;
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            refreshDashboard();
        });
    }

    private void openAlwaysOnSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_VPN_SETTINGS));
        } catch (Exception exception) {
            Toast.makeText(this, "Open Android Settings → Network & Internet → VPN.", Toast.LENGTH_LONG).show();
        }
    }

    private void openCloudBilling() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://console.cloud.google.com/billing")));
        } catch (Exception exception) {
            Toast.makeText(this, "Open Google Cloud Console → Billing.", Toast.LENGTH_LONG).show();
        }
    }

    private void refreshDashboard() {
        if (engine == null || statusText == null) return;
        engine.getDashboardSnapshot(this::renderDashboard);
    }

    private void renderDashboard(VpnEngine.DashboardSnapshot snapshot) {
        if (isFinishing() || statusText == null) return;

        statusText.setText(snapshot.connected ? "CONNECTED" : "DISCONNECTED");
        statusText.setTextColor(snapshot.connected
                ? Color.rgb(66, 214, 164) : Color.rgb(255, 190, 96));
        statusDetailText.setText(snapshot.connected
                ? "WireGuard tunnel is active • traffic is routed through Mumbai"
                : (snapshot.paired ? "Ready to connect to the Mumbai server" : "Complete one-time device pairing"));

        pairingCard.setVisibility(snapshot.paired ? View.GONE : View.VISIBLE);
        actionButton.setVisibility(snapshot.paired ? View.VISIBLE : View.GONE);
        actionButton.setEnabled(!actionInProgress);
        actionButton.setText(actionInProgress ? pendingActionText
                : (snapshot.connected ? "DISCONNECT" : "CONNECT"));

        monthText.setText("BILLING MONTH  •  " + snapshot.usage.month);
        totalUsageText.setText(formatBytes(snapshot.usage.totalBytes()));
        downloadText.setText(formatBytes(snapshot.usage.downloadBytes));
        uploadText.setText(formatBytes(snapshot.usage.uploadBytes));
        billingText.setText(String.format(Locale.US, "$%.2f USD", snapshot.usage.estimatedUaeEgressUsd()));

        if (snapshot.latestHandshakeEpochMillis > 0L) {
            handshakeText.setText("Last WireGuard handshake: " +
                    formatAge(System.currentTimeMillis() - snapshot.latestHandshakeEpochMillis));
        } else if (snapshot.connected) {
            handshakeText.setText("Tunnel active • waiting for first peer handshake");
        } else {
            handshakeText.setText("No recent handshake recorded while disconnected");
        }

        renderingControls = true;
        autoReconnectSwitch.setChecked(snapshot.autoReconnectEnabled);
        renderingControls = false;
    }

    private String formatAge(long ageMillis) {
        long seconds = Math.max(0L, ageMillis / 1000L);
        if (seconds < 60L) return seconds + " seconds ago";
        long minutes = seconds / 60L;
        if (minutes < 60L) return minutes + " minutes ago";
        long hours = minutes / 60L;
        if (hours < 24L) return hours + " hours ago";
        return (hours / 24L) + " days ago";
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024L) return bytes + " B";
        double value = bytes;
        String[] units = {"B", "KiB", "MiB", "GiB", "TiB"};
        int unit = 0;
        while (value >= 1024.0 && unit < units.length - 1) {
            value /= 1024.0;
            unit++;
        }
        return new DecimalFormat("0.00").format(value) + " " + units[unit];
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
        layout.setBackground(roundRect(Color.rgb(17, 28, 46), dp(17)));
        return layout;
    }

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(Color.rgb(7, 20, 30));
        button.setBackground(roundRect(Color.rgb(66, 214, 164), dp(13)));
        return button;
    }

    private Button secondaryButton(String label) {
        Button button = button(label);
        button.setTextSize(12);
        button.setTextColor(Color.WHITE);
        button.setBackground(roundRect(Color.rgb(38, 57, 82), dp(11)));
        return button;
    }

    private void addTopMargin(LinearLayout parent, View child, int marginDp) {
        LinearLayout.LayoutParams childParams = params(-1, -2);
        childParams.topMargin = dp(marginDp);
        parent.addView(child, childParams);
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
