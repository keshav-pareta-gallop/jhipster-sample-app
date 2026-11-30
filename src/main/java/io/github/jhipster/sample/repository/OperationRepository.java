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
        value = "select operation from Operation operation left join fetch operation.bankAccount",
        countQuery = "select count(operation) from Operation operation"
    )
    Page<Operation> findAllWithToOneRelationships(Pageable pageable);

    @Query("select operation from Operation operation left join fetch operation.bankAccount")
    List<Operation> findAllWithToOneRelationships();

    @Query("select operation from Operation operation left join fetch operation.bankAccount where operation.id =:id")
    Optional<Operation> findOneWithToOneRelationships(@Param("id") Long id);

    // Owner-scoped queries: operations on accounts whose user has the given login.

    default Page<Operation> findAllWithEagerRelationshipsByOwnerLogin(String login, Pageable pageable) {
        return this.fetchBagRelationships(this.findAllWithToOneRelationshipsByOwnerLogin(login, pageable));
    }

    default Optional<Operation> findOneWithEagerRelationshipsByIdAndOwnerLogin(Long id, String login) {
        return this.fetchBagRelationships(this.findOneWithToOneRelationshipsByIdAndOwnerLogin(id, login));
    }

    @Query(
        value = "select operation from Operation operation join fetch operation.bankAccount bankAccount where bankAccount.user.login = :login",
        countQuery = "select count(operation) from Operation operation where operation.bankAccount.user.login = :login"
    )
    Page<Operation> findAllWithToOneRelationshipsByOwnerLogin(@Param("login") String login, Pageable pageable);

    @Query("select operation from Operation operation where operation.bankAccount.user.login = :login")
    Page<Operation> findAllByOwnerLogin(@Param("login") String login, Pageable pageable);

    @Query(
        "select operation from Operation operation join fetch operation.bankAccount bankAccount where operation.id = :id and bankAccount.user.login = :login"
    )
    Optional<Operation> findOneWithToOneRelationshipsByIdAndOwnerLogin(@Param("id") Long id, @Param("login") String login);

    // Statement queries. Ranges are half-open: [from, to).

    /**
     * Operations of an account dated in [from, to), oldest first, with labels loaded.
     */
    default List<Operation> findAllWithLabelsByBankAccountIdAndDateRange(Long bankAccountId, Instant from, Instant to) {
        return this.fetchBagRelationships(this.findAllByBankAccountIdAndDateRange(bankAccountId, from, to));
    }

    @Query(
        "select operation from Operation operation where operation.bankAccount.id = :bankAccountId and operation.date >= :from and operation.date < :to order by operation.date asc, operation.id asc"
    )
    List<Operation> findAllByBankAccountIdAndDateRange(
        @Param("bankAccountId") Long bankAccountId,
        @Param("from") Instant from,
        @Param("to") Instant to
    );

    /**
     * Sum of the amounts of an account's operations dated at or after {@code from}; 0 when there are none.
     */
    @Query(
        "select coalesce(sum(operation.amount), 0) from Operation operation where operation.bankAccount.id = :bankAccountId and operation.date >= :from"
    )
    BigDecimal sumAmountByBankAccountIdAndDateFrom(@Param("bankAccountId") Long bankAccountId, @Param("from") Instant from);

    // Duplicate detection for CSV import.

    boolean existsByBankAccountIdAndImportHash(Long bankAccountId, String importHash);

    /**
     * Fallback duplicate lookup for operations without an import hash: same account, date in [from, to) (one UTC day),
     * same amount and same lower-cased, trimmed description.
     */
    @Query(
        "select operation from Operation operation where operation.bankAccount.id = :bankAccountId and operation.date >= :from and operation.date < :to and operation.amount = :amount and lower(trim(coalesce(operation.description, ''))) = :normalizedDescription"
    )
    List<Operation> findDuplicates(
        @Param("bankAccountId") Long bankAccountId,
        @Param("from") Instant from,
        @Param("to") Instant to,
        @Param("amount") BigDecimal amount,
        @Param("normalizedDescription") String normalizedDescription
    );

    // Transfers and recurring postings.

    List<Operation> findByTransferRef(String transferRef);

    boolean existsByRecurringOperationIdAndPeriodDate(Long recurringOperationId, LocalDate periodDate);

    long countByRecurringOperationId(Long recurringOperationId);

    /**
     * Detaches the operations generated by a schedule before it is deleted, so its history is kept. A bulk update, so
     * Hibernate also invalidates the cached operations (the database {@code ON DELETE SET NULL} alone would not).
     */
    @Modifying
    @Query(
        "update Operation operation set operation.recurringOperation = null where operation.recurringOperation.id = :recurringOperationId"
    )
    int detachFromRecurringOperation(@Param("recurringOperationId") Long recurringOperationId);
}
