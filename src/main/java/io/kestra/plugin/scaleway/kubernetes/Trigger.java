package io.kestra.plugin.scaleway.kubernetes;

import io.kestra.core.models.annotations.Example;
import io.kestra.core.models.annotations.Plugin;
import io.kestra.core.models.annotations.PluginProperty;
import io.kestra.core.models.conditions.ConditionContext;
import io.kestra.core.models.executions.Execution;
import io.kestra.core.models.property.Property;
import io.kestra.core.models.triggers.AbstractTrigger;
import io.kestra.core.models.triggers.PollingTriggerInterface;
import io.kestra.core.models.triggers.TriggerContext;
import io.kestra.core.models.triggers.TriggerOutput;
import io.kestra.core.models.triggers.TriggerService;
import io.kestra.core.runners.RunContext;
import io.kestra.core.storages.kv.KVMetadata;
import io.kestra.core.storages.kv.KVValueAndMetadata;
import io.kestra.plugin.scaleway.ScalewayClient;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

// Connection properties duplicate AbstractScalewayConnection (a trigger cannot extend Task): keep them in lockstep.
@SuperBuilder
@ToString
@EqualsAndHashCode
@Getter
@NoArgsConstructor
@Schema(
    title = "Trigger on a Scaleway Kapsule cluster status",
    description = """
        Polls a single Kapsule cluster and fires an execution the first time its status transitions into one \
        of the configured targetStatuses. The last observed status is persisted in the flow's namespace KV \
        store so the trigger does not fire again on every subsequent poll while the cluster stays in that status.
        """
)
@Plugin(
    examples = {
        @Example(
            title = "Trigger a flow once a newly created cluster becomes ready",
            full = true,
            code = """
                id: scaleway_kapsule_ready
                namespace: company.team

                tasks:
                  - id: log_ready
                    type: io.kestra.plugin.core.log.Log
                    message: "Cluster {{ trigger.cluster.name }} is now {{ trigger.status }}"

                triggers:
                  - id: cluster_ready
                    type: io.kestra.plugin.scaleway.kubernetes.Trigger
                    secretKey: "{{ secret('SCW_SECRET_KEY') }}"
                    region: fr-par
                    clusterId: "11111111-1111-1111-1111-111111111111"
                    interval: PT30S
                """
        )
    }
)
public class Trigger extends AbstractTrigger implements PollingTriggerInterface, TriggerOutput<Trigger.Output> {

    @Schema(
        title = "Secret key",
        description = "Scaleway IAM API secret key used to authenticate requests. Generate one from the Scaleway console under IAM > API keys."
    )
    @NotNull
    @PluginProperty(group = "connection", secret = true)
    @ToString.Exclude
    protected Property<String> secretKey;

    @Schema(
        title = "Region",
        description = "Scaleway region hosting the cluster: fr-par, nl-ams, or pl-waw. Defaults to fr-par."
    )
    @Builder.Default
    @PluginProperty(group = "connection")
    protected Property<String> region = Property.ofValue("fr-par");

    @Schema(
        title = "API endpoint",
        description = "Base URL of the Scaleway API. Defaults to https://api.scaleway.com. Override only to target a proxy or a mock."
    )
    @Builder.Default
    @PluginProperty(group = "connection")
    protected Property<String> endpoint = Property.ofValue(ScalewayClient.DEFAULT_ENDPOINT);

    @Schema(title = "Cluster ID", description = "UUID of the Kapsule cluster to watch.")
    @NotNull
    @PluginProperty(group = "main")
    protected Property<String> clusterId;

    @Schema(
        title = "Target statuses",
        description = "Cluster statuses that trigger an execution once reached, e.g. ready, error. Defaults to [\"ready\"]. Matching is case-insensitive."
    )
    @Builder.Default
    @PluginProperty(group = "main")
    protected Property<List<String>> targetStatuses = Property.ofValue(List.of("ready"));

    @Schema(title = "Polling interval", description = "ISO-8601 duration between polls. Defaults to PT30S.")
    @Builder.Default
    @PluginProperty(group = "execution")
    protected Duration interval = Duration.ofSeconds(30);

    @Override
    public Duration getInterval() {
        return this.interval;
    }

    @Override
    public Optional<Execution> evaluate(ConditionContext conditionContext, TriggerContext context) throws Exception {
        var runContext = conditionContext.getRunContext();
        var logger = runContext.logger();

        var rSecretKey = runContext.render(this.secretKey).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("secretKey is required to authenticate with the Scaleway API"));
        var rRegion = runContext.render(this.region).as(String.class).orElse("fr-par");
        var rClusterId = runContext.render(this.clusterId).as(String.class)
            .orElseThrow(() -> new IllegalArgumentException("clusterId is required"));
        var rTargetStatuses = Optional.ofNullable(runContext.render(this.targetStatuses).asList(String.class))
            .filter(statuses -> !statuses.isEmpty())
            .orElse(List.of("ready"));

        var rEndpoint = runContext.render(this.endpoint).as(String.class).orElse(ScalewayClient.DEFAULT_ENDPOINT);
        var url = "%s/clusters/%s".formatted(ScalewayClient.k8sRegionalUrl(rEndpoint, rRegion), rClusterId);
        var body = ScalewayClient.call(runContext, rSecretKey, "GET", url);
        var cluster = ScalewayClient.readRequired(body, Cluster.class, "cluster '%s'".formatted(rClusterId));
        var status = cluster.getStatus();

        var kv = runContext.namespaceKv(context.getNamespace());
        var kvKey = watermarkKey(context.getFlowId(), context.getTriggerId(), rClusterId);
        var previousStatus = kv.getValue(kvKey).map(v -> String.valueOf(v.value())).orElse(null);

        if (status != null) {
            kv.put(kvKey, new KVValueAndMetadata(new KVMetadata((String) null, (Duration) null), status));
        }

        var matchesTarget = status != null && rTargetStatuses.stream().anyMatch(status::equalsIgnoreCase);
        var statusChanged = previousStatus == null || !previousStatus.equalsIgnoreCase(status);

        if (!matchesTarget || !statusChanged) {
            return Optional.empty();
        }

        logger.info("Kapsule cluster {} reached status '{}', triggering execution", rClusterId, status);

        var output = Output.builder()
            .status(status)
            .cluster(cluster)
            .build();

        return Optional.of(TriggerService.generateExecution(this, conditionContext, context, output));
    }

    // Length-prefixed segments so ("ab", "c") and ("a", "bc") never produce the same key.
    private static String watermarkKey(String flowId, String triggerId, String clusterId) {
        return "scw_kapsule_status_%s%s%s".formatted(segment(flowId), segment(triggerId), segment(clusterId));
    }

    private static String segment(String value) {
        var normalized = Objects.requireNonNullElse(value, "");
        return "%d_%s_".formatted(normalized.length(), normalized);
    }

    @Builder
    @Getter
    public static class Output implements io.kestra.core.models.tasks.Output {
        @Schema(title = "Cluster status", description = "The Kapsule cluster status that matched one of the configured targetStatuses and triggered this execution.")
        private final String status;

        @Schema(title = "Cluster", description = "Full Kapsule cluster details at the time the trigger fired.")
        private final Cluster cluster;
    }
}
