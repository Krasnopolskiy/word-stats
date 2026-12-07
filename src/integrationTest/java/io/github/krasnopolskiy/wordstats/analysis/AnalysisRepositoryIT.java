package io.github.krasnopolskiy.wordstats.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krasnopolskiy.wordstats.PostgresContainerConfig;
import io.github.krasnopolskiy.wordstats.TextStats;
import io.github.krasnopolskiy.wordstats.WordCount;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
@Import(PostgresContainerConfig.class)
class AnalysisRepositoryIT {

    @Autowired
    private AnalysisRepository repository;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void savesAndReadsBackAnalysis() {
        TextStats stats = new TextStats(
            2,
            7,
            27,
            List.of(new WordCount("the", 3), new WordCount("and", 1), new WordCount("dog", 1))
        );

        Analysis saved = repository.save(3, stats);

        assertThat(saved.id()).isPositive();
        assertThat(saved.top()).isEqualTo(3);
        assertThat(saved.lines()).isEqualTo(2);
        assertThat(saved.words()).isEqualTo(7);
        assertThat(saved.characters()).isEqualTo(27);
        assertThat(saved.topWords()).isEqualTo(stats.topWords());
        assertThat(repository.findById(saved.id())).contains(saved);
    }

    @Test
    void keepsCyrillicAndEmojiWords() {
        List<WordCount> words = List.of(new WordCount("ёжик", 2), new WordCount("мир", 1), new WordCount("🙂", 1));
        Analysis saved = repository.save(5, new TextStats(1, 4, 14, words));

        assertThat(repository.findById(saved.id())).get().extracting(Analysis::topWords).isEqualTo(words);
    }

    @Test
    void missingIdGivesEmpty() {
        assertThat(repository.findById(999_999)).isEmpty();
    }

    @Test
    void findRecentReturnsNewestFirstAndRespectsLimit() {
        TextStats stats = new TextStats(1, 1, 3, List.of(new WordCount("one", 1)));
        repository.save(1, stats);
        Analysis second = repository.save(1, stats);
        Analysis third = repository.save(1, stats);

        List<AnalysisSummary> recent = repository.findRecent(2);

        assertThat(recent).extracting(AnalysisSummary::id).containsExactly(third.id(), second.id());
        assertThat(recent.getFirst()).isEqualTo(new AnalysisSummary(third.id(), third.createdAt(), 1, 1, 3));
    }

    @Test
    void flywayAppliedV1() {
        List<String> versions = jdbc
            .sql("select version from flyway_schema_history where success")
            .query(String.class)
            .list();

        assertThat(versions).contains("1");
    }
}
