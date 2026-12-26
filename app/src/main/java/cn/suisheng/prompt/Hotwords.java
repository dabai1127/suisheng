package cn.suisheng.prompt;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.*;

final class Hotwords {
    private static final Pattern terms = Pattern.compile("[《“「【]([一-龥A-Za-z]{2,12})[》”」】]|[A-Za-z]{2,14}|[一-龥]{2,}");
    private final Set<Character> vocabulary = new HashSet<>();

    Hotwords(String tokens) throws IOException {
        for (String line : Files.readAllLines(Paths.get(tokens))) {
            if (line.length() > 1 && line.charAt(1) == ' ') vocabulary.add(line.charAt(0));
        }
    }

    String extract(String text) {
        Set<String> words = new LinkedHashSet<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        Matcher m = terms.matcher(text.substring(0, Math.min(12000, text.length())));
        while (m.find() && words.size() < 48) {
            if (m.group(1) != null || m.group().charAt(0) < 128) {
                String word = m.group(1) == null ? m.group() : m.group(1);
                add(words, word.toUpperCase(Locale.ROOT));
                continue;
            }
            String part = m.group();
            if (part.length() <= 6) add(words, part);
            for (int i = 0; i + 3 <= part.length(); i++) {
                String word = part.substring(i, i + 3);
                if (counts.merge(word, 1, Integer::sum) == 2) add(words, word);
            }
        }
        return String.join("/", words);
    }

    private void add(Set<String> words, String word) {
        if (words.size() >= 48) return;
        for (int i = 0; i < word.length(); i++) if (!vocabulary.contains(word.charAt(i))) return;
        words.add(word);
    }
}
