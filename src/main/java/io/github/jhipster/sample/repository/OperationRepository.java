package io.github.jhipster.sample.repository;

import io.github.jhipster.sample.domain.Operation;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the Operation entity.
 *
 * When extending this class, extend OperationRepositoryWithBagRelationships too.
 * For more information refer to https://github.com/jhipster/generator-jhipster/issues/17990.
 */
@Repository
public interface OperationRepository extends OperationRepositoryWithBagRelationships, JpaRepository<Operation, Long> {
    default Optional<Operation> findOneWithEagerRelationships(Long id) {
        return this.fetchBagRelationships(this.findOneWithToOneRelationships(id));
    }

    default List<Operation> findAllWithEagerRelationships() {
        return this.fetchBagRelationships(this.findAllWithToOneRelationships());
    }

    default Page<Operation> findAllWithEagerRelationships(Pageable pageable) {
        return this.fetchBagRelationships(this.findAllWithToOneRelationships(pageable));
    }

    @Query(
        value = "select operation from Operation operation left join fetch operation.bankAccount left join fetch operation.recurringOperation",
        countQuery = "select count(operation) from Operation operation"
    )
    Page<Operation> findAllWithToOneRelationships(Pageable pageable);

    @Query("select operation from Operation operation left join fetch operation.bankAccount left join fetch operation.recurringOperation")
    List<Operation> findAllWithToOneRelationships();

    @Query(
        "select operation from Operation operation left join fetch operation.bankAccount left join fetch operation.recurringOperation where operation.id =:id"
    )
    Optional<Operation> findOneWithToOneRelationships(@Param("id") Long id);

    default Page<Operation> findAllWithEagerRelationshipsByUserLogin(String login, Pageable pageable) {
        return this.fetchBagRelationships(this.findAllWithToOneRelationshipsByUserLogin(login, pageable));
    }

    /**
     * Operations of the accounts owned by {@code login} (paginated, bank account and recurring operation fetched).
     */
    @Query(
        value = "select operation from Operation operation left join fetch operation.bankAccount left join fetch operation.recurringOperation " +
            "where operation.bankAccount.user.login = :login",
        countQuery = "select count(operation) from Operation operation where operation.bankAccount.user.login = :login"
    )
    Page<Operation> findAllWithToOneRelationshipsByUserLogin(@Param("login") String login, Pageable pageable);

    @Query(
        value = "select operation from Operation operation where operation.bankAccount.user.login = :login",
        countQuery = "select count(operation) from Operation operation where operation.bankAccount.user.login = :login"
    )
    Page<Operation> findAllByUserLogin(@Param("login") String login, Pageable pageable);

    /**
     * Sum of the amounts of an account's operations dated on or after {@code from} (0 when none).
     */
    @Query(
        "select coalesce(sum(operation.amount), 0) from Operation operation where operation.bankAccount.id = :bankAccountId and operation.date >= :from"
    )
    BigDecimal sumAmountByBankAccountIdSince(@Param("bankAccountId") Long bankAccountId, @Param("from") Instant from);

    /**
     * Operations of an account in {@code [from, to)}, ordered by date then id, with labels and recurring operation fetched.
     */
    @Query(
        "select distinct operation from Operation operation left join fetch operation.labels left join fetch operation.recurringOperation " +
            "where operation.bankAccount.id = :bankAccountId and operation.date >= :from and operation.date < :to order by operation.date, operation.id"
    )
    List<Operation> findByBankAccountIdAndDateRange(
        @Param("bankAccountId") Long bankAccountId,
        @Param("from") Instant from,
        @Param("to") Instant to
    );

    /**
     * Candidate duplicates for CSV import: same account, date in {@code [from, to)} and same amount.
     * Description comparison (trimmed, case-insensitive) is done by the caller.
     */
    @Query(
        "select operation from Operation operation where operation.bankAccount.id = :bankAccountId " +
            "and operation.date >= :from and operation.date < :to and operation.amount = :amount"
    )
    List<Operation> findDuplicateCandidates(
        @Param("bankAccountId") Long bankAccountId,
        @Param("from") Instant from,
        @Param("to") Instant to,
        @Param("amount") BigDecimal amount
    );

    boolean existsByRecurringOperationIdAndOccurrenceDate(Long recurringOperationId, LocalDate occurrenceDate);

    List<Operation> findByTransferRef(String transferRef);

    /**
     * Unlinks the operations generated by a recurring operation (history is kept when the schedule is deleted).
     * A bulk update (Hibernate also evicts the Operation cache region); pending changes are flushed and the persistence
     * context cleared, so no managed operation keeps a stale reference.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(
        "update Operation operation set operation.recurringOperation = null where operation.recurringOperation.id = :recurringOperationId"
    )
    int detachRecurringOperation(@Param("recurringOperationId") Long recurringOperationId);
}
