package io.github.jhipster.sample.repository;

import io.github.jhipster.sample.domain.RecurringOperation;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

/**
 * Utility repository to load bag relationships based on https://vladmihalcea.com/hibernate-multiplebagfetchexception/
 */
public class RecurringOperationRepositoryWithBagRelationshipsImpl implements RecurringOperationRepositoryWithBagRelationships {

    private static final String ID_PARAMETER = "id";
    private static final String RECURRING_OPERATIONS_PARAMETER = "recurringOperations";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Optional<RecurringOperation> fetchBagRelationships(Optional<RecurringOperation> recurringOperation) {
        return recurringOperation.map(this::fetchLabels);
    }

    @Override
    public Page<RecurringOperation> fetchBagRelationships(Page<RecurringOperation> recurringOperations) {
        return new PageImpl<>(
            fetchBagRelationships(recurringOperations.getContent()),
            recurringOperations.getPageable(),
            recurringOperations.getTotalElements()
        );
    }

    @Override
    public List<RecurringOperation> fetchBagRelationships(List<RecurringOperation> recurringOperations) {
        return Optional.of(recurringOperations).map(this::fetchLabels).orElse(List.of());
    }

    RecurringOperation fetchLabels(RecurringOperation result) {
        return entityManager
            .createQuery(
                "select recurringOperation from RecurringOperation recurringOperation left join fetch recurringOperation.labels where recurringOperation.id = :id",
                RecurringOperation.class
            )
            .setParameter(ID_PARAMETER, result.getId())
            .getSingleResult();
    }

    List<RecurringOperation> fetchLabels(List<RecurringOperation> recurringOperations) {
        if (recurringOperations.isEmpty()) {
            return recurringOperations;
        }
        HashMap<Object, Integer> order = new HashMap<>();
        IntStream.range(0, recurringOperations.size()).forEach(index -> order.put(recurringOperations.get(index).getId(), index));
        List<RecurringOperation> result = entityManager
            .createQuery(
                "select recurringOperation from RecurringOperation recurringOperation left join fetch recurringOperation.labels where recurringOperation in :recurringOperations",
                RecurringOperation.class
            )
            .setParameter(RECURRING_OPERATIONS_PARAMETER, recurringOperations)
            .getResultList();
        result.sort((o1, o2) -> Integer.compare(order.get(o1.getId()), order.get(o2.getId())));
        return result;
    }
}
