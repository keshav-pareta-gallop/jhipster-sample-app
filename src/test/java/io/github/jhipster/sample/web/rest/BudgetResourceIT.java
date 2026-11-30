package io.github.jhipster.sample.web.rest;

import static io.github.jhipster.sample.domain.BudgetAsserts.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.BudgetRepository;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.service.dto.BudgetUsageDTO;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.lang3.RandomStringUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for the {@link BudgetResource} REST controller: CRUD, validation, the
 * one-budget-per-(user, label, month) rule, ownership security and the usage calculation.
 * <p>
 * Every test runs in a rolled-back transaction. The mock usernames below are created as real users
 * in {@link #initTest()}, because the service resolves the owner with {@code UserRepository.findOneByLogin}.
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
class BudgetResourceIT {

    private static final String ALICE = "budget-it-alice";
    private static final String BOB = "budget-it-bob";
    private static final String ADMIN = "budget-it-admin";

    private static final String MONTH = "2026-11";
    private static final String OTHER_MONTH = "2026-12";

    private static final BigDecimal DEFAULT_LIMIT = new BigDecimal("100");
    private static final BigDecimal UPDATED_LIMIT = new BigDecimal("250.50");

    private static final String ENTITY_API_URL = "/api/budgets";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";
    private static final String ENTITY_API_URL_USAGE = ENTITY_API_URL + "/{id}/usage";

    @Autowired
    private ObjectMapper om;

    @Autowired
    private BudgetRepository budgetRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private EntityManager em;

    @Autowired
    private MockMvc restBudgetMockMvc;

    private User alice;
    private User bob;
    private User admin;
    private Label groceries;
    private Label transport;

    @BeforeEach
    void initTest() {
        alice = createUser(ALICE);
        bob = createUser(BOB);
        admin = createUser(ADMIN);
        groceries = labelRepository.saveAndFlush(new Label().label("Groceries-" + RandomStringUtils.insecure().nextAlphabetic(6)));
        transport = labelRepository.saveAndFlush(new Label().label("Transport-" + RandomStringUtils.insecure().nextAlphabetic(6)));
    }

    // ---------------------------------------------------------------- helpers

    private User createUser(String login) {
        User user = new User();
        user.setLogin(login);
        user.setPassword(RandomStringUtils.insecure().nextAlphanumeric(60));
        user.setActivated(true);
        user.setEmail(login + "-" + RandomStringUtils.insecure().nextAlphabetic(5).toLowerCase(Locale.ROOT) + "@localhost");
        user.setFirstName(login);
        user.setLastName("test");
        user.setLangKey("en");
        return userRepository.saveAndFlush(user);
    }

    private Budget insertBudget(User owner, Label label, String month, String limit) {
        return budgetRepository.saveAndFlush(new Budget().user(owner).label(label).month(month).limitAmount(new BigDecimal(limit)));
    }

    private BankAccount createAccount(User owner) {
        return bankAccountRepository.saveAndFlush(
            new BankAccount().name("acct-" + owner.getLogin()).balance(BigDecimal.ZERO).user(owner)
        );
    }

    private Operation createOperation(BankAccount account, String isoInstant, String amount, Label... labels) {
        Operation operation = new Operation()
            .date(Instant.parse(isoInstant))
            .description("op " + amount)
            .amount(new BigDecimal(amount))
            .bankAccount(account);
        for (Label label : labels) {
            operation.addLabel(label);
        }
        return operationRepository.saveAndFlush(operation);
    }

    /** JSON body as a map so tests can send invalid shapes (bad month text, missing fields, foreign user). */
    private static Map<String, Object> body(Long id, Long labelId, String month, Object limitAmount) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (id != null) {
            body.put("id", id);
        }
        if (labelId != null) {
            body.put("label", Map.of("id", labelId));
        }
        if (month != null) {
            body.put("month", month);
        }
        if (limitAmount != null) {
            body.put("limitAmount", limitAmount);
        }
        return body;
    }

    private ResultActions postBudget(Map<String, Object> body) throws Exception {
        return restBudgetMockMvc.perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(body)));
    }

    private ResultActions putBudget(Long pathId, Map<String, Object> body) throws Exception {
        return restBudgetMockMvc.perform(
            put(ENTITY_API_URL_ID, pathId).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(body))
        );
    }

    private ResultActions patchBudget(Long pathId, Map<String, Object> body) throws Exception {
        return restBudgetMockMvc.perform(
            patch(ENTITY_API_URL_ID, pathId).contentType("application/merge-patch+json").content(om.writeValueAsBytes(body))
        );
    }

    private BudgetUsageDTO getUsage(Long id) throws Exception {
        String json = restBudgetMockMvc
            .perform(get(ENTITY_API_URL_USAGE, id))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andReturn()
            .getResponse()
            .getContentAsString();
        return om.readValue(json, BudgetUsageDTO.class);
    }

    /** Re-read from the database, bypassing the persistence context. */
    private Budget reload(Long id) {
        em.flush();
        em.clear();
        return budgetRepository.findOneWithToOneRelationships(id).orElseThrow();
    }

    // ---------------------------------------------------------------- (a) CRUD

    @Test
    @WithMockUser(username = ALICE)
    void createBudgetForcesOwnerToCurrentUser() throws Exception {
        long countBefore = budgetRepository.count();
        Map<String, Object> request = body(null, groceries.getId(), MONTH, DEFAULT_LIMIT);
        request.put("user", Map.of("id", bob.getId(), "login", BOB));

        String json = postBudget(request)
            .andExpect(status().isCreated())
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.month").value(MONTH))
            .andExpect(jsonPath("$.label.id").value(groceries.getId().intValue()))
            .andExpect(jsonPath("$.label.label").value(groceries.getLabel()))
            .andExpect(jsonPath("$.user.id").value(alice.getId().intValue()))
            .andExpect(jsonPath("$.user.login").value(ALICE))
            .andExpect(jsonPath("$.user.email").doesNotExist())
            .andExpect(jsonPath("$.user.password").doesNotExist())
            .andReturn()
            .getResponse()
            .getContentAsString();
        Budget returned = om.readValue(json, Budget.class);

        assertThat(budgetRepository.count()).isEqualTo(countBefore + 1);
        Budget persisted = reload(returned.getId());
        assertBudgetAllPropertiesEquals(returned, persisted);
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo(DEFAULT_LIMIT);
        assertThat(persisted.getUser().getId()).isEqualTo(alice.getId());
    }

    @Test
    @WithMockUser(username = ALICE)
    void getOwnBudget() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL_ID, budget.getId()))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.id").value(budget.getId().intValue()))
            .andExpect(jsonPath("$.month").value(MONTH))
            .andExpect(jsonPath("$.limitAmount").value(TestUtil.sameNumber(new BigDecimal("100.00"))))
            .andExpect(jsonPath("$.label.id").value(groceries.getId().intValue()))
            .andExpect(jsonPath("$.label.label").value(groceries.getLabel()))
            .andExpect(jsonPath("$.label.operations").doesNotExist())
            .andExpect(jsonPath("$.user.id").value(alice.getId().intValue()))
            .andExpect(jsonPath("$.user.login").value(ALICE))
            .andExpect(jsonPath("$.user.email").doesNotExist())
            .andExpect(jsonPath("$.user.authorities").doesNotExist());
    }

    @Test
    @WithMockUser(username = ALICE)
    void getNonExistingBudget() throws Exception {
        restBudgetMockMvc.perform(get(ENTITY_API_URL_ID, Long.MAX_VALUE)).andExpect(status().isNotFound());
        restBudgetMockMvc.perform(get(ENTITY_API_URL_USAGE, Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = ALICE)
    void putOwnBudget() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");
        long countBefore = budgetRepository.count();

        Map<String, Object> request = body(budget.getId(), transport.getId(), OTHER_MONTH, UPDATED_LIMIT);
        request.put("user", Map.of("id", bob.getId()));

        putBudget(budget.getId(), request)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.month").value(OTHER_MONTH))
            .andExpect(jsonPath("$.label.id").value(transport.getId().intValue()))
            .andExpect(jsonPath("$.user.login").value(ALICE));

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
        Budget persisted = reload(budget.getId());
        assertThat(persisted.getMonth()).isEqualTo(OTHER_MONTH);
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo(UPDATED_LIMIT);
        assertThat(persisted.getLabel().getId()).isEqualTo(transport.getId());
        assertThat(persisted.getUser().getId()).as("owner is kept").isEqualTo(alice.getId());
    }

    @Test
    @WithMockUser(username = ALICE)
    void putKeepingSameLabelAndMonthIsNotADuplicateOfItself() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");

        putBudget(budget.getId(), body(budget.getId(), groceries.getId(), MONTH, UPDATED_LIMIT)).andExpect(status().isOk());

        assertThat(reload(budget.getId()).getLimitAmount()).isEqualByComparingTo(UPDATED_LIMIT);
    }

    @Test
    @WithMockUser(username = ALICE)
    void patchOwnBudgetOnlyChangesGivenFields() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");

        patchBudget(budget.getId(), body(budget.getId(), null, null, new BigDecimal("50")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.month").value(MONTH))
            .andExpect(jsonPath("$.label.id").value(groceries.getId().intValue()))
            .andExpect(jsonPath("$.user.login").value(ALICE));

        Budget persisted = reload(budget.getId());
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo("50");
        assertThat(persisted.getMonth()).isEqualTo(MONTH);
        assertThat(persisted.getLabel().getId()).isEqualTo(groceries.getId());
        assertThat(persisted.getUser().getId()).isEqualTo(alice.getId());
    }

    @Test
    @WithMockUser(username = ALICE)
    void patchWithLabelAndMonth() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");

        patchBudget(budget.getId(), body(budget.getId(), transport.getId(), OTHER_MONTH, null)).andExpect(status().isOk());

        Budget persisted = reload(budget.getId());
        assertThat(persisted.getLabel().getId()).isEqualTo(transport.getId());
        assertThat(persisted.getMonth()).isEqualTo(OTHER_MONTH);
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo("100");
    }

    @Test
    @WithMockUser(username = ALICE)
    void deleteOwnBudget() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");
        long countBefore = budgetRepository.count();

        restBudgetMockMvc
            .perform(delete(ENTITY_API_URL_ID, budget.getId()).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNoContent());

        assertThat(budgetRepository.count()).isEqualTo(countBefore - 1);
        restBudgetMockMvc.perform(get(ENTITY_API_URL_ID, budget.getId())).andExpect(status().isNotFound());
        restBudgetMockMvc.perform(delete(ENTITY_API_URL_ID, budget.getId())).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = ALICE)
    void listReturnsOnlyOwnBudgets() throws Exception {
        Budget own1 = insertBudget(alice, groceries, MONTH, "100.00");
        Budget own2 = insertBudget(alice, transport, MONTH, "40.00");
        Budget bobs = insertBudget(bob, groceries, MONTH, "75.00");

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.[*].id").value(hasItem(own1.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(hasItem(own2.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(bobs.getId().intValue()))))
            .andExpect(jsonPath("$.[*].user.login").value(not(hasItem(BOB))))
            .andExpect(jsonPath("$.[*].user.login").value(not(hasItem("admin"))))
            .andExpect(jsonPath("$.[*].user.email").isEmpty());
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        restBudgetMockMvc.perform(get(ENTITY_API_URL)).andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- (b) validation

    @Test
    @WithMockUser(username = ALICE)
    void createWithMissingFieldsIsRejected() throws Exception {
        long countBefore = budgetRepository.count();

        postBudget(body(null, null, MONTH, DEFAULT_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.validation"))
            .andExpect(jsonPath("$.fieldErrors.[*].field").value(hasItem("label")));
        postBudget(body(null, groceries.getId(), null, DEFAULT_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors.[*].field").value(hasItem("month")));
        postBudget(body(null, groceries.getId(), MONTH, null))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.fieldErrors.[*].field").value(hasItem("limitAmount")));

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @WithMockUser(username = ALICE)
    void createWithBadMonthFormatIsRejected() throws Exception {
        long countBefore = budgetRepository.count();

        for (String badMonth : new String[] { "2026-13", "2026/11", "2026-00", "2026-1", "November" }) {
            postBudget(body(null, groceries.getId(), badMonth, DEFAULT_LIMIT))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("error.validation"))
                .andExpect(jsonPath("$.fieldErrors.[*].field").value(hasItem("month")));
        }

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @WithMockUser(username = ALICE)
    void createWithZeroOrNegativeLimitIsRejected() throws Exception {
        long countBefore = budgetRepository.count();

        for (BigDecimal badLimit : new BigDecimal[] { BigDecimal.ZERO, new BigDecimal("-1"), new BigDecimal("-0.01") }) {
            postBudget(body(null, groceries.getId(), MONTH, badLimit))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("error.validation"))
                .andExpect(jsonPath("$.fieldErrors.[*].field").value(hasItem("limitAmount")));
        }
        // more than 2 decimals breaks @Digits(fraction = 2)
        postBudget(body(null, groceries.getId(), MONTH, new BigDecimal("10.123"))).andExpect(status().isBadRequest());

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @WithMockUser(username = ALICE)
    void smallestPositiveLimitIsAccepted() throws Exception {
        postBudget(body(null, groceries.getId(), MONTH, new BigDecimal("0.01"))).andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(username = ALICE)
    void createWithExistingIdIsRejected() throws Exception {
        long countBefore = budgetRepository.count();

        postBudget(body(1L, groceries.getId(), MONTH, DEFAULT_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.idexists"));

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @WithMockUser(username = ALICE)
    void createWithUnknownLabelIsRejected() throws Exception {
        long countBefore = budgetRepository.count();

        postBudget(body(null, Long.MAX_VALUE, MONTH, DEFAULT_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.labelnotfound"))
            .andExpect(jsonPath("$.title").value("Bad Request"));

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @WithMockUser(username = ALICE)
    void putWithNullOrMismatchedIdIsRejected() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");

        putBudget(budget.getId(), body(null, groceries.getId(), MONTH, UPDATED_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.idnull"));
        putBudget(budget.getId(), body(budget.getId() + 1, groceries.getId(), MONTH, UPDATED_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.idinvalid"));
        patchBudget(budget.getId(), body(null, null, null, UPDATED_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.idnull"));
        patchBudget(budget.getId(), body(budget.getId() + 1, null, null, UPDATED_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.idinvalid"));

        assertThat(reload(budget.getId()).getLimitAmount()).isEqualByComparingTo("100");
    }

    @Test
    @WithMockUser(username = ALICE)
    void putWithInvalidFieldsIsRejected() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");

        putBudget(budget.getId(), body(budget.getId(), groceries.getId(), "2026-13", UPDATED_LIMIT)).andExpect(status().isBadRequest());
        putBudget(budget.getId(), body(budget.getId(), groceries.getId(), MONTH, BigDecimal.ZERO)).andExpect(status().isBadRequest());
        putBudget(budget.getId(), body(budget.getId(), Long.MAX_VALUE, MONTH, UPDATED_LIMIT))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.labelnotfound"));

        Budget persisted = reload(budget.getId());
        assertThat(persisted.getMonth()).isEqualTo(MONTH);
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo("100");
    }

    @Test
    @WithMockUser(username = ALICE)
    void patchWithInvalidMonthIsRejected() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");

        patchBudget(budget.getId(), body(budget.getId(), null, "2026-13", null))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.validation"));
    }

    // ---------------------------------------------------------------- (c) uniqueness

    @Test
    @WithMockUser(username = ALICE)
    void duplicateCreateIsRejected() throws Exception {
        postBudget(body(null, groceries.getId(), MONTH, DEFAULT_LIMIT)).andExpect(status().isCreated());
        long countBefore = budgetRepository.count();

        postBudget(body(null, groceries.getId(), MONTH, new BigDecimal("999")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.message").value("error.budgetexists"))
            .andExpect(jsonPath("$.title").value("Bad Request"))
            .andExpect(header().string("X-jhipsterSampleApplicationApp-error", "error.budgetexists"));

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
    }

    @Test
    @WithMockUser(username = ALICE)
    void sameLabelOtherMonthIsAllowed() throws Exception {
        insertBudget(alice, groceries, MONTH, "100.00");

        postBudget(body(null, groceries.getId(), OTHER_MONTH, DEFAULT_LIMIT)).andExpect(status().isCreated());
        postBudget(body(null, transport.getId(), MONTH, DEFAULT_LIMIT)).andExpect(status().isCreated());
    }

    @Test
    @WithMockUser(username = BOB)
    void sameLabelAndMonthForAnotherUserIsAllowed() throws Exception {
        insertBudget(alice, groceries, MONTH, "100.00");

        postBudget(body(null, groceries.getId(), MONTH, DEFAULT_LIMIT))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.user.login").value(BOB));
    }

    @Test
    @WithMockUser(username = ALICE)
    void updateThatCollidesIsRejected() throws Exception {
        insertBudget(alice, groceries, MONTH, "100.00");
        Budget other = insertBudget(alice, transport, MONTH, "40.00");

        putBudget(other.getId(), body(other.getId(), groceries.getId(), MONTH, new BigDecimal("41")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.budgetexists"));

        Budget persisted = reload(other.getId());
        assertThat(persisted.getLabel().getId()).isEqualTo(transport.getId());
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo("40");
    }

    @Test
    @WithMockUser(username = ALICE)
    void patchThatCollidesIsRejected() throws Exception {
        insertBudget(alice, groceries, OTHER_MONTH, "100.00");
        Budget other = insertBudget(alice, groceries, MONTH, "40.00");

        patchBudget(other.getId(), body(other.getId(), null, OTHER_MONTH, null))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.budgetexists"));

        assertThat(reload(other.getId()).getMonth()).isEqualTo(MONTH);
    }

    @Test
    void databaseUniqueConstraintIsTheSafetyNet() {
        insertBudget(alice, groceries, MONTH, "100.00");

        assertThatThrownBy(() -> insertBudget(alice, groceries, MONTH, "50.00"))
            .isInstanceOf(DataIntegrityViolationException.class)
            .satisfies(ex -> {
                StringBuilder messages = new StringBuilder();
                for (Throwable t = ex; t != null; t = t.getCause() == t ? null : t.getCause()) {
                    messages.append(t.getMessage()).append('\n');
                }
                // ExceptionTranslator relies on the constraint name appearing in the message chain
                assertThat(messages.toString().toLowerCase(Locale.ROOT)).contains("ux_budget__user_label_month");
            });
    }

    // ---------------------------------------------------------------- (d) ownership

    @Test
    @WithMockUser(username = ALICE)
    void userCannotSeeOrChangeAnotherUsersBudget() throws Exception {
        Budget bobs = insertBudget(bob, groceries, MONTH, "75.00");
        long countBefore = budgetRepository.count();

        restBudgetMockMvc.perform(get(ENTITY_API_URL_ID, bobs.getId())).andExpect(status().isNotFound());
        restBudgetMockMvc.perform(get(ENTITY_API_URL_USAGE, bobs.getId())).andExpect(status().isNotFound());
        putBudget(bobs.getId(), body(bobs.getId(), transport.getId(), OTHER_MONTH, UPDATED_LIMIT)).andExpect(status().isNotFound());
        patchBudget(bobs.getId(), body(bobs.getId(), null, null, UPDATED_LIMIT)).andExpect(status().isNotFound());
        restBudgetMockMvc.perform(delete(ENTITY_API_URL_ID, bobs.getId())).andExpect(status().isNotFound());

        assertThat(budgetRepository.count()).isEqualTo(countBefore);
        Budget persisted = reload(bobs.getId());
        assertThat(persisted.getLimitAmount()).isEqualByComparingTo("75");
        assertThat(persisted.getMonth()).isEqualTo(MONTH);
        assertThat(persisted.getLabel().getId()).isEqualTo(groceries.getId());
        assertThat(persisted.getUser().getId()).isEqualTo(bob.getId());
    }

    @Test
    @WithMockUser(username = ALICE)
    void notOwnedAndNonExistingBudgetsLookTheSame() throws Exception {
        Budget bobs = insertBudget(bob, groceries, MONTH, "75.00");

        String notOwned = restBudgetMockMvc.perform(get(ENTITY_API_URL_ID, bobs.getId())).andReturn().getResponse().getContentAsString();
        String missing = restBudgetMockMvc.perform(get(ENTITY_API_URL_ID, Long.MAX_VALUE)).andReturn().getResponse().getContentAsString();

        assertThat(notOwned.replace(String.valueOf(bobs.getId()), "ID")).isEqualTo(missing.replace(String.valueOf(Long.MAX_VALUE), "ID"));
    }

    // ---------------------------------------------------------------- (e) admin

    @Test
    @WithMockUser(username = ADMIN, authorities = AuthoritiesConstants.ADMIN)
    void adminSeesAllBudgets() throws Exception {
        Budget alices = insertBudget(alice, groceries, MONTH, "100.00");
        Budget bobs = insertBudget(bob, groceries, MONTH, "75.00");

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(alices.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(hasItem(bobs.getId().intValue())))
            .andExpect(jsonPath("$.[*].user.login").value(hasItem(ALICE)))
            .andExpect(jsonPath("$.[*].user.login").value(hasItem(BOB)));

        restBudgetMockMvc
            .perform(get(ENTITY_API_URL_ID, bobs.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.login").value(BOB));
    }

    @Test
    @WithMockUser(username = ADMIN, authorities = AuthoritiesConstants.ADMIN)
    void adminUsageSumsTheOwnersOperationsNotTheAdmins() throws Exception {
        Budget alices = insertBudget(alice, groceries, MONTH, "100.00");
        createOperation(createAccount(alice), "2026-11-10T12:00:00Z", "30.00", groceries);
        createOperation(createAccount(admin), "2026-11-10T12:00:00Z", "500.00", groceries);

        BudgetUsageDTO usage = getUsage(alices.getId());

        assertThat(usage.spent()).isEqualByComparingTo("30");
        assertThat(usage.remaining()).isEqualByComparingTo("70");
        assertThat(usage.percentUsed()).isEqualByComparingTo("30");
    }

    @Test
    @WithMockUser(username = ADMIN, authorities = AuthoritiesConstants.ADMIN)
    void adminCanUpdateAndDeleteAnotherUsersBudgetAndOwnerIsKept() throws Exception {
        Budget alices = insertBudget(alice, groceries, MONTH, "100.00");
        Budget bobs = insertBudget(bob, groceries, MONTH, "75.00");

        putBudget(alices.getId(), body(alices.getId(), groceries.getId(), MONTH, UPDATED_LIMIT))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.user.login").value(ALICE));
        assertThat(reload(alices.getId()).getUser().getId()).isEqualTo(alice.getId());

        restBudgetMockMvc.perform(delete(ENTITY_API_URL_ID, bobs.getId())).andExpect(status().isNoContent());
        assertThat(budgetRepository.findById(bobs.getId())).isEmpty();
    }

    @Test
    @WithMockUser(username = ADMIN, authorities = AuthoritiesConstants.ADMIN)
    void adminCreateIsOwnedByTheAdmin() throws Exception {
        insertBudget(alice, groceries, MONTH, "100.00");

        postBudget(body(null, groceries.getId(), MONTH, DEFAULT_LIMIT))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.user.login").value(ADMIN));
    }

    // ---------------------------------------------------------------- (f) usage

    @Test
    @WithMockUser(username = ALICE)
    void usageSumsOnlyMatchingLabelMonthAndOwner() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");
        BankAccount alicesAccount = createAccount(alice);
        BankAccount alicesSecondAccount = createAccount(alice);
        BankAccount bobsAccount = createAccount(bob);

        // included: first instant of the month, last second of the month, a second account, a two-label operation
        createOperation(alicesAccount, "2026-11-01T00:00:00Z", "10.00", groceries);
        createOperation(alicesAccount, "2026-11-30T23:59:59Z", "20.00", groceries);
        createOperation(alicesSecondAccount, "2026-11-15T08:30:00Z", "2.50", groceries);
        createOperation(alicesAccount, "2026-11-15T12:00:00Z", "5.00", groceries, transport);
        // excluded: next month at 00:00Z, previous month, other label, no label, other user
        createOperation(alicesAccount, "2026-12-01T00:00:00Z", "1000.00", groceries);
        createOperation(alicesAccount, "2026-10-31T23:59:59Z", "2000.00", groceries);
        createOperation(alicesAccount, "2026-11-15T12:00:00Z", "3000.00", transport);
        createOperation(alicesAccount, "2026-11-15T12:00:00Z", "4000.00");
        createOperation(bobsAccount, "2026-11-15T12:00:00Z", "5000.00", groceries);

        BudgetUsageDTO usage = getUsage(budget.getId());

        assertThat(usage.budgetId()).isEqualTo(budget.getId());
        assertThat(usage.month()).isEqualTo(MONTH);
        assertThat(usage.label().id()).isEqualTo(groceries.getId());
        assertThat(usage.label().label()).isEqualTo(groceries.getLabel());
        assertThat(usage.limit()).isEqualByComparingTo("100");
        assertThat(usage.spent()).isEqualByComparingTo("37.50");
        assertThat(usage.remaining()).isEqualByComparingTo("62.50");
        assertThat(usage.percentUsed()).isEqualByComparingTo("37.50");
    }

    @Test
    @WithMockUser(username = ALICE)
    void operationWithTwoLabelsCountsInFullTowardEachBudget() throws Exception {
        Budget groceriesBudget = insertBudget(alice, groceries, MONTH, "100.00");
        Budget transportBudget = insertBudget(alice, transport, MONTH, "40.00");
        createOperation(createAccount(alice), "2026-11-20T10:00:00Z", "30.00", groceries, transport);

        assertThat(getUsage(groceriesBudget.getId()).spent()).isEqualByComparingTo("30");
        BudgetUsageDTO transportUsage = getUsage(transportBudget.getId());
        assertThat(transportUsage.spent()).isEqualByComparingTo("30");
        assertThat(transportUsage.remaining()).isEqualByComparingTo("10");
        assertThat(transportUsage.percentUsed()).isEqualByComparingTo("75.00");
    }

    @Test
    @WithMockUser(username = ALICE)
    void usageAtEightyPercent() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");
        createOperation(createAccount(alice), "2026-11-05T10:00:00Z", "80.00", groceries);

        BudgetUsageDTO usage = getUsage(budget.getId());

        assertThat(usage.spent()).isEqualByComparingTo("80");
        assertThat(usage.remaining()).isEqualByComparingTo("20");
        assertThat(usage.percentUsed()).isEqualByComparingTo("80.00");
    }

    @Test
    @WithMockUser(username = ALICE)
    void usageOverTheLimitGivesNegativeRemainingAndUncappedPercent() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "50.00");
        createOperation(createAccount(alice), "2026-11-05T10:00:00Z", "85.00", groceries);

        String json = restBudgetMockMvc
            .perform(get(ENTITY_API_URL_USAGE, budget.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.budgetId").value(budget.getId().intValue()))
            .andExpect(jsonPath("$.label.id").value(groceries.getId().intValue()))
            .andExpect(jsonPath("$.month").value(MONTH))
            .andExpect(jsonPath("$.limit").value(TestUtil.sameNumber(new BigDecimal("50"))))
            .andExpect(jsonPath("$.spent").value(TestUtil.sameNumber(new BigDecimal("85"))))
            .andExpect(jsonPath("$.remaining").value(TestUtil.sameNumber(new BigDecimal("-35"))))
            .andExpect(jsonPath("$.percentUsed").value(TestUtil.sameNumber(new BigDecimal("170"))))
            .andReturn()
            .getResponse()
            .getContentAsString();
        BudgetUsageDTO usage = om.readValue(json, BudgetUsageDTO.class);

        assertThat(usage.remaining()).isEqualByComparingTo("-35");
        assertThat(usage.percentUsed()).isEqualByComparingTo("170.00");
    }

    @Test
    @WithMockUser(username = ALICE)
    void usageFollowsALimitChange() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");
        createOperation(createAccount(alice), "2026-11-05T10:00:00Z", "85.00", groceries);

        assertThat(getUsage(budget.getId()).percentUsed()).isEqualByComparingTo("85");
        patchBudget(budget.getId(), body(budget.getId(), null, null, new BigDecimal("50"))).andExpect(status().isOk());

        BudgetUsageDTO usage = getUsage(budget.getId());
        assertThat(usage.limit()).isEqualByComparingTo("50");
        assertThat(usage.remaining()).isEqualByComparingTo("-35");
        assertThat(usage.percentUsed()).isEqualByComparingTo("170");
    }

    // ---------------------------------------------------------------- (g) no operations

    @Test
    @WithMockUser(username = ALICE)
    void usageWithNoOperationsIsZero() throws Exception {
        Budget budget = insertBudget(alice, groceries, MONTH, "100.00");

        BudgetUsageDTO usage = getUsage(budget.getId());

        assertThat(usage.limit()).isEqualByComparingTo("100");
        assertThat(usage.spent()).isEqualByComparingTo("0");
        assertThat(usage.remaining()).isEqualByComparingTo("100");
        assertThat(usage.percentUsed()).isEqualByComparingTo("0");
    }
}
