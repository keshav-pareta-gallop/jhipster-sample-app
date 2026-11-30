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

    // Owner-scoped queries: rows whose bank account belongs to the given login.

    default Page<RecurringOperation> findAllWithEagerRelationshipsByOwnerLogin(String login, Pageable pageable) {
        return this.fetchBagRelationships(this.findAllWithToOneRelationshipsByOwnerLogin(login, pageable));
    }

    default Optional<RecurringOperation> findOneWithEagerRelationshipsByIdAndOwnerLogin(Long id, String login) {
        return this.fetchBagRelationships(this.findOneWithToOneRelationshipsByIdAndOwnerLogin(id, login));
    }

    @Query(
        value = "select recurringOperation from RecurringOperation recurringOperation join fetch recurringOperation.bankAccount bankAccount where bankAccount.user.login = :login",
        countQuery = "select count(recurringOperation) from RecurringOperation recurringOperation where recurringOperation.bankAccount.user.login = :login"
    )
    Page<RecurringOperation> findAllWithToOneRelationshipsByOwnerLogin(@Param("login") String login, Pageable pageable);

    @Query("select recurringOperation from RecurringOperation recurringOperation where recurringOperation.bankAccount.user.login = :login")
    Page<RecurringOperation> findAllByOwnerLogin(@Param("login") String login, Pageable pageable);

    @Query(
        "select recurringOperation from RecurringOperation recurringOperation join fetch recurringOperation.bankAccount bankAccount where recurringOperation.id = :id and bankAccount.user.login = :login"
    )
    Optional<RecurringOperation> findOneWithToOneRelationshipsByIdAndOwnerLogin(@Param("id") Long id, @Param("login") String login);

    /**
     * Active schedules with a period due on or before the given date, oldest id first.
     */
    @Query(
        "select recurringOperation from RecurringOperation recurringOperation where recurringOperation.active = true and recurringOperation.nextRunDate <= :date order by recurringOperation.id"
    )
    List<RecurringOperation> findAllActiveDue(@Param("date") LocalDate date);
}
