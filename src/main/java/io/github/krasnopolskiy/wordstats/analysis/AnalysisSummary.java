package io.github.krasnopolskiy.wordstats.analysis;

import java.time.Instant;

/** An entry of the recent analyses list, without the word list. */
public record AnalysisSummary(long id, Instant createdAt, long lines, long words, long characters) {}
