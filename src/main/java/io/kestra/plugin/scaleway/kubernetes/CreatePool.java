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
    title = "Create a Scaleway Kapsule node pool",
    description = "Adds a new node pool to an existing Kapsule cluster."
)
@Plugin(
    examples = {
        @Example(
            title = "Add an autoscaling node pool to an existing cluster",
            full = true,
            code = """
                id: scaleway_create_kapsule_pool
                namespace: company.team

                tasks:
                  - id: create_pool
                    type: io.kestra.plugin.scaleway.kubernetes.CreatePool
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    region: fr-par
                    clusterId: "11111111-1111-1111-1111-111111111111"
                    name: workers
                    nodeType: DEV1-M
                    size: 3
                    autoscaling: true
                    minSize: 2
                    maxSize: 6
                """
        )
    }
)
public class CreatePool extends AbstractKapsule implements RunnableTask<Pool> {

    @Schema(title = "Cluster ID", description = "UUID of the Kapsule cluster to add the pool to.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> clusterId;

    @Schema(title = "Pool name", description = "Name of the node pool to create, must be unique within the cluster.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> name;

    @Schema(title = "Node type", description = "Scaleway commercial instance type to use for the pool nodes, e.g. DEV1-M, GP1-M, RENDER-S.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> nodeType;

    @Schema(title = "Pool size", description = "Number of nodes to create in the pool, 0 or more.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<@Min(0) Integer> size;

    @Schema(title = "Minimum size", description = "Lower bound used by the autoscaler when autoscaling is enabled, 0 or more.")
    @PluginProperty(group = "advanced")
    private Property<@Min(0) Integer> minSize;

    @Schema(title = "Maximum size", description = "Upper bound used by the autoscaler when autoscaling is enabled, 0 or more.")
    @PluginProperty(group = "advanced")
    private Property<@Min(0) Integer> maxSize;

    @Schema(title = "Autoscaling enabled", description = "Whether the pool automatically scales between minSize and maxSize. Defaults to false.")
    @Builder.Default
    @PluginProperty(group = "advanced")
    private Property<Boolean> autoscaling = Property.ofValue(false);

    @Schema(title = "Autohealing enabled", description = "Whether Scaleway automatically replaces unhealthy nodes in the pool. Defaults to true.")
    @Builder.Default
    @PluginProperty(group = "advanced")
    private Property<Boolean> autohealing = Property.ofValue(true);

    @Override
    public Pool run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rClusterId = runContext.render(clusterId).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("clusterId is required to create a node pool"));
        var rName = runContext.render(name).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("name is required to create a node pool"));

        var spec = PoolSpec.builder()
            .name(rName)
            .nodeType(runContext.render(nodeType).as(String.class)
                .orElseThrow(() -> new IllegalArgumentException("nodeType is required to create a node pool")))
            .size(runContext.render(size).as(Integer.class)
                .orElseThrow(() -> new IllegalArgumentException("size is required to create a node pool")))
            .minSize(runContext.render(minSize).as(Integer.class).orElse(null))
            .maxSize(runContext.render(maxSize).as(Integer.class).orElse(null))
            .autoscaling(runContext.render(autoscaling).as(Boolean.class).orElse(false))
            .autohealing(runContext.render(autohealing).as(Boolean.class).orElse(true))
            .build();

        logger.info("Creating node pool '{}' on Kapsule cluster {}", rName, rClusterId);

        try (var client = client(runContext, rRegion)) {
            var path = "/clusters/%s/pools".formatted(ScalewayClient.identifier(rClusterId, "clusterId"));
            return client.request("POST", path, spec, Pool.class);
        }
    }
}
