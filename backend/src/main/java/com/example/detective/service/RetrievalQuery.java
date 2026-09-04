package com.example.detective.service;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

final class RetrievalQuery {
    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "and", "are", "as", "at", "be", "by", "did", "do", "does", "for", "from",
            "how", "i", "in", "is", "it", "me", "of", "on", "or", "that", "the", "this", "to",
            "was", "what", "when", "where", "who", "why", "with", "you"
    );

    private RetrievalQuery() {
    }

    static Set<String> terms(String value) {
        Set<String> result = new LinkedHashSet<>();
        for (String term : normalize(value).split("[^a-z0-9'-]+")) {
            if (term.length() > 1 && !STOP_WORDS.contains(term)) result.add(term);
        }
        return result;
    }

    static boolean broad(String value) {
        return normalize(value).matches(".*\\b(all|everything|entire|compare|timeline|alibis?|case summary)\\b.*");
    }

    static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
