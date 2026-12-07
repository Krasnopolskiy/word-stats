package io.github.krasnopolskiy.wordstats.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.TestMethodOrder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * A user's journey through a running deployment at E2E_BASE_URL: open the page, analyse a text, open the saved
 * analysis, find it among the recent ones, get an error for an empty text. Each step builds on the one before.
 */
@TestInstance(Lifecycle.PER_CLASS)
@TestMethodOrder(OrderAnnotation.class)
class AnalysisJourneyE2ETest {

    private static final URI BASE = URI.create(
        System.getenv().getOrDefault("E2E_BASE_URL", "http://localhost:8080").replaceAll("/*$", "/")
    );

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final JsonMapper json = JsonMapper.builder().build();
    private final String marker = UUID.randomUUID().toString();

    private JsonNode created;
    private String location;

    @Test
    @Order(1)
    void healthIsUp() throws Exception {
        HttpResponse<String> response = get("actuator/health");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.readTree(response.body()).get("status").asString()).isEqualTo("UP");
    }

    @Test
    @Order(2)
    void homePageShowsForm() throws Exception {
        HttpResponse<String> response = get("");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("id=\"analyze-form\"", "word-stats");
    }

    @Test
    @Order(3)
    void userAnalysesTextAndGetsCorrectStats() throws Exception {
        HttpResponse<String> response = post("{\"text\": \"alpha beta alpha " + marker + "\", \"top\": 1}");

        assertThat(response.statusCode()).isEqualTo(201);
        created = json.readTree(response.body());
        location = response.headers().firstValue("Location").orElseThrow();
        assertThat(created.get("lines").asLong()).isEqualTo(1);
        assertThat(created.get("words").asLong()).isEqualTo(4);
        assertThat(created.get("topWords")).hasSize(1);
        assertThat(created.at("/topWords/0/word").asString()).isEqualTo("alpha");
        assertThat(created.at("/topWords/0/count").asLong()).isEqualTo(2);
    }

    @Test
    @Order(4)
    void userOpensSavedAnalysisByLocation() throws Exception {
        HttpResponse<String> response = get(location.replaceFirst("^/", ""));

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.readTree(response.body())).isEqualTo(created);
    }

    @Test
    @Order(5)
    void analysisAppearsInRecentList() throws Exception {
        HttpResponse<String> response = get("api/analyses?limit=100");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.readTree(response.body()).findValues("id"))
            .extracting(JsonNode::asLong)
            .contains(created.get("id").asLong());
    }

    @Test
    @Order(6)
    void emptyTextIsRejected() throws Exception {
        HttpResponse<String> response = post("{\"text\": \"\"}");

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(json.readTree(response.body()).at("/errors/text").isMissingNode()).isFalse();
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(BASE.resolve(path)).timeout(Duration.ofSeconds(30)).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(BASE.resolve("api/analyses"))
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
