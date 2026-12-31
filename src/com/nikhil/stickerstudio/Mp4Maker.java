package com.nikhil.stickerstudio;

import android.graphics.*;
import android.media.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** 512x512 H.264 video with optional AAC sound. */
final class Mp4Maker {
    private static final int SIZE = 512, FPS = 12;

    static final class Pcm {
        byte[] data;
        int rate, channels;
    }

    private static final class Sample {
        byte[] data;
        long pts;
        int flags;
    }

    static final class Track {
        MediaFormat format;
        final List<Sample> samples = new ArrayList<Sample>();
    }

    interface Feeder {
        /** Fill one input buffer and queue it. Returns false after queueing end of stream. */
        boolean feed(MediaCodec codec, int index);
    }

    static void make(final Source src, final Style st, final RectF crop, final long startMs, long lengthMs,
                     File audioFile, long audioStartMs, final int background, File out) throws Exception {
        make(src, st, crop, startMs, lengthMs, audioFile, audioStartMs, background, 1.0f, out);
    }

    /** speed=2 samples source twice as fast while keeping the requested output duration. */
    static void make(final Source src, final Style st, final RectF crop, final long startMs, long lengthMs,
                     File audioFile, long audioStartMs, final int background, final float speed, File out) throws Exception {
        Pcm pcm = null;
        if (audioFile != null) {
            pcm = decode(audioFile, audioStartMs, lengthMs);
            if (pcm == null) throw new Exception("Aa file lo sound ledu. Mute select cheyandi leda vere audio pettandi.");
            if (!src.video) lengthMs = Math.max(1000, pcm.data.length / 2 / pcm.channels * 1000L / pcm.rate);
        }

        final int frames = (int) Math.max(1, lengthMs * FPS / 1000);
        MediaFormat vf = MediaFormat.createVideoFormat("video/avc", SIZE, SIZE);
        vf.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        vf.setInteger(MediaFormat.KEY_BIT_RATE, 650000);
        vf.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
        vf.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
        final Bitmap canvas = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        final int[] pixels = new int[SIZE * SIZE];
        Track video = encode("video/avc", vf, new Feeder() {
            int i = 0;
            Bitmap last;

            public boolean feed(MediaCodec codec, int index) {
                if (i >= frames) {
                    codec.queueInputBuffer(index, 0, 0, i * 1000000L / FPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    return false;
                }
                float sec = i / (float) FPS;
                Bitmap in = src.cropped(startMs + (long) (sec * 1000 * speed), crop, SIZE);
                if (in == null) in = last != null ? last : src.cropped(startMs + (long) (sec * 1000 * speed), crop, SIZE);
                last = in;
                canvas.eraseColor(background);
                st.draw(new Canvas(canvas), SIZE, in, null, sec);
                canvas.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE);
                toYuv(pixels, codec.getInputImage(index));
                codec.queueInputBuffer(index, 0, SIZE * SIZE * 3 / 2, i * 1000000L / FPS, 0);
                i++;
                return true;
            }
        });

        Track audio = null;
        if (pcm != null) {
            final Pcm a = pcm;
            MediaFormat af = MediaFormat.createAudioFormat("audio/mp4a-latm", a.rate, a.channels);
            af.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            af.setInteger(MediaFormat.KEY_BIT_RATE, 128000);
            audio = encode("audio/mp4a-latm", af, new Feeder() {
                int off = 0;

                public boolean feed(MediaCodec codec, int index) {
                    long pts = off / 2 / a.channels * 1000000L / a.rate;
                    if (off >= a.data.length) {
                        codec.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        return false;
                    }
                    ByteBuffer b = codec.getInputBuffer(index);
                    b.clear();
                    int frame = 2 * a.channels;
                    int n = Math.min(b.remaining() / frame * frame, a.data.length - off);
                    b.put(a.data, off, n);
                    codec.queueInputBuffer(index, 0, n, pts, 0);
                    off += n;
                    return true;
                }
            });
        }

        MediaMuxer mux = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        int vi = mux.addTrack(video.format);
        int ai = audio == null ? -1 : mux.addTrack(audio.format);
        mux.start();
        write(mux, vi, video);
        if (audio != null) write(mux, ai, audio);
        mux.stop();
        mux.release();
    }

    static void write(MediaMuxer mux, int track, Track t) {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        for (Sample s : t.samples) {
            info.set(0, s.data.length, s.pts, s.flags);
            mux.writeSampleData(track, ByteBuffer.wrap(s.data), info);
        }
    }

    static Track encode(String mime, MediaFormat format, Feeder feeder) throws Exception {
        MediaCodec codec = MediaCodec.createEncoderByType(mime);
        Track t = new Track();
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean feeding = true;
            long idleSince = System.currentTimeMillis();
            while (true) {
                if (feeding) {
                    int in = codec.dequeueInputBuffer(10000);
                    if (in >= 0) feeding = feeder.feed(codec, in);
                }
                int o = codec.dequeueOutputBuffer(info, 10000);
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    t.format = codec.getOutputFormat();
                } else if (o >= 0) {
                    idleSince = System.currentTimeMillis();
                    if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        ByteBuffer b = codec.getOutputBuffer(o);
                        b.position(info.offset);
                        Sample s = new Sample();
                        s.data = new byte[info.size];
                        b.get(s.data);
                        s.pts = info.presentationTimeUs;
                        s.flags = info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME;
                        t.samples.add(s);
                    }
                    codec.releaseOutputBuffer(o, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                } else if (!feeding && System.currentTimeMillis() - idleSince > 8000) {
                    throw new IOException("Encoder aagipoyindi");
                }
            }
        } finally {
            codec.release();
        }
        return t;
    }

    private static void toYuv(int[] argb, Image img) {
        Image.Plane[] p = img.getPlanes();
        ByteBuffer yb = p[0].getBuffer(), ub = p[1].getBuffer(), vb = p[2].getBuffer();
        int yr = p[0].getRowStride(), yp = p[0].getPixelStride();
        int ur = p[1].getRowStride(), up = p[1].getPixelStride();
        int vr = p[2].getRowStride(), vp = p[2].getPixelStride();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int c = argb[y * SIZE + x];
                int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                yb.put(y * yr + x * yp, (byte) (((66 * r + 129 * g + 25 * b + 128) >> 8) + 16));
                if ((x & 1) == 0 && (y & 1) == 0) {
                    ub.put(y / 2 * ur + x / 2 * up, (byte) (((-38 * r - 74 * g + 112 * b + 128) >> 8) + 128));
                    vb.put(y / 2 * vr + x / 2 * vp, (byte) (((112 * r - 94 * g - 18 * b + 128) >> 8) + 128));
                }
            }
        }
    }

    /** 16-bit PCM of [startMs, startMs+lengthMs], or null when the file has no audio. */
    static Pcm decode(File f, long startMs, long lengthMs) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        ex.setDataSource(f.getPath());
        MediaFormat format = null;
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat m = ex.getTrackFormat(i);
            if (m.getString(MediaFormat.KEY_MIME).startsWith("audio/")) {
                ex.selectTrack(i);
                format = m;
                break;
            }
        }
        if (format == null) {
            ex.release();
            return null;
        }
        MediaCodec codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
        codec.configure(format, null, null, 0);
        codec.start();
        long from = startMs * 1000, to = (startMs + lengthMs) * 1000;
        ex.seekTo(from, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
        int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
        int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
        boolean floats = false, inputDone = false;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        long idleSince = System.currentTimeMillis();
        while (System.currentTimeMillis() - idleSince < 5000) {
            if (!inputDone) {
                int in = codec.dequeueInputBuffer(10000);
                if (in >= 0) {
                    int n = ex.readSampleData(codec.getInputBuffer(in), 0);
                    if (n < 0 || ex.getSampleTime() > to) {
                        codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inputDone = true;
                    } else {
                        codec.queueInputBuffer(in, 0, n, ex.getSampleTime(), 0);
                        ex.advance();
                    }
                }
            }
            int o = codec.dequeueOutputBuffer(info, 10000);
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat m = codec.getOutputFormat();
                rate = m.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                channels = m.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                floats = m.containsKey("pcm-encoding") && m.getInteger("pcm-encoding") == 4;
            } else if (o >= 0) {
                idleSince = System.currentTimeMillis();
                if (info.size > 0) {
                    ByteBuffer b = codec.getOutputBuffer(o);
                    b.position(info.offset);
                    b.limit(info.offset + info.size);
                    b.order(java.nio.ByteOrder.nativeOrder());
                    int bytes = floats ? 4 : 2;
                    int frameBytes = bytes * channels;
                    int frames = info.size / frameBytes;
                    int first = (int) Math.max(0, Math.ceil((from - info.presentationTimeUs) * rate / 1000000.0));
                    int last = (int) Math.min(frames, Math.ceil((to - info.presentationTimeUs) * rate / 1000000.0));
                    int keep = Math.min(2, channels);
                    for (int frame = first; frame < last; frame++) {
                        b.position(info.offset + frame * frameBytes);
                        for (int ch = 0; ch < channels; ch++) {
                            int v = floats ? (int) (Math.max(-1, Math.min(1, b.getFloat())) * 32767) : b.getShort();
                            if (ch < keep) {
                                out.write(v & 255);
                                out.write((v >> 8) & 255);
                            }
                        }
                    }
                }
                codec.releaseOutputBuffer(o, false);
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
            }
        }
        codec.release();
        ex.release();
        if (out.size() == 0) return null;
        Pcm p = new Pcm();
        p.data = out.toByteArray();
        p.rate = rate;
        p.channels = Math.min(2, channels);
        return p;
    }
}
