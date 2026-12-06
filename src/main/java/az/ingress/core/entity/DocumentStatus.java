package az.ingress.core.entity;

public enum DocumentStatus {
    /**
     * Indexed and used in answers.
     */
    ACTIVE,
    /**
     * Replaced by a newer version. The row is soft-deleted and its chunks are removed from the index.
     */
    SUPERSEDED,
    /**
     * Removed by an admin. The row is soft-deleted and its chunks are removed from the index.
     */
    REMOVED
}
