package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.exceptions.IllegalVariableEvaluationException;
import io.kestra.core.runners.RunContext;
import io.kestra.plugin.scaleway.AbstractScalewayConnection;
import io.kestra.plugin.scaleway.ScalewayHttp;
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

    protected String regionalUrl(RunContext runContext, String rRegion) throws IllegalVariableEvaluationException {
        return ScalewayHttp.k8sRegionalUrl(rEndpoint(runContext), rRegion);
    }

    protected <T> T readJson(String body, Class<T> type, String resourceDescription) throws java.io.IOException {
        return ScalewayHttp.readRequired(body, type, resourceDescription);
    }
}
