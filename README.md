# Key Manager

A private Android admin app (built for personal use first;
kept clean so it can go public later) for managing your own Outline VPN server.
Version 1.0.4 (versionCode 5), package `me.gcworld.keymanager`.

## What it does

- Connect to your Outline server by pasting the management JSON
  (`apiUrl` + `certSha256`) from your server's `access.txt`.
  The certificate fingerprint is pinned, so the app only talks to
  your exact server.
- List access keys with data usage, GB limits, and Active/Inactive
  status (last traffic seen + peak device estimate from the server's
  experimental metrics; falls back to locally observed usage changes
  on older servers).
- Create keys, rename them, set or clear GB limits, and delete keys.
- Copy or share a key's `ss://` access URL.
- Keep app-local expiry notes per key (Outline itself has no expiry):
  Home shows total keys, total data used, active keys, and keys
  expiring within 7 days.
- Search keys, refresh, and protect the app with fingerprint / phone
  PIN lock (can be turned off in Settings).

## Privacy

- No account, no analytics, no third-party server. The app talks
  directly to the Outline server you configure.
- The management URL and certificate fingerprint are stored only on
  the phone, in EncryptedSharedPreferences backed by the Android
  Keystore. Nothing is hardcoded in the app.
- Expiry notes are stored locally on the phone only; uninstalling
  the app removes them (server keys are unaffected).

## Building

Requires the local toolchain in `toolchain/` (JDK 17, Android SDK 34,
Gradle 8.7):

    toolchain/build.sh :app:assembleRelease :app:lintRelease

Release signing reads `toolchain/keystore.properties` and the
keystore it points to. Both are local-only and gitignored.

**Keep a secure backup of the release keystore and its password.**
If they are lost, future builds cannot be signed with the same key,
so updates will not install over the existing app — users would
have to uninstall first (losing local settings and expiry notes).

## Help / error reports

Settings → အကူအညီ / Help opens Telegram contact https://t.me/Arcade2028 for error reports.
