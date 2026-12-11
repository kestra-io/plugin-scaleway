package io.kestra.plugin.scaleway;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.kestra.core.exceptions.IllegalVariableEvaluationException;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.Task;
import io.kestra.core.runners.RunContext;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

/**
 * Base class for Scaleway task connection properties, shared by every Kestra Scaleway task.
 * Only holds the pieces common to any Scaleway API call (auth, region, project); resource-specific
 * base URLs live in per-service abstract classes such as {@code AbstractKapsule}.
 */
@SuperBuilder
@ToString
@EqualsAndHashCode
@Getter
@NoArgsConstructor
public abstract class AbstractScalewayConnection extends Task {

    @Schema(
        title = "Secret key",
        description = "Scaleway IAM API secret key used to authenticate requests. Generate one from the Scaleway console under IAM > API keys."
    )
    @NotNull
    @PluginProperty(group = "connection", secret = true)
    @ToString.Exclude
    protected Property<String> secretKey;

    @Schema(
        title = "Region",
        description = "Scaleway region hosting the resources: fr-par, nl-ams, or pl-waw. Defaults to fr-par."
    )
    @Builder.Default
    @PluginProperty(group = "connection")
    protected Property<String> region = Property.ofValue("fr-par");

    @Schema(
        title = "API endpoint",
        description = "Base URL of the Scaleway API. Defaults to https://api.scaleway.com. Override only to target a proxy or a mock."
    )
    @Builder.Default
    @PluginProperty(group = "connection")
    protected Property<String> endpoint = Property.ofValue(ScalewayHttp.DEFAULT_ENDPOINT);

    @Schema(
        title = "Project ID",
        description = "Scaleway project ID owning the resources. Required when the API key is not scoped to a single project."
    )
    @PluginProperty(group = "connection")
    protected Property<String> projectId;

    protected static final ObjectMapper MAPPER = ScalewayHttp.MAPPER;

    protected String rSecretKey(RunContext runContext) throws IllegalVariableEvaluationException {
        return runContext.render(secretKey).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("secretKey is required to authenticate with the Scaleway API"));
    }

    protected String rRegion(RunContext runContext) throws IllegalVariableEvaluationException {
        return runContext.render(region).as(String.class).orElse("fr-par");
    }

    protected String rEndpoint(RunContext runContext) throws IllegalVariableEvaluationException {
        return runContext.render(endpoint).as(String.class).orElse(ScalewayHttp.DEFAULT_ENDPOINT);
    }

    protected String rProjectId(RunContext runContext) throws IllegalVariableEvaluationException {
        return runContext.render(projectId).as(String.class).orElse(null);
    }

    protected String call(RunContext runContext, String method, String url) throws Exception {
        return ScalewayHttp.call(runContext, rSecretKey(runContext), method, url);
    }

    protected String call(RunContext runContext, String method, String url, String jsonBody) throws Exception {
        return ScalewayHttp.call(runContext, rSecretKey(runContext), method, url, jsonBody);
    }
}
