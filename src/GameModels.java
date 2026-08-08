import java.io.Serializable;

/**
 * BandRave — shared game model classes.
 */

// ---------------------------------------------------------------------------
// Note
// ---------------------------------------------------------------------------
class Note implements Comparable<Note> {
    private final int  lane;
    private final long timestamp;
    private final long durationMs;    // 0 = tap; >0 = long/hold note

    private int     y            = 0;
    private int     tailY        = 0;
    private boolean holdActive   = false;
    private boolean holdComplete = false;

    Note(int lane, long timestamp, long durationMs) {
        this.lane       = lane;
        this.timestamp  = timestamp;
        this.durationMs = Math.max(0, durationMs);
    }

    // ── Getters ──────────────────────────────────────────────────────────
    int  getLane()        { return lane; }
    long getTimestamp()   { return timestamp; }
    long getDurationMs()  { return durationMs; }
    boolean isLongNote()  { return durationMs > 0; }

    int  getY()           { return y; }
    void setY(int y)      { this.y = y; }
    int  getTailY()       { return tailY; }
    void setTailY(int y)  { this.tailY = y; }

    boolean isHoldActive()   { return holdActive; }
    boolean isHoldComplete() { return holdComplete; }
    void    activateHold()   { holdActive = true; }
    void    completeHold()   { holdComplete = true; }

    @Override
    public int compareTo(Note other) {
        return Long.compare(this.timestamp, other.timestamp);
    }
}

// ---------------------------------------------------------------------------
// ComboTier
// ---------------------------------------------------------------------------
/**
 * Milestone tiers that gate the score multiplier.
 * <p>
 * Tiers are evaluated in order from highest threshold to lowest, so
 * {@link #forCombo(int)} can do a simple linear scan and return the first
 * tier whose {@code minCombo} the player has reached.
 *
 * <pre>
 *  Combo    Tier         Multiplier
 *  ──────────────────────────────────
 *   0–9     (none)       1.0×
 *  10–24    HOT          1.5×
 *  25–49    FEVER        2.0×
 *  50–99    BLAZING      2.5×
 *  100+     MAX FEVER    3.0×
 * </pre>
 */
enum ComboTier {

    MAX_FEVER (100, "MAX FEVER", 3.0),
    BLAZING   ( 50, "BLAZING",   2.5),
    FEVER     ( 25, "FEVER",     2.0),
    HOT       ( 10, "HOT",       1.5),
    NONE      (  0, "",          1.0);

    /** Minimum combo count to enter this tier. */
    public final int    minCombo;
    /** Display label shown in-game (empty for NONE). */
    public final String label;
    /** Score multiplier applied while in this tier. */
    public final double multiplier;

    ComboTier(int minCombo, String label, double multiplier) {
        this.minCombo   = minCombo;
        this.label      = label;
        this.multiplier = multiplier;
    }

    /**
     * Returns the highest tier the player has reached for the given combo count.
     * Guaranteed never to return {@code null}.
     */
    public static ComboTier forCombo(int combo) {
        // Values are declared highest-first, so the first match is correct.
        for (ComboTier tier : values()) {
            if (combo >= tier.minCombo) return tier;
        }
        return NONE;
    }
}

// ---------------------------------------------------------------------------
// Player  (serialisable — used only by DataManager for legacy compat)
// ---------------------------------------------------------------------------
class Player implements Serializable, Comparable<Player> {
    private static final long serialVersionUID = 2L;
    private final String name;
    private int easyHighScore;
    private int mediumHighScore;
    private int hardHighScore;

    Player(String name) {
        this.name = name;
    }

    String getName()       { return name; }
    int    getHighScore()  { return getBestScore(); }

    void setHighScore(int score, int difficulty) {
        switch (difficulty) {
            case 0 -> { if (score > easyHighScore)   easyHighScore   = score; }
            case 1 -> { if (score > mediumHighScore) mediumHighScore = score; }
            case 2 -> { if (score > hardHighScore)   hardHighScore   = score; }
        }
    }

    int getBestScore() {
        return Math.max(easyHighScore, Math.max(mediumHighScore, hardHighScore));
    }

    @Override
    public int compareTo(Player o) {
        return Integer.compare(o.getBestScore(), this.getBestScore());
    }
}

// ---------------------------------------------------------------------------
// Song
// ---------------------------------------------------------------------------
class Song {
    private final String title;
    private final String path;

    Song(String title, String path) {
        this.title = title;
        this.path  = path;
    }

    String getTitle() { return title; }
    String getPath()  { return path; }

    @Override
    public String toString() { return title; }
}

// ---------------------------------------------------------------------------
// JudgementEffect
// ---------------------------------------------------------------------------
class JudgementEffect {
    enum Type { PERFECT, GOOD, EARLY, MISS }

    private static final int DURATION_MS = 350;

    private final Type type;
    private final int  x;
    private final int  y;
    private final long startTime;

    JudgementEffect(Type type, int x, int y) {
        this.type      = type;
        this.x         = x;
        this.y         = y;
        this.startTime = System.currentTimeMillis();
    }

    Type getType() { return type; }
    int  getX()    { return x; }

    /** Y drifts upward as the effect ages (rises 30 px over its lifetime). */
    int getCurrentY() {
        return y - (int)(getProgress() * 30);
    }

    /** Progress 0.0 → 1.0 over DURATION_MS. */
    float getProgress() {
        long elapsed = System.currentTimeMillis() - startTime;
        return Math.min(elapsed / (float) DURATION_MS, 1.0f);
    }

    /** Pops to 1.2× at 20 % progress then eases back to 1.0×. */
    float getScale() {
        float p = getProgress();
        return (p < 0.2f)
                ? 1.0f + (p / 0.2f) * 0.2f           // 1.0 → 1.2
                : 1.2f - ((p - 0.2f) / 0.8f) * 0.2f; // 1.2 → 1.0
    }

    /** Fully opaque for the first 60 %, then fades out. */
    float getAlpha() {
        float p = getProgress();
        return (p < 0.6f) ? 1.0f : 1.0f - (p - 0.6f) / 0.4f;
    }

    boolean isFinished() {
        return System.currentTimeMillis() - startTime >= DURATION_MS;
    }
}