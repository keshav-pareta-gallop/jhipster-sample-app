package io.github.jhipster.sample.repository;

import io.github.jhipster.sample.domain.BankAccount;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the BankAccount entity.
 */
@Repository
public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {
    @Query("select bankAccount from BankAccount bankAccount where bankAccount.user.login = ?#{authentication.name}")
    List<BankAccount> findByUserIsCurrentUser();

    default Optional<BankAccount> findOneWithEagerRelationships(Long id) {
        return this.findOneWithToOneRelationships(id);
    }

    default List<BankAccount> findAllWithEagerRelationships() {
        return this.findAllWithToOneRelationships();
    }

    default Page<BankAccount> findAllWithEagerRelationships(Pageable pageable) {
        return this.findAllWithToOneRelationships(pageable);
    }

    @Query(
        value = "select bankAccount from BankAccount bankAccount left join fetch bankAccount.user",
        countQuery = "select count(bankAccount) from BankAccount bankAccount"
    )
    Page<BankAccount> findAllWithToOneRelationships(Pageable pageable);

    @Query("select bankAccount from BankAccount bankAccount left join fetch bankAccount.user")
    List<BankAccount> findAllWithToOneRelationships();

    @Query("select bankAccount from BankAccount bankAccount left join fetch bankAccount.user where bankAccount.id =:id")
    Optional<BankAccount> findOneWithToOneRelationships(@Param("id") Long id);

    /**
     * Loads the account with a {@code PESSIMISTIC_WRITE} lock ({@code SELECT ... FOR UPDATE}) so balance changes are serialised.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select bankAccount from BankAccount bankAccount where bankAccount.id = :id")
    Optional<BankAccount> findByIdForUpdate(@Param("id") Long id);

    // Owner-scoped queries: accounts whose user has the given login.

    @Query("select bankAccount from BankAccount bankAccount join fetch bankAccount.user user where user.login = :login")
    List<BankAccount> findAllWithEagerRelationshipsByUserLogin(@Param("login") String login);

    @Query("select bankAccount from BankAccount bankAccount where bankAccount.user.login = :login")
    List<BankAccount> findAllByUserLogin(@Param("login") String login);

    @Query(
        "select bankAccount from BankAccount bankAccount join fetch bankAccount.user user where bankAccount.id = :id and user.login = :login"
    )
    Optional<BankAccount> findOneWithEagerRelationshipsByIdAndUserLogin(@Param("id") Long id, @Param("login") String login);

    @Query("select bankAccount from BankAccount bankAccount where bankAccount.id = :id and bankAccount.user.login = :login")
    Optional<BankAccount> findByIdAndUserLogin(@Param("id") Long id, @Param("login") String login);
}
