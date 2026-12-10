package com.security.behaviour;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/** Calls the Python ML service. Sends only the numbers and a model id, never anything else. */
@Component
public class MlAuthClient {

    public record Verdict(double score, double threshold, boolean match) {
    }

    public record TrainResult(double threshold, int nTrain, int nVal, int nGenuine, int nImpostor,
                              String source) {
    }

    private final RestClient client;
    private final String key;

    public MlAuthClient(@Value("${ml.service.url:http://localhost:8000}") String url,
                        @Value("${ML_INTERNAL_KEY}") String key) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
        this.key = key;
    }

    public Verdict predict(String modelId, List<Double> features) {
        Map<?, ?> body = client.post()
                .uri("/ml/authentication/predict")
                .header("X-Internal-Key", key)
                .body(Map.of("user_id", modelId, "features", features))
                .retrieve()
                .body(Map.class);
        if (body == null || !(body.get("score") instanceof Number s)
                || !(body.get("threshold") instanceof Number t) || !(body.get("match") instanceof Boolean m)) {
            throw new IllegalStateException("unexpected response from the ML service");
        }
        return new Verdict(s.doubleValue(), t.doubleValue(), m);
    }

    /** Trains a per-user model from real browser samples; others' samples are the impostors. */
    public TrainResult train(String modelId, List<List<Double>> genuine, List<List<Double>> impostors) {
        Map<?, ?> body = client.post()
                .uri("/ml/authentication/train")
                .header("X-Internal-Key", key)
                .body(Map.of("user_id", modelId, "genuine", genuine, "impostors", impostors))
                .retrieve()
                .body(Map.class);
        if (body == null || !(body.get("threshold") instanceof Number t)) {
            throw new IllegalStateException("unexpected response from the ML service");
        }
        return new TrainResult(t.doubleValue(), asInt(body.get("n_train")), asInt(body.get("n_val")),
                asInt(body.get("n_genuine")), asInt(body.get("n_impostor")), asString(body.get("data_source")));
    }

    private static int asInt(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    private static String asString(Object value) {
        return value instanceof String s ? s : "";
    }
}
