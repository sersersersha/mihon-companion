# Mihon Companion

A simple Android app that searches Mihon Suite and adds series to your library.

You type a name such as **Spider-Man**, **X-Men**, or **Thor**, tap **Search**, then add everything or only the series you want.

## What you need

1. **Mihon Suite** installed on the same phone (`app.mihon.suite`).
2. At least one source installed in Mihon Suite, including comic extensions.
3. This companion app.

Both apps must be on the same device. The companion talks only to `127.0.0.1` on that phone.

## Install

1. Open the [latest debug release](https://github.com/sersersersha/mihon-companion/releases/tag/latest-debug) on this repository, or the APK from the latest GitHub Actions run.
2. Download `app-debug.apk`.
3. On your phone, allow installs from the browser or Files app if Android asks.
4. Open the APK and install **Mihon Companion**.

If Android says the app is from an unknown source, allow that install. Debug builds are signed with a debug key, so you may need to uninstall an older copy before installing a newer APK.

## Turn on the Mihon Suite server

1. Open **Mihon Suite**.
2. Go to **Settings → Companion Suite**.
3. Under **Local control server**, turn on **Enable local control server**.
4. Leave the token empty unless you want a password. If you set a token, copy the same value into Mihon Companion settings.

Keep Mihon Suite running while you search. If the server is off, the companion shows:

> Turn on Local control server in Mihon Suite settings

## Use the app

1. Open **Mihon Companion**.
2. Type a keyword and tap **Search**.
3. Review the list. Each row shows the title, source name, and cover when one is available.
4. Tap **Add all**, or tick only the series you want and tap **Add selected**.
5. Open Mihon Suite library to confirm the series are there.

Search looks at every installed Mihon Suite source that is not disabled, including comic extensions, and returns up to 50 matches. Language filters in Mihon Suite do not hide those sources from this app.

## Settings

Tap the gear icon:

- **Optional token** — same token as Mihon Suite, if you set one.
- **Server port** — default `8080`.
- **Test connection** — checks that Mihon Suite is reachable.

## For developers

Package name: `app.mihon.companion`

The app calls the Mihon Suite local control server:

- `GET /search?q=KEYWORD&all=true`
- `POST /library/add-bulk` (falls back to `POST /library/add`)
- `GET /sources?all=true` and `GET /library` for connection status

`all=true` asks Mihon Suite for every non-disabled source, including comic extensions, instead of only the sources that match the current language filters. If an older server rejects that parameter, the app retries the same request without it.

If a token is set, requests send `Authorization: Bearer <token>` and `X-Auth-Token`.

Build a debug APK:

```bash
./gradlew test assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

GitHub Actions builds that APK on every push and pull request. Pushes to `main` also update the `latest-debug` release.
