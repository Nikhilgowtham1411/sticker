package com.nikhil.stickerstudio;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int PICK_MEDIA = 1, PICK_AUDIO = 2, PICK_FONT = 3, PICK_MANY = 4, ADD_WHATSAPP = 5;
    private static final int[] COLORS = {0xFFFFFFFF, 0xFF000000, 0xFFFFEB3B, 0xFFFF1744, 0xFFFF4081,
            0xFF7C4DFF, 0xFF2979FF, 0xFF00E5FF, 0xFF25D366, 0xFFFF9100};

    private final Style style = new Style();
    private final Handler ui = new Handler();
    private Source source;
    private File newAudio;
    private CropView cropView;
    private PreviewView preview;
    private SeekBar startBar, endBar, audioBar;
    private TextView trimLabel, audioLabel, packLabel;
    private RadioGroup soundMode;
    private LinearLayout packRow, root;
    private String packId = "";
    private volatile int frameRequest;
    private boolean busy;

    private interface Job {
        String run() throws Exception;
    }

    private interface Pick {
        void on(int value);
    }

    private final ExecutorService seeker = Executors.newSingleThreadExecutor();
    private final List<Button> tabs = new ArrayList<Button>();
    private final List<LinearLayout> panels = new ArrayList<LinearLayout>();
    private LinearLayout tabBar, pages;
    private ScrollView scroll;
    private EditText number, myNumber;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        getWindow().setStatusBarColor(0xFF0B141A);
        packId = getPreferences(0).getString("pack", "");

        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setBackgroundColor(0xFF0B141A);
        setContentView(screen);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(8), dp(12), dp(8));
        TextView name = new TextView(this);
        name.setText("Sticker Studio");
        name.setTextSize(20);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(Color.WHITE);
        header.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        button(header, "＋ Video / Photo", new Runnable() {
            public void run() {
                pick("*/*", new String[]{"video/*", "image/*"}, PICK_MEDIA, false);
            }
        });
        screen.addView(header);

        FrameLayout stage = new FrameLayout(this);
        cropView = new CropView(this);
        preview = new PreviewView(this, style, cropView);
        stage.addView(cropView);
        stage.addView(preview);
        screen.addView(stage, new LinearLayout.LayoutParams(-1, 0, 11));
        cropView.changed = new Runnable() {
            public void run() {
                preview.clip = null;
                preview.invalidate();
            }
        };

        HorizontalScrollView bar = new HorizontalScrollView(this);
        bar.setHorizontalScrollBarEnabled(false);
        tabBar = new LinearLayout(this);
        tabBar.setPadding(dp(8), dp(6), dp(8), dp(2));
        bar.addView(tabBar);
        screen.addView(bar);

        scroll = new ScrollView(this);
        pages = new LinearLayout(this);
        pages.setOrientation(LinearLayout.VERTICAL);
        pages.setPadding(dp(16), dp(4), dp(16), dp(24));
        scroll.addView(pages);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 10));

        tab("✂ Crop");

        LinearLayout ratios = scrollRow();
        String[] names = {"1:1", "16:9", "9:16", "4:3", "3:4", "Free"};
        final float[] values = {1, 16 / 9f, 9 / 16f, 4 / 3f, 3 / 4f, 0};
        for (int i = 0; i < names.length; i++) {
            final float v = values[i];
            button(ratios, names[i], new Runnable() {
                public void run() {
                    setRatio(v);
                }
            });
        }
        button(ratios, "Custom", new Runnable() {
            public void run() {
                customRatio();
            }
        });
        hint("Box ni drag cheyandi. Green dot tho size marchandi.");

        tab("⏱ Trim");
        trimLabel = hint("Video select chesaka trim cheyochu");
        startBar = seek(root, 1, 0, new Pick() {
            public void on(int v) {
                if (endBar.getProgress() < v + 5) endBar.setProgress(v + 5);
                trimChanged(v);
            }
        });
        endBar = seek(root, 1, 1, new Pick() {
            public void on(int v) {
                if (startBar.getProgress() > v - 5) startBar.setProgress(Math.max(0, v - 5));
                trimChanged(v);
            }
        });
        button(root, "▶  Trim chesina part play", new Runnable() {
            public void run() {
                playClip();
            }
        });

        
        tab("🔊 Sound");
        soundMode = new RadioGroup(this);
        String[] modes = {"Video lo unna sound", "Mute", "Kotha audio upload"};
        for (int i = 0; i < modes.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setId(100 + i);
            r.setText(modes[i]);
            r.setTextColor(Color.WHITE);
            soundMode.addView(r);
        }
        soundMode.check(100);
        root.addView(soundMode);
        button(root, "🎵  Audio file select", new Runnable() {
            public void run() {
                pick("*/*", new String[]{"audio/*", "video/*"}, PICK_AUDIO, false);
            }
        });
        audioLabel = hint("Audio select cheyaledu");
        audioBar = seek(root, 1, 0, new Pick() {
            public void on(int v) {
                if (newAudio != null) audioLabel.setText("Audio start: " + time(v * 100L));
            }
        });
        label("Mee number (pampedi). Spare number vaadandi");
        myNumber = savedNumber("mine");
        label("Evariki pampali?");
        number = savedNumber("number");
        button(root, "🔊  Sound sticker pampu", new Runnable() {
            public void run() {
                sendSound();
            }
        });
        button(root, "💾  MP4 save / share (video ga)", new Runnable() {
            public void run() {
                saveMp4();
            }
        });
        button(root, "Link remove (vere number kosam)", new Runnable() {
            public void run() {
                new File(getFilesDir(), "session.db").delete();
                toast("Link teesesanu");
            }
        });
        hint("Modati saari pairing code vastundi: WhatsApp > Linked devices > Link a device > Link with phone number. "
                + "Idi unofficial daari, pampe number ban avvochu. Video 5 sec varaku.");

        tab("🅰 Text");
        EditText text = new EditText(this);
        text.setHint("Text rayandi (Telugu / English / emoji)");
        text.setTextColor(Color.WHITE);
        text.setHintTextColor(0xFF8696A0);
        text.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            public void onTextChanged(CharSequence s, int a, int b, int c) {
                style.text = s.toString();
            }

            public void afterTextChanged(Editable s) {
            }
        });
        root.addView(text);
        label("Font");
        spinner(Style.FONTS, new Pick() {
            public void on(int v) {
                style.face = Style.font(v);
            }
        });
        button(root, "Mee font file (.ttf / .otf) load", new Runnable() {
            public void run() {
                pick("*/*", null, PICK_FONT, false);
            }
        });
        label("Animation");
        spinner(Style.ANIMS, new Pick() {
            public void on(int v) {
                style.anim = v;
            }
        });
        label("Text size");
        seek(root, 140, 40, new Pick() {
            public void on(int v) {
                style.textSize = v + 24;
            }
        });
        label("Text color");
        colors(new Pick() {
            public void on(int v) {
                style.textColor = v;
            }
        });
        label("Outline color");
        colors(new Pick() {
            public void on(int v) {
                style.outlineColor = v;
            }
        });
        hint("Preview meeda drag chesthe text kadulutundi.");

        
        tab("▢ Border");
        label("Thickness");
        seek(root, 40, 0, new Pick() {
            public void on(int v) {
                style.border = v;
            }
        });
        label("Corner (square → circle)");
        seek(root, 100, 10, new Pick() {
            public void on(int v) {
                style.corner = v / 100f;
            }
        });
        colors(new Pick() {
            public void on(int v) {
                style.borderColor = v;
            }
        });

        
        tab("📚 Pack");
        button(root, "➕  Sticker create → pack lo add", new Runnable() {
            public void run() {
                createSticker();
            }
        });
        button(root, "📚  Bunch: chala files okesari", new Runnable() {
            public void run() {
                pick("*/*", new String[]{"video/*", "image/*"}, PICK_MANY, true);
            }
        });
        packLabel = label("");
        packRow = scrollRow();
        LinearLayout packButtons = scrollRow();
        button(packButtons, "New pack", new Runnable() {
            public void run() {
                newPack();
            }
        });
        button(packButtons, "Switch pack", new Runnable() {
            public void run() {
                switchPack();
            }
        });
        button(root, "✅  WhatsApp ki add cheyandi", new Runnable() {
            public void run() {
                addToWhatsApp();
            }
        });
        hint("Pack lo 1-2 stickers unte WhatsApp rule (min 3) kosam avi repeat avutayi.");

        
        select(0);
        refreshPack();
    }

    private void tab(String name) {
        final int index = panels.size();
        Button b = new Button(this);
        b.setText(name);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setStateListAnimator(null);
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                select(index);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(40));
        lp.rightMargin = dp(6);
        tabBar.addView(b, lp);
        tabs.add(b);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        pages.addView(root);
        panels.add(root);
    }

    private void select(int index) {
        for (int i = 0; i < panels.size(); i++) {
            panels.get(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
            tabs.get(i).setBackground(round(i == index ? 0xFF00A884 : 0xFF202C33));
        }
        boolean cropping = index < 2;
        cropView.setVisibility(cropping ? View.VISIBLE : View.GONE);
        preview.setVisibility(cropping ? View.GONE : View.VISIBLE);
        scroll.scrollTo(0, 0);
    }

    private GradientDrawable round(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(20));
        return g;
    }

    // ---------- sound sticker ----------

    private EditText savedNumber(String key) {
        EditText e = number("10 digit number");
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(0xFF8696A0);
        e.setText(getPreferences(0).getString(key, ""));
        root.addView(e);
        return e;
    }

    private static String withCountry(EditText e) {
        String n = e.getText().toString().replaceAll("\\D", "");
        return n.length() == 10 ? "91" + n : n;
    }

    private void sendSound() {
        if (source == null) {
            toast("Mundu video / photo select cheyandi");
            return;
        }
        final String mine = withCountry(myNumber), to = withCountry(number);
        final boolean linked = new File(getFilesDir(), "session.db").exists();
        if (to.length() < 11 || (!linked && mine.length() < 11)) {
            toast("Numbers ivvandi");
            return;
        }
        final Source s = source;
        final int mode = soundMode.getCheckedRadioButtonId() - 100;
        if (mode == 1 || (mode == 0 && !s.video)) {
            toast("Sound select cheyandi (video sound leda kotha audio)");
            return;
        }
        if (mode == 2 && newAudio == null) {
            toast("Audio file select cheyandi");
            return;
        }
        getPreferences(0).edit().putString("mine", myNumber.getText().toString())
                .putString("number", number.getText().toString()).apply();
        final File audio = mode == 0 ? s.file : newAudio;
        final long audioStart = mode == 0 ? start() : audioBar.getProgress() * 100L;
        final long from = start();
        final long length = s.video ? Math.max(500, Math.min(5000, end() - from)) : 10000;
        final RectF crop = new RectF(cropView.crop);
        final String dns = dnsServers();
        work("Sound sticker tayaru avutundi...", new Job() {
            public String run() throws Exception {
                File ogg = new File(getCacheDir(), "sound.ogg");
                File webp = new File(getCacheDir(), "sound.webp");
                int seconds = SoundSticker.ogg(audio, audioStart, length, ogg);
                byte[] sticker = Maker.sticker(s, style, crop, from, from + length);
                DataInputStream in = new DataInputStream(new FileInputStream(ogg));
                byte[] sound = new byte[(int) ogg.length()];
                in.readFully(sound);
                in.close();
                OutputStream out = new FileOutputStream(webp);
                out.write(SoundSticker.tag(sticker, sound));
                out.close();
                return runEngine(new ProcessBuilder(getApplicationInfo().nativeLibraryDir + "/libsender.so",
                        "-dir", getFilesDir().getPath(), "-dns", dns, "-phone", mine, "-to", to,
                        "-webp", webp.getPath(), "-ogg", ogg.getPath(), "-seconds", String.valueOf(seconds)));
            }
        });
    }

    private String dnsServers() {
        StringBuilder b = new StringBuilder();
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        LinkProperties p = cm.getActiveNetwork() == null ? null : cm.getLinkProperties(cm.getActiveNetwork());
        if (p != null) {
            for (java.net.InetAddress a : p.getDnsServers()) b.append(a.getHostAddress()).append(',');
        }
        return b.toString();
    }

    private String runEngine(ProcessBuilder builder) throws Exception {
        java.lang.Process process = builder.redirectErrorStream(true).start();
        BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream(), "UTF-8"));
        String line, last = "";
        while ((line = r.readLine()) != null) {
            android.util.Log.i("StickerEngine", line);
            last = line;
            if (line.startsWith("CODE ")) showCode(line.substring(5));
            else if (line.startsWith("STATUS ")) status(line.substring(7));
            else if (line.equals("OK")) return "Sound sticker pampanu ✅ Chat lo tap chesi chudandi";
            else if (line.startsWith("ERR ")) return line.substring(4);
        }
        return "Engine aagipoyindi: " + last;
    }

    private void showCode(final String code) {
        ui.post(new Runnable() {
            public void run() {
                ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE))
                        .setPrimaryClip(ClipData.newPlainText("code", code));
                new AlertDialog.Builder(MainActivity.this).setTitle("Pairing code: " + code)
                        .setMessage("Copy ayindi. WhatsApp > Linked devices > Link a device > "
                                + "Link with phone number lo paste cheyandi. Ee app close cheyakandi.")
                        .setPositiveButton("OK", null).show();
            }
        });
    }

    private void status(final String text) {
        ui.post(new Runnable() {
            public void run() {
                toast(text);
            }
        });
    }

    // ---------- actions ----------

    private void setRatio(float r) {
        cropView.ratio = r;
        cropView.reset();
    }

    private void customRatio() {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(24), 0, dp(24), 0);
        final EditText w = number("Width"), h = number("Height");
        row.addView(w, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(h, new LinearLayout.LayoutParams(0, -2, 1));
        new AlertDialog.Builder(this).setTitle("Custom ratio").setView(row)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        try {
                            float a = Float.parseFloat(w.getText().toString());
                            float b = Float.parseFloat(h.getText().toString());
                            if (a > 0 && b > 0) setRatio(a / b);
                        } catch (NumberFormatException e) {
                            toast("Numbers ivvandi");
                        }
                    }
                }).show();
    }

    private long start() {
        return startBar.getProgress() * 100L;
    }

    private long end() {
        return endBar.getProgress() * 100L;
    }

    private void trimChanged(int tenths) {
        if (source == null || !source.video) return;
        trimLabel.setText("Start " + time(start()) + "  →  End " + time(end()) + "   (" + time(end() - start()) + ")"
                + (end() - start() > 10000 ? "\nSticker lo modati 10 sec matrame" : ""));
        preview.clip = null;
        final long at = tenths * 100L;
        final Source s = source;
        final int id = ++frameRequest;
        seeker.execute(new Runnable() {
            public void run() {
                if (id != frameRequest) return;
                final Bitmap b = s.screenFrame(at);
                ui.post(new Runnable() {
                    public void run() {
                        if (id == frameRequest && b != null) cropView.setFrame(b);
                    }
                });
            }
        });
    }

    private void playClip() {
        if (source == null || !source.video) {
            toast("Mundu video select cheyandi");
            return;
        }
        final Source s = source;
        final RectF crop = new RectF(cropView.crop);
        final long from = start(), to = Math.min(end(), from + 10000);
        work("Preview ready avutundi...", new Job() {
            public String run() {
                final List<Bitmap> frames = new ArrayList<Bitmap>();
                for (long t = from; t < to; t += 125) {
                    Bitmap b = s.cropped(t, crop, 320);
                    if (b != null) frames.add(b);
                }
                ui.post(new Runnable() {
                    public void run() {
                        preview.clip = frames;
                        cropView.setVisibility(View.GONE);
                        preview.setVisibility(View.VISIBLE);
                    }
                });
                return null;
            }
        });
    }

    private void createSticker() {
        if (source == null) {
            toast("Mundu video / photo select cheyandi");
            return;
        }
        final Source s = source;
        final RectF crop = new RectF(cropView.crop);
        final long from = start(), to = end();
        work("Sticker create avutundi...", new Job() {
            public String run() throws Exception {
                packId = Packs.add(MainActivity.this, packId, Maker.sticker(s, style, crop, from, to));
                return "Sticker pack lo add ayindi";
            }
        });
    }

    private void createMany(final List<Uri> uris) {
        final float ratio = cropView.ratio;
        final long from = source != null && source.video ? start() : 0;
        final long length = source != null && source.video ? end() - start() : 3000;
        work(uris.size() + " stickers create avutunnayi...", new Job() {
            public String run() throws Exception {
                int ok = 0;
                String error = "";
                for (Uri u : uris) {
                    try {
                        Source s = Source.open(MainActivity.this, u, "batch.bin");
                        Bitmap f = s.frame(0);
                        RectF r = new RectF(0, 0, 1, 1);
                        if (ratio > 0) {
                            float src = f.getWidth() / (float) f.getHeight();
                            float w = ratio > src ? 1 : ratio / src, h = ratio > src ? src / ratio : 1;
                            r.set((1 - w) / 2, (1 - h) / 2, (1 + w) / 2, (1 + h) / 2);
                        }
                        long a = from < s.durationMs - 500 ? from : 0;
                        packId = Packs.add(MainActivity.this, packId, Maker.sticker(s, style, r, a, Math.min(s.durationMs, a + length)));
                        ok++;
                    } catch (Exception e) {
                        error = "\n" + e.getMessage();
                    }
                }
                return ok + "/" + uris.size() + " stickers add ayyayi" + error;
            }
        });
    }

    private void saveMp4() {
        if (source == null) {
            toast("Mundu video / photo select cheyandi");
            return;
        }
        final Source s = source;
        final int mode = soundMode.getCheckedRadioButtonId() - 100;
        if (mode == 2 && newAudio == null) {
            toast("Audio file select cheyandi");
            return;
        }
        if (mode == 0 && !s.video) {
            toast("Photo ki sound ledu. Mute leda Kotha audio select cheyandi");
            return;
        }
        final File audio = mode == 0 ? s.file : mode == 2 ? newAudio : null;
        final long audioStart = mode == 0 ? start() : audioBar.getProgress() * 100L;
        final long from = start();
        final long length = s.video ? Math.max(500, Math.min(5000, end() - from)) : audio != null ? 10000 : 3000;
        final RectF crop = new RectF(cropView.crop);
        work("MP4 ready avutundi...", new Job() {
            public String run() throws Exception {
                File tmp = new File(getCacheDir(), "out.mp4");
                Mp4Maker.make(s, style, crop, from, length, audio, audioStart, Color.BLACK, tmp);
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, "sticker_" + System.currentTimeMillis() + ".mp4");
                v.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
                v.put("relative_path", "Movies/StickerStudio");
                final Uri uri = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new IOException("Gallery lo save avvaledu");
                InputStream in = new FileInputStream(tmp);
                OutputStream out = getContentResolver().openOutputStream(uri);
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                in.close();
                out.close();
                ui.post(new Runnable() {
                    public void run() {
                        Intent send = new Intent(Intent.ACTION_SEND).setType("video/mp4")
                                .putExtra(Intent.EXTRA_STREAM, uri)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(send, "MP4 pampandi"));
                    }
                });
                return "Movies/StickerStudio lo save ayindi";
            }
        });
    }

    // ---------- packs ----------

    private Packs.Pack current() {
        List<Packs.Pack> list = Packs.load(this);
        Packs.Pack p = Packs.find(list, packId);
        if (p == null && !list.isEmpty()) {
            p = list.get(list.size() - 1);
            packId = p.id;
        }
        return p;
    }

    private void refreshPack() {
        Packs.Pack p = current();
        getPreferences(0).edit().putString("pack", packId).apply();
        packRow.removeAllViews();
        if (p == null) {
            packLabel.setText("Pack: inka stickers levu");
            return;
        }
        packLabel.setText("Pack: " + p.name + " (" + p.files.size() + "/30). Delete cheyadaniki sticker meeda tap.");
        for (int i = 0; i < p.files.size(); i++) {
            final int index = i;
            ImageView v = new ImageView(this);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4;
            v.setImageBitmap(BitmapFactory.decodeFile(new File(Packs.dir(this, p), p.files.get(i)).getPath(), o));
            v.setBackgroundColor(0xFF222B31);
            v.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    new AlertDialog.Builder(MainActivity.this).setMessage("Ee sticker delete cheyala?")
                            .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface d, int w) {
                                    try {
                                        Packs.remove(MainActivity.this, packId, index);
                                    } catch (Exception e) {
                                        toast(e.getMessage());
                                    }
                                    refreshPack();
                                }
                            }).setNegativeButton("Vaddu", null).show();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(72), dp(72));
            lp.rightMargin = dp(8);
            packRow.addView(v, lp);
        }
    }

    private void newPack() {
        final EditText name = new EditText(this);
        name.setHint("Pack name");
        new AlertDialog.Builder(this).setTitle("New pack").setView(name)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String n = name.getText().toString().trim();
                        try {
                            packId = Packs.create(MainActivity.this, n.length() == 0 ? "My Stickers" : n).id;
                        } catch (Exception e) {
                            toast(e.getMessage());
                        }
                        refreshPack();
                    }
                }).show();
    }

    private void switchPack() {
        final List<Packs.Pack> list = Packs.load(this);
        if (list.isEmpty()) return;
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = list.get(i).name + " (" + list.get(i).files.size() + ")";
        new AlertDialog.Builder(this).setTitle("Packs").setItems(names, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int i) {
                packId = list.get(i).id;
                refreshPack();
            }
        }).show();
    }

    private void addToWhatsApp() {
        Packs.Pack p = current();
        if (p == null || p.files.isEmpty()) {
            toast("Mundu sticker create cheyandi");
            return;
        }
        Intent i = new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");
        i.putExtra("sticker_pack_id", p.id);
        i.putExtra("sticker_pack_authority", StickerProvider.AUTHORITY);
        i.putExtra("sticker_pack_name", p.name);
        for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
            try {
                startActivityForResult(i.setPackage(pkg), ADD_WHATSAPP);
                return;
            } catch (ActivityNotFoundException ignored) {
            }
        }
        toast("WhatsApp kanipinchaledu");
    }

    // ---------- picking files ----------

    private void pick(String type, String[] mimes, int code, boolean many) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type);
        if (mimes != null) i.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
        if (many) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, code);
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        if (code == ADD_WHATSAPP) {
            String error = data == null ? null : data.getStringExtra("validation_error");
            if (error != null) {
                new AlertDialog.Builder(this).setTitle("WhatsApp error").setMessage(error)
                        .setPositiveButton("OK", null).show();
            }
            return;
        }
        if (result != RESULT_OK || data == null) return;
        if (code == PICK_MANY) {
            List<Uri> uris = new ArrayList<Uri>();
            ClipData clip = data.getClipData();
            if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            else if (data.getData() != null) uris.add(data.getData());
            if (!uris.isEmpty()) createMany(uris);
            return;
        }
        final Uri uri = data.getData();
        if (uri == null) return;
        if (code == PICK_MEDIA) {
            work("Load avutundi...", new Job() {
                public String run() throws Exception {
                    final Source s = Source.open(MainActivity.this, uri, "media_" + System.currentTimeMillis());
                    final Bitmap first = s.screenFrame(0);
                    ui.post(new Runnable() {
                        public void run() {
                            if (source != null) source.file.delete();
                            source = s;
                            preview.clip = null;
                            cropView.setFrame(first);
                            cropView.reset();
                            int max = s.video ? (int) Math.max(5, s.durationMs / 100) : 1;
                            startBar.setMax(max);
                            endBar.setMax(max);
                            startBar.setProgress(0);
                            endBar.setProgress(Math.min(max, 50));
                            if (s.video) trimChanged(0);
                            else trimLabel.setText("Photo ki trim avasaram ledu");
                        }
                    });
                    return null;
                }
            });
        } else if (code == PICK_AUDIO) {
            work("Audio load avutundi...", new Job() {
                public String run() throws Exception {
                    final File f = Source.copy(MainActivity.this, uri, "audio.bin");
                    android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
                    r.setDataSource(f.getPath());
                    String d = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                    r.release();
                    final long ms = d == null ? 0 : Long.parseLong(d);
                    ui.post(new Runnable() {
                        public void run() {
                            newAudio = f;
                            audioBar.setMax((int) Math.max(1, ms / 100 - 10));
                            audioBar.setProgress(0);
                            audioLabel.setText("Audio ready (" + time(ms) + "). Start point select cheyandi.");
                            soundMode.check(102);
                        }
                    });
                    return null;
                }
            });
        } else if (code == PICK_FONT) {
            try {
                File f = Source.copy(this, uri, "font_" + System.currentTimeMillis());
                Typeface t = Typeface.createFromFile(f);
                style.face = t;
                toast("Font load ayindi");
            } catch (Exception e) {
                toast("Ee file font kaadu");
            }
        }
    }

    // ---------- small helpers ----------

    private void work(String message, final Job job) {
        if (busy) return;
        busy = true;
        final ProgressDialog d = ProgressDialog.show(this, null, message, true, false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        new Thread() {
            public void run() {
                String result;
                try {
                    result = job.run();
                } catch (Throwable e) {
                    android.util.Log.e("StickerStudio", "job", e);
                    result = "Error: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                }
                final String message = result;
                ui.post(new Runnable() {
                    public void run() {
                        busy = false;
                        if (isDestroyed()) return;
                        d.dismiss();
                        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                        refreshPack();
                        if (message != null) toast(message);
                    }
                });
            }
        }.start();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static String time(long ms) {
        return String.format(java.util.Locale.US, "%.1fs", ms / 1000f);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private void title(String s) {
        TextView t = label(s);
        t.setTextSize(19);
        t.setTextColor(0xFF25D366);
        t.setPadding(0, dp(18), 0, dp(8));
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setPadding(0, dp(6), 0, dp(2));
        root.addView(t);
        return t;
    }

    private TextView hint(String s) {
        TextView t = label(s);
        t.setTextColor(0xFF8696A0);
        t.setTextSize(12);
        return t;
    }

    private EditText number(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return e;
    }

    private void button(LinearLayout parent, String s, final Runnable action) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setStateListAnimator(null);
        b.setPadding(dp(14), 0, dp(14), 0);
        b.setBackground(round(parent.getOrientation() == LinearLayout.VERTICAL ? 0xFF00A884 : 0xFF202C33));
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                parent.getOrientation() == LinearLayout.VERTICAL ? -1 : -2, dp(44));
        lp.setMargins(0, dp(4), dp(6), dp(4));
        parent.addView(b, lp);
    }

    private LinearLayout scrollRow() {
        HorizontalScrollView h = new HorizontalScrollView(this);
        LinearLayout row = new LinearLayout(this);
        h.addView(row);
        root.addView(h);
        return row;
    }

    private SeekBar seek(LinearLayout parent, int max, int value, final Pick pick) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(value);
        s.setPadding(dp(16), dp(10), dp(16), dp(10));
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int v, boolean user) {
                if (user) pick.on(v);
            }

            public void onStartTrackingTouch(SeekBar bar) {
            }

            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        parent.addView(s, new LinearLayout.LayoutParams(-1, -2));
        return s;
    }

    private void spinner(String[] items, final Pick pick) {
        Spinner s = new Spinner(this);
        s.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, items));
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            private boolean first = true;

            public void onItemSelected(AdapterView<?> a, View v, int i, long id) {
                if (!first) pick.on(i);
                first = false;
            }

            public void onNothingSelected(AdapterView<?> a) {
            }
        });
        root.addView(s);
    }

    private void colors(final Pick pick) {
        LinearLayout row = scrollRow();
        for (final int color : COLORS) {
            View v = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(color);
            g.setStroke(dp(2), 0xFF8696A0);
            v.setBackground(g);
            v.setOnClickListener(new View.OnClickListener() {
                public void onClick(View view) {
                    pick.on(color);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
            lp.setMargins(0, dp(4), dp(10), dp(4));
            row.addView(v, lp);
        }
    }
}
