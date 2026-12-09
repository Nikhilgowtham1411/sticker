# Sticker Studio

Android 10+ app: make WhatsApp animated stickers from video/photo (crop, custom ratio, trim, border, text, fonts, animations, packs) and 512x512 MP4s with sound.

**Download:** [apk/StickerStudio.apk](https://github.com/Nikhilgowtham1411/sticker/raw/main/apk/StickerStudio.apk)

WhatsApp third-party sticker packs cannot carry audio, so sound is exported as MP4 video.

Build: `KEYSTORE=key.jks KEYPASS=... ./build.sh` (the signing key is not in this repo).

## Sound sticker sender (Termux, unofficial)

`sound/` sends an MP4 saved by the app as a sound sticker, through an unofficial WhatsApp client (Baileys). This breaks WhatsApp's terms and the sending number can be banned.
