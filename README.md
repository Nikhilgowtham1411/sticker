# Sticker Studio

Android 10+ sticker editor for animated image stickers and WhatsApp sound-sticker preparation.

## Features
- Create animated WebP stickers from photos and videos.
- Crop, trim, add text, borders, fonts and animation effects.
- Build and add standard sticker packs to WhatsApp using WhatsApp's documented sticker content-provider flow.
- Create a WhatsApp-ready MP4 with edited visuals and selected audio, then open WhatsApp to finish creating and sending it as a sound sticker.
- Import audio files or use the source video's original audio.
- No phone number, QR pairing, linked-device session, or unofficial WhatsApp client is required.

## Sound sticker workflow
1. Select a video or photo in Sticker Studio.
2. Select the source video's audio or import an audio file.
3. Trim and style the visual.
4. Tap **Create sound sticker for WhatsApp**. The app exports an MP4 to **Movies/StickerStudio** and opens WhatsApp.
5. In WhatsApp, open a chat → sticker keyboard → **Create sticker** → select the exported video → tap the sound control → choose the audio option → preview and send.

**Important platform limitation:** WhatsApp's public third-party sticker-pack integration supports standard sticker packs, not importing a third-party app's audio attachment into a native WhatsApp sound sticker. The app therefore prepares the video/audio asset and hands off to WhatsApp; WhatsApp's own editor performs the final sound-sticker creation and sending. The WhatsApp sound-sticker editor is being rolled out gradually, so its availability depends on the WhatsApp version/account.

## Build
```sh
KEYSTORE=key.jks KEYPASS=... ./build.sh
```
The signing key is not included in this repository. The Android APK build no longer depends on the unofficial `engine/` sender library.
