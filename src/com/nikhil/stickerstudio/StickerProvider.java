package com.nikhil.stickerstudio;

import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/** The interface WhatsApp reads sticker packs through. */
public class StickerProvider extends ContentProvider {
    static final String AUTHORITY = "com.nikhil.stickerstudio.stickercontentprovider";

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        List<String> s = uri.getPathSegments();
        if (s.isEmpty()) return null;
        List<Packs.Pack> packs = Packs.load(getContext());
        if (s.get(0).equals("metadata")) {
            MatrixCursor c = new MatrixCursor(new String[]{"sticker_pack_identifier", "sticker_pack_name",
                    "sticker_pack_publisher", "sticker_pack_icon", "android_play_store_link",
                    "ios_app_download_link", "sticker_pack_publisher_email", "sticker_pack_publisher_website",
                    "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website",
                    "image_data_version", "whatsapp_will_not_cache_stickers", "animated_sticker_pack"});
            for (Packs.Pack p : packs) {
                if (p.files.isEmpty() || (s.size() > 1 && !p.id.equals(s.get(1)))) continue;
                c.addRow(new Object[]{p.id, p.name, "Sticker Studio", "tray.png", "", "", "", "", "", "",
                        String.valueOf(p.version), 0, 1});
            }
            return c;
        }
        if (s.get(0).equals("stickers") && s.size() > 1) {
            MatrixCursor c = new MatrixCursor(new String[]{"sticker_file_name", "sticker_emoji", "sticker_accessibility_text", "sticker_sound_file_name"});
            Packs.Pack p = Packs.find(packs, s.get(1));
            if (p != null) for (String f : p.published()) {
                String base = f.startsWith("copy") ? f.substring(f.indexOf('_') + 1) : f;
                String sound = base.substring(0, base.lastIndexOf('.')) + ".opus";
                File soundFile = new File(Packs.dir(getContext(), p), sound);
                c.addRow(new Object[]{f, "🔊", "Sound sticker", soundFile.isFile() ? sound : ""});
            }
            return c;
        }
        return null;
    }

    @Override
    public AssetFileDescriptor openAssetFile(Uri uri, String mode) throws FileNotFoundException {
        List<String> s = uri.getPathSegments();
        if (s.size() == 3 && s.get(0).equals("stickers_asset")) {
            Packs.Pack p = Packs.find(Packs.load(getContext()), s.get(1));
            String name = s.get(2);
            if (p != null && (name.equals("tray.png") || p.published().contains(name)
                    || (name.endsWith(".opus") && new File(Packs.dir(getContext(), p), name).isFile()))) {
                if (name.startsWith("copy")) name = name.substring(name.indexOf('_') + 1);
                File f = new File(Packs.dir(getContext(), p), name);
                return new AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY),
                        0, AssetFileDescriptor.UNKNOWN_LENGTH);
            }
        }
        throw new FileNotFoundException(uri.toString());
    }

    @Override
    public String getType(Uri uri) {
        List<String> s = uri.getPathSegments();
        String first = s.isEmpty() ? "" : s.get(0);
        if (first.equals("metadata"))
            return (s.size() > 1 ? "vnd.android.cursor.item" : "vnd.android.cursor.dir") + "/vnd." + AUTHORITY + ".metadata";
        if (first.equals("stickers")) return "vnd.android.cursor.dir/vnd." + AUTHORITY + ".stickers";
        if (uri.toString().endsWith(".opus")) return "audio/ogg";
        return uri.toString().endsWith(".png") ? "image/png" : "image/webp";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
}
