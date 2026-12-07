package io.github.krasnopolskiy.wordstats.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.krasnopolskiy.wordstats.PostgresContainerConfig;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The API over real HTTP with the real database. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfig.class)
class AnalysisApiIT {

    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = JsonMapper.builder().build();

    @LocalServerPort
    private int port;

    @Test
    void postThenGetReturnsSameAnalysis() throws Exception {
        HttpResponse<String> created = post("{\"text\": \"the fox and the dog\\nthe end\", \"top\": 2}");

        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode body = json.readTree(created.body());
        assertThat(body.get("lines").asLong()).isEqualTo(2);
        assertThat(body.get("words").asLong()).isEqualTo(7);
        assertThat(words(body)).containsExactly("the 3", "and 1");

        String location = created.headers().firstValue("Location").orElseThrow();
        HttpResponse<String> fetched = get(location);

        assertThat(fetched.statusCode()).isEqualTo(200);
        assertThat(json.readTree(fetched.body())).isEqualTo(body);
    }

    @Test
    void punctuationOnlyTextGivesZeroWords() throws Exception {
        HttpResponse<String> created = post("{\"text\": \"!!! ... ?\"}");

        assertThat(created.statusCode()).isEqualTo(201);
        JsonNode body = json.readTree(created.body());
        assertThat(body.get("words").asLong()).isZero();
        assertThat(body.get("topWords").isEmpty()).isTrue();
    }

    @Test
    void recentListsNewestFirst() throws Exception {
        long first = json.readTree(post("{\"text\": \"first\"}").body()).get("id").asLong();
        long second = json.readTree(post("{\"text\": \"second\"}").body()).get("id").asLong();

        JsonNode recent = json.readTree(get("/api/analyses?limit=2").body());

        assertThat(recent.findValues("id")).extracting(JsonNode::asLong).containsExactly(second, first);
    }

    @Test
    void unknownIdGives404() throws Exception {
        HttpResponse<String> response = get("/api/analyses/999999999");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
    }

    private static List<String> words(JsonNode analysis) {
        return analysis
            .get("topWords")
            .valueStream()
            .map(word -> word.get("word").asString() + " " + word.get("count").asLong())
            .toList();
    }

    private HttpResponse<String> post(String body) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(uri("/api/analyses"))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(uri(path)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port).resolve(path);
    }
}
