package io.github.jhipster.sample.web.rest;

import static io.github.jhipster.sample.domain.BudgetAsserts.*;
import static io.github.jhipster.sample.web.rest.TestUtil.sameNumber;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Budget;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.repository.BudgetRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for the {@link BudgetResource} REST controller.
 * <p>
 * Every test runs in a rolled-back transaction. The mock users below are persisted in {@link #initTest()},
 * because the service resolves the owner from the jhi_user table.
 */
@IntegrationTest
@AutoConfigureMockMvc
@WithMockUser(BudgetResourceIT.USER_A)
@Transactional
class BudgetResourceIT {

    static final String USER_A = "budget-user-a";
    static final String USER_B = "budget-user-b";
    static final String ADMIN = "budget-admin";

    private static final String DEFAULT_MONTH = "2026-11";
    private static final String UPDATED_MONTH = "2026-12";

    private static final BigDecimal DEFAULT_LIMIT_AMOUNT = new BigDecimal("100.00");
    private static final BigDecimal UPDATED_LIMIT_AMOUNT = new BigDecimal("250.00");

    private static final String ENTITY_API_URL = "/api/budgets";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";
    private static final String ENTITY_API_URL_USAGE = ENTITY_API_URL_ID + "/usage";

    @Autowired
    private ObjectMapper om;

    @Autowired
    private BudgetRepository budgetRepository;

    @Autowired
    private EntityManager em;

    @Autowired
    private MockMvc restBudgetMockMvc;

    private User userA;
    private User userB;
    private Label label;
    private Label otherLabel;

    @BeforeEach
    void initTest() {
        userA = persistUser(USER_A);
        userB = persistUser(USER_B);
        persistUser(ADMIN);
        label = persistLabel();
        otherLabel = persistLabel();
        em.flush();
    }

    private User persistUser(String login) {
        User user = UserResourceIT.createEntity();
        user.setLogin(login);
        em.persist(user);
        return user;
    }

    private Label persistLabel() {
        Label l = new Label().label("budget-" + UUID.randomUUID());
        em.persist(l);
        return l;
    }

    private Budget persistBudget(User owner, Label l, String month, BigDecimal limit) {
        Budget budget = new Budget().month(month).limitAmount(limit).label(l).user(owner);
        em.persist(budget);
        em.flush();
        return budget;
    }

    private BankAccount persistAccount(User owner) {
        BankAccount account = new BankAccount().name("budget-account").balance(BigDecimal.ZERO).user(owner);
        em.persist(account);
        return account;
    }

    private void persistOperation(BankAccount account, Label l, String date, String amount) {
        Operation operation = new Operation().date(Instant.parse(date)).amount(new BigDecimal(amount)).bankAccount(account);
        operation.addLabel(l);
        em.persist(operation);
    }

    /** JSON request body; null values are left out. */
    private byte[] body(Long id, String month, BigDecimal limit, Long labelId, Long userId) {
        Map<String, Object> json = new LinkedHashMap<>();
        if (id != null) json.put("id", id);
        if (month != null) json.put("month", month);
        if (limit != null) json.put("limitAmount", limit);
        if (labelId != null) json.put("label", Map.of("id", labelId));
        if (userId != null) json.put("user", Map.of("id", userId));
        return om.writeValueAsBytes(json);
    }

    // --- create ---------------------------------------------------------------------------

    @Test
    void createBudgetAssignsCurrentUser() throws Exception {
        long countBefore = budgetRepository.count();

        var returned = om.readValue(
            restBudgetMockMvc
                .perform(
                    post(ENTITY_API_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(null, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.login").value(USER_A))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            Budget.class
        );

        assertThat(budgetRepository.count()).isEqualTo(countBefore + 1);
        Budget persisted = budgetRepository.findOneWithEagerRelationships(returned.getId()).orElseThrow();
        assertBudgetUpdatableFieldsEquals(returned, persisted);
        assertThat(persisted.getUser().getLogin()).isEqualTo(USER_A);
        assertThat(persisted.getLabel().getId()).isEqualTo(label.getId());
    }

    @Test
    void createBudgetIgnoresClientSentOwner() throws Exception {
        restBudgetMockMvc
            .perform(
                post(ENTITY_API_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(null, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), userB.getId()))
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.user.login").value(USER_A));
    }

    @Test
    void createBudgetWithExistingId() throws Exception {
        long countBefore = budgetRepository.count();

        restBudgetMockMvc
            .perform(
                post(ENTITY_API_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(1L, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.idexists"));

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    @Test
    void checkMonthIsRequired() throws Exception {
        assertCreateRejected(body(null, null, DEFAULT_LIMIT_AMOUNT, label.getId(), null));
    }

    @Test
    void checkLimitAmountIsRequired() throws Exception {
        assertCreateRejected(body(null, DEFAULT_MONTH, null, label.getId(), null));
    }

    @Test
    void checkLabelIsRequired() throws Exception {
        assertCreateRejected(body(null, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, null, null));
    }

    @Test
    void checkLimitAmountMustBePositive() throws Exception {
        assertCreateRejected(body(null, DEFAULT_MONTH, BigDecimal.ZERO, label.getId(), null));
        assertCreateRejected(body(null, DEFAULT_MONTH, new BigDecimal("-5"), label.getId(), null));
    }

    @Test
    void checkMonthFormat() throws Exception {
        assertCreateRejected(body(null, "2026-13", DEFAULT_LIMIT_AMOUNT, label.getId(), null));
        assertCreateRejected(body(null, "2026-1", DEFAULT_LIMIT_AMOUNT, label.getId(), null));
        assertCreateRejected(body(null, "11-2026", DEFAULT_LIMIT_AMOUNT, label.getId(), null));
    }

    private void assertCreateRejected(byte[] content) throws Exception {
        long countBefore = budgetRepository.count();
        restBudgetMockMvc
            .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(content))
            .andExpect(status().isBadRequest());
        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    // --- uniqueness -----------------------------------------------------------------------

    @Test
    void createDuplicateBudgetIsRejected() throws Exception {
        persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);
        long countBefore = budgetRepository.count();

        restBudgetMockMvc
            .perform(
                post(ENTITY_API_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(null, DEFAULT_MONTH, UPDATED_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.budgetexists"));

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    @Test
    void sameLabelAndMonthIsAllowedForAnotherUserOrMonth() throws Exception {
        persistBudget(userB, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);
        persistBudget(userA, label, UPDATED_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(
                post(ENTITY_API_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(null, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isCreated());
    }

    @Test
    void updateIntoDuplicateIsRejected() throws Exception {
        persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);
        Budget other = persistBudget(userA, label, UPDATED_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(
                put(ENTITY_API_URL_ID, other.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(other.getId(), DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.budgetexists"));

        restBudgetMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, other.getId())
                    .contentType("application/merge-patch+json")
                    .content(body(other.getId(), DEFAULT_MONTH, null, null, null))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.budgetexists"));
    }

    @Test
    void updateWithUnchangedValuesIsAllowed() throws Exception {
        Budget budget = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(
                put(ENTITY_API_URL_ID, budget.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(budget.getId(), DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isOk());
    }

    // --- read -----------------------------------------------------------------------------

    @Test
    void getAllBudgetsReturnsOnlyOwnBudgets() throws Exception {
        Budget mine = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);
        Budget theirs = persistBudget(userB, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.[*].id").value(hasItem(mine.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(theirs.getId().intValue()))))
            .andExpect(jsonPath("$.[*].month").value(hasItem(DEFAULT_MONTH)))
            .andExpect(jsonPath("$.[*].limitAmount").value(hasItem(sameNumber(DEFAULT_LIMIT_AMOUNT))));
    }

    @Test
    void getBudget() throws Exception {
        Budget budget = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL_ID, budget.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(budget.getId().intValue()))
            .andExpect(jsonPath("$.month").value(DEFAULT_MONTH))
            .andExpect(jsonPath("$.limitAmount").value(sameNumber(DEFAULT_LIMIT_AMOUNT)))
            .andExpect(jsonPath("$.label.id").value(label.getId().intValue()))
            .andExpect(jsonPath("$.user.login").value(USER_A));
    }

    @Test
    void getNonExistingBudget() throws Exception {
        restBudgetMockMvc.perform(get(ENTITY_API_URL_ID, Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    // --- update ---------------------------------------------------------------------------

    @Test
    void putExistingBudget() throws Exception {
        Budget budget = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);
        em.detach(budget);

        restBudgetMockMvc
            .perform(
                put(ENTITY_API_URL_ID, budget.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(budget.getId(), UPDATED_MONTH, UPDATED_LIMIT_AMOUNT, otherLabel.getId(), null))
            )
            .andExpect(status().isOk());

        Budget persisted = budgetRepository.findOneWithEagerRelationships(budget.getId()).orElseThrow();
        assertThat(persisted.getMonth()).isEqualTo(UPDATED_MONTH);
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo(UPDATED_LIMIT_AMOUNT);
        assertThat(persisted.getLabel().getId()).isEqualTo(otherLabel.getId());
        assertThat(persisted.getUser().getLogin()).isEqualTo(USER_A);
    }

    @Test
    void putWithIdMismatchOrMissingId() throws Exception {
        Budget budget = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(
                put(ENTITY_API_URL_ID, budget.getId() + 1)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(budget.getId(), DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.idinvalid"));

        restBudgetMockMvc
            .perform(
                put(ENTITY_API_URL_ID, budget.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(null, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.idnull"));
    }

    @Test
    void putNonExistingBudget() throws Exception {
        restBudgetMockMvc
            .perform(
                put(ENTITY_API_URL_ID, Long.MAX_VALUE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(Long.MAX_VALUE, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isNotFound());
    }

    @Test
    void patchLimitOnly() throws Exception {
        Budget budget = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, budget.getId())
                    .contentType("application/merge-patch+json")
                    .content(body(budget.getId(), null, UPDATED_LIMIT_AMOUNT, null, null))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.month").value(DEFAULT_MONTH))
            .andExpect(jsonPath("$.limitAmount").value(sameNumber(UPDATED_LIMIT_AMOUNT)));

        Budget persisted = budgetRepository.findById(budget.getId()).orElseThrow();
        assertThat(persisted.getMonth()).isEqualTo(DEFAULT_MONTH);
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo(UPDATED_LIMIT_AMOUNT);
    }

    @Test
    void patchRejectsInvalidValues() throws Exception {
        Budget budget = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, budget.getId())
                    .contentType("application/merge-patch+json")
                    .content(body(budget.getId(), null, BigDecimal.ZERO, null, null))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.limitinvalid"));

        restBudgetMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, budget.getId())
                    .contentType("application/merge-patch+json")
                    .content(body(budget.getId(), "2026-13", null, null, null))
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.monthinvalid"));
    }

    // --- delete ---------------------------------------------------------------------------

    @Test
    void deleteBudget() throws Exception {
        Budget budget = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);
        long countBefore = budgetRepository.count();

        restBudgetMockMvc.perform(delete(ENTITY_API_URL_ID, budget.getId())).andExpect(status().isNoContent());

        assertThat(budgetRepository.count()).isEqualTo(countBefore - 1);
    }

    @Test
    void deleteNonExistingBudget() throws Exception {
        restBudgetMockMvc.perform(delete(ENTITY_API_URL_ID, Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    // --- ownership ------------------------------------------------------------------------

    @Test
    void otherUsersBudgetIsNotFound() throws Exception {
        Budget theirs = persistBudget(userB, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);
        long countBefore = budgetRepository.count();

        restBudgetMockMvc.perform(get(ENTITY_API_URL_ID, theirs.getId())).andExpect(status().isNotFound());
        restBudgetMockMvc.perform(get(ENTITY_API_URL_USAGE, theirs.getId())).andExpect(status().isNotFound());
        restBudgetMockMvc
            .perform(
                put(ENTITY_API_URL_ID, theirs.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(theirs.getId(), DEFAULT_MONTH, new BigDecimal("1"), label.getId(), null))
            )
            .andExpect(status().isNotFound());
        restBudgetMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, theirs.getId())
                    .contentType("application/merge-patch+json")
                    .content(body(theirs.getId(), null, new BigDecimal("1"), null, null))
            )
            .andExpect(status().isNotFound());
        restBudgetMockMvc.perform(delete(ENTITY_API_URL_ID, theirs.getId())).andExpect(status().isNotFound());

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
        Budget unchanged = budgetRepository.findOneWithEagerRelationships(theirs.getId()).orElseThrow();
        assertThat(unchanged.getLimitAmount()).isEqualByComparingTo(DEFAULT_LIMIT_AMOUNT);
        assertThat(unchanged.getUser().getLogin()).isEqualTo(USER_B);
    }

    @Test
    @WithMockUser(username = ADMIN, authorities = AuthoritiesConstants.ADMIN)
    void adminSeesAndChangesEveryBudget() throws Exception {
        Budget aBudget = persistBudget(userA, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);
        Budget bBudget = persistBudget(userB, label, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(aBudget.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(hasItem(bBudget.getId().intValue())));

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL_ID, bBudget.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.login").value(USER_B));
        restBudgetMockMvc.perform(get(ENTITY_API_URL_USAGE, bBudget.getId())).andExpect(status().isOk());

        // PUT without a user keeps the existing owner
        restBudgetMockMvc
            .perform(
                put(ENTITY_API_URL_ID, bBudget.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(bBudget.getId(), DEFAULT_MONTH, UPDATED_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.login").value(USER_B))
            .andExpect(jsonPath("$.limitAmount").value(sameNumber(UPDATED_LIMIT_AMOUNT)));

        restBudgetMockMvc.perform(delete(ENTITY_API_URL_ID, bBudget.getId())).andExpect(status().isNoContent());
        assertThat(budgetRepository.findById(bBudget.getId())).isEmpty();
    }

    @Test
    @WithMockUser(username = ADMIN, authorities = AuthoritiesConstants.ADMIN)
    void adminCreatesForThemselvesOrForAUser() throws Exception {
        restBudgetMockMvc
            .perform(
                post(ENTITY_API_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(null, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), null))
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.user.login").value(ADMIN));

        restBudgetMockMvc
            .perform(
                post(ENTITY_API_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body(null, DEFAULT_MONTH, DEFAULT_LIMIT_AMOUNT, label.getId(), userB.getId()))
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.user.login").value(USER_B));
    }

    // --- usage ----------------------------------------------------------------------------

    @Test
    void usageSumsOnlyMatchingLabelUserAndMonth() throws Exception {
        Budget budget = persistBudget(userA, label, DEFAULT_MONTH, new BigDecimal("50.00"));
        BankAccount accountA = persistAccount(userA);
        BankAccount accountB = persistAccount(userB);
        BankAccount ownerless = persistAccount(null);

        // counted: 5 + 40 + 20 = 65
        persistOperation(accountA, label, "2026-11-01T00:00:00Z", "5.00");
        persistOperation(accountA, label, "2026-11-10T12:00:00Z", "40.00");
        persistOperation(accountA, label, "2026-11-30T23:59:59Z", "20.00");
        // not counted
        persistOperation(accountA, label, "2026-10-31T23:59:59Z", "100.00");
        persistOperation(accountA, label, "2026-12-01T00:00:00Z", "100.00");
        persistOperation(accountA, otherLabel, "2026-11-10T12:00:00Z", "100.00");
        persistOperation(accountB, label, "2026-11-10T12:00:00Z", "100.00");
        persistOperation(ownerless, label, "2026-11-10T12:00:00Z", "100.00");
        persistOperation(null, label, "2026-11-10T12:00:00Z", "100.00");
        em.flush();

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL_USAGE, budget.getId()))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.budgetId").value(budget.getId().intValue()))
            .andExpect(jsonPath("$.label").value(label.getLabel()))
            .andExpect(jsonPath("$.month").value(DEFAULT_MONTH))
            .andExpect(jsonPath("$.limit").value(sameNumber(new BigDecimal("50"))))
            .andExpect(jsonPath("$.spent").value(sameNumber(new BigDecimal("65"))))
            .andExpect(jsonPath("$.remaining").value(sameNumber(new BigDecimal("-15"))))
            .andExpect(jsonPath("$.percentUsed").value(sameNumber(new BigDecimal("130.00"))));
    }

    @Test
    void usageWithoutOperationsIsZero() throws Exception {
        Budget budget = persistBudget(userA, label, UPDATED_MONTH, DEFAULT_LIMIT_AMOUNT);

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL_USAGE, budget.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.spent").value(sameNumber(BigDecimal.ZERO)))
            .andExpect(jsonPath("$.remaining").value(sameNumber(DEFAULT_LIMIT_AMOUNT)))
            .andExpect(jsonPath("$.percentUsed").value(sameNumber(BigDecimal.ZERO)));
    }

    @Test
    void usageOfNonExistingBudget() throws Exception {
        restBudgetMockMvc.perform(get(ENTITY_API_URL_USAGE, Long.MAX_VALUE)).andExpect(status().isNotFound());
    }
}
