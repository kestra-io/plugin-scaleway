package io.kestra.plugin.scaleway.kubernetes;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.RunnableTask;
import io.kestra.core.models.tasks.common.FetchType;
import io.kestra.core.runners.RunContext;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;

@SuperBuilder
@ToString
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@Schema(
    title = "Download a Scaleway Kapsule cluster's kubeconfig",
    description = """
        Fetches the kubeconfig for a Kapsule cluster, decodes it, and by default stores the plain YAML in \
        Kestra internal storage rather than returning it inline, since it embeds a client certificate and key. \
        Use the stored URI with a downstream task that accepts a kubeconfig file, such as io.kestra.plugin.kubernetes tasks.
        """
)
@Plugin(
    examples = {
        @Example(
            title = "Download a cluster's kubeconfig for use in a later task",
            full = true,
            code = """
                id: scaleway_get_kapsule_kubeconfig
                namespace: company.team

                tasks:
                  - id: get_kubeconfig
                    type: io.kestra.plugin.scaleway.kubernetes.GetKubeconfig
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    region: fr-par
                    clusterId: "11111111-1111-1111-1111-111111111111"
                """
        )
    }
)
public class GetKubeconfig extends AbstractKapsule implements RunnableTask<GetKubeconfig.Output> {

    @Schema(title = "Cluster ID", description = "UUID of the Kapsule cluster whose kubeconfig to download.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> clusterId;

    @Schema(
        title = "How to return the kubeconfig",
        description = "STORE saves the decoded kubeconfig YAML to internal storage and returns its URI (recommended, since it contains credentials). NONE returns the decoded YAML inline as a string output. Defaults to STORE."
    )
    @Builder.Default
    @PluginProperty(group = "processing")
    private Property<FetchType> fetchType = Property.ofValue(FetchType.STORE);

    @Override
    public Output run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rClusterId = runContext.render(clusterId).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("clusterId is required to download a kubeconfig"));
        var rFetchType = runContext.render(fetchType).as(FetchType.class).orElse(FetchType.STORE);

        if (rFetchType != FetchType.STORE && rFetchType != FetchType.NONE) {
            throw new IllegalArgumentException("fetchType must be STORE or NONE for GetKubeconfig, got %s".formatted(rFetchType));
        }

        logger.info("Fetching kubeconfig for Kapsule cluster {} in region {}", rClusterId, rRegion);

        var url = "%s/clusters/%s/kubeconfig".formatted(regionalUrl(runContext, rRegion), rClusterId);
        var response = call(runContext, "GET", url);
        var kubeconfig = readJson(response, KubeconfigResponse.class, "kubeconfig for cluster '%s'".formatted(rClusterId));

        if (kubeconfig.getContent() == null || kubeconfig.getContent().isBlank()) {
            throw new IllegalStateException("Empty kubeconfig content returned by the Scaleway API for cluster '%s'".formatted(rClusterId));
        }

        var decoded = new String(Base64.getDecoder().decode(kubeconfig.getContent()), StandardCharsets.UTF_8);

        if (rFetchType == FetchType.NONE) {
            return Output.builder().content(decoded).build();
        }

        var tempFile = runContext.workingDir().createTempFile(".yaml").toFile();
        Files.writeString(tempFile.toPath(), decoded, StandardCharsets.UTF_8);
        var uri = runContext.storage().putFile(tempFile);

        return Output.builder().uri(uri).build();
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @lombok.Data
    static class KubeconfigResponse {
        private String content;
    }

    @Builder
    @Getter
    public static class Output implements io.kestra.core.models.tasks.Output {
        @Schema(title = "Kubeconfig URI", description = "URI of the decoded kubeconfig YAML in Kestra internal storage. Populated when fetchType is STORE.")
        private final URI uri;

        @Schema(title = "Kubeconfig content", description = "Decoded kubeconfig YAML. Populated when fetchType is NONE.")
        private final String content;
    }
}
