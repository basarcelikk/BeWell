package io.github.basarcelikk.bewell;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@RestController
public class HelloController {

    private int todaySteps = 7200;

    @GetMapping("/api/hello")
    public String hello() {
        return "BeWell is running!";
    }

    private final Map<LocalDate, Integer> stepsByDate = new ConcurrentHashMap<>();

@GetMapping("/api/steps")
public Map<LocalDate, Integer> getSteps() {
    return Map.copyOf(stepsByDate);
}

@PostMapping("/api/steps")
public Map<String, Integer> saveSteps(
        @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
        @RequestParam("steps") int steps) {
    stepsByDate.put(date, steps);
    return Map.of("steps", steps);
}
}
