package io.kestra.plugin.scaleway.kubernetes;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.extern.jackson.Jacksonized;

import java.util.List;

/**
 * Shared shape for the Scaleway Kapsule cluster resource, returned by Create, Get and List,
 * and used as the Trigger output when a cluster reaches a watched status.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Builder
@Jacksonized
@Getter
public class Cluster implements io.kestra.core.models.tasks.Output {

    @Schema(title = "Cluster ID", description = "UUID assigned by Scaleway.")
    private final String id;

    @Schema(title = "Cluster name")
    private final String name;

    @Schema(title = "Cluster description")
    private final String description;

    @Schema(title = "Cluster type", description = "Scaleway cluster offer type, e.g. kapsule.")
    private final String type;

    @Schema(title = "Cluster status", description = "One of creating, ready, updating, deleting, deleted, locked, pool_required, or error.")
    private final String status;

    @Schema(title = "Kubernetes version")
    private final String version;

    @Schema(title = "Region", description = "Scaleway region the cluster runs in, e.g. fr-par.")
    private final String region;

    @Schema(title = "Project ID", description = "Scaleway project ID owning the cluster.")
    @JsonProperty("project_id")
    private final String projectId;

    @Schema(title = "CNI plugin", description = "Container Network Interface plugin used for pod networking.")
    private final String cni;

    @Schema(title = "Tags", description = "Tags attached to the cluster.")
    private final List<String> tags;

    @Schema(title = "Creation timestamp", description = "ISO-8601 timestamp of when the cluster was created.")
    @JsonProperty("created_at")
    private final String createdAt;

    @Schema(title = "Last update timestamp", description = "ISO-8601 timestamp of the last update to the cluster.")
    @JsonProperty("updated_at")
    private final String updatedAt;
}
