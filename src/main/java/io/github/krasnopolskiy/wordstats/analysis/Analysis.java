package io.github.krasnopolskiy.wordstats.analysis;

import io.github.krasnopolskiy.wordstats.WordCount;
import java.time.Instant;
import java.util.List;

/** A saved analysis: the counts of one text and its most frequent words, most frequent first. */
public record Analysis(
    long id,
    Instant createdAt,
    int top,
    long lines,
    long words,
    long characters,
    List<WordCount> topWords
) {
    public Analysis {
        topWords = List.copyOf(topWords);
    }
}
