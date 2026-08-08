import java.io.*;
import java.util.*;

/**
 * BandRave — parses .chart files produced by ChartEditor.
 *
 * Format:
 *   TITLE:  My Song
 *   AUDIO:  mysong.wav
 *   OFFSET: 0
 *
 *   # comment
 *   3000  | 1          <- tap note on lane 1 at 3000 ms
 *   4875  | 1 3        <- chord: lanes 1 and 3
 *   5000  | 2:400      <- long note: lane 2, hold 400 ms
 *   5500  | 1:300 4    <- long lane 1 (300 ms) + tap lane 4
 */
public class ChartParser {

    // ── Chart data container ─────────────────────────────────────────────

    public static class ChartData {
        public String      title     = "Unknown";
        public String      audio     = "";
        public long        offset    = 0;
        /**
         * Each entry: long[] { timestamp_ms, encoded0, encoded1, … }
         * Encoding: lane * 100_000 + durationMs   (tap = duration 0)
         */
        public List<long[]> noteLines = new ArrayList<>();
    }

    // ── Encoding helpers ─────────────────────────────────────────────────

    /** Encode lane (0-based) and duration into a single int. */
    public static int  encodeLane(int lane, long durationMs) {
        return (int)(lane * 100_000L + Math.min(durationMs, 99_999));
    }

    /** Decode 0-based lane from an encoded value. */
    public static int  decodeLane(long encoded)     { return (int)(encoded / 100_000L); }

    /** Decode hold duration (ms) from an encoded value. */
    public static long decodeDuration(long encoded) { return encoded % 100_000L; }

    // ── Parser ───────────────────────────────────────────────────────────

    public static ChartData parse(String chartPath) {
        ChartData data = new ChartData();
        try (BufferedReader br = new BufferedReader(new FileReader(chartPath))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;

                if (line.startsWith("TITLE:")) {
                    data.title = line.substring(6).trim();
                } else if (line.startsWith("AUDIO:")) {
                    data.audio = line.substring(6).trim();
                } else if (line.startsWith("OFFSET:")) {
                    try { data.offset = Long.parseLong(line.substring(7).trim()); }
                    catch (NumberFormatException ignored) {}
                } else if (line.contains("|")) {
                    parseLine(line, data);
                }
            }
        } catch (Exception e) {
            System.err.println("ChartParser: could not read " + chartPath + " — " + e.getMessage());
            return null;
        }
        System.out.println("ChartParser: loaded \"" + data.title
                + "\" — " + data.noteLines.size() + " note lines.");
        return data;
    }

    private static void parseLine(String line, ChartData data) {
        String[] parts = line.split("\\|");
        if (parts.length < 2) return;

        long ts;
        try { ts = Long.parseLong(parts[0].trim()); }
        catch (NumberFormatException e) { return; }

        // Strip inline comments
        String lanesPart = parts[1];
        int commentIdx = lanesPart.indexOf('#');
        if (commentIdx >= 0) lanesPart = lanesPart.substring(0, commentIdx);

        String[] tokens = lanesPart.trim().split("\\s+");
        long[] entry = new long[1 + tokens.length];
        entry[0] = ts + data.offset;

        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i].trim();
            if (token.isEmpty()) return;
            try {
                int  lane1;
                long dur = 0;
                if (token.contains(":")) {
                    String[] sub = token.split(":");
                    lane1 = Integer.parseInt(sub[0].trim());
                    dur   = Long.parseLong(sub[1].trim());
                } else {
                    lane1 = Integer.parseInt(token);
                }
                int lane0 = lane1 - 1; // chart is 1-based → 0-based
                if (lane0 < 0 || lane0 > 3) return;
                entry[i + 1] = encodeLane(lane0, dur);
            } catch (NumberFormatException e) { return; }
        }
        data.noteLines.add(entry);
    }

    // ── Utility ──────────────────────────────────────────────────────────

    /**
     * Returns the path of the .chart file paired with the given WAV,
     * or null if it does not exist.
     */
    public static String findChartForWav(String wavPath) {
        String chartPath = wavPath.replaceAll("(?i)\\.wav$", ".chart");
        return new java.io.File(chartPath).exists() ? chartPath : null;
    }
}