package io.kestra.plugin.scaleway.kubernetes;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

@Value
@Builder
@Jacksonized
@Schema(title = "Node pool specification", description = "Node pool settings sent to the Scaleway API when creating a pool.")
public class PoolSpec {

    @Schema(title = "Pool name", description = "Name of the node pool, must be unique within the cluster.")
    @NotNull
    String name;

    @Schema(title = "Node type", description = "Scaleway commercial instance type to use for the pool nodes, e.g. DEV1-M, GP1-M, RENDER-S.")
    @NotNull
    String nodeType;

    @Schema(title = "Pool size", description = "Number of nodes to create in the pool, 0 or more.")
    @NotNull
    @Min(0)
    Integer size;

    @Schema(title = "Minimum size", description = "Lower bound used by the autoscaler when autoscaling is enabled, 0 or more.")
    @Min(0)
    Integer minSize;

    @Schema(title = "Maximum size", description = "Upper bound used by the autoscaler when autoscaling is enabled, 0 or more.")
    @Min(0)
    Integer maxSize;

    @Schema(title = "Autoscaling enabled", description = "Whether the pool automatically scales between minSize and maxSize.")
    Boolean autoscaling;

    @Schema(title = "Autohealing enabled", description = "Whether Scaleway automatically replaces unhealthy nodes in the pool.")
    Boolean autohealing;
}
