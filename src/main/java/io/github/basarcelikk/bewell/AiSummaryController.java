package io.github.basarcelikk.bewell;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.jdbc.core.simple.JdbcClient;

@RestController
public class AiSummaryController {

    private final WeeklyReportController reports;
    private final RestClient gemini;
    private final String apiKey;
    private final JdbcClient jdbc;

    public AiSummaryController(
            WeeklyReportController reports,
            JdbcClient jdbc,
            @Value("${GEMINI_API_KEY:}") String apiKey) {
        this.reports = reports;
        this.jdbc = jdbc;
        this.apiKey = apiKey;

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(20));

        this.gemini = RestClient.builder()
                .baseUrl("https://generativelanguage.googleapis.com")
                .requestFactory(requestFactory)
                .build();
    }

    @PostMapping("/api/reports/weekly/ai-summary")
    public Map<String, String> generateSummary() {
        var report = reports.weeklyReport();

        var recordedFindings = report.findings().stream()
                .filter(finding -> finding.evidence().stream()
                        .flatMap(evidence -> evidence.dates().stream())
                        .anyMatch(date -> !date.isBefore(report.start())
                                && !date.isAfter(report.end())))
                .toList();

        if (recordedFindings.isEmpty()) {
            return Map.of("summary",
                    "No check-ins yet this week. Log a measurement to see a weekly insight.");
        }

        if (apiKey.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "AI summary is disabled.");
        }

        String findings = recordedFindings.stream()
                .map(WeeklyReportController.Finding::summary)
                .collect(Collectors.joining("\n"));

        String prompt = """
                Summarize the most useful findings from these BeWell weekly results.
                Write 2 or 3 short English sentences in one plain-text paragraph.
                Use no lists or headings.
                Use only facts and numbers explicitly present in the findings.
                Copy every number exactly as written. Never round, convert, or calculate new numbers.
                Keep each number attached to its original measurement, unit, and week.
                Compare weeks only where the findings support a comparison.
                Focus on recorded measurements. Do not list missing measurements.
                Do not add medical advice, diagnoses, or explanations for why something changed.

                Findings:
                """ + findings;

        var body = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(Map.of("text", prompt)))));

        LocalDate usageDate = LocalDate.now(ZoneId.of("America/New_York"));

        boolean slotReserved = jdbc.sql("""
                INSERT INTO ai_daily_usage (usage_date, request_count)
                VALUES (:usageDate, 1)
                ON CONFLICT (usage_date) DO UPDATE
                SET request_count = ai_daily_usage.request_count + 1
                WHERE ai_daily_usage.request_count < 20
                RETURNING request_count
                """)
                .param("usageDate", usageDate)
                .query(Integer.class)
                .optional()
                .isPresent();

        if (!slotReserved) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS, "Daily AI summary limit reached.");
        }
        GeminiResponse response;
        try {
            response = gemini.post()
                    .uri("/v1beta/models/gemini-3.5-flash-lite:generateContent")
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(GeminiResponse.class);
        } catch (RestClientException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Gemini request failed.");
        }

        if (response == null || response.candidates() == null
                || response.candidates().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Gemini returned no summary.");
        }

        Content content = response.candidates().get(0).content();
        if (content == null || content.parts() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Gemini returned no summary.");
        }

        String summary = content.parts().stream()
                .map(Part::text)
                .filter(text -> text != null && !text.isBlank())
                .collect(Collectors.joining(" "))
                .replaceAll("\\s+", " ")
                .strip();

        if (summary.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY, "Gemini returned no summary.");
        }

        return Map.of("summary", summary);

    }

    public record GeminiResponse(List<Candidate> candidates) {
    }

    public record Candidate(Content content) {
    }

    public record Content(List<Part> parts) {
    }

    public record Part(String text) {
    }
}
