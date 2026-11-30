package io.github.jhipster.sample.service;

import java.io.Serial;

/**
 * Thrown when a resource does not exist or is not visible to the current user
 * (non-owned resources are reported as not found). Translated to a {@code 404} problem.
 */
public class ResourceNotFoundException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final String entityName;

    public ResourceNotFoundException(String entityName, Object id) {
        super(entityName + " " + id + " not found");
        this.entityName = entityName;
    }

    public String getEntityName() {
        return entityName;
    }
}
