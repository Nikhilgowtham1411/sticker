package com.nikhil.stickerstudio;

import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import org.json.*;

/** Sticker packs saved in app storage. packs.json holds the list. */
final class Packs {
    static final int MAX = 30, MIN = 3;

    static final class Pack {
        String id, name;
        int version = 1;
        final List<String> files = new ArrayList<String>();

        /** WhatsApp needs 3 stickers, so a smaller pack repeats its stickers under new names. */
        List<String> published() {
            List<String> l = new ArrayList<String>(files);
            for (int i = 0; !files.isEmpty() && l.size() < MIN; i++) l.add("copy" + i + "_" + files.get(i % files.size()));
            return l;
        }
    }

    static File dir(Context c, Pack p) {
        File d = new File(c.getFilesDir(), "packs/" + p.id);
        d.mkdirs();
        return d;
    }

    static synchronized List<Pack> load(Context c) {
        List<Pack> list = new ArrayList<Pack>();
        try {
            File f = new File(c.getFilesDir(), "packs.json");
            if (!f.exists()) return list;
            byte[] b = new byte[(int) f.length()];
            DataInputStream in = new DataInputStream(new FileInputStream(f));
            in.readFully(b);
            in.close();
            JSONArray a = new JSONArray(new String(b, "UTF-8"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Pack p = new Pack();
                p.id = o.getString("id");
                p.name = o.getString("name");
                p.version = o.getInt("version");
                JSONArray s = o.getJSONArray("files");
                for (int j = 0; j < s.length(); j++) p.files.add(s.getString(j));
                list.add(p);
            }
        } catch (Exception e) {
            android.util.Log.e("Packs", "load", e);
        }
        return list;
    }

    static synchronized void save(Context c, List<Pack> list) throws Exception {
        JSONArray a = new JSONArray();
        for (Pack p : list) {
            JSONObject o = new JSONObject();
            o.put("id", p.id);
            o.put("name", p.name);
            o.put("version", p.version);
            o.put("files", new JSONArray(p.files));
            a.put(o);
        }
        File tmp = new File(c.getFilesDir(), "packs.tmp");
        FileOutputStream out = new FileOutputStream(tmp);
        out.write(a.toString().getBytes("UTF-8"));
        out.close();
        if (!tmp.renameTo(new File(c.getFilesDir(), "packs.json"))) throw new IOException("Save failed");
    }

    static Pack create(Context c, String name) throws Exception {
        List<Pack> list = load(c);
        Pack p = new Pack();
        p.id = "p" + System.currentTimeMillis();
        p.name = name;
        list.add(p);
        save(c, list);
        return p;
    }

    static Pack find(List<Pack> list, String id) {
        for (Pack p : list) if (p.id.equals(id)) return p;
        return null;
    }

    /** Adds to the given pack; starts a new one when it is full. Returns the pack id used. */
    static synchronized String add(Context c, String id, byte[] webp) throws Exception {
        List<Pack> list = load(c);
        Pack p = find(list, id);
        if (p == null || p.files.size() >= MAX) {
            p = create(c, "My Stickers " + (list.size() + 1));
            list = load(c);
            p = find(list, p.id);
        }
        String name = "s" + System.currentTimeMillis() + ".webp";
        FileOutputStream out = new FileOutputStream(new File(dir(c, p), name));
        out.write(webp);
        out.close();
        p.files.add(name);
        p.version++;
        if (p.files.size() == 1) tray(c, p);
        save(c, list);
        return p.id;
    }

    static synchronized void remove(Context c, String id, int index) throws Exception {
        List<Pack> list = load(c);
        Pack p = find(list, id);
        if (p == null || index >= p.files.size()) return;
        new File(dir(c, p), p.files.remove(index)).delete();
        p.version++;
        if (!p.files.isEmpty()) tray(c, p);
        save(c, list);
    }

    private static void tray(Context c, Pack p) throws Exception {
        Bitmap b = BitmapFactory.decodeFile(new File(dir(c, p), p.files.get(0)).getPath());
        if (b == null) {
            b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            b.eraseColor(0xFF25D366);
        }
        FileOutputStream out = new FileOutputStream(new File(dir(c, p), "tray.png"));
        Bitmap.createScaledBitmap(b, 96, 96, true).compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
    }
}
