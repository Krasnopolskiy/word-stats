package io.github.krasnopolskiy.wordstats.analysis;

import io.github.krasnopolskiy.wordstats.TextAnalyzer;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AnalysisService {

    private final TextAnalyzer analyzer;
    private final AnalysisRepository repository;

    public AnalysisService(TextAnalyzer analyzer, AnalysisRepository repository) {
        this.analyzer = analyzer;
        this.repository = repository;
    }

    public Analysis create(AnalysisRequest request) {
        return repository.save(request.top(), analyzer.analyze(request.text(), request.top()));
    }

    public Analysis get(long id) {
        return repository.findById(id).orElseThrow(() -> new AnalysisNotFoundException(id));
    }

    public List<AnalysisSummary> recent(int limit) {
        return repository.findRecent(limit);
    }
}
