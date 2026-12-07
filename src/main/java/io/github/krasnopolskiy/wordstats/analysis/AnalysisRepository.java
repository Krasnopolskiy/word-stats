package io.github.krasnopolskiy.wordstats.analysis;

import io.github.krasnopolskiy.wordstats.TextStats;
import io.github.krasnopolskiy.wordstats.WordCount;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class AnalysisRepository {

    private final JdbcClient jdbc;

    public AnalysisRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Analysis save(int top, TextStats stats) {
        Analysis saved = jdbc
            .sql(
                """
                insert into analysis (top_n, lines, words, characters)
                values (:top, :lines, :words, :characters)
                returning id, created_at, top_n, lines, words, characters
                """
            )
            .param("top", top)
            .param("lines", stats.lines())
            .param("words", stats.words())
            .param("characters", stats.characters())
            .query((rs, row) -> analysis(rs, stats.topWords()))
            .single();
        List<WordCount> words = stats.topWords();
        for (int rank = 0; rank < words.size(); rank++) {
            jdbc.sql("insert into analysis_word (analysis_id, rank, word, count) values (:id, :rank, :word, :count)")
                .param("id", saved.id())
                .param("rank", rank + 1)
                .param("word", words.get(rank).word())
                .param("count", words.get(rank).count())
                .update();
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<Analysis> findById(long id) {
        List<WordCount> words = jdbc
            .sql("select word, count from analysis_word where analysis_id = :id order by rank")
            .param("id", id)
            .query((rs, row) -> new WordCount(rs.getString("word"), rs.getLong("count")))
            .list();
        return jdbc
            .sql("select id, created_at, top_n, lines, words, characters from analysis where id = :id")
            .param("id", id)
            .query((rs, row) -> analysis(rs, words))
            .optional();
    }

    @Transactional(readOnly = true)
    public List<AnalysisSummary> findRecent(int limit) {
        return jdbc
            .sql(
                """
                select id, created_at, lines, words, characters from analysis
                order by created_at desc, id desc
                limit :limit
                """
            )
            .param("limit", limit)
            .query((rs, row) ->
                new AnalysisSummary(
                    rs.getLong("id"),
                    createdAt(rs),
                    rs.getLong("lines"),
                    rs.getLong("words"),
                    rs.getLong("characters")
                )
            )
            .list();
    }

    private static Analysis analysis(ResultSet rs, List<WordCount> topWords) throws SQLException {
        return new Analysis(
            rs.getLong("id"),
            createdAt(rs),
            rs.getInt("top_n"),
            rs.getLong("lines"),
            rs.getLong("words"),
            rs.getLong("characters"),
            topWords
        );
    }

    private static Instant createdAt(ResultSet rs) throws SQLException {
        return rs.getObject("created_at", OffsetDateTime.class).toInstant();
    }
}
