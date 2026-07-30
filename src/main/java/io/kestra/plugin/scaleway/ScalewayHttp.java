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

/**
 * Shared HTTP + auth logic for the Scaleway Kubernetes Kapsule plugin.
 * Extracted as a static helper (rather than living only on {@link AbstractScalewayConnection}) because
 * {@code Trigger} extends {@code AbstractTrigger} and cannot share a Task superclass, yet still needs
 * the exact same request and error-parsing behavior.
 */
public final class ScalewayHttp {

    /**
     * Mutable only for unit tests, to redirect requests to a local mock server instead of the real Scaleway API.
     * Not a plugin property: it never appears in the task/trigger schema.
     */
    public static volatile String apiBaseUrl = "https://api.scaleway.com";

    public static final ObjectMapper MAPPER = JacksonMapper.ofJson();

    private ScalewayHttp() {
    }

    public static HttpConfiguration httpConfiguration() {
        return HttpConfiguration.builder()
            .timeout(TimeoutConfiguration.builder()
                .connectTimeout(Property.ofValue(Duration.ofSeconds(30)))
                .readIdleTimeout(Property.ofValue(Duration.ofSeconds(60)))
                .build())
            .build();
    }

    /**
     * Parses a JSON response body into the given type, failing with a clear message instead of a raw
     * Jackson exception when the API returns a 2xx with an empty body for an endpoint that always
     * returns a single resource on success (cluster/pool get, create, resize).
     */
    public static <T> T readRequired(String body, Class<T> type, String resourceDescription) throws java.io.IOException {
        if (body == null || body.isBlank()) {
            throw new IllegalStateException("Empty response from Scaleway API while fetching " + resourceDescription);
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
                message = (type != null && !type.isBlank()) ? "[" + type + "] " + apiMessage : apiMessage;
            }
        } catch (Exception ignored) {
            // response body is not JSON, fall back to the raw body
        }

        return new IllegalStateException(
            "Scaleway API returned HTTP " + status + ": " + message
                + " - check your secretKey, region and resource identifiers"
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
