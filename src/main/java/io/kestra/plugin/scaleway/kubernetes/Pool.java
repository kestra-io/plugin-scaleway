package io.kestra.plugin.scaleway.kubernetes;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.extern.jackson.Jacksonized;

/**
 * Shared shape for the Scaleway Kapsule node pool resource, returned by CreatePool and ResizePool.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Builder
@Jacksonized
@Getter
public class Pool implements io.kestra.core.models.tasks.Output {

    @Schema(title = "Pool ID", description = "UUID assigned by Scaleway.")
    private final String id;

    @Schema(title = "Cluster ID", description = "UUID of the cluster this pool belongs to.")
    @JsonProperty("cluster_id")
    private final String clusterId;

    @Schema(title = "Pool name")
    private final String name;

    @Schema(title = "Pool status", description = "One of ready, creating, deleting, deleted, scaling, upgrading, warning, locked, or error.")
    private final String status;

    @Schema(title = "Node type", description = "Scaleway commercial instance type used by the pool nodes, e.g. DEV1-M.")
    @JsonProperty("node_type")
    private final String nodeType;

    @Schema(title = "Pool size", description = "Current number of nodes in the pool.")
    private final Integer size;

    @Schema(title = "Minimum size", description = "Lower bound used by the autoscaler.")
    @JsonProperty("min_size")
    private final Integer minSize;

    @Schema(title = "Maximum size", description = "Upper bound used by the autoscaler.")
    @JsonProperty("max_size")
    private final Integer maxSize;

    @Schema(title = "Autoscaling enabled", description = "Whether the pool automatically scales between minSize and maxSize.")
    private final Boolean autoscaling;

    @Schema(title = "Autohealing enabled", description = "Whether Scaleway automatically replaces unhealthy nodes in the pool.")
    private final Boolean autohealing;

    @Schema(title = "Creation timestamp", description = "ISO-8601 timestamp of when the pool was created.")
    @JsonProperty("created_at")
    private final String createdAt;

    @Schema(title = "Last update timestamp", description = "ISO-8601 timestamp of the last update to the pool.")
    @JsonProperty("updated_at")
    private final String updatedAt;
}
