# How to use the Scaleway plugin

Manages [Scaleway](https://www.scaleway.com/) cloud resources from Kestra workflows, starting with Kubernetes Kapsule clusters.

## Authentication

Every task and the trigger authenticate with a Scaleway IAM API secret key, sent as the `X-Auth-Token` header on every request:

- `secretKey` (required): an IAM API secret key. Store it as a [secret](https://kestra.io/docs/concepts/secret) and reference it with `{{ secret('SCW_SECRET_KEY') }}`, never inline.
- `region` (optional, defaults to `fr-par`): the Scaleway region hosting the resources, one of `fr-par`, `nl-ams`, or `pl-waw`.
- `projectId` (optional): the Scaleway project ID owning the resources, required when the API key is not already scoped to a single project.
- `endpoint` (optional, defaults to `https://api.scaleway.com`): the API base URL. Override only to target a proxy or a mock.

Set `secretKey` and `region` once with [plugin defaults](https://kestra.io/docs/workflow-components/plugin-defaults) to avoid repeating them on every task.

## Tasks

### Kubernetes Kapsule (`io.kestra.plugin.scaleway.kubernetes`)

Tasks for managing Kapsule clusters and their node pools:

- `Create`: creates a cluster, optionally with node pools, and returns as soon as the API accepts the request without waiting for it to become ready. Without pools the cluster stays in `pool_required` until `CreatePool` adds one.
- `Get`: reads a single cluster's current details and status.
- `List`: lists every cluster in the configured region, filtered by `projectId` when set. Supports `fetchType` (`FETCH`, `FETCH_ONE`, `STORE`, `NONE`).
- `Delete`: permanently deletes a cluster, optionally with `withAdditionalResources` to also remove load balancers and volumes Kapsule created.
- `CreatePool`: adds a node pool to an existing cluster.
- `ResizePool`: updates a pool's fixed size or autoscaler `minSize`/`maxSize` bounds.
- `DeletePool`: permanently deletes a node pool.
- `GetKubeconfig`: downloads and decodes a cluster's kubeconfig and stores it in Kestra internal storage, since it holds cluster admin credentials. The output is the file URI.

Node pool specs (on `Create.pools` and `CreatePool`) use the Scaleway API's own field names (`node_type`, `min_size`, `max_size`, `autoscaling`, `autohealing`), not camelCase, since they are passed through as a map.

## Triggers

### `io.kestra.plugin.scaleway.kubernetes.Trigger`

Polls a single cluster (by `clusterId`) on an interval (`interval`, defaults to `PT30S`) and fires an execution the first time the cluster's status transitions into one of `targetStatuses` (defaults to `["ready"]`). The last observed status is persisted in the flow's namespace KV store so the trigger does not re-fire on every poll while the cluster stays in that status, only on the next transition.

Outputs `status` (the matched status) and `cluster` (the full cluster details at fire time).
