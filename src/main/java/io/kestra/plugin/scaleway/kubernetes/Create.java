package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.tasks.RunnableTask;
import io.kestra.core.runners.RunContext;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.util.List;
import java.util.Locale;

@SuperBuilder
@ToString
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@Schema(
    title = "Create a Scaleway Kubernetes Kapsule cluster",
    description = """
        Creates a new Kapsule cluster, optionally with node pools. Cluster provisioning takes several minutes; \
        this task returns as soon as the API accepts the request, without waiting for the cluster to become ready. \
        Use the Trigger in this package to react once the cluster reaches the `ready` status.
        """
)
@Plugin(
    examples = {
        @Example(
            title = "Create a Kapsule cluster with a single node pool",
            full = true,
            code = """
                id: scaleway_create_kapsule
                namespace: company.team

                tasks:
                  - id: create_cluster
                    type: io.kestra.plugin.scaleway.kubernetes.Create
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    projectId: "11111111-1111-1111-1111-111111111111"
                    region: fr-par
                    name: prod-cluster
                    kubernetesVersion: "1.30.5"
                    pools:
                      - name: default
                        nodeType: DEV1-M
                        size: 3
                """
        )
    }
)
public class Create extends AbstractKapsule implements RunnableTask<Cluster> {
    private static final String DEFAULT_CLUSTER_TYPE = "kapsule";

    @Schema(title = "Project ID", description = "Scaleway project ID that will own the cluster.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> projectId;

    @Schema(title = "Cluster name", description = "Name of the Kubernetes cluster to create, must be unique within the project.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> name;

    @Schema(title = "Kubernetes version", description = "Kubernetes version to deploy, e.g. 1.30.5. See the Scaleway console for the list of supported versions.")
    @NotNull
    @PluginProperty(group = "main")
    private Property<String> kubernetesVersion;

    @Schema(
        title = "Node pools",
        description = "Node pools to create with the cluster. Without pools the cluster stays in pool_required until a CreatePool task adds one."
    )
    @PluginProperty(group = "main")
    private Property<List<PoolSpec>> pools;

    // String: Scaleway adds offer types (kapsule-dedicated-*) over time.
    @Schema(title = "Cluster type", description = "Scaleway cluster offer type. Defaults to kapsule.")
    @Builder.Default
    @PluginProperty(group = "advanced")
    private Property<String> clusterType = Property.ofValue(DEFAULT_CLUSTER_TYPE);

    @Schema(title = "CNI plugin", description = "Container Network Interface plugin used for pod networking. Defaults to CILIUM.")
    @Builder.Default
    @PluginProperty(group = "advanced")
    private Property<Cni> cni = Property.ofValue(Cni.CILIUM);

    @Schema(title = "Tags", description = "Tags to attach to the cluster.")
    @PluginProperty(group = "advanced")
    private Property<List<String>> tags;

    @Override
    public Cluster run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rProjectId = runContext.render(projectId).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("projectId is required to create a Kapsule cluster"));
        var rName = runContext.render(name).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("name is required to create a Kapsule cluster"));
        var rVersion = runContext.render(kubernetesVersion).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("kubernetesVersion is required to create a Kapsule cluster"));
        var rType = runContext.render(clusterType).as(String.class).orElse(DEFAULT_CLUSTER_TYPE);
        var rCni = runContext.render(cni).as(Cni.class).orElse(Cni.CILIUM);
        var rTags = runContext.render(tags).asList(String.class);
        var rPools = runContext.render(pools).asList(PoolSpec.class);

        var request = new CreateClusterRequest(
            rProjectId,
            rName,
            rVersion,
            rType,
            rCni.name().toLowerCase(Locale.ROOT),
            rTags.isEmpty() ? null : rTags,
            rPools.isEmpty() ? null : rPools
        );

        logger.info("Creating Kapsule cluster '{}' in region {}", rName, rRegion);

        try (var client = client(runContext, rRegion)) {
            var cluster = client.request("POST", "/clusters", request, Cluster.class);
            logger.info("Created Kapsule cluster {} ({})", cluster.getName(), cluster.getId());
            return cluster;
        }
    }

    private record CreateClusterRequest(
        String projectId,
        String name,
        String version,
        String type,
        String cni,
        List<String> tags,
        List<PoolSpec> pools
    ) {
    }
}
