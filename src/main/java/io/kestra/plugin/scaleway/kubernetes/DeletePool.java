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
    title = "Delete a Scaleway Kapsule node pool",
    description = "Permanently removes a node pool and its nodes from a Kapsule cluster. This cannot be undone."
)
@Plugin(
    examples = {
        @Example(
            title = "Delete a node pool",
            full = true,
            code = """
                id: scaleway_delete_kapsule_pool
                namespace: company.team

                tasks:
                  - id: delete_pool
                    type: io.kestra.plugin.scaleway.kubernetes.DeletePool
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    region: fr-par
                    poolId: "22222222-2222-2222-2222-222222222222"
                """
        )
    }
)
public class DeletePool extends AbstractKapsule implements RunnableTask<VoidOutput> {

    @Schema(title = "Pool ID", description = "UUID of the node pool to delete.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> poolId;

    @Override
    public VoidOutput run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rPoolId = runContext.render(poolId).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("poolId is required to delete a node pool"));

        logger.info("Deleting node pool {} in region {}", rPoolId, rRegion);

        try (var client = client(runContext, rRegion)) {
            client.request("DELETE", "/pools/%s".formatted(ScalewayClient.identifier(rPoolId, "poolId")), null, Void.class);
        }

        return null;
    }
}
