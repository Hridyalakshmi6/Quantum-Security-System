package com.security.health;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final RestClient mlClient;
    private final String mlKey;

    public HealthController(
            @Value("${ml.service.url:http://localhost:8000}") String mlUrl,
            @Value("${ML_INTERNAL_KEY}") String mlKey) {
        this.mlClient = RestClient.builder().baseUrl(mlUrl).build();
        this.mlKey = mlKey;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("backend", "UP");
        try {
            Map<?, ?> ml = mlClient.get()
                    .uri("/ml/health")
                    .header("X-Internal-Key", mlKey)
                    .retrieve()
                    .body(Map.class);
            result.put("mlService", ml);
        } catch (Exception e) {
            result.put("mlService", "DOWN");
        }
        return result;
    }
}