package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.models.tasks.Output;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.extern.jackson.Jacksonized;

import java.time.Instant;
import java.util.List;

@Builder
@Jacksonized
@Getter
public class Cluster implements Output {

    @Schema(title = "Cluster ID", description = "UUID assigned by Scaleway.")
    private final String id;

    @Schema(title = "Cluster name")
    private final String name;

    @Schema(title = "Cluster description")
    private final String description;

    @Schema(title = "Cluster type", description = "Scaleway cluster offer type, e.g. kapsule.")
    private final String type;

    // String rather than ClusterStatus: a status added by Scaleway later must not break deserialization.
    @Schema(title = "Cluster status", description = "One of creating, ready, updating, deleting, deleted, locked, or pool_required.")
    private final String status;

    @Schema(title = "Kubernetes version")
    private final String version;

    @Schema(title = "Region", description = "Scaleway region the cluster runs in, e.g. fr-par.")
    private final String region;

    @Schema(title = "Project ID", description = "Scaleway project ID owning the cluster.")
    private final String projectId;

    @Schema(title = "CNI plugin", description = "Container Network Interface plugin used for pod networking.")
    private final String cni;

    @Schema(title = "Tags", description = "Tags attached to the cluster.")
    private final List<String> tags;

    @Schema(title = "Creation timestamp", description = "Timestamp of when the cluster was created.")
    private final Instant createdAt;

    @Schema(title = "Last update timestamp", description = "Timestamp of the last update to the cluster.")
    private final Instant updatedAt;
}
