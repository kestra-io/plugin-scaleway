# Kestra Scaleway Plugin

## What

- Provides plugin components under `io.kestra.plugin.scaleway`.
- Root package holds shared connection/HTTP plumbing: `AbstractScalewayConnection` (base class for every task, holds `secretKey`, `region`, `endpoint`), `ScalewayClient` (HTTP client opened once per run: auth, snake_case JSON, ID validation, error hints, shared by tasks and the trigger since a trigger cannot extend a Task base class) and `ScalewayApiException` (non-2xx response with its status code).
- `io.kestra.plugin.scaleway.kubernetes` provides tasks and a trigger for Scaleway Kubernetes Kapsule: `Create`, `Get`, `List`, `Delete`, `CreatePool`, `ResizePool`, `DeletePool`, `GetKubeconfig`, and `Trigger`.

## Why

- What user problem does this solve? Teams running workloads on Scaleway need to provision, inspect, and tear down Kubernetes Kapsule clusters as part of a Kestra workflow, instead of scripting the Scaleway API by hand.
- Why would a team adopt this plugin in a workflow? It lets a flow create a cluster, wait for it to become ready via the trigger, download its kubeconfig, and hand off to `io.kestra.plugin.kubernetes` tasks, all declaratively.
- What operational/business outcome does it enable? Automates cluster lifecycle management (creation, scaling, teardown) and removes manual `scw` CLI or console steps from infrastructure workflows.

## How

### Architecture

Single-module plugin. Source packages under `io.kestra.plugin`:

- `scaleway` (connection base class, shared HTTP helper)
- `scaleway.kubernetes` (Kapsule tasks and trigger)

### Key Plugin Classes

- `io.kestra.plugin.scaleway.AbstractScalewayConnection`
- `io.kestra.plugin.scaleway.ScalewayClient`
- `io.kestra.plugin.scaleway.kubernetes.AbstractKapsule`
- `io.kestra.plugin.scaleway.kubernetes.Cluster` / `Pool` (response models), `PoolSpec` (node pool input shared by `Create` and `CreatePool`), `ClusterStatus` / `Cni` (enums)
- `io.kestra.plugin.scaleway.kubernetes.Create` / `Get` / `List` / `Delete`
- `io.kestra.plugin.scaleway.kubernetes.CreatePool` / `ResizePool` / `DeletePool`
- `io.kestra.plugin.scaleway.kubernetes.GetKubeconfig`
- `io.kestra.plugin.scaleway.kubernetes.Trigger`

### Project Structure

```
plugin-scaleway/
├── src/main/java/io/kestra/plugin/scaleway/
│   ├── AbstractScalewayConnection.java
│   ├── ScalewayClient.java
│   └── kubernetes/
├── src/test/java/io/kestra/plugin/scaleway/kubernetes/
├── build.gradle
└── README.md
```

## Local rules

- Base the wording on the implemented packages and classes, not on template README text.
- Put validation constraints on the Property type argument (`Property<@Min(0) Integer>`), never on the field: Hibernate Validator cannot validate the `Property` wrapper itself.
- Pass every rendered ID or region through `ScalewayClient.identifier(...)` before it goes into a URL, so a value with `/` or `..` cannot reach another Scaleway API with the user's token.

## References

- https://kestra.io/docs/plugin-developer-guide
- https://kestra.io/docs/plugin-developer-guide/contribution-guidelines

## Agents

- This is a Kestra plugin repository (`plugin-` prefix). Delegate coding tasks to the `kestra-plugins:developer` agent.
