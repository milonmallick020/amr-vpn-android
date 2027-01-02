# Stable APK signing for in-place updates

The Android package name remains `com.amr.vpn` and this project increments `versionCode` to 2 (`versionName` 1.1.0). Android preserves app data and the Android Keystore identity during an in-place update only when the new APK is signed by the same signing certificate as the installed APK.

## Required GitHub repository secrets

The GitHub Actions workflow intentionally requires a persistent signing key. Do not put the keystore or password in the Git repository.

Create these two **Repository secrets** under GitHub → repository → Settings → Secrets and variables → Actions → New repository secret:

1. `AMR_KEYSTORE_BASE64` — the one-line Base64 content from the separate `AMR-VPN-SIGNING-SECRETS.txt` file supplied with this project update.
2. `AMR_KEYSTORE_PASSWORD` — the password shown in that same separate secrets file.

The key alias is fixed as `amrvpn`; store type is PKCS12. The workflow restores the keystore to the temporary GitHub runner and uses it only for APK signing. The keystore is not part of this project ZIP and must never be committed to GitHub.

## Windows PowerShell alternative for creating Base64

If you have the `.p12` file rather than the supplied Base64 text, run this locally in PowerShell:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("C:\path\to\AMR-VPN-android-signing.p12")) | Set-Clipboard
```

Paste the clipboard contents as the value of `AMR_KEYSTORE_BASE64`.

## Important existing-install compatibility note

The earlier GitHub Actions workflow built a default debug APK without an explicitly retained signing key. A GitHub-hosted runner can generate a temporary debug key. The private signing key cannot be recovered from an APK. Therefore, this new stable signing certificate guarantees consistent updates **from the first APK signed with this key onward**, but it cannot be assumed to match the APK already installed on the phone.

Do not uninstall the existing AMR VPN app or clear its data just to test this update. First install the new APK over the existing app. If Android reports that the package/signature conflicts or refuses the update, stop and keep the old app installed. The old install's private signing key would be required for a seamless update; without it, an in-place signature migration is not possible.

After a successful in-place update, the same application ID, SharedPreferences, and Android Keystore AES key preserve this phone's WireGuard client identity, pairing flag, auto-reconnect setting, and monthly counters. Uninstalling the app or clearing app data deletes this locally protected identity and the local usage history.

Keep an offline backup of the keystore and its password. Losing them means future builds cannot update the installation signed with this certificate.
