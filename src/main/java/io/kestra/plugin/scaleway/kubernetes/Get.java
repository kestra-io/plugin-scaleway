package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.RunnableTask;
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
    title = "Get a Scaleway Kubernetes Kapsule cluster",
    description = "Reads a single Kapsule cluster's details, including its current status."
)
@Plugin(
    examples = {
        @Example(
            title = "Get a cluster and log its status",
            full = true,
            code = """
                id: scaleway_get_kapsule
                namespace: company.team

                tasks:
                  - id: get_cluster
                    type: io.kestra.plugin.scaleway.kubernetes.Get
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    region: fr-par
                    clusterId: "11111111-1111-1111-1111-111111111111"
                  - id: log_status
                    type: io.kestra.plugin.core.log.Log
                    message: "Cluster {{ outputs.get_cluster.name }} is {{ outputs.get_cluster.status }}"
                """
        )
    }
)
public class Get extends AbstractKapsule implements RunnableTask<Cluster> {

    @Schema(title = "Cluster ID", description = "UUID of the Kapsule cluster to read.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> clusterId;

    @Override
    public Cluster run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rClusterId = runContext.render(clusterId).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("clusterId is required to get a Kapsule cluster"));

        logger.info("Fetching Kapsule cluster {} in region {}", rClusterId, rRegion);

        var url = "%s/clusters/%s".formatted(regionalUrl(runContext, rRegion), rClusterId);
        var response = call(runContext, "GET", url);

        return ScalewayClient.readRequired(response, Cluster.class, "cluster '%s'".formatted(rClusterId));
    }
}
