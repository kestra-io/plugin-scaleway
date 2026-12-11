# How to use the Scaleway plugin

Manages [Scaleway](https://www.scaleway.com/) cloud resources from Kestra workflows, starting with Kubernetes Kapsule clusters.

## Authentication

Every task and the trigger authenticate with a Scaleway IAM API secret key, sent as the `X-Auth-Token` header on every request:

- `secretKey` (required): an IAM API secret key. Store it as a [secret](https://kestra.io/docs/concepts/secret) and reference it with `{{ secret('SCW_SECRET_KEY') }}`, never inline.
- `region` (optional, defaults to `fr-par`): the Scaleway region hosting the resources, one of `fr-par`, `nl-ams`, or `pl-waw`.
- `endpoint` (optional, defaults to `https://api.scaleway.com`): the API base URL. Override only to target a proxy or a mock.

Set `secretKey` and `region` once with [plugin defaults](https://kestra.io/docs/workflow-components/plugin-defaults) to avoid repeating them on every task.

## Tasks

### Kubernetes Kapsule (`io.kestra.plugin.scaleway.kubernetes`)

Tasks for managing Kapsule clusters and their node pools:

- `Create`: creates a cluster in `projectId`, optionally with node pools, and returns as soon as the API accepts the request without waiting for it to become ready. Without pools the cluster stays in `pool_required` until `CreatePool` adds one.
- `Get`: reads a single cluster's current details and status.
- `List`: lists every cluster in the configured region, filtered by `projectId` when set. Pages through all results. Supports `fetchType` (`FETCH`, `FETCH_ONE`, `STORE`, `NONE`).
- `Delete`: permanently deletes a cluster, optionally with `withAdditionalResources` to also remove load balancers and volumes Kapsule created.
- `CreatePool`: adds a node pool to an existing cluster.
- `ResizePool`: updates a pool's fixed size or autoscaler `minSize`/`maxSize` bounds.
- `DeletePool`: permanently deletes a node pool.
- `GetKubeconfig`: downloads and decodes a cluster's kubeconfig and stores it in Kestra internal storage, since it holds cluster admin credentials. The output is the file URI.

`Create.pools` and `CreatePool` use the same node pool fields: `name`, `nodeType`, `size`, and optionally `minSize`, `maxSize`, `autoscaling`, `autohealing`. Sizes must be 0 or more.

IDs and regions may only contain letters, digits and hyphens. API errors name the HTTP status and what to check.

## Triggers

### `io.kestra.plugin.scaleway.kubernetes.Trigger`

Polls a single cluster (by `clusterId`) on an interval (`interval`, defaults to `PT30S`) and fires an execution when the cluster's status changes into one of `targetStatuses` (defaults to `[READY]`). The first poll only records the current status, so a cluster that is already in a target status does not fire. The last observed status is kept in the flow's namespace KV store. A cluster that returns HTTP 404 is reported as `deleted`, so `DELETED` works as a target.

Outputs `cluster`, the cluster details when it fired. Read the status with `{{ trigger.cluster.status }}`.
