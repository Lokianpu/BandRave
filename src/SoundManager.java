import javax.sound.sampled.*;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.util.IdentityHashMap;

/**
 * BandRave — audio back-end.
 *
 * Responsibilities:
 *  • Load and play the song's WAV clip.
 *  • Provide a precise playback-position clock for the engine.
 *  • Play synthesised SFX (miss sound) without blocking the game loop.
 */
public class SoundManager {

    private Clip musicClip;

    // PCM data & format keyed by clip instance (for pitch-shifted async playback)
    private final IdentityHashMap<Clip, byte[]>       storedPcm = new IdentityHashMap<>();
    private final IdentityHashMap<Clip, AudioFormat>  storedFmt = new IdentityHashMap<>();

    private final Clip missClip;

    public SoundManager() {
        missClip = buildToneClip(220f, 130);
    }

    // ── Music ────────────────────────────────────────────────────────────

    /**
     * Load a WAV file for playback.
     * @return true on success, false if the file cannot be opened.
     */
    public boolean loadMusic(String filePath) {
        try {
            AudioInputStream ais = AudioSystem.getAudioInputStream(new File(filePath));
            musicClip = AudioSystem.getClip();
            musicClip.open(ais);
            return true;
        } catch (Exception e) {
            System.err.println("SoundManager: could not load \"" + filePath + "\" — " + e.getMessage());
            return false;
        }
    }

    /**
     * Start music from position 0 and return the wall-clock origin (ms) at
     * which clip position 0 occurred, accounting for hardware-buffer latency.
     * The engine uses this value so its clock stays in lock-step with the audio.
     */
    public long startMusicAndGetOriginMs() {
        if (musicClip == null) return System.currentTimeMillis();
        musicClip.setMicrosecondPosition(0);
        musicClip.start();
        long clipOffsetUs = musicClip.getMicrosecondPosition();
        long wallNow      = System.currentTimeMillis();
        return wallNow - clipOffsetUs / 1000;
    }

    /**
     * Current music playback position in milliseconds.
     * Returns -1 if no clip is loaded (engine falls back to wall clock).
     */
    public long getMusicPositionMs() {
        if (musicClip == null) return -1;
        return musicClip.getMicrosecondPosition() / 1000;
    }

    public void stopMusic() {
        if (musicClip != null) musicClip.stop();
    }

    public void resumeMusic() {
        if (musicClip != null) musicClip.start();
    }

    // ── SFX ─────────────────────────────────────────────────────────────

    /** Play the miss sound asynchronously so it never blocks the game loop. */
    public void playMiss() {
        if (missClip != null) playAsync(missClip, 1.0f);
    }

    // ── Internals ────────────────────────────────────────────────────────

    /** Play a pre-built clip asynchronously at a given pitch multiplier. */
    private void playAsync(Clip template, float pitch) {
        byte[]      raw     = storedPcm.get(template);
        AudioFormat baseFmt = storedFmt.get(template);
        if (raw == null || baseFmt == null) return;

        Thread t = new Thread(() -> {
            try {
                AudioFormat playFmt = new AudioFormat(
                        baseFmt.getEncoding(),
                        baseFmt.getSampleRate()  * pitch,
                        baseFmt.getSampleSizeInBits(),
                        baseFmt.getChannels(),
                        baseFmt.getFrameSize(),
                        baseFmt.getFrameRate()   * pitch,
                        baseFmt.isBigEndian());

                long frames = raw.length / baseFmt.getFrameSize();
                AudioInputStream ais = new AudioInputStream(
                        new ByteArrayInputStream(raw), playFmt, frames);

                Clip c = AudioSystem.getClip();
                c.open(ais);
                c.start();
                long waitMs = c.getMicrosecondLength() / 1000 + 50;
                Thread.sleep(Math.max(waitMs, 10));
                c.close();
            } catch (Exception ignored) {}
        });
        t.setDaemon(true);
        t.start();
    }

    /** Synthesise a short decaying sine-wave tone and return it as a Clip. */
    private Clip buildToneClip(float frequency, int durationMs) {
        try {
            final float sampleRate    = 44100f;
            final int   channels      = 1;
            final int   bitsPerSample = 16;
            final int   frameSize     = channels * (bitsPerSample / 8);
            final int   totalFrames   = (int)(sampleRate * durationMs / 1000f);
            byte[] data = new byte[totalFrames * frameSize];

            for (int i = 0; i < totalFrames; i++) {
                double angle    = 2.0 * Math.PI * i * frequency / sampleRate;
                double envelope = 1.0 - (double) i / totalFrames;
                short  sample   = (short)(Math.sin(angle) * envelope * Short.MAX_VALUE * 0.7);
                data[i * 2]     = (byte)  (sample & 0xFF);
                data[i * 2 + 1] = (byte) ((sample >> 8) & 0xFF);
            }

            AudioFormat fmt = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    sampleRate, bitsPerSample, channels,
                    frameSize, sampleRate, false);

            AudioInputStream ais = new AudioInputStream(
                    new ByteArrayInputStream(data), fmt, totalFrames);

            Clip clip = AudioSystem.getClip();
            clip.open(ais);
            storedPcm.put(clip, data);
            storedFmt.put(clip, fmt);
            return clip;
        } catch (Exception e) {
            System.err.println("SoundManager: could not build tone — " + e.getMessage());
            return null;
        }
    }
}