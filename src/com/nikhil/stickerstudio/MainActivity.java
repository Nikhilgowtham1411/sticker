package com.nikhil.stickerstudio;

import android.app.*;
import android.content.*;
import android.content.ContentValues;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.os.Environment;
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
    private final List<String> batchPackIds = new ArrayList<String>();
    private int batchAddIndex = 0;
    private boolean batchAddActive = false;
    private String batchMode = "stickers";
    private volatile int frameRequest;
    private boolean busy;
    private MediaPlayer previewPlayer;
    private boolean previewAudioActive;
    private long previewAudioStart, previewAudioEnd;
    private final Runnable previewAudioGuard = new Runnable() {
        public void run() {
            if (previewPlayer == null || !previewAudioActive) return;
            try {
                if (previewPlayer.isPlaying() && previewPlayer.getCurrentPosition() >= previewAudioEnd) {
                    previewPlayer.seekTo((int) previewAudioStart);
                }
                ui.postDelayed(this, 80);
            } catch (IllegalStateException ignored) { }
        }
    };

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
        header.setPadding(dp(18), dp(14), dp(18), dp(12));
        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(this);
        name.setText("STICKER STUDIO");
        name.setTextSize(18);
        name.setLetterSpacing(0.06f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(Color.WHITE);
        TextView subtitle = new TextView(this);
        subtitle.setText("Create • Edit • Share");
        subtitle.setTextSize(11);
        subtitle.setTextColor(0xFF9BAAB3);
        brand.addView(name);
        brand.addView(subtitle);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        Button addMedia = new Button(this);
        addMedia.setText("+  Import");
        addMedia.setTextSize(13);
        addMedia.setAllCaps(false);
        addMedia.setTypeface(Typeface.DEFAULT_BOLD);
        addMedia.setTextColor(Color.WHITE);
        addMedia.setStateListAnimator(null);
        addMedia.setBackground(round(0xFF16A085));
        addMedia.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                pick("*/*", new String[]{"video/*", "image/*"}, PICK_MEDIA, false);
            }
        });
        header.addView(addMedia, new LinearLayout.LayoutParams(-2, dp(44)));
        screen.addView(header);

        FrameLayout stage = new FrameLayout(this);
        stage.setBackground(round(0xFF17232B));
        stage.setClipToOutline(true);
        cropView = new CropView(this);
        preview = new PreviewView(this, style, cropView);
        stage.addView(cropView);
        stage.addView(preview);
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(-1, 0, 10);
        stageLp.setMargins(dp(14), dp(4), dp(14), dp(8));
        screen.addView(stage, stageLp);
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
        pages.setPadding(dp(14), dp(8), dp(14), dp(28));
        scroll.addView(pages);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 10));

        tab("Crop");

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
        hint("Crop box ni drag cheyyandi. Video upload ayyaka Trim tab lo preview + sound play avutayi.");

        tab("Trim");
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
        button(root, "▶  Play video + original audio", new Runnable() {
            public void run() {
                playClip();
            }
        });

        
        tab("Sound");
        soundMode = new RadioGroup(this);
        String[] modes = {"Original video audio (default)", "Mute video", "Replace with audio file"};
        for (int i = 0; i < modes.length; i++) {
            RadioButton r = new RadioButton(this);
            r.setId(100 + i);
            r.setText(modes[i]);
            r.setTextColor(Color.WHITE);
            soundMode.addView(r);
        }
        soundMode.check(100);
        soundMode.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                if (checkedId == 101) {
                    stopPreviewAudio();
                } else if (checkedId == 100 && source != null && source.video) {
                    startPreviewAudio(source, start(), end());
                } else if (checkedId == 102 && newAudio != null) {
                    startReplacementAudio(newAudio, audioBar.getProgress() * 100L,
                            Math.max(500, Math.min(10000, end() - start())));
                }
            }
        });
        root.addView(soundMode);
        button(root, "＋  Choose replacement audio", new Runnable() {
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
        button(root, "Export video for WhatsApp sound sticker", new Runnable() {
            public void run() {
                exportSoundVideo();
            }
        });
        button(root, "Create sound sticker → WhatsApp pack", new Runnable() {
            public void run() {
                createSoundSticker();
            }
        });
        LinearLayout batchModes = scrollRow();
        button(batchModes, "STICKERS", new Runnable() {
            public void run() { batchMode = "stickers"; toast("Sticker mode: 10-sec clips / 30 per pack"); }
        });
        button(batchModes, "GIFS", new Runnable() {
            public void run() { batchMode = "gifs"; toast("GIF mode: 30-sec WhatsApp-ready video clips"); }
        });
        button(root, "✂  Create all clips from long video", new Runnable() {
            public void run() {
                if ("gifs".equals(batchMode)) createAllGifs();
                else createAllSoundStickers();
            }
        });
        hint("Maximum source length: 300 minutes. Stickers: 10 sec each, 30 per pack. GIF mode exports 30-sec MP4 clips that WhatsApp can send as GIF-style videos.");

        tab("Text");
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
                preview.invalidate();
            }
        });
        button(root, "▰  Text background on / off", new Runnable() {
            public void run() {
                style.textBackground = !style.textBackground;
                preview.invalidate();
                toast(style.textBackground ? "Text background on" : "Text background off");
            }
        });
        button(root, "✦  Text shadow on / off", new Runnable() {
            public void run() {
                style.textShadow = !style.textShadow;
                preview.invalidate();
                toast(style.textShadow ? "Text shadow on" : "Text shadow off");
            }
        });
        button(root, "Center text", new Runnable() {
            public void run() {
                style.textX = .5f;
                style.textY = .82f;
                preview.invalidate();
            }
        });
        hint("Text ni preview meeda drag chesi position set cheyyandi. Font, color, outline, shadow, background and 15 animation styles.");

        
        tab("Border");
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

        
        tab("Pack");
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
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setStateListAnimator(null);
        b.setPadding(dp(18), 0, dp(18), 0);
        b.setBackground(round(0xFF202E37));
        b.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                select(index);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(42));
        lp.rightMargin = dp(6);
        tabBar.addView(b, lp);
        tabs.add(b);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(12), dp(14), dp(14));
        root.setBackground(round(0xFF14212A));
        LinearLayout.LayoutParams panelLp = new LinearLayout.LayoutParams(-1, -2);
        panelLp.setMargins(0, dp(4), 0, dp(8));
        pages.addView(root, panelLp);
        panels.add(root);
    }

    private void select(int index) {
        for (int i = 0; i < panels.size(); i++) {
            panels.get(i).setVisibility(i == index ? View.VISIBLE : View.GONE);
            tabs.get(i).setBackground(round(i == index ? 0xFF16A085 : 0xFF202E37));
        }
        boolean cropping = index == 0;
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

    private void createSoundSticker() {
        if (source == null) {
            toast("Mundu video / photo select cheyandi");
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
        final File audio = mode == 0 ? s.file : newAudio;
        final long audioStart = mode == 0 ? start() : audioBar.getProgress() * 100L;
        final long from = start();
        final long requestedLength = s.video ? Math.max(500, Math.min(10000, end() - from)) : 10000;
        final RectF crop = new RectF(cropView.crop);
        work("Sound sticker pack tayaru avutundi...", new Job() {
            public String run() throws Exception {
                File ogg = new File(getCacheDir(), "sound_" + System.currentTimeMillis() + ".opus");
                byte[] webp = Maker.sticker(s, style, crop, from, from + requestedLength);
                long animationMs = WebpAnim.durationMs(webp);
                if (animationMs <= 0 || animationMs > 10000) {
                    throw new IOException("Sticker animation duration must be 10 seconds or less");
                }
                int durationMs = SoundSticker.ogg(audio, audioStart, animationMs, ogg);
                byte[] sound = new byte[(int) ogg.length()];
                DataInputStream in = new DataInputStream(new FileInputStream(ogg));
                try { in.readFully(sound); } finally { in.close(); }
                if (sound.length < 4 || sound[0] != 'O' || sound[1] != 'g'
                        || sound[2] != 'g' || sound[3] != 'S') {
                    ogg.delete();
                    throw new IOException("Generated audio is not a valid Ogg/Opus container");
                }
                if (sound.length > 256 * 1024 || durationMs > 10000) {
                    ogg.delete();
                    throw new IOException("WhatsApp sound limit: maximum 256 KB and 10 seconds");
                }
                byte[] taggedWebp = SoundSticker.tag(webp, sound);
                packId = Packs.add(MainActivity.this, packId, taggedWebp);
                Packs.Pack p = Packs.find(Packs.load(MainActivity.this), packId);
                if (p == null || p.files.isEmpty()) throw new IOException("Sticker pack save avvaledu");
                String stickerName = p.files.get(p.files.size() - 1);
                String audioName = stickerName.substring(0, stickerName.lastIndexOf('.')) + ".opus";
                File audioOut = new File(Packs.dir(MainActivity.this, p), audioName);
                FileOutputStream out = new FileOutputStream(audioOut);
                try { out.write(sound); } finally { out.close(); }
                List<Packs.Pack> updated = Packs.load(MainActivity.this);
                Packs.Pack updatedPack = Packs.find(updated, p.id);
                if (updatedPack != null) {
                    updatedPack.version++;
                    Packs.save(MainActivity.this, updated);
                }
                ogg.delete();
                android.util.Log.i("StickerStudio", "Sound attached: " + audioName
                        + ", bytes=" + sound.length + ", durationMs=" + durationMs);
                return "Sound sticker ready (" + durationMs + " ms, " + sound.length
                        + " bytes). Add it to WhatsApp, then tap the speaker icon to test.";
            }
        });
    }

    /** Split up to 300 minutes into 10-second sound stickers; Packs.add rolls over at 30. */
    private void createAllSoundStickers() {
        if (source == null || !source.video) { toast("Long video select cheyandi"); return; }
        final Source s = source;
        final long duration = Math.min(s.durationMs, 300L * 60L * 1000L);
        if (duration < 1000) { toast("Video at least 1 second undali"); return; }
        final RectF crop = new RectF(cropView.crop);
        final String initialPack = packId;
        batchPackIds.clear();
        work("Preparing 10-sec sticker packs...", new Job() {
            public String run() throws Exception {
                int created = 0, failed = 0;
                long at = 0;
                String activePack = initialPack;
                while (at < duration) {
                    long length = Math.min(10000, duration - at);
                    if (length < 1000) { at = Math.max(0, duration - 1000); length = duration - at; }
                    File ogg = new File(getCacheDir(), "batch_sound_" + System.nanoTime() + ".opus");
                    try {
                        byte[] webp = Maker.sticker(s, style, crop, at, at + length);
                        long animationMs = WebpAnim.durationMs(webp);
                        if (animationMs <= 0 || animationMs > 10000) throw new IOException("Invalid sticker duration");
                        int audioMs = SoundSticker.ogg(s.file, at, animationMs, ogg);
                        byte[] sound = new byte[(int) ogg.length()];
                        DataInputStream in = new DataInputStream(new FileInputStream(ogg));
                        try { in.readFully(sound); } finally { in.close(); }
                        if (sound.length < 4 || sound[0] != 'O' || sound[1] != 'g' || sound[2] != 'g' ||
                                sound[3] != 'S' || sound.length > 256 * 1024 || audioMs > 10000)
                            throw new IOException("Audio validation failed at " + time(at));
                        activePack = Packs.add(MainActivity.this, activePack, SoundSticker.tag(webp, sound));
                        if (!batchPackIds.contains(activePack)) batchPackIds.add(activePack);
                        Packs.Pack p = Packs.find(Packs.load(MainActivity.this), activePack);
                        if (p == null || p.files.isEmpty()) throw new IOException("Sticker pack save avvaledu");
                        String stickerName = p.files.get(p.files.size() - 1);
                        String audioName = stickerName.substring(0, stickerName.lastIndexOf('.')) + ".opus";
                        File audioOut = new File(Packs.dir(MainActivity.this, p), audioName);
                        FileOutputStream out = new FileOutputStream(audioOut);
                        try { out.write(sound); } finally { out.close(); }
                        created++;
                    } catch (Exception e) {
                        failed++;
                        android.util.Log.e("StickerStudio", "Batch clip failed at " + at, e);
                    } finally { ogg.delete(); }
                    at += length;
                }
                packId = activePack;
                return created + " stickers created, " + failed + " failed across " + batchPackIds.size() +
                        " pack(s). Pack tab lo review chesi Add to WhatsApp tap cheyandi.";
            }
        });
    }

    /** Export silent, WhatsApp-GIF-ready clips. WhatsApp's GIF toggle requires clips under six seconds. */
    private void createAllGifs() {
        if (source == null || !source.video) { toast("Long video select cheyandi"); return; }
        final Source s = source;
        final long duration = Math.min(s.durationMs, 300L * 60L * 1000L);
        if (duration < 1000) { toast("Video at least 1 second undali"); return; }
        final RectF crop = new RectF(cropView.crop);
        work("Creating silent WhatsApp GIF clips...", new Job() {
            public String run() throws Exception {
                final long clipMs = 5000L;
                int made = 0, failed = 0;
                long total = (duration + clipMs - 1) / clipMs;
                for (long at = 0; at < duration; at += clipMs) {
                    long length = Math.min(clipMs, duration - at);
                    if (length < 500) break;
                    File temp = new File(getCacheDir(), "wa_gif_" + System.nanoTime() + ".mp4");
                    Uri saved = null;
                    try {
                        // Null audioFile is deliberate: WhatsApp GIFs are silent.
                        Mp4Maker.make(s, style, crop, at, length, null, 0, Color.BLACK, temp);
                        ContentValues values = new ContentValues();
                        values.put(MediaStore.MediaColumns.DISPLAY_NAME,
                                String.format(java.util.Locale.US, "StickerStudio_GIF_%04d.mp4", made + 1));
                        values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
                        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/StickerStudio/GIFs");
                        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                        saved = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
                        if (saved == null) throw new IOException("Gallery item create avvaledu");
                        InputStream in = new FileInputStream(temp);
                        OutputStream out = getContentResolver().openOutputStream(saved);
                        if (out == null) throw new IOException("Gallery output open avvaledu");
                        try {
                            byte[] buffer = new byte[65536];
                            int n;
                            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
                        } finally {
                            in.close();
                            out.close();
                        }
                        ContentValues ready = new ContentValues();
                        ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                        getContentResolver().update(saved, ready, null, null);
                        made++;
                    } catch (Exception e) {
                        failed++;
                        if (saved != null) getContentResolver().delete(saved, null, null);
                        android.util.Log.e("StickerStudio", "WhatsApp GIF clip failed at " + at, e);
                    } finally {
                        temp.delete();
                    }
                }
                return made + " silent clips saved to Movies/StickerStudio/GIFs (" + failed +
                        " failed). WhatsApp > Chat > Attach > Gallery > select a clip > tap GIF > Send. " +
                        "Each clip is under 6 seconds for WhatsApp GIF mode.";
            }
        });
    }

    // Export a square H.264/AAC video for WhatsApp's own sound-sticker editor.
    private void exportSoundVideo() {
        if (source == null) {
            toast("Mundu video / photo select cheyandi");
            return;
        }
        final Source s = source;
        final int mode = soundMode.getCheckedRadioButtonId() - 100;
        if (mode == 1) {
            toast("Sound mode mute lo undi. Original audio or replacement audio select cheyandi");
            return;
        }
        if (mode == 2 && newAudio == null) {
            toast("Replacement audio file select cheyandi");
            return;
        }
        if (mode == 0 && !s.video) {
            toast("Photo ki replacement audio select cheyandi");
            return;
        }
        final File audio = mode == 0 ? s.file : newAudio;
        final long audioStart = mode == 0 ? start() : audioBar.getProgress() * 100L;
        final long from = start();
        final long length = s.video ? Math.max(1000, Math.min(10000, end() - from)) : 5000;
        final RectF crop = new RectF(cropView.crop);
        work("Sound video export avutundi...", new Job() {
            public String run() throws Exception {
                File temp = new File(getCacheDir(), "wa_sound_" + System.currentTimeMillis() + ".mp4");
                Mp4Maker.make(s, style, crop, from, length, audio, audioStart, Color.TRANSPARENT, temp);
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, "StickerStudio_Sound_" + System.currentTimeMillis() + ".mp4");
                values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/StickerStudio");
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri saved = getContentResolver().insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
                if (saved == null) throw new IOException("Gallery lo save cheyyalekapoyanu");
                InputStream in = new FileInputStream(temp);
                OutputStream out = getContentResolver().openOutputStream(saved);
                try {
                    byte[] buffer = new byte[65536];
                    int n;
                    while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
                } finally {
                    in.close();
                    if (out != null) out.close();
                    temp.delete();
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(saved, ready, null, null);
                final Uri shareUri = saved;
                ui.post(new Runnable() {
                    public void run() {
                        Intent send = new Intent(Intent.ACTION_SEND);
                        send.setType("video/mp4");
                        send.putExtra(Intent.EXTRA_STREAM, shareUri);
                        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(send, "Open / share exported sound video"));
                    }
                });
                return "MP4 Gallery > Movies/StickerStudio lo save ayindi. WhatsApp lo sticker tray open chesi + / Create sticker > Gallery video select cheyyandi. WhatsApp editor lo sound/audio option kanipisthe enable chesi sticker send cheyyandi.";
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
        stopPreviewAudio();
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
                        startPreviewAudio(s, from, to);
                    }
                });
                return null;
            }
        });
    }

    private void startPreviewAudio(final Source s, final long from, final long to) {
        stopPreviewAudio();
        if (!s.video || s.file == null) return;
        previewAudioActive = true;
        previewAudioStart = from;
        previewAudioEnd = to;
        try {
            previewPlayer = new MediaPlayer();
            previewPlayer.setDataSource(s.file.getAbsolutePath());
            previewPlayer.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                public void onPrepared(MediaPlayer player) {
                    if (!previewAudioActive || source != s) {
                        stopPreviewAudio();
                        return;
                    }
                    player.setOnSeekCompleteListener(new MediaPlayer.OnSeekCompleteListener() {
                        public void onSeekComplete(MediaPlayer mp) {
                            if (!previewAudioActive || source != s) return;
                            // Start both clocks in the same UI callback after the audio seek completes.
                            preview.startClipNow();
                            mp.start();
                            ui.removeCallbacks(previewAudioGuard);
                            ui.post(previewAudioGuard);
                        }
                    });
                    player.seekTo((int) from);
                }
            });
            previewPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer player) {
                    if (!previewAudioActive || source != s) return;
                    try {
                        player.seekTo((int) from);
                        preview.startClipNow();
                        player.start();
                    } catch (IllegalStateException ignored) { }
                }
            });
            previewPlayer.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                public boolean onError(MediaPlayer player, int what, int extra) {
                    stopPreviewAudio();
                    toast("Ee video audio preview play avvaledu. Video file check cheyyandi.");
                    return true;
                }
            });
            previewPlayer.prepareAsync();
        } catch (Exception e) {
            stopPreviewAudio();
            toast("Audio preview start avvaledu: " + e.getMessage());
        }
    }

    private void startReplacementAudio(File audio, long from, long length) {
        stopPreviewAudio();
        previewAudioActive = true;
        previewAudioStart = from;
        previewAudioEnd = from + length;
        try {
            previewPlayer = new MediaPlayer();
            previewPlayer.setDataSource(audio.getAbsolutePath());
            previewPlayer.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                public void onPrepared(MediaPlayer player) {
                    if (!previewAudioActive) { stopPreviewAudio(); return; }
                    player.seekTo((int) previewAudioStart);
                    player.start();
                    ui.removeCallbacks(previewAudioGuard);
                    ui.post(previewAudioGuard);
                }
            });
            previewPlayer.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                public void onCompletion(MediaPlayer player) {
                    if (!previewAudioActive) return;
                    try { player.seekTo((int) previewAudioStart); player.start(); }
                    catch (IllegalStateException ignored) { }
                }
            });
            previewPlayer.prepareAsync();
        } catch (Exception e) {
            stopPreviewAudio();
            toast("Replacement audio preview start avvaledu");
        }
    }

    private void stopPreviewAudio() {
        previewAudioActive = false;
        ui.removeCallbacks(previewAudioGuard);
        if (previewPlayer != null) {
            try { previewPlayer.stop(); } catch (Exception ignored) { }
            try { previewPlayer.release(); } catch (Exception ignored) { }
            previewPlayer = null;
        }
    }

    @Override
    protected void onPause() {
        stopPreviewAudio();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopPreviewAudio();
        seeker.shutdownNow();
        super.onDestroy();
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
        if (!batchPackIds.isEmpty()) {
            batchAddActive = true;
            batchAddIndex = 0;
            confirmNextBatchPack();
            return;
        }
        Packs.Pack p = current();
        if (p == null || p.files.isEmpty()) { toast("Mundu sticker create cheyandi"); return; }
        launchPackToWhatsApp(p);
    }

    private void confirmNextBatchPack() {
        while (batchAddIndex < batchPackIds.size()) {
            final Packs.Pack p = Packs.find(Packs.load(this), batchPackIds.get(batchAddIndex));
            final int shown = batchAddIndex + 1;
            if (p == null || p.files.isEmpty()) { batchAddIndex++; continue; }
            new AlertDialog.Builder(this).setTitle("Add pack " + shown + "/" + batchPackIds.size() + " to WhatsApp?")
                    .setMessage(p.name + " • " + p.files.size() + "/30 stickers")
                    .setPositiveButton("Yes", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { launchPackToWhatsApp(p); }
                    }).setNegativeButton("No", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { batchAddIndex++; confirmNextBatchPack(); }
                    }).setOnCancelListener(new DialogInterface.OnCancelListener() {
                        public void onCancel(DialogInterface d) { batchAddIndex++; confirmNextBatchPack(); }
                    }).show();
            return;
        }
        batchAddActive = false;
        toast("All selected pack prompts completed.");
    }

    private void launchPackToWhatsApp(Packs.Pack p) {
        Intent i = new Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK");
        i.putExtra("sticker_pack_id", p.id);
        i.putExtra("sticker_pack_authority", StickerProvider.AUTHORITY);
        i.putExtra("sticker_pack_name", p.name);
        for (String pkg : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
            try { startActivityForResult(i.setPackage(pkg), ADD_WHATSAPP); return; }
            catch (ActivityNotFoundException ignored) { }
        }
        toast("WhatsApp kanipinchaledu");
        if (batchAddActive) { batchAddIndex++; confirmNextBatchPack(); }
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
            if (error != null) new AlertDialog.Builder(this).setTitle("WhatsApp error").setMessage(error)
                    .setPositiveButton("OK", null).show();
            if (batchAddActive) { batchAddIndex++; ui.post(new Runnable() {
                public void run() { confirmNextBatchPack(); }
            }); }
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
                            endBar.setProgress(Math.min(max, 100));
                            if (s.video) {
                                soundMode.check(100);
                                select(1);
                                trimChanged(0);
                                playClip();
                            } else {
                                trimLabel.setText("Photo ki trim avasaram ledu");
                                select(0);
                            }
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
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(10), 0, dp(4));
        root.addView(t);
        return t;
    }

    private TextView hint(String s) {
        TextView t = label(s);
        t.setTextColor(0xFF8696A0);
        t.setTextSize(12);
        t.setTypeface(Typeface.DEFAULT);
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
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setStateListAnimator(null);
        b.setPadding(dp(14), 0, dp(14), 0);
        boolean primary = s.contains("WhatsApp") || s.contains("Sticker create") || s.contains("Play video");
        b.setBackground(round(primary ? 0xFF16A085 : (parent.getOrientation() == LinearLayout.VERTICAL ? 0xFF263640 : 0xFF202E37)));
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
