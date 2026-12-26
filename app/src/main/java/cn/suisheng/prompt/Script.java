package cn.suisheng.prompt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.io.DataInputStream;
import java.io.InputStream;
import java.io.IOException;

/** All public offsets refer to the original UTF-16 text, including punctuation. */
final class Script {
    private static volatile short[] sounds;
    static void loadSounds(InputStream input) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(input))) {
            if (sounds != null) return;
            short[] table = new short[0xa000 - 0x4e00];
            for (int i = 0; i < table.length; i++) table[i] = in.readShort();
            sounds = table;
        }
    }

    private static boolean homophones(char a, char b) {
        short[] table = sounds;
        if (table == null || a < 0x4e00 || a >= 0xa000 || b < 0x4e00 || b >= 0xa000) return false;
        short sound = table[a - 0x4e00];
        return sound != 0 && sound == table[b - 0x4e00];
    }
    final String text;
    final List<Integer> starts = new ArrayList<>();
    private final int[] offsets;
    private final String tokens;
    private int cursor;
    private String previous = "";
    private int confirmedLength;

    Script(String text) {
        this.text = text;
        StringBuilder normalized = new StringBuilder();
        offsets = new int[text.length() + 1];
        boolean boundary = true;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isLetterOrDigit(ch)) {
                if (boundary) starts.add(i);
                boundary = false;
                offsets[normalized.length()] = i;
                normalized.append(fold(ch));
            } else if ("。！？，；!?;,\n".indexOf(ch) >= 0 ||
                    (ch == '.' && (i + 1 == text.length() || Character.isWhitespace(text.charAt(i + 1))))) {
                boundary = true;
            }
        }
        tokens = normalized.toString();
        offsets[tokens.length()] = text.length();
    }

    private static char fold(char ch) {
        if (ch == '〇') return '零';
        if (Character.isDigit(ch)) return "零一二三四五六七八九".charAt(Character.digit(ch, 10));
        return Character.toLowerCase(ch);
    }

    static String normalize(CharSequence input) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            if (Character.isLetterOrDigit(ch)) result.append(fold(ch));
        }
        return result.toString();
    }

    boolean finished() { return cursor == tokens.length(); }
    void next() { if (!finished()) cursor++; }
    int position() { return cursor == 0 ? 0 : offsets[cursor]; }

    void seek(int offset) {
        int index = Arrays.binarySearch(offsets, 0, tokens.length() + 1, offset);
        cursor = index < 0 ? Math.min(tokens.length(), -index - 1) : index;
        beginUtterance();
    }

    void beginUtterance() {
        previous = "";
        confirmedLength = 0;
    }

    // Keep the unconfirmed suffix across partial results. A substitution at
    // the end of one chunk may only align once the following words arrive.
    boolean accept(String phrase, boolean complete) {
        String heard = normalize(phrase);
        if (heard.isEmpty() || finished()) return false;
        int common = 0;
        while (common < heard.length() && common < previous.length()
                && heard.charAt(common) == previous.charAt(common)) common++;
        confirmedLength = Math.min(confirmedLength, common);
        int fresh = heard.length() - confirmedLength;
        previous = heard;
        if (fresh == 0) return false;

        int old = cursor;
        // Some engines provide just one final transcript for an entire passage.
        if (fresh > 96 && tokens.startsWith(heard.substring(confirmedLength), cursor)) {
            cursor += fresh;
            confirmedLength = heard.length();
            return true;
        }
        String tail = heard.substring(Math.max(0, heard.length() - 96));
        int preceding = tokens.lastIndexOf(tail, cursor - tail.length());
        if (preceding >= Math.max(0, cursor - 160) && tail.length() >= 2) {
            // A complete replay of recent speech takes precedence over a
            // shorter suffix that happens to match the upcoming text.
            if (!tokens.startsWith(tail, cursor) || tail.length() < 3) return false;
        }

        // Local alignment allows a filler, substitution or omitted syllable.
        // Only paths ending on a matching character or homophone can advance.
        int left = Math.max(0, cursor - tail.length() - 4);
        int right = Math.min(tokens.length(), cursor + Math.min(tail.length(), fresh) + 2);
        int width = right - left;
        int[] scores = new int[width + 1];
        int[] matches = new int[width + 1];
        int best = 0;
        for (int row = 0; row < tail.length(); row++) {
            int diagonal = 0;
            int diagonalCount = 0;
            for (int j = 1; j <= width; j++) {
                int end = left + j;
                char written = tokens.charAt(end - 1);
                char spoken = tail.charAt(row);
                boolean exact = written == spoken;
                boolean equal = exact || homophones(written, spoken);
                int score = diagonal + (exact ? 3 : equal ? 2 : -3);
                int count = diagonalCount + (equal ? 1 : 0);
                if (row == tail.length() - 1 && equal) {
                    int step = end - old;
                    boolean anchored = step <= count || (count >= 3 && step <= count + 1);
                    boolean confirmed = (count >= 2 && score >= 5)
                            || (step == 1 && exact && complete && tail.length() == 1);
                    if (step <= 0 || (anchored && confirmed && step <= fresh + 1)) {
                        int rank = score - Math.max(0, step - count) * 2;
                        if (rank > best) {
                            best = rank;
                            cursor = Math.max(old, end);
                        }
                    }
                }
                if (scores[j] - 3 > score) {
                    score = scores[j] - 3;
                    count = matches[j];
                }
                if (scores[j - 1] - 3 > score) {
                    score = scores[j - 1] - 3;
                    count = matches[j - 1];
                }
                diagonal = scores[j];
                diagonalCount = matches[j];
                scores[j] = Math.max(0, score);
                matches[j] = score > 0 ? count : 0;
            }
        }
        if (cursor == old && fresh >= 6) cursor = locateAfterSkip(tail);
        if (cursor == old) return false;
        confirmedLength = heard.length();
        return true;
    }

    // A unique six-character anchor within the next 120 characters can
    // realign after a skipped line. Reject repeats and short coincidences.
    private int locateAfterSkip(String heard) {
        int found = -1;
        int start = heard.length() - 6;
        int limit = Math.min(tokens.length(), cursor + 120);
        for (int end = Math.max(6, cursor - 120); end <= limit; end++) {
            int exact = 0;
            int aligned = 0;
            for (int i = 0; i < 6; i++) {
                char a = tokens.charAt(end - 6 + i);
                char b = heard.charAt(start + i);
                if (a == b) exact++;
                if (a == b || homophones(a, b)) aligned++;
            }
            if (aligned == 6 && exact >= 5) {
                if (end <= cursor || found >= 0) return cursor;
                found = end;
            }
        }
        return found < 0 ? cursor : found;
    }
}
