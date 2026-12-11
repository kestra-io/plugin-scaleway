package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.RunnableTask;
import io.kestra.core.runners.RunContext;
import io.kestra.plugin.scaleway.ScalewayClient;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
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
    title = "Resize a Scaleway Kapsule node pool",
    description = """
        Updates a node pool's size or autoscaler bounds. Provide size for a fixed resize, or minSize/maxSize \
        to adjust the autoscaler range; at least one of the three must be set.
        """
)
@Plugin(
    examples = {
        @Example(
            title = "Scale a node pool up to 5 nodes",
            full = true,
            code = """
                id: scaleway_resize_kapsule_pool
                namespace: company.team

                tasks:
                  - id: resize_pool
                    type: io.kestra.plugin.scaleway.kubernetes.ResizePool
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    region: fr-par
                    poolId: "22222222-2222-2222-2222-222222222222"
                    size: 5
                """
        )
    }
)
public class ResizePool extends AbstractKapsule implements RunnableTask<Pool> {

    @Schema(title = "Pool ID", description = "UUID of the node pool to resize.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> poolId;

    @Schema(title = "Pool size", description = "New fixed number of nodes in the pool, 0 or more.")
    @PluginProperty(group = "main")
    private Property<@Min(0) Integer> size;

    @Schema(title = "Minimum size", description = "New lower bound used by the autoscaler, 0 or more.")
    @PluginProperty(group = "advanced")
    private Property<@Min(0) Integer> minSize;

    @Schema(title = "Maximum size", description = "New upper bound used by the autoscaler, 0 or more.")
    @PluginProperty(group = "advanced")
    private Property<@Min(0) Integer> maxSize;

    @Override
    public Pool run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rPoolId = runContext.render(poolId).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("poolId is required to resize a node pool"));
        var request = new ResizeRequest(
            runContext.render(size).as(Integer.class).orElse(null),
            runContext.render(minSize).as(Integer.class).orElse(null),
            runContext.render(maxSize).as(Integer.class).orElse(null)
        );

        if (request.size() == null && request.minSize() == null && request.maxSize() == null) {
            throw new IllegalArgumentException("At least one of size, minSize, or maxSize is required to resize a node pool");
        }

        logger.info("Resizing node pool {} in region {}", rPoolId, rRegion);

        try (var client = client(runContext, rRegion)) {
            var path = "/pools/%s".formatted(ScalewayClient.identifier(rPoolId, "poolId"));
            return client.request("PATCH", path, request, Pool.class);
        }
    }

    private record ResizeRequest(Integer size, Integer minSize, Integer maxSize) {
    }
}
