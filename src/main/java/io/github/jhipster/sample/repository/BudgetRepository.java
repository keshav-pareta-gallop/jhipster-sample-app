package io.github.jhipster.sample.repository;

import io.github.jhipster.sample.domain.Budget;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the Budget entity.
 */
@Repository
public interface BudgetRepository extends JpaRepository<Budget, Long> {
    @Query(
        "select budget from Budget budget left join fetch budget.label left join fetch budget.user where budget.user.login = ?#{authentication.name}"
    )
    List<Budget> findByUserIsCurrentUser();

    default Optional<Budget> findOneWithEagerRelationships(Long id) {
        return this.findOneWithToOneRelationships(id);
    }

    default List<Budget> findAllWithEagerRelationships() {
        return this.findAllWithToOneRelationships();
    }

    @Query("select budget from Budget budget left join fetch budget.label left join fetch budget.user")
    List<Budget> findAllWithToOneRelationships();

    @Query("select budget from Budget budget left join fetch budget.label left join fetch budget.user where budget.id =:id")
    Optional<Budget> findOneWithToOneRelationships(@Param("id") Long id);

    boolean existsByUserIdAndLabelIdAndMonth(Long userId, Long labelId, String month);

    boolean existsByUserIdAndLabelIdAndMonthAndIdNot(Long userId, Long labelId, String month, Long id);

    /**
     * Sum of the amounts of the user's operations carrying the label, dated in [from, to).
     */
    @Query(
        "select coalesce(sum(o.amount), 0) from Operation o join o.labels l " +
            "where l.id = :labelId and o.bankAccount.user.id = :userId and o.date >= :from and o.date < :to"
    )
    BigDecimal sumSpent(@Param("userId") Long userId, @Param("labelId") Long labelId, @Param("from") Instant from, @Param("to") Instant to);
}
