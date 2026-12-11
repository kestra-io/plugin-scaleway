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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@SuperBuilder
@ToString
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@Schema(
    title = "Create a Scaleway Kubernetes Kapsule cluster",
    description = """
        Creates a new Kapsule cluster with at least one node pool. Cluster provisioning takes several minutes; \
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
                        node_type: DEV1-M
                        size: 3
                """
        )
    }
)
public class Create extends AbstractKapsule implements RunnableTask<Cluster> {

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
        description = """
            At least one node pool to create with the cluster. Each entry is a map using the Scaleway API field \
            names: name, node_type, size, and optionally min_size, max_size, autoscaling, autohealing.
            """
    )
    @NotNull
    @PluginProperty(group = "main")
    private Property<List<Map<String, Object>>> pools;

    @Schema(title = "Cluster type", description = "Scaleway cluster offer type. Defaults to kapsule.")
    @Builder.Default
    @PluginProperty(group = "advanced")
    private Property<String> clusterType = Property.ofValue("kapsule");

    @Schema(title = "CNI plugin", description = "Container Network Interface plugin used for pod networking: cilium, calico, flannel, or kilo. Defaults to cilium.")
    @Builder.Default
    @PluginProperty(group = "advanced")
    private Property<String> cni = Property.ofValue("cilium");

    @Schema(title = "Tags", description = "Tags to attach to the cluster.")
    @PluginProperty(group = "advanced")
    private Property<List<String>> tags;

    @Override
    public Cluster run(RunContext runContext) throws Exception {
        var logger = runContext.logger();

        var rRegion = rRegion(runContext);
        var rName = runContext.render(name).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("name is required to create a Kapsule cluster"));
        var rVersion = runContext.render(kubernetesVersion).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("kubernetesVersion is required to create a Kapsule cluster"));
        var rType = runContext.render(clusterType).as(String.class).orElse("kapsule");
        var rCni = runContext.render(cni).as(String.class).orElse("cilium");
        var rProjectId = rProjectId(runContext);
        var rTags = Optional.ofNullable(runContext.render(tags).asList(String.class)).orElse(List.of());

        var rPools = runContext.render(pools).asList(Map.class);
        if (rPools.isEmpty()) {
            throw new IllegalArgumentException("pools must contain at least one node pool to create a Kapsule cluster");
        }

        var body = new LinkedHashMap<String, Object>();
        body.put("name", rName);
        body.put("version", rVersion);
        body.put("type", rType);
        body.put("cni", rCni);
        if (rProjectId != null) {
            body.put("project_id", rProjectId);
        }
        if (!rTags.isEmpty()) {
            body.put("tags", rTags);
        }
        body.put("pools", rPools);

        logger.info("Creating Kapsule cluster '{}' in region {}", rName, rRegion);

        var url = "%s/clusters".formatted(regionalUrl(runContext, rRegion));
        var response = call(runContext, "POST", url, MAPPER.writeValueAsString(body));
        var cluster = readJson(response, Cluster.class, "created cluster '%s'".formatted(rName));

        logger.info("Created Kapsule cluster {} ({})", cluster.getName(), cluster.getId());

        return cluster;
    }
}
