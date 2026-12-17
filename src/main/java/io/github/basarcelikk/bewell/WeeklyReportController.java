package io.github.basarcelikk.bewell;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleFunction;
import java.util.function.Function;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.basarcelikk.bewell.HelloController.DailyCheckIn;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;

@RestController
public class WeeklyReportController {

        private static final int STEP_GOAL = 8_000;
        private static final double ML_PER_FL_OZ = 29.5735295625;
        @Value("${bewell.demo-report-date:}")
        private String demoReportDate = "";

        private final JdbcClient jdbc;

        public WeeklyReportController(JdbcClient jdbc) {
                this.jdbc = jdbc;
        }

        public record Evidence(String period, List<LocalDate> dates) {
        }

        public record Finding(String summary, List<Evidence> evidence) {
        }

        public record WeeklyReport(
                        LocalDate start,
                        LocalDate end,
                        LocalDate previousStart,
                        LocalDate previousEnd,
                        List<Finding> findings) {
        }

        @GetMapping("/api/reports/weekly")
        public WeeklyReport weeklyReport() {
                LocalDate today = demoReportDate.isBlank()
                                ? LocalDate.now(ZoneId.of("America/New_York"))
                                : LocalDate.parse(demoReportDate);
                LocalDate start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                LocalDate previousStart = start.minusWeeks(1);
                LocalDate previousEnd = start.minusDays(1);

                List<DailyCheckIn> entries = jdbc.sql("""
                                SELECT entry_date, steps, sleep_minutes, water_ml, weight_lb, resting_bpm
                                FROM step_entries
                                WHERE entry_date BETWEEN :previousStart AND :today
                                ORDER BY entry_date
                                """)
                                .param("previousStart", previousStart)
                                .param("today", today)
                                .query((row, rowNumber) -> new DailyCheckIn(
                                                row.getObject("entry_date", LocalDate.class),
                                                row.getObject("steps", Integer.class),
                                                row.getObject("sleep_minutes", Integer.class),
                                                row.getObject("water_ml", Integer.class),
                                                row.getBigDecimal("weight_lb"),
                                                row.getObject("resting_bpm", Integer.class)))
                                .list();

                List<DailyCheckIn> current = entries.stream()
                                .filter(entry -> !entry.date().isBefore(start))
                                .toList();

                List<DailyCheckIn> previous = entries.stream()
                                .filter(entry -> entry.date().isBefore(start))
                                .toList();

                List<Finding> findings = new ArrayList<>();

                findings.add(compare("Average sleep", entry -> entry.sleepMinutes(),
                                WeeklyReportController::sleepDuration, current, previous));

                findings.add(compare("Average daily steps", entry -> entry.steps(),
                                value -> String.format(Locale.US, "%,.0f steps", value),
                                current, previous));

                findings.add(compare("Average daily water", entry -> entry.waterMl(),
                                value -> String.format(Locale.US, "%.1f fl oz", value / ML_PER_FL_OZ),
                                current, previous));

                findings.add(compare("Average weight", entry -> entry.weightLb(),
                                value -> String.format(Locale.US, "%.1f lb", value),
                                current, previous));

                findings.add(compare("Average resting heart rate", entry -> entry.restingBpm(),
                                value -> String.format(Locale.US, "%.1f bpm", value),
                                current, previous));

                List<DailyCheckIn> stepDays = recorded(current, entry -> entry.steps());
                List<DailyCheckIn> goalDays = stepDays.stream()
                                .filter(entry -> {
                                        Integer steps = entry.steps();
                                        return steps != null && steps >= STEP_GOAL;
                                })
                                .toList();

                String goal = String.format(Locale.US, "%,d steps", STEP_GOAL);
                String goalSummary = stepDays.isEmpty()
                                ? "Step goal (" + goal + "): no step records this week."
                                : "You reached the " + goal + " goal on " + goalDays.size()
                                                + " of " + stepDays.size() + " recorded days this week.";

                findings.add(new Finding(goalSummary, List.of(
                                evidence("Days with step records", stepDays),
                                evidence("Days that met the goal", goalDays))));

                return new WeeklyReport(start, today, previousStart, previousEnd, findings);
        }

        private static Finding compare(
                        String label,
                        Function<DailyCheckIn, ? extends Number> metric,
                        DoubleFunction<String> format,
                        List<DailyCheckIn> current,
                        List<DailyCheckIn> previous) {
                List<DailyCheckIn> currentDays = recorded(current, metric);
                List<DailyCheckIn> previousDays = recorded(previous, metric);

                String currentValue = currentDays.isEmpty()
                                ? "no records"
                                : format.apply(average(currentDays, metric));

                String previousValue = previousDays.isEmpty()
                                ? "no records"
                                : format.apply(average(previousDays, metric));

                String summary = label + " — this week: " + currentValue
                                + "; last week: " + previousValue + ".";

                if (!currentDays.isEmpty() && !previousDays.isEmpty()) {
                        double difference = average(currentDays, metric) - average(previousDays, metric);
                        String formattedDifference = format.apply(Math.abs(difference));

                        if (!formattedDifference.equals(format.apply(0))) {
                                summary += " " + formattedDifference
                                                + (difference > 0 ? " more" : " less") + " this week.";
                        }
                }

                return new Finding(summary, List.of(
                                evidence("This week", currentDays),
                                evidence("Last week", previousDays)));
        }

        private static List<DailyCheckIn> recorded(
                        List<DailyCheckIn> entries,
                        Function<DailyCheckIn, ? extends Number> metric) {
                return entries.stream()
                                .filter(entry -> metric.apply(entry) != null)
                                .toList();
        }

        private static Evidence evidence(String period, List<DailyCheckIn> entries) {
                return new Evidence(period, entries.stream().map(entry -> entry.date()).toList());
        }

        private static double average(
                        List<DailyCheckIn> entries,
                        Function<DailyCheckIn, ? extends Number> metric) {
                return entries.stream()
                                .map(metric)
                                .filter(value -> value != null)
                                .mapToDouble(value -> value.doubleValue())
                                .average()
                                .orElseThrow();
        }

        private static String sleepDuration(double minutes) {
                long rounded = Math.round(minutes);
                return rounded / 60 + " hr " + rounded % 60 + " min";
        }
}