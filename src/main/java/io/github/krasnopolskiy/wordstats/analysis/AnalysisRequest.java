package io.github.krasnopolskiy.wordstats.analysis;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * A text to analyse and how many frequent words to keep (10 when omitted). The length limit counts UTF-16 chars,
 * as {@link String#length()} does.
 */
public record AnalysisRequest(@NotBlank @Size(max = MAX_TEXT_LENGTH) String text, @Min(1) @Max(MAX_TOP) Integer top) {
    public static final int MAX_TEXT_LENGTH = 100_000;
    public static final int MAX_TOP = 100;
    public static final int DEFAULT_TOP = 10;

    public AnalysisRequest {
        if (top == null) {
            top = DEFAULT_TOP;
        }
    }
}
