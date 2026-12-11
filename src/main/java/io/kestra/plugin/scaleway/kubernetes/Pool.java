package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.models.tasks.Output;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.extern.jackson.Jacksonized;

import java.time.Instant;

@Builder
@Jacksonized
@Getter
public class Pool implements Output {

    @Schema(title = "Pool ID", description = "UUID assigned by Scaleway.")
    private final String id;

    @Schema(title = "Cluster ID", description = "UUID of the cluster this pool belongs to.")
    private final String clusterId;

    @Schema(title = "Pool name")
    private final String name;

    @Schema(title = "Pool status", description = "One of ready, scaling, upgrading, warning, locked, deleting, or deleted.")
    private final String status;

    @Schema(title = "Node type", description = "Scaleway commercial instance type used by the pool nodes, e.g. DEV1-M.")
    private final String nodeType;

    @Schema(title = "Pool size", description = "Current number of nodes in the pool.")
    private final Integer size;

    @Schema(title = "Minimum size", description = "Lower bound used by the autoscaler.")
    private final Integer minSize;

    @Schema(title = "Maximum size", description = "Upper bound used by the autoscaler.")
    private final Integer maxSize;

    @Schema(title = "Autoscaling enabled", description = "Whether the pool automatically scales between minSize and maxSize.")
    private final Boolean autoscaling;

    @Schema(title = "Autohealing enabled", description = "Whether Scaleway automatically replaces unhealthy nodes in the pool.")
    private final Boolean autohealing;

    @Schema(title = "Creation timestamp", description = "Timestamp of when the pool was created.")
    private final Instant createdAt;

    @Schema(title = "Last update timestamp", description = "Timestamp of the last update to the pool.")
    private final Instant updatedAt;
}
