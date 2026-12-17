package io.github.basarcelikk.bewell;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.beans.factory.annotation.Value;

@RestController
public class HelloController {

    private final JdbcClient jdbc;
    private final boolean demoMode;

    public HelloController(JdbcClient jdbc, @Value("${bewell.demo-mode:false}") boolean demoMode) {
        this.jdbc = jdbc;
        this.demoMode = demoMode;
    }

    @GetMapping("/api/config")
    public Map<String, Boolean> config() {
        return Map.of("demoMode", demoMode);
    }

    @GetMapping("/api/hello")
    public String hello() {
        return "BeWell is running!";
    }

    @GetMapping("/api/steps")
    public Map<LocalDate, Integer> getSteps() {
        return jdbc.sql("""
                SELECT entry_date, steps
                FROM step_entries
                WHERE steps IS NOT NULL
                """)
                .query(rows -> {
                    Map<LocalDate, Integer> entries = new HashMap<>();
                    while (rows.next()) {
                        entries.put(
                                rows.getObject("entry_date", LocalDate.class),
                                rows.getInt("steps"));
                    }
                    return entries;
                });
    }

    @PostMapping("/api/steps")
    public Map<String, Integer> saveSteps(
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam("steps") int steps) {
        saveCheckIn(date, steps, null, null, null, null);
        return Map.of("steps", steps);
    }

    public record DailyCheckIn(
            LocalDate date,
            Integer steps,
            Integer sleepMinutes,
            Integer waterMl,
            BigDecimal weightLb,
            Integer restingBpm) {
    }

    @GetMapping("/api/check-ins")
    public List<DailyCheckIn> getCheckIns() {
        return jdbc.sql("""
                SELECT entry_date, steps, sleep_minutes, water_ml, weight_lb, resting_bpm
                FROM step_entries
                ORDER BY entry_date DESC
                """)
                .query((row, rowNumber) -> new DailyCheckIn(
                        row.getObject("entry_date", LocalDate.class),
                        row.getObject("steps", Integer.class),
                        row.getObject("sleep_minutes", Integer.class),
                        row.getObject("water_ml", Integer.class),
                        row.getBigDecimal("weight_lb"),
                        row.getObject("resting_bpm", Integer.class)))
                .list();
    }

    @PostMapping("/api/check-ins")
    public Map<String, LocalDate> saveCheckIn(
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(name = "steps", required = false) Integer steps,
            @RequestParam(name = "sleepMinutes", required = false) Integer sleepMinutes,
            @RequestParam(name = "waterMl", required = false) Integer waterMl,
            @RequestParam(name = "weightLb", required = false) BigDecimal weightLb,
            @RequestParam(name = "restingBpm", required = false) Integer restingBpm) {
            if (demoMode) {
               throw new ResponseStatusException(
            HttpStatus.FORBIDDEN, "Demo check-ins are read-only.");     
               }

        if (steps == null && sleepMinutes == null && waterMl == null
                && weightLb == null && restingBpm == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Enter at least one measurement");
        }

        if ((steps != null && steps < 0)
                || (sleepMinutes != null && (sleepMinutes < 0 || sleepMinutes > 1440))
                || (waterMl != null && waterMl < 0)
                || (weightLb != null && weightLb.signum() <= 0)
                || (restingBpm != null && restingBpm <= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid check-in values");
        }

        jdbc.sql("""
                INSERT INTO step_entries
                    (entry_date, steps, sleep_minutes, water_ml, weight_lb, resting_bpm)
                VALUES (:date, :steps, :sleepMinutes, :waterMl, :weightLb, :restingBpm)
                ON CONFLICT (entry_date) DO UPDATE SET
                    steps = COALESCE(EXCLUDED.steps, step_entries.steps),
                    sleep_minutes = COALESCE(EXCLUDED.sleep_minutes, step_entries.sleep_minutes),
                    water_ml = COALESCE(EXCLUDED.water_ml, step_entries.water_ml),
                    weight_lb = COALESCE(EXCLUDED.weight_lb, step_entries.weight_lb),
                    resting_bpm = COALESCE(EXCLUDED.resting_bpm, step_entries.resting_bpm)
                """)
                .param("date", date)
                .param("steps", steps)
                .param("sleepMinutes", sleepMinutes)
                .param("waterMl", waterMl)
                .param("weightLb", weightLb)
                .param("restingBpm", restingBpm)
                .update();

        return Map.of("date", date);
    }
}