# AMR VPN for Android

A single-device Android VPN app for the existing Google Cloud Mumbai WireGuard server. The WireGuard tunnel engine is embedded in the APK; the separate WireGuard Android app is not required.

## Fixed server settings already included

- Server: `india-browser-server`
- Region / zone: Mumbai, India / `asia-south1-a`
- Endpoint: `34.14.198.118:51820` (UDP)
- WireGuard server public key: `CdJbQE1C/XHbkiY4y1PfiPdBKiwJZqLeLGCa6Y/NQTo=`
- Tunnel network: `10.66.66.0/24`
- This phone's tunnel address: `10.66.66.2/32`
- DNS: `1.1.1.1`, `1.0.0.1`
- Initial MTU: `1280`

If the VM's external IP or WireGuard server key changes, update `app/src/main/java/com/amr/vpn/ServerConfig.java` and rebuild.

## One-time first-install pairing

The phone creates its own WireGuard client keypair on first launch. The client private key is encrypted with an AES key held in Android Keystore; it is not embedded in the APK and is not sent to the server. The app displays only the client public key.

1. Build and install the APK, then open AMR VPN.
2. Tap **COPY ONE-TIME SERVER PAIRING COMMAND**. The command contains only this phone's public key, not its private key.
3. Paste the copied command into the existing SSH terminal connected to the Mumbai VM. It adds this phone as the one allowed client (`10.66.66.2/32`) and saves the active WireGuard configuration.
4. Return to the app and tap **SERVER KEY ADDED — CONTINUE**.
5. Tap **CONNECT** and approve Android's system VPN permission dialog.

The one-time peer-registration command copied by the app is equivalent to:

```bash
sudo wg set wg0 peer '<PHONE_CLIENT_PUBLIC_KEY>' allowed-ips 10.66.66.2/32 persistent-keepalive 25
sudo wg-quick save wg0
```

Replace the placeholder with the public key shown by the app. Never ask the user for the phone's private key.

After this one-time pairing, the app already knows the server endpoint, server public key, DNS, MTU, and tunnel address. The user does not need to type those values again.

## GitHub Actions build

1. Create a GitHub repository and upload the contents of this folder to its root.
2. Push to `main` (or `master`) or open **Actions → Android APK Build → Run workflow**.
3. Open the successful workflow run and download the `AMR-VPN-debug-APK` artifact.
4. Extract the artifact ZIP and install `app-debug.apk` on the Android phone.

The workflow uses `android-actions/setup-android@v4` to install Android command-line tools, put `sdkmanager` on `PATH`, and accept Android SDK licenses. It then installs Android platform 36 and build-tools 36.0.0, uses JDK 17 and Gradle 8.13 with Android Gradle Plugin 8.13.2, and builds `assembleDebug`. No signing secrets are required for the debug APK.

## Always-on option

Android requires the user to approve VPN access the first time. For automatic restart after reboot, open Android **Settings → Network & Internet → VPN → AMR VPN** and enable **Always-on VPN**. Android may also offer a lockdown option. These are Android system settings and cannot be silently enabled by the app.

## Privacy and compatibility notes

- Android displays its system VPN indicator and exposes VPN transport state to apps that query Android networking APIs. This app does not spoof or hide that operating-system state.
- Full-tunnel routes are configured for IPv4 and IPv6. The current Mumbai server NAT/forwarding setup is IPv4-only; IPv6 traffic is directed into the tunnel but is not currently routed to the public internet. IPv6-only services may therefore fail until IPv6 routing is added on the server. This avoids sending IPv6 traffic outside the tunnel.
- The initial MTU is 1280 for conservative mobile-network compatibility. It can be tuned after testing on the user's Wi-Fi and mobile networks.
- The app's “VPN tunnel active” state confirms that Android created the local tunnel; it does not by itself prove the server handshake or internet routing. Verify the public IP and DNS from the phone after first pairing.
- Speed depends on the mobile carrier, route between Dubai and Mumbai, Google Cloud VM capacity, and network egress. The current `e2-micro` VM is small and cannot guarantee line-rate speed.
- The app has not been tested on the user's physical phone yet. Test DNS, IPv4/IPv6 behavior, app compatibility, reconnect after Wi-Fi/mobile switching, and reboot before relying on it for important services.

## Build configuration

- Application ID: `com.amr.vpn`
- Minimum Android: API 24 (Android 7.0)
- Compile SDK: 36
- Target SDK: 35
- Embedded dependency: `com.wireguard.android:tunnel:1.0.20260102` (Apache-2.0)
