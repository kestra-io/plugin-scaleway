package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.exceptions.IllegalVariableEvaluationException;
import io.kestra.core.runners.RunContext;
import io.kestra.plugin.scaleway.AbstractScalewayConnection;
import io.kestra.plugin.scaleway.ScalewayClient;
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
public abstract class AbstractKapsule extends AbstractScalewayConnection {

    // @Min cannot validate a Property<Integer> on Kestra 1.3, so bounds are checked after rendering.
    protected static void requireNonNegative(Integer value, String name) {
        if (value != null && value < 0) {
            throw new IllegalArgumentException("%s must be 0 or more, got %d".formatted(name, value));
        }
    }

    protected String regionalUrl(RunContext runContext, String rRegion) throws IllegalVariableEvaluationException {
        return ScalewayClient.k8sRegionalUrl(rEndpoint(runContext), rRegion);
    }
}
