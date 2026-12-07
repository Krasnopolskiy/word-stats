package io.github.krasnopolskiy.wordstats.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import io.github.krasnopolskiy.wordstats.WordCount;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(AnalysisController.class)
class AnalysisControllerTest {

    private static final Analysis SAMPLE = new Analysis(
        42,
        Instant.parse("2026-12-07T10:00:00Z"),
        2,
        2,
        7,
        27,
        List.of(new WordCount("the", 3), new WordCount("and", 1))
    );

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private AnalysisService service;

    @Test
    void createReturns201WithLocationAndBody() {
        given(service.create(any())).willReturn(SAMPLE);

        MvcTestResult result = post("{\"text\": \"the fox and the dog\\nthe end\", \"top\": 2}");

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/analyses/42");
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(42);
        assertThat(result).bodyJson().extractingPath("$.createdAt").isEqualTo("2026-12-07T10:00:00Z");
        assertThat(result).bodyJson().extractingPath("$.top").isEqualTo(2);
        assertThat(result).bodyJson().extractingPath("$.lines").isEqualTo(2);
        assertThat(result).bodyJson().extractingPath("$.words").isEqualTo(7);
        assertThat(result).bodyJson().extractingPath("$.characters").isEqualTo(27);
        assertThat(result).bodyJson().extractingPath("$.topWords[0].word").isEqualTo("the");
        assertThat(result).bodyJson().extractingPath("$.topWords[0].count").isEqualTo(3);
    }

    @Test
    void topDefaultsToTen() {
        given(service.create(any())).willReturn(SAMPLE);

        assertThat(post("{\"text\": \"the fox\"}")).hasStatus(HttpStatus.CREATED);

        then(service).should().create(new AnalysisRequest("the fox", 10));
    }

    @Test
    void blankTextGives400() {
        MvcTestResult result = post("{\"text\": \"   \"}");

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.text").isNotNull();
    }

    @Test
    void textOfExactly100000CharsIsAccepted() {
        given(service.create(any())).willReturn(SAMPLE);

        assertThat(post(textOfLength(100_000))).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void textOf100001CharsGives400() {
        MvcTestResult result = post(textOfLength(100_001));

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.text").isNotNull();
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 101 })
    void topOutOfRangeGives400(int top) {
        MvcTestResult result = post("{\"text\": \"the fox\", \"top\": " + top + "}");

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.top").isNotNull();
    }

    @Test
    void malformedJsonGives400() {
        assertProblem(post("{\"text\": "), HttpStatus.BAD_REQUEST);
    }

    @Test
    void missingTextGives400() {
        MvcTestResult result = post("{\"top\": 3}");

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.text").isNotNull();
    }

    @Test
    void topAsStringGives400() {
        assertProblem(post("{\"text\": \"the fox\", \"top\": \"ten\"}"), HttpStatus.BAD_REQUEST);
        then(service).should(never()).create(any());
    }

    @Test
    void getReturnsAnalysis() {
        given(service.get(42)).willReturn(SAMPLE);

        MvcTestResult result = mvc.get().uri("/api/analyses/42").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.topWords[1].word").isEqualTo("and");
    }

    @Test
    void nonNumericIdGives400() {
        assertProblem(mvc.get().uri("/api/analyses/abc").exchange(), HttpStatus.BAD_REQUEST);
    }

    @Test
    void unknownIdGives404() {
        given(service.get(7)).willThrow(new AnalysisNotFoundException(7));

        MvcTestResult result = mvc.get().uri("/api/analyses/7").exchange();

        assertProblem(result, HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Analysis 7 does not exist");
    }

    @Test
    void recentDefaultsToTwenty() {
        given(service.recent(20)).willReturn(
            List.of(new AnalysisSummary(42, Instant.parse("2026-12-07T10:00:00Z"), 2, 7, 27))
        );

        MvcTestResult result = mvc.get().uri("/api/analyses").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$[0].id").isEqualTo(42);
        assertThat(result).bodyJson().doesNotHavePath("$[0].topWords");
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, 101 })
    void limitOutOfRangeGives400(int limit) {
        assertProblem(
            mvc
                .get()
                .uri("/api/analyses?limit=" + limit)
                .exchange(),
            HttpStatus.BAD_REQUEST
        );
        then(service).should(never()).recent(limit);
    }

    private MvcTestResult post(String json) {
        return mvc.post().uri("/api/analyses").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private static String textOfLength(int length) {
        return "{\"text\": \"" + "a".repeat(length) + "\"}";
    }

    private static void assertProblem(MvcTestResult result, HttpStatus status) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
    }
}
