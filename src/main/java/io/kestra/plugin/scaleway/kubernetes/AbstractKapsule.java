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

    protected ScalewayClient client(RunContext runContext, String rRegion) throws IllegalVariableEvaluationException {
        return ScalewayClient.kapsule(runContext, rSecretKey(runContext), rEndpoint(runContext), rRegion);
    }
}
