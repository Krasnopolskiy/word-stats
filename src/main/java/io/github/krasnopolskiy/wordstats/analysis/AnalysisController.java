package io.github.krasnopolskiy.wordstats.analysis;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/analyses")
public class AnalysisController {

    private final AnalysisService service;

    public AnalysisController(AnalysisService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Analysis> create(@Valid @RequestBody AnalysisRequest request) {
        Analysis analysis = service.create(request);
        return ResponseEntity.created(URI.create("/api/analyses/" + analysis.id())).body(analysis);
    }

    @GetMapping("/{id}")
    public Analysis get(@PathVariable long id) {
        return service.get(id);
    }

    @GetMapping
    public List<AnalysisSummary> recent(@RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return service.recent(limit);
    }
}
