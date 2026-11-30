package io.github.jhipster.sample.repository;

import io.github.jhipster.sample.domain.Budget;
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
    @Query("select budget from Budget budget where budget.user.login = ?#{authentication.name}")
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

    @Query("select budget from Budget budget left join fetch budget.label left join fetch budget.user where budget.user.login = :login")
    List<Budget> findAllByUserLoginWithToOneRelationships(@Param("login") String login);

    @Query(
        "select budget from Budget budget left join fetch budget.label left join fetch budget.user where budget.id =:id and budget.user.login = :login"
    )
    Optional<Budget> findOneByIdAndUserLoginWithToOneRelationships(@Param("id") Long id, @Param("login") String login);

    boolean existsByUserIdAndLabelIdAndMonth(Long userId, Long labelId, String month);

    boolean existsByUserIdAndLabelIdAndMonthAndIdNot(Long userId, Long labelId, String month, Long id);
}
