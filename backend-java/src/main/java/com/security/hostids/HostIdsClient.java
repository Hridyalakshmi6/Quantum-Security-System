package com.security.hostids;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/** Calls the Python host-intrusion endpoint. Sends only named counts. */
@Component
public class HostIdsClient {

    public record Verdict(double score, double threshold, boolean flagged) {
    }

    private final RestClient client;
    private final String key;

    public HostIdsClient(@Value("${ml.service.url:http://localhost:8000}") String url,
                         @Value("${ML_INTERNAL_KEY}") String key) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                        .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
        this.key = key;
    }

    public Verdict predict(Map<String, Integer> window) {
        Map<?, ?> body = client.post()
                .uri("/ml/host/predict")
                .header("X-Internal-Key", key)
                .body(window)
                .retrieve()
                .body(Map.class);
        if (body == null || !(body.get("score") instanceof Number s)
                || !(body.get("threshold") instanceof Number t) || !(body.get("flagged") instanceof Boolean f)) {
            throw new IllegalStateException("unexpected response from the ML service");
        }
        return new Verdict(s.doubleValue(), t.doubleValue(), f);
    }
}
