package io.github.krasnopolskiy.wordstats.analysis;

public class AnalysisNotFoundException extends RuntimeException {

    public AnalysisNotFoundException(long id) {
        super("Analysis " + id + " does not exist");
    }
}
