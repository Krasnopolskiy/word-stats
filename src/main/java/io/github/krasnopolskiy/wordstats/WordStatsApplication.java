package io.github.krasnopolskiy.wordstats;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class WordStatsApplication {

    public static void main(String[] args) {
        SpringApplication.run(WordStatsApplication.class, args);
    }

    @Bean
    TextAnalyzer textAnalyzer() {
        return new TextAnalyzer();
    }
}
