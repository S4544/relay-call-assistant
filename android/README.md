# Relay Android App

Kotlin + Jetpack Compose + Material 3 client for the Relay AI call assistant (`com.relay.assistant`).

## Architecture
- **CallScreeningService (`RelayScreeningService`)**: Checks `ContactsContract.PhoneLookup` when `READ_CONTACTS` is granted. Saved contacts ring normally; unknown callers are rejected (`setDisallowCall(true).setRejectCall(true)`) so carrier conditional busy forwarding routes them to your Relay cloud number.
- **Live updates**: Keeps an OkHttp WebSocket open to `/ws?userId=...` while the app is in the foreground, surfacing the floating **Incoming Caller Card** and live transcript bubbles. In production, `FcmService` is the hook for waking the app via high-priority FCM pushes when backgrounded.
- **Carrier forwarding (`CarrierForwarding`)**: Generates GSM (`**67*`, `**61*`, `**62*`) and Verizon (`*71`) MMI codes and launches the dialer with URI-encoded `#`.

## Build & Test
```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
The debug APK is at `app/build/outputs/apk/debug/app-debug.apk` (and copied to `relay-debug.apk`).

## Connecting to the Backend
- **Android Emulator**: Default server URL is `http://10.0.2.2:8080`.
- **Physical device**: Open **Settings -> Backend connection** in the app and set your machine's LAN IP or HTTPS tunnel URL (e.g. `https://your-host.ngrok.app`).
