import java.io.*;
import java.util.*;

/**
 * BandRave — per-song, per-player high-score store.
 *
 * Structure:  songTitle → ( playerName → highScore )
 * Serialised to leaderboard_v3.dat as a plain HashMap.
 *
 * Also maintains a session-scoped HashSet of song titles played this run,
 * providing O(1) membership checks and automatic duplicate prevention.
 */
public class DataManager {

    private static final String DATA_FILE = "leaderboard_v3.dat";

    /** songTitle → ( playerName → highScore ) */
    private Map<String, Map<String, Integer>> songScores;

    /**
     * Tracks unique song titles played in the current session (not persisted).
     * HashSet guarantees O(1) insert and lookup, and automatically prevents
     * duplicate entries — a song title appears at most once regardless of how
     * many times it is played.
     */
    private final Set<String> playedSongsThisSession = new HashSet<>();

    public DataManager() {
        songScores = new HashMap<>();
        loadData();
    }

    // ── Score management ─────────────────────────────────────────────────

    /** Save score only if it is a new personal best for the song. */
    public void addScore(String songTitle, String playerName, int score) {
        playedSongsThisSession.add(songTitle);   // Set: record this song as played this session
        songScores.computeIfAbsent(songTitle, k -> new HashMap<>());
        Map<String, Integer> board = songScores.get(songTitle);
        if (score > board.getOrDefault(playerName, 0)) {
            board.put(playerName, score);
            saveData();
        }
    }

    /** Return a player's best score for the given song (0 if none). */
    public int getPlayerScore(String songTitle, String playerName) {
        Map<String, Integer> board = songScores.get(songTitle);
        return (board != null) ? board.getOrDefault(playerName, 0) : 0;
    }

    // ── Leaderboard queries ──────────────────────────────────────────────

    /** All entries for a song, sorted by score descending.
     *  Each element is String[2] { playerName, score }. */
    public List<String[]> getSortedLeaderboard(String songTitle) {
        Map<String, Integer> board = songScores.getOrDefault(songTitle, Collections.emptyMap());
        List<String[]> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> e : board.entrySet()) {
            if (e.getValue() > 0) rows.add(new String[]{ e.getKey(), String.valueOf(e.getValue()) });
        }
        rows.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
        return rows;
    }

    /** Case-insensitive partial name search within a song's leaderboard. */
    public List<String[]> searchPlayersByName(String songTitle, String query) {
        Map<String, Integer> board = songScores.getOrDefault(songTitle, Collections.emptyMap());
        String lower = query.toLowerCase();
        List<String[]> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> e : board.entrySet()) {
            if (e.getValue() > 0 && e.getKey().toLowerCase().contains(lower))
                rows.add(new String[]{ e.getKey(), String.valueOf(e.getValue()) });
        }
        rows.sort((a, b) -> Integer.compare(Integer.parseInt(b[1]), Integer.parseInt(a[1])));
        return rows;
    }

    // ── Player deletion ──────────────────────────────────────────────────

    /** Remove a player's score from a song's leaderboard.
     *  Returns true if the entry existed and was removed. */
    public boolean deletePlayerFromSong(String songTitle, String playerName) {
        Map<String, Integer> board = songScores.get(songTitle);
        if (board != null && board.containsKey(playerName)) {
            board.remove(playerName);
            if (board.isEmpty()) songScores.remove(songTitle);
            saveData();
            return true;
        }
        return false;
    }

    // ── Session tracking ─────────────────────────────────────────────────

    /**
     * Returns the Set of unique song titles played in this session.
     * The Set uses hashing internally, giving O(1) contains() checks.
     * External callers should treat this as read-only.
     */
    public Set<String> getPlayedSongsThisSession() {
        return Collections.unmodifiableSet(playedSongsThisSession);
    }

    /**
     * Returns true if the given song title has already been played
     * at least once in the current session.  O(1) HashSet lookup.
     */
    public boolean hasPlayedThisSession(String songTitle) {
        return playedSongsThisSession.contains(songTitle);
    }

    // ── Persistence ──────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private void loadData() {
        File f = new File(DATA_FILE);
        if (!f.exists()) return;
        try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(f))) {
            Object obj = ois.readObject();
            if (obj instanceof Map) songScores = (Map<String, Map<String, Integer>>) obj;
        } catch (Exception e) {
            System.err.println("DataManager: load error — " + e.getMessage());
            songScores = new HashMap<>();
        }
    }

    private void saveData() {
        try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(DATA_FILE))) {
            oos.writeObject(songScores);
        } catch (IOException e) {
            System.err.println("DataManager: save error — " + e.getMessage());
        }
    }
}