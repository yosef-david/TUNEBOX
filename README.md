# TUNEBOX

Android source project. Hebrew RTL UI, dark theme, locally stored approved YouTube channel links.

## Current features
- Add a channel name and HTTPS YouTube channel URL.
- Save the approved list locally with Android DataStore.
- Search only the saved channel names.
- Open selected channel in the official YouTube app/browser.
- Remove a saved channel.

## Limitations
This version does not query YouTube, retrieve channel metadata, verify that a URL belongs to the entered name, or provide an in-app player. Without an authorized metadata source/API, it cannot safely perform global YouTube search and enforce channel-only results. Playback is handed off to YouTube.

## Build in GitHub Actions
Pushes to main and manual workflow dispatch build a debug APK and upload it as the workflow artifact named TUNEBOX-debug-APK. The APK is for testing, not a signed store release.

## Android requirements
- minSdk 23 (Android 6.0)
- compile/target SDK 35
- Java 17
