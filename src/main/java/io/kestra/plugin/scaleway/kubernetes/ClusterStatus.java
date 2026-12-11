package io.kestra.plugin.scaleway.kubernetes;

public enum ClusterStatus {
    CREATING,
    READY,
    UPDATING,
    LOCKED,
    POOL_REQUIRED,
    DELETING,
    DELETED
}
