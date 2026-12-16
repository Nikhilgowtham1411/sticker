# Sticker Studio

Android 10+ animated sticker editor and experimental WhatsApp sound-sticker pack prototype.

## Standard sticker packs
- Create animated WebP stickers from photos and videos.
- Crop, trim, add text, borders, fonts and animation effects.
- Add standard sticker packs to WhatsApp using the documented Android sticker content-provider handoff.

## Experimental sound sticker packs
- Select a video or photo and choose original video audio or an imported audio file.
- Encode audio as Ogg/Opus and generate the sticker WebP with a sound hash metadata tag.
- Store the Ogg sidecar with the sticker in the app's internal pack.
- Expose the audio sidecar as an additional content-provider column and attempt WhatsApp pack import through the existing **Add to WhatsApp** action.
- No phone number, QR pairing, linked-device session, or gallery export is used in this experimental flow.

**Important:** WhatsApp's public third-party sticker-pack API documentation currently describes image/animated WebP stickers and does not document the audio sidecar column used here. The audio metadata/provider extension is experimental and may be ignored or rejected by WhatsApp. A successful pack import does not prove sound playback works in WhatsApp. This build is intended to test whether the current WhatsApp Android client recognizes the sound sticker metadata.

## Build APK
A GitHub Actions workflow builds a debug APK and uploads it as an artifact:
- Actions workflow: `.github/workflows/sound-sticker-apk.yml`
- Run it from the `experiment/whatsapp-native-sound-pack` branch.
- Download the `StickerStudio-experimental-debug` artifact from the completed workflow run.

This is an unsigned debug APK, suitable for local testing. It is not a Play Store release.


Build workflow status is tracked in GitHub Actions; the APK is not considered ready until the workflow succeeds and the sound sticker is confirmed inside WhatsApp.


## Editor update
- Uploaded videos open the Trim screen and start visual preview with the original source audio.
- Original audio is the default; Mute stops playback; replacement audio can be previewed from the selected start point.
- Trim preview loops the selected video segment and stops audio at the selected end point.

Note: this is app-side preview behavior. It does not make WhatsApp's third-party sticker-pack provider accept sound stickers; that remains unverified and is not part of the documented provider contract.
