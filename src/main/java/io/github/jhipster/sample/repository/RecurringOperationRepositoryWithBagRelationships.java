package io.github.jhipster.sample.repository;

import io.github.jhipster.sample.domain.RecurringOperation;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;

public interface RecurringOperationRepositoryWithBagRelationships {
    Optional<RecurringOperation> fetchBagRelationships(Optional<RecurringOperation> recurringOperation);

    List<RecurringOperation> fetchBagRelationships(List<RecurringOperation> recurringOperations);

    Page<RecurringOperation> fetchBagRelationships(Page<RecurringOperation> recurringOperations);
}
