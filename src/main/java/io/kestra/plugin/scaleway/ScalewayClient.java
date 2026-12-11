package io.kestra.plugin.scaleway;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.kestra.core.http.HttpRequest;
import io.kestra.core.http.client.HttpClient;
import io.kestra.core.http.client.HttpClientResponseException;
import io.kestra.core.http.client.configurations.HttpConfiguration;
import io.kestra.core.http.client.configurations.TimeoutConfiguration;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContext;
import io.kestra.core.serializers.JacksonMapper;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

// Static so Trigger, which cannot extend a Task base class, shares the same HTTP and error handling.
public final class ScalewayClient {

    public static final String DEFAULT_ENDPOINT = "https://api.scaleway.com";

    public static final ObjectMapper MAPPER = JacksonMapper.ofJson();

    private ScalewayClient() {
    }

    public static String k8sRegionalUrl(String rEndpoint, String rRegion) {
        return "%s/k8s/v1/regions/%s".formatted(rEndpoint.replaceAll("/+$", ""), rRegion);
    }

    public static HttpConfiguration httpConfiguration() {
        return HttpConfiguration.builder()
            .timeout(TimeoutConfiguration.builder()
                .connectTimeout(Property.ofValue(Duration.ofSeconds(30)))
                .readIdleTimeout(Property.ofValue(Duration.ofSeconds(60)))
                .build())
            .build();
    }

    public static <T> T readRequired(String body, Class<T> type, String resourceDescription) throws java.io.IOException {
        if (body == null || body.isBlank()) {
            throw new IllegalStateException("Empty response from Scaleway API while fetching %s".formatted(resourceDescription));
        }
        return MAPPER.readValue(body, type);
    }

    public static String call(RunContext runContext, String secretKey, String method, String url) throws Exception {
        return call(runContext, secretKey, method, url, null);
    }

    public static String call(RunContext runContext, String secretKey, String method, String url, String jsonBody) throws Exception {
        try (var client = new HttpClient(runContext, httpConfiguration())) {
            var requestBuilder = HttpRequest.builder()
                .addHeader("X-Auth-Token", secretKey)
                .addHeader("Accept", "application/json")
                .uri(URI.create(url))
                .method(method);

            if (jsonBody != null) {
                requestBuilder.addHeader("Content-Type", "application/json")
                    .body(HttpRequest.StringRequestBody.builder()
                        .content(jsonBody)
                        .contentType("application/json")
                        .build());
            }

            try {
                var response = client.request(requestBuilder.build(), String.class);
                return response.getBody() != null ? response.getBody() : "";
            } catch (HttpClientResponseException e) {
                throw parseAndThrowError(e);
            }
        }
    }

    private static RuntimeException parseAndThrowError(HttpClientResponseException e) {
        var status = e.getResponse() != null ? e.getResponse().getStatus().getCode() : 0;
        var body = responseBodyAsString(e);
        var message = body;

        try {
            var json = MAPPER.readTree(body);
            var apiMessage = json.path("message").asText(null);
            if (apiMessage != null) {
                var type = json.path("type").asText(null);
                message = (type != null && !type.isBlank()) ? "[%s] %s".formatted(type, apiMessage) : apiMessage;
            }
        } catch (Exception ignored) {
            // response body is not JSON, fall back to the raw body
        }

        return new IllegalStateException(
            "Scaleway API returned HTTP %d: %s - check your secretKey, region and resource identifiers".formatted(status, message)
        );
    }

    private static String responseBodyAsString(HttpClientResponseException e) {
        var body = e.getResponse() != null ? e.getResponse().getBody() : null;
        if (body == null) {
            return "";
        }
        if (body instanceof String s) {
            return s;
        }
        if (body instanceof byte[] b) {
            return new String(b, StandardCharsets.UTF_8);
        }
        return body.toString();
    }
}
