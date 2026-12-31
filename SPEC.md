# Key Manager — specification

Private-first, Outline-only Android admin app (not published;
kept clean so it can go public later). Version 1.0.4 (versionCode 5),
package `me.gcworld.keymanager`, label "Key Manager".

## Scope

- Setup: paste Outline management JSON (`apiUrl` + `certSha256`);
  the self-signed server certificate is pinned by SHA-256 fingerprint.
- Keys: list with usage/limit and Active/Inactive status (green dot +
  last-seen from experimental server metrics `lastTrafficSeen`, peak
  device estimate; usage-delta fallback when metrics unavailable;
  60s auto-refresh on list), create, rename, set/clear GB limit,
  delete, copy/share the `ss://` access URL.
- Home/Overview: Outline-only stats — total keys, total data used,
  active keys, expiring soon (app-local expiry notes) — plus an
  expiring-soon list.
- Bottom bar: Home · + · Outline; Refresh in top header (Search · Refresh · Settings), sliding frosted capsule,
  flat cards, smooth transitions, press feedback.
- Fixed Outline green palette throughout. Logo: green left
  GC logo shape in solid green #2FBF9B on #02120D (adaptive icon + header tile).
- Fingerprint/PIN app lock, disableable in Settings.
- Credentials in EncryptedSharedPreferences (Android Keystore).
  No hardcoded server, token, or customer data.

## Out of scope

- Any other VPN protocol or backend service.
- Server-side expiry: Outline has none, so expiry is an app-local
  note only and is lost on uninstall.
