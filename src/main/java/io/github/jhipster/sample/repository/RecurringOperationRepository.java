package io.github.jhipster.sample.repository;

import io.github.jhipster.sample.domain.RecurringOperation;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the RecurringOperation entity.
 *
 * When extending this class, extend RecurringOperationRepositoryWithBagRelationships too.
 * For more information refer to https://github.com/jhipster/generator-jhipster/issues/17990.
 */
@Repository
public interface RecurringOperationRepository
    extends RecurringOperationRepositoryWithBagRelationships, JpaRepository<RecurringOperation, Long>
{
    default Optional<RecurringOperation> findOneWithEagerRelationships(Long id) {
        return this.fetchBagRelationships(this.findOneWithToOneRelationships(id));
    }

    default List<RecurringOperation> findAllWithEagerRelationships() {
        return this.fetchBagRelationships(this.findAllWithToOneRelationships());
    }

    default Page<RecurringOperation> findAllWithEagerRelationships(Pageable pageable) {
        return this.fetchBagRelationships(this.findAllWithToOneRelationships(pageable));
    }

    @Query(
        value = "select recurringOperation from RecurringOperation recurringOperation left join fetch recurringOperation.bankAccount",
        countQuery = "select count(recurringOperation) from RecurringOperation recurringOperation"
    )
    Page<RecurringOperation> findAllWithToOneRelationships(Pageable pageable);

    @Query("select recurringOperation from RecurringOperation recurringOperation left join fetch recurringOperation.bankAccount")
    List<RecurringOperation> findAllWithToOneRelationships();

    @Query(
        "select recurringOperation from RecurringOperation recurringOperation left join fetch recurringOperation.bankAccount where recurringOperation.id =:id"
    )
    Optional<RecurringOperation> findOneWithToOneRelationships(@Param("id") Long id);

    /**
     * Page of recurring operations whose bank account belongs to the given user login.
     */
    @Query(
        value = "select recurringOperation from RecurringOperation recurringOperation join fetch recurringOperation.bankAccount bankAccount where bankAccount.user.login = :login",
        countQuery = "select count(recurringOperation) from RecurringOperation recurringOperation where recurringOperation.bankAccount.user.login = :login"
    )
    Page<RecurringOperation> findByBankAccountUserLogin(@Param("login") String login, Pageable pageable);

    /**
     * Page of recurring operations of one bank account.
     */
    @Query(
        value = "select recurringOperation from RecurringOperation recurringOperation join fetch recurringOperation.bankAccount bankAccount where bankAccount.id = :bankAccountId",
        countQuery = "select count(recurringOperation) from RecurringOperation recurringOperation where recurringOperation.bankAccount.id = :bankAccountId"
    )
    Page<RecurringOperation> findByBankAccountId(@Param("bankAccountId") Long bankAccountId, Pageable pageable);

    /**
     * Ids of active schedules that are due on or before {@code today}, oldest first. The scheduler loads each one
     * in its own transaction.
     */
    @Query(
        "select recurringOperation.id from RecurringOperation recurringOperation where recurringOperation.active = true and recurringOperation.nextRunDate <= :today order by recurringOperation.nextRunDate, recurringOperation.id"
    )
    List<Long> findDueIds(@Param("today") LocalDate today);

    /**
     * Active schedules due on or before {@code today}, with bank account and labels loaded.
     */
    default List<RecurringOperation> findDue(LocalDate today) {
        return this.fetchBagRelationships(this.findDueWithToOneRelationships(today));
    }

    @Query(
        "select recurringOperation from RecurringOperation recurringOperation left join fetch recurringOperation.bankAccount where recurringOperation.active = true and recurringOperation.nextRunDate <= :today order by recurringOperation.nextRunDate, recurringOperation.id"
    )
    List<RecurringOperation> findDueWithToOneRelationships(@Param("today") LocalDate today);
}
