package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.RunnableTask;
import io.kestra.core.models.tasks.VoidOutput;
import io.kestra.core.runners.RunContext;
import io.kestra.plugin.scaleway.ScalewayClient;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

@SuperBuilder
@ToString
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@Schema(
    title = "Delete a Scaleway Kubernetes Kapsule cluster",
    description = "Permanently destroys a Kapsule cluster. This cannot be undone."
)
@Plugin(
    examples = {
        @Example(
            title = "Delete a Kapsule cluster and its attached resources",
            full = true,
            code = """
                id: scaleway_delete_kapsule
                namespace: company.team

                tasks:
                  - id: delete_cluster
                    type: io.kestra.plugin.scaleway.kubernetes.Delete
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    region: fr-par
                    clusterId: "11111111-1111-1111-1111-111111111111"
                    withAdditionalResources: true
                """
        )
    }
)
public class Delete extends AbstractKapsule implements RunnableTask<VoidOutput> {

    @Schema(title = "Cluster ID", description = "UUID of the Kapsule cluster to delete.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> clusterId;

    @Schema(
        title = "Delete additional resources",
        description = "Whether to also delete resources Kapsule created on the customer's behalf, e.g. load balancers and volumes. Defaults to false."
    )
    @Builder.Default
    @PluginProperty(group = "advanced")
    private Property<Boolean> withAdditionalResources = Property.ofValue(false);

    @Override
    public VoidOutput run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rClusterId = runContext.render(clusterId).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("clusterId is required to delete a Kapsule cluster"));
        var rWithAdditionalResources = runContext.render(withAdditionalResources).as(Boolean.class).orElse(false);

        logger.info("Deleting Kapsule cluster {} in region {} (withAdditionalResources={})", rClusterId, rRegion, rWithAdditionalResources);

        try (var client = client(runContext, rRegion)) {
            var path = "/clusters/%s?with_additional_resources=%s".formatted(ScalewayClient.identifier(rClusterId, "clusterId"), rWithAdditionalResources);
            client.request("DELETE", path, null, Void.class);
        }

        return null;
    }
}
