import java.util.*;

/**
 * BandRave — core game loop / note-hit logic.
 *
 * ── Combo rules ──────────────────────────────────────────────────────────────
 *  • PERFECT hit       → +1 combo
 *  • GOOD hit          → +1 combo
 *  • MISS              → combo reset to 0  (note scrolls past untouched)
 *  • Mispress          → combo reset to 0  (key pressed with no note in window)
 *  • Hold released early → +1 combo  (EARLY judgement effect shown)
 *  • Hold completed      → +1 combo  (PERFECT judgement effect shown)
 *
 * ── Scoring formula (per note) ───────────────────────────────────────────────
 *  BASE_SCORE  = 100
 *  multiplier  = ComboTier.forCombo(combo).multiplier   (1.0× … 3.0×)
 *
 *  Tap / hold-head:
 *    PERFECT → round( 100 × 1.00 × multiplier )
 *    GOOD    → round( 100 × 0.80 × multiplier )
 *
 *  Hold completion bonus (awarded when tail crosses the hit line):
 *    round( 100 × 0.50 × multiplier )
 *    — replaces the old per-tick drip; easier to reason about and
 *      stays clearly connected to the combo the player built.
 *
 * ── Combo tiers (see ComboTier enum in GameModels.java) ──────────────────────
 *   0–9   → 1.0×   10–24 → 1.5× (HOT)   25–49 → 2.0× (FEVER)
 *  50–99  → 2.5× (BLAZING)               100+  → 3.0× (MAX FEVER)
 *
 * ── Time model ───────────────────────────────────────────────────────────────
 *  All note timestamps are stored as  raw_chart_ms + LEAD_IN_MS.
 *  The engine's "elapsed" time is     soundManager.getMusicPositionMs() + LEAD_IN_MS
 *  (or wall clock if no clip is loaded).  Both scales are identical, so
 *  note Y positions are always:
 *    y = HIT_LINE_Y − (note.timestamp − elapsed) × FALL_SPEED
 */
public class GameEngine {

    // ── Timing / layout (must match GamePanel constants) ─────────────────
    private static final long   LEAD_IN_MS        = 3_000;
    private static final double FALL_SPEED         = 0.30;   // px / ms
    private static final int    HIT_LINE_Y         = 500;
    private static final int    NOTE_DESPAWN_Y     = 550;
    private static final int    LANE_START_X       = 200;
    private static final int    LANE_WIDTH         = 100;
    private static final int    LANE_CENTER_OFFSET = 50;

    // ── Hit windows ──────────────────────────────────────────────────────
    private static final int HIT_WINDOW        = 60;   // ±px for any hit
    private static final int PERFECT_THRESHOLD = 24;   // ±px for PERFECT

    // ── Scoring ──────────────────────────────────────────────────────────
    /** Base score awarded before judgement bonus and combo multiplier. */
    private static final int BASE_SCORE = 100;

    /** Judgement quality multipliers (applied on top of combo multiplier). */
    private static final double JUDGEMENT_PERFECT = 1.00;
    private static final double JUDGEMENT_GOOD    = 0.80;

    /**
     * Fraction of BASE_SCORE awarded as a hold-completion bonus.
     * Applied once when the tail crosses the hit line; uses the combo
     * multiplier active at that moment.
     */
    private static final double HOLD_COMPLETION_BONUS = 0.50;

    // ── Lives ────────────────────────────────────────────────────────────
    private static final int MAX_LIVES       = 5;
    private static final int REGEN_THRESHOLD = 20;  // consecutive hits → +1 life

    // ── Note feed window ─────────────────────────────────────────────────
    // Notes must enter the pool early enough to be visible at the top.
    // Travel time = HIT_LINE_Y / FALL_SPEED ≈ 1667 ms; +200 ms buffer = 1867 ms.
    private static final long FEED_WINDOW_MS =
            (long)(HIT_LINE_Y / FALL_SPEED) + 200;

    // ── State ────────────────────────────────────────────────────────────
    private final PriorityQueue<Note>   notePool;
    /** LinkedList gives O(1) mid-list removal during hit/miss processing. */
    private final LinkedList<Note>      activeNotes;
    private final List<JudgementEffect> judgementEffects;
    private final boolean[]             heldLanes = new boolean[4];

    private final SoundManager soundManager;

    /**
     * Hit-history Deque — records the last HIT_HISTORY_LIMIT judgement results
     * (PERFECT / GOOD / MISS) in LIFO order.  The front (peek) always holds the
     * most recent judgement; the tail is the oldest.
     * ArrayDeque gives true O(1) push (addFirst) and O(1) tail eviction (removeLast),
     * unlike the previous Stack which called remove(0) — an O(n) Vector operation.
     */
    private final ArrayDeque<String> hitHistory        = new ArrayDeque<>();
    private static final int         HIT_HISTORY_LIMIT = 10;

    private long    originMs        = 0;
    private boolean isRunning       = false;

    private int score           = 0;
    private int combo           = 0;
    private int lives           = MAX_LIVES;
    private int consecutiveHits = 0;

    // ── Constructor ──────────────────────────────────────────────────────

    /**
     * Build the engine from a parsed chart.
     *
     * @throws IllegalArgumentException if {@code chartData} is {@code null}.
     */
    public GameEngine(SoundManager sm, ChartParser.ChartData chartData) {
        if (chartData == null) throw new IllegalArgumentException("chartData must not be null");
        this.soundManager     = sm;
        this.notePool         = new PriorityQueue<>();
        this.activeNotes      = new LinkedList<>();
        this.judgementEffects = new ArrayList<>();
        loadNotesFromChart(chartData);
    }

    private void loadNotesFromChart(ChartParser.ChartData chart) {
        int added = 0;
        for (long[] line : chart.noteLines) {
            long ts = line[0] + LEAD_IN_MS;
            for (int i = 1; i < line.length; i++) {
                int  lane = ChartParser.decodeLane(line[i]);
                long dur  = ChartParser.decodeDuration(line[i]);
                if (lane >= 0 && lane <= 3) {
                    notePool.add(new Note(lane, ts, dur));
                    added++;
                }
            }
        }
        System.out.println("GameEngine: loaded " + added + " notes from chart.");
    }

    // ── Scoring helpers ───────────────────────────────────────────────────

    /**
     * Calculate the score for a single tap/hold-head hit.
     *
     * @param isPerfect true if the hit was within the PERFECT threshold
     * @return points to award (already rounded)
     */
    private int calcHitScore(boolean isPerfect) {
        double judgement  = isPerfect ? JUDGEMENT_PERFECT : JUDGEMENT_GOOD;
        double multiplier = ComboTier.forCombo(combo).multiplier;
        return (int) Math.round(BASE_SCORE * judgement * multiplier);
    }

    /**
     * Calculate the hold-completion bonus awarded when a held note's tail
     * crosses the hit line.
     *
     * @return points to award (already rounded)
     */
    private int calcHoldCompletionScore() {
        double multiplier = ComboTier.forCombo(combo).multiplier;
        return (int) Math.round(BASE_SCORE * HOLD_COMPLETION_BONUS * multiplier);
    }

    // ── Life mechanics ────────────────────────────────────────────────────

    private void registerHit() {
        consecutiveHits++;
        if (consecutiveHits % REGEN_THRESHOLD == 0 && lives < MAX_LIVES) lives++;
    }

    private void registerMiss() {
        consecutiveHits = 0;
        if (lives > 0) lives--;
    }

    // ── Game loop ─────────────────────────────────────────────────────────

    public void update() {
        if (!isRunning) return;

        long clipPos = soundManager.getMusicPositionMs();
        long elapsed = (clipPos >= 0)
                ? clipPos + LEAD_IN_MS
                : System.currentTimeMillis() - originMs;

        // ── Move and evaluate active notes ────────────────────────────────
        Iterator<Note> it = activeNotes.iterator();
        while (it.hasNext()) {
            Note n = it.next();
            n.setY((int)(HIT_LINE_Y - (n.getTimestamp() - elapsed) * FALL_SPEED));

            if (n.isLongNote()) {
                long tailTs = n.getTimestamp() + n.getDurationMs();
                n.setTailY((int)(HIT_LINE_Y - (tailTs - elapsed) * FALL_SPEED));

                if (n.isHoldComplete()) {
                    // Tail has crossed the hit line — wait until it is off-screen.
                    if (n.getTailY() > NOTE_DESPAWN_Y) it.remove();
                    continue;
                }

                if (n.isHoldActive()) {
                    if (heldLanes[n.getLane()]) {
                        // Correct hold in progress — check for tail completion.
                        if (n.getTailY() >= HIT_LINE_Y) {
                            // Tail reached hit line → award hold completion bonus.
                            score += calcHoldCompletionScore();
                            n.completeHold();
                            combo++;
                            registerHit();
                            spawnEffect(JudgementEffect.Type.PERFECT, n.getLane());
                        }
                        // Otherwise keep holding — no per-tick points.
                    } else {
                        // Key released before the tail — EARLY release.
                        // Still counts as a hit: +1 combo, register for life-regen,
                        // but the EARLY effect signals the player they let go too soon.
                        combo++;
                        registerHit();
                        spawnEffect(JudgementEffect.Type.EARLY, n.getLane());
                        it.remove();
                    }
                    continue;
                }

                // Head was never pressed and the note scrolled past the despawn line.
                if (n.getY() > NOTE_DESPAWN_Y) {
                    combo = 0;
                    registerMiss();
                    spawnEffect(JudgementEffect.Type.MISS, n.getLane());
                    soundManager.playMiss();
                    it.remove();
                }

            } else {
                // Tap note — missed if it falls past the despawn line.
                if (n.getY() > NOTE_DESPAWN_Y) {
                    combo = 0;
                    registerMiss();
                    spawnEffect(JudgementEffect.Type.MISS, n.getLane());
                    soundManager.playMiss();
                    it.remove();
                }
            }
        }

        // Remove expired visual effects.
        judgementEffects.removeIf(JudgementEffect::isFinished);

        // Feed upcoming notes into the active list.
        while (!notePool.isEmpty()
                && notePool.peek().getTimestamp() - elapsed < FEED_WINDOW_MS) {
            activeNotes.add(notePool.poll());
        }
    }

    // ── Input handling ────────────────────────────────────────────────────

    /**
     * Called on key-DOWN for a lane.
     * <p>
     * Hit detection (evaluated in order):
     * <ol>
     *   <li><b>Hold in progress on this lane</b> — a long note is already
     *       {@code holdActive} or {@code holdComplete} on this lane.  The hold
     *       is fully tracked by {@link #update()}; re-pressing the key near the
     *       tail is still inside the note's coverage and must <em>not</em> be
     *       treated as a mispress.  Return immediately — no combo change,
     *       no effect.</li>
     *   <li><b>Note in hit window</b> — judge as PERFECT or GOOD, award score,
     *       increment combo.</li>
     *   <li><b>No note in window</b> — mispress: combo resets to 0
     *       (no life penalty).</li>
     * </ol>
     */
    public void processInput(int lane) {
        if (lane < 0 || lane > 3) return;
        heldLanes[lane] = true;

        // ── Guard: hold already in progress on this lane ──────────────────
        // If the player is correctly holding a long note (holdActive) or has
        // just completed one (holdComplete), a key-down event on the same lane
        // is still inside the note's coverage.  Silently ignore it so the
        // mispress fallthrough below never fires while the hold is live.
        for (Note n : activeNotes) {
            if (n.getLane() == lane && (n.isHoldActive() || n.isHoldComplete())) {
                return;
            }
        }

        // ── Normal hit detection ──────────────────────────────────────────
        Iterator<Note> it = activeNotes.iterator();
        while (it.hasNext()) {
            Note n = it.next();
            if (n.getLane() != lane) continue;

            if (Math.abs(n.getY() - HIT_LINE_Y) < HIT_WINDOW) {
                boolean isPerfect = Math.abs(n.getY() - HIT_LINE_Y) < PERFECT_THRESHOLD;
                JudgementEffect.Type judgement = isPerfect
                        ? JudgementEffect.Type.PERFECT
                        : JudgementEffect.Type.GOOD;

                // Score uses the combo BEFORE this hit increments it,
                // matching most rhythm-game conventions (first hit = 1× base).
                score += calcHitScore(isPerfect);

                combo++;
                registerHit();

                if (n.isLongNote()) {
                    n.activateHold();
                    spawnEffect(judgement, lane);
                } else {
                    spawnEffect(judgement, lane);
                    it.remove();
                }
                return;  // Only one note hit per key-press.
            }
        }

        // ── Mispress: key pressed with no note in window ──────────────────
        // Only reached when no hold is active and no note is in the hit window.
        combo = 0;
    }

    /** Called on key-UP for a lane. */
    public void processRelease(int lane) {
        if (lane >= 0 && lane <= 3) heldLanes[lane] = false;
        // update() detects the released key next tick and handles early-release.
    }

    // ── Start / pause / resume ────────────────────────────────────────────

    /** Start the engine, aligned to the music clip's time origin. */
    public void startWithOrigin(long originMs) {
        this.originMs  = originMs;
        this.isRunning = true;
    }

    /** Pause: stop advancing the engine (music is paused externally). */
    public void pause() { isRunning = false; }

    /** Resume: re-enable engine advancement (music is resumed externally). */
    public void resume() { isRunning = true; }

    // ── Queries ───────────────────────────────────────────────────────────

    public boolean isFinished() { return notePool.isEmpty() && activeNotes.isEmpty(); }
    public boolean isGameOver() { return lives <= 0; }

    public List<Note>            getActiveNotes()      { return activeNotes; }
    public List<JudgementEffect> getJudgementEffects() { return judgementEffects; }

    public int getScore()           { return score; }
    public int getCombo()           { return combo; }
    public int getLives()           { return lives; }
    public int getMaxLives()        { return MAX_LIVES; }
    public int getConsecutiveHits() { return consecutiveHits; }

    /**
     * Returns the {@link ComboTier} the player is currently in.
     * Useful for the GUI to render the tier label and colour.
     */
    public ComboTier getCurrentTier() { return ComboTier.forCombo(combo); }

    // ── Helpers ───────────────────────────────────────────────────────────

    private void spawnEffect(JudgementEffect.Type type, int lane) {
        int ex = LANE_START_X + LANE_CENTER_OFFSET + lane * LANE_WIDTH;
        judgementEffects.add(new JudgementEffect(type, ex, HIT_LINE_Y));

        // Maintain a bounded LIFO hit-history deque.
        // Evict the oldest entry (tail) before pushing if at capacity.
        // Both operations are O(1) with ArrayDeque — unlike the previous
        // Stack.remove(0) which was O(n) on the underlying Vector (Bug #8 fix).
        if (hitHistory.size() >= HIT_HISTORY_LIMIT) hitHistory.removeLast();
        hitHistory.addFirst(type.name());
    }

    /**
     * Returns the hit-history deque (LIFO).
     * The first element ({@code peekFirst()}) is the most recent judgement;
     * treat as read-only.
     */
    public Deque<String> getHitHistory() { return hitHistory; }
}