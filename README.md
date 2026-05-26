# Greenhouses Bridge Android

This Android app now works as a cache-first client for the Telegram-only greenhouse bridge.

## What it does

- Reads the latest greenhouse state from local bridge cache for both the app and widget.
- Falls back to the old HTTP dashboard only for the first bootstrap when cache is empty.
- Imports encrypted bridge packets from shared Telegram text.
- Auto-ingests bridge packets from Telegram notifications when notification access is granted.
- Stores the latest command status locally and shows it in the app and widget.
- Builds encrypted control packets and sends them back through Telegram quick reply when a live bridge notification is available.

## Current flow

`Telegram bridge packet -> decrypt -> local cache -> widget/app UI`

`app command -> encrypt -> Telegram quick reply -> bot chat -> Raspberry bridge -> ESP32`

The UI no longer depends on direct Tailscale access for normal updates.

## Main files

- [MainActivity.kt](C:/Users/EliteBook/Documents/Codex/2026-05-09/32/greenhouses-widget-android/app/src/main/java/ua/codex/greenhouseswidget/MainActivity.kt)
- [BridgeCrypto.kt](C:/Users/EliteBook/Documents/Codex/2026-05-09/32/greenhouses-widget-android/app/src/main/java/ua/codex/greenhouseswidget/BridgeCrypto.kt)
- [BridgeCommandComposer.kt](C:/Users/EliteBook/Documents/Codex/2026-05-09/32/greenhouses-widget-android/app/src/main/java/ua/codex/greenhouseswidget/BridgeCommandComposer.kt)
- [BridgePacketIngestor.kt](C:/Users/EliteBook/Documents/Codex/2026-05-09/32/greenhouses-widget-android/app/src/main/java/ua/codex/greenhouseswidget/BridgePacketIngestor.kt)
- [TelegramNotificationListenerService.kt](C:/Users/EliteBook/Documents/Codex/2026-05-09/32/greenhouses-widget-android/app/src/main/java/ua/codex/greenhouseswidget/TelegramNotificationListenerService.kt)
- [GreenhousesWidgetUpdater.kt](C:/Users/EliteBook/Documents/Codex/2026-05-09/32/greenhouses-widget-android/app/src/main/java/ua/codex/greenhouseswidget/GreenhousesWidgetUpdater.kt)

## Build

The latest debug build completed successfully.

- [app-debug.apk](C:/Users/EliteBook/Documents/Codex/2026-05-09/32/greenhouses-widget-android/app/build/outputs/apk/debug/app-debug.apk)
