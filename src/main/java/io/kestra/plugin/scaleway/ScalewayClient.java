package io.kestra.plugin.scaleway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import io.kestra.core.exceptions.IllegalVariableEvaluationException;
import io.kestra.core.http.HttpRequest;
import io.kestra.core.http.client.HttpClient;
import io.kestra.core.http.client.HttpClientResponseException;
import io.kestra.core.http.client.configurations.HttpConfiguration;
import io.kestra.core.http.client.configurations.TimeoutConfiguration;
import io.kestra.core.models.property.Property;
import io.kestra.core.runners.RunContext;
import io.kestra.core.serializers.JacksonMapper;
import jakarta.annotation.Nullable;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Pattern;

// Shared by tasks and the Trigger, which cannot extend a Task base class. Open one per run and close it.
public final class ScalewayClient implements AutoCloseable {
    public static final String DEFAULT_ENDPOINT = "https://api.scaleway.com";
    public static final String DEFAULT_REGION = "fr-par";

    // The Scaleway API speaks snake_case. Outputs stay camelCase since Kestra serializes them with its own mapper.
    public static final ObjectMapper MAPPER = JacksonMapper.ofJson(false).copy()
        .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);

    // Scaleway IDs and regions only use these characters. Anything else could rewrite the request path.
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z0-9-]+");
    private static final int MAX_ERROR_BODY_LENGTH = 500;
    private static final HttpConfiguration HTTP_CONFIGURATION = HttpConfiguration.builder()
        .timeout(TimeoutConfiguration.builder()
            .connectTimeout(Property.ofValue(Duration.ofSeconds(30)))
            .readIdleTimeout(Property.ofValue(Duration.ofSeconds(60)))
            .build())
        .build();

    private final HttpClient http;
    private final String secretKey;
    private final String baseUrl;

    private ScalewayClient(RunContext runContext, String secretKey, String baseUrl) throws IllegalVariableEvaluationException {
        this.http = new HttpClient(runContext, HTTP_CONFIGURATION);
        this.secretKey = secretKey;
        this.baseUrl = baseUrl;
    }

    public static ScalewayClient kapsule(RunContext runContext, String rSecretKey, String rEndpoint, String rRegion) throws IllegalVariableEvaluationException {
        var baseUrl = "%s/k8s/v1/regions/%s".formatted(rEndpoint.replaceAll("/+$", ""), identifier(rRegion, "region"));
        return new ScalewayClient(runContext, rSecretKey, baseUrl);
    }

    public static String identifier(String value, String name) {
        if (!IDENTIFIER.matcher(value).matches()) {
            throw new IllegalArgumentException("%s must contain only letters, digits and hyphens, got '%s'.".formatted(name, value));
        }
        return value;
    }

    // Returns null for Void.class. Throws ScalewayApiException on a non-2xx status, IllegalStateException on an empty body.
    public <T> T request(String method, String path, @Nullable Object body, Class<T> type) throws Exception {
        var builder = HttpRequest.builder()
            .addHeader("X-Auth-Token", secretKey)
            .addHeader("Accept", "application/json")
            .uri(URI.create("%s%s".formatted(baseUrl, path)))
            .method(method);
        if (body != null) {
            builder.body(HttpRequest.StringRequestBody.builder()
                .content(MAPPER.writeValueAsString(body))
                .contentType("application/json")
                .build());
        }

        String response;
        try {
            response = http.request(builder.build(), String.class).getBody();
        } catch (HttpClientResponseException e) {
            throw toApiException(e);
        }

        if (type == Void.class) {
            return null;
        }
        if (response == null || response.isBlank()) {
            throw new IllegalStateException("Scaleway API returned an empty response for %s %s, retry the task.".formatted(method, path));
        }
        return MAPPER.readValue(response, type);
    }

    @Override
    public void close() throws IOException {
        http.close();
    }

    private static ScalewayApiException toApiException(HttpClientResponseException e) {
        var status = e.getResponse() != null ? e.getResponse().getStatus().getCode() : 0;
        var body = responseBody(e);
        var message = body.length() > MAX_ERROR_BODY_LENGTH ? "%s...".formatted(body.substring(0, MAX_ERROR_BODY_LENGTH)) : body;

        try {
            var json = MAPPER.readTree(body);
            var apiMessage = json.path("message").asText(null);
            if (apiMessage != null) {
                var errorType = json.path("type").asText("");
                message = errorType.isBlank() ? apiMessage : "[%s] %s".formatted(errorType, apiMessage);
            }
        } catch (IOException ignored) {
            // not JSON, keep the truncated raw body
        }

        return new ScalewayApiException(status, "Scaleway API returned HTTP %d: %s. %s".formatted(status, message, hint(status)));
    }

    private static String hint(int status) {
        return switch (status) {
            case 401, 403 -> "Check the secretKey and its IAM permissions.";
            case 404 -> "Check the resource ID and the region.";
            case 409, 412 -> "The resource is busy or in an incompatible state, retry once it is ready.";
            case 429 -> "Rate limit reached, retry later.";
            default -> status >= 500 ? "Scaleway is unavailable, retry later." : "Check the task properties.";
        };
    }

    private static String responseBody(HttpClientResponseException e) {
        var body = e.getResponse() != null ? e.getResponse().getBody() : null;
        return switch (body) {
            case null -> "";
            case String s -> s;
            case byte[] b -> new String(b, StandardCharsets.UTF_8);
            default -> body.toString();
        };
    }
}
