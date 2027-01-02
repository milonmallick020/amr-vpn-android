# AMR VPN for Android

A single-device Android VPN app for the existing Google Cloud Mumbai WireGuard server. The WireGuard tunnel engine is embedded in the APK; the separate WireGuard Android app is not required.

## Fixed server settings already included

- Server: `india-browser-server`
- Region / zone: Mumbai, India / `asia-south1-a`
- Endpoint: `34.14.198.118:51820` (UDP)
- WireGuard server public key: `CdJbQE1C/XHbkiY4y1PfiPdBKiwJZqLeLGCa6Y/NQTo=`
- Tunnel network: `10.66.66.0/24`
- This device's tunnel address: `10.66.66.2/32`
- DNS: `1.1.1.1`, `1.0.0.1`
- MTU: `1280`

If the VM's external IP or server public key changes, update `app/src/main/java/com/amr/vpn/ServerConfig.java` and rebuild.

## Dashboard and connection controls (version 1.1.0)

- One action button is shown: `CONNECT` while disconnected and `DISCONNECT` while connected.
- Monthly Download, Upload and Total counters are sampled from the embedded WireGuard backend and saved in app-private SharedPreferences.
- Monthly totals survive a normal in-place APK update when the same application ID and signing certificate are retained. Uninstalling the app or clearing app data deletes local counters and the device identity.
- The server card shows the last WireGuard handshake known to the phone. This is a tunnel statistic, not a direct Google Cloud VM health API check.
- Auto Reconnect can be enabled or paused in the app. It retries after a default network becomes available if a previously connected tunnel is down. WireGuard PersistentKeepalive is enabled in the client profile. For restart-after-reboot behavior, also enable Android's system **Always-on VPN** setting.
- The app does not silently enable Android Always-on or lockdown settings; Android requires the user to choose those in system settings.

## Monthly transfer cost estimate

The dashboard estimates traffic from the current device's WireGuard payload counters. It shows an indicative Premium-Tier egress cost using the currently documented Google Cloud rate assumption for internet egress to the Middle East excluding Saudi Arabia: first 1 GiB per billing account per month free, then USD $0.15/GiB for the next pricing band.

This is **not** a live Google Cloud Billing API result or an invoice. It assumes the free account allowance has not already been used, assumes the relevant egress destination pricing band, and uses decrypted WireGuard payload counters rather than Google Cloud's billable network-byte meter. Actual cost can differ due to destination regions, account-wide usage, protocol overhead, VM compute, disk, public IP, taxes and other services. Use the **Open Google Cloud Billing** button in the app to check actual charges.

Official pricing reference: https://cloud.google.com/vpc/network-pricing

## One-time first-install pairing

The phone creates its own WireGuard client keypair on first launch. The client private key is encrypted with an AES key held in Android Keystore; it is not embedded in the APK and is not sent to the server. The app displays only the client public key.

1. Build and install the APK, then open AMR VPN.
2. Tap **COPY ONE-TIME SERVER PAIRING COMMAND**. The command contains only this phone's public key, not its private key.
3. Paste the copied command into the existing SSH terminal connected to the Mumbai VM. It adds the phone as the one allowed client (`10.66.66.2/32`) and saves the active WireGuard configuration.
4. Return to the app and tap **SERVER KEY ADDED — CONTINUE**.
5. Tap **CONNECT** and approve Android's system VPN permission dialog.

After pairing, the app already knows the server endpoint, server public key, DNS, MTU and tunnel address. The user does not need to type those values again.

## Device identity and app updates

- The WireGuard client key is generated once per installation/device and kept encrypted using Android Keystore.
- A normal APK update over the existing app preserves app data, pairing state, monthly counters and the same client public key **only if** the package name and signing certificate match.
- A new physical phone creates a different keypair and must be registered once as a new server peer.
- Do not uninstall or clear app data to apply updates. Uninstalling removes the app's Android Keystore identity, so the device will need a new peer registration.
- `applicationId` remains `com.amr.vpn`; `versionCode` is now 2 and `versionName` is 1.1.0.
- GitHub Actions now uses a persistent PKCS12 signing key supplied through repository Secrets. Follow `SIGNING-SETUP.md`. Never upload the signing keystore/password into the repository.
- The earlier workflow produced a debug APK without retaining an explicit signing key. The new stable signing key may not match the APK already installed on the phone. Android will not permit an in-place update if the signature differs. **Do not uninstall the current app if Android rejects the update**; stop and check the signing certificate first. From the first build signed with the new stable key onward, subsequent builds can update one another in place.

## GitHub Actions build

1. Create a private GitHub repository and upload the contents of this project folder to its root.
2. Follow `SIGNING-SETUP.md` and add `AMR_KEYSTORE_BASE64` and `AMR_KEYSTORE_PASSWORD` as repository Actions secrets.
3. Push to `main` (or `master`) or open **Actions → Android APK Build → Run workflow**.
4. Open the successful workflow run and download the `AMR-VPN-debug-APK-v1.1.0` artifact.
5. Extract the artifact ZIP and install `app-debug.apk` directly over the existing app only if Android accepts the signing certificate. Do not uninstall to bypass a signature mismatch.

The workflow uses `android-actions/setup-android@v4`, JDK 17, Android platform 36, build-tools 36.0.0, Gradle 8.13 and Android Gradle Plugin 8.13.2. It verifies that the APK is signed with the configured persistent certificate before uploading the artifact.

## Privacy and compatibility notes

- Android displays its system VPN indicator and exposes VPN transport state to apps that query Android networking APIs. This app does not spoof or hide that operating-system state.
- Full-tunnel routes are configured for IPv4 and IPv6. The current Mumbai server NAT/forwarding setup is IPv4-only; IPv6 traffic is directed into the tunnel but is not currently routed to the public internet. IPv6-only services may fail until IPv6 routing is added on the server. This avoids sending IPv6 traffic outside the tunnel.
- The initial MTU is 1280 for conservative mobile-network compatibility.
- The app's tunnel-active state confirms that Android created the local tunnel; the last-handshake field reports the WireGuard peer handshake available to the phone.
- The `e2-micro` VM is small; speed depends on the mobile carrier, route between Dubai and Mumbai, Google Cloud VM capacity and network egress. No line-rate speed is guaranteed.
- The monthly usage monitor samples while the app process/VPN service is running. As with any on-device counter, it can miss a small amount of traffic during abrupt process/device failure.
- No service-account key or Google Cloud billing credential is embedded in the APK.
