package io.github.jhipster.sample.web.rest;

import static io.github.jhipster.sample.domain.RecurringOperationAsserts.*;
import static io.github.jhipster.sample.web.rest.TestUtil.createUpdateProxyForBean;
import static io.github.jhipster.sample.web.rest.TestUtil.sameNumber;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.domain.enumeration.Frequency;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.RecurringOperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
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
 * Integration tests for the {@link RecurringOperationResource} REST controller.
 */
@IntegrationTest
@AutoConfigureMockMvc
// Generated-style CRUD tests run as admin; ownership tests override the user per method.
@WithMockUser(authorities = AuthoritiesConstants.ADMIN)
class RecurringOperationResourceIT {

    private static final BigDecimal DEFAULT_AMOUNT = new BigDecimal(-1);
    private static final BigDecimal UPDATED_AMOUNT = new BigDecimal(2);

    private static final String DEFAULT_DESCRIPTION = "AAAAAAAAAA";
    private static final String UPDATED_DESCRIPTION = "BBBBBBBBBB";

    private static final Frequency DEFAULT_FREQUENCY = Frequency.DAILY;
    private static final Frequency UPDATED_FREQUENCY = Frequency.WEEKLY;

    private static final LocalDate DEFAULT_START_DATE = LocalDate.ofEpochDay(0L);
    private static final LocalDate UPDATED_START_DATE = LocalDate.now(ZoneId.systemDefault());

    private static final LocalDate DEFAULT_END_DATE = LocalDate.ofEpochDay(10L);
    private static final LocalDate UPDATED_END_DATE = LocalDate.now(ZoneId.systemDefault()).plusDays(30);

    private static final Boolean DEFAULT_ACTIVE = true;
    private static final Boolean UPDATED_ACTIVE = false;

    private static final String ENTITY_API_URL = "/api/recurring-operations";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final String OWNER_A = "recurring-owner-a";
    private static final String OWNER_B = "recurring-owner-b";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private RecurringOperationRepository recurringOperationRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManager em;

    @Autowired
    private MockMvc restRecurringOperationMockMvc;

    private RecurringOperation recurringOperation;

    /**
     * Create an entity for this test, on a new bank account.
     */
    public static RecurringOperation createEntity(EntityManager em) {
        BankAccount bankAccount = new BankAccount().name("Recurring").balance(new BigDecimal("1000.00"));
        em.persist(bankAccount);
        em.flush();
        return new RecurringOperation()
            .amount(DEFAULT_AMOUNT)
            .description(DEFAULT_DESCRIPTION)
            .frequency(DEFAULT_FREQUENCY)
            .startDate(DEFAULT_START_DATE)
            .endDate(DEFAULT_END_DATE)
            .active(DEFAULT_ACTIVE)
            .bankAccount(bankAccount);
    }

    /**
     * Create an updated entity for this test (same account).
     */
    public static RecurringOperation createUpdatedEntity(BankAccount bankAccount) {
        return new RecurringOperation()
            .amount(UPDATED_AMOUNT)
            .description(UPDATED_DESCRIPTION)
            .frequency(UPDATED_FREQUENCY)
            .startDate(UPDATED_START_DATE)
            .endDate(UPDATED_END_DATE)
            .active(UPDATED_ACTIVE)
            .bankAccount(bankAccount);
    }

    @BeforeEach
    void initTest() {
        recurringOperation = createEntity(em);
    }

    private RecurringOperation insert(RecurringOperation entity) {
        if (entity.getNextRunDate() == null) {
            entity.setNextRunDate(entity.getStartDate());
        }
        return recurringOperationRepository.saveAndFlush(entity);
    }

    private User createUser(String login) {
        User user = UserResourceIT.createEntity();
        user.setLogin(login);
        user.setEmail(login + "@example.com");
        return userRepository.saveAndFlush(user);
    }

    @Test
    @Transactional
    void createRecurringOperation() throws Exception {
        long databaseSizeBeforeCreate = recurringOperationRepository.count();
        // the client cannot choose nextRunDate
        recurringOperation.setNextRunDate(LocalDate.of(2099, 1, 1));

        var returned = om.readValue(
            restRecurringOperationMockMvc
                .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(recurringOperation)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nextRunDate").value(DEFAULT_START_DATE.toString()))
                .andReturn()
                .getResponse()
                .getContentAsString(),
            RecurringOperation.class
        );

        assertThat(recurringOperationRepository.count()).isEqualTo(databaseSizeBeforeCreate + 1);
        RecurringOperation persisted = recurringOperationRepository.findById(returned.getId()).orElseThrow();
        assertRecurringOperationUpdatableFieldsEquals(returned, persisted);
        assertThat(persisted.getNextRunDate()).isEqualTo(DEFAULT_START_DATE);
    }

    @Test
    @Transactional
    void createRecurringOperationWithoutEndDateAndActive() throws Exception {
        String body =
            "{\"amount\":-5,\"frequency\":\"MONTHLY\",\"startDate\":\"2026-01-31\",\"bankAccount\":{\"id\":" +
            recurringOperation.getBankAccount().getId() +
            "}}";

        restRecurringOperationMockMvc
            .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.endDate").doesNotExist())
            .andExpect(jsonPath("$.nextRunDate").value("2026-01-31"));
    }

    @Test
    @Transactional
    void createRecurringOperationWithExistingId() throws Exception {
        recurringOperation.setId(1L);
        long databaseSizeBeforeCreate = recurringOperationRepository.count();

        restRecurringOperationMockMvc
            .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(recurringOperation)))
            .andExpect(status().isBadRequest());

        assertThat(recurringOperationRepository.count()).isEqualTo(databaseSizeBeforeCreate);
    }

    @Test
    @Transactional
    void checkRequiredFields() throws Exception {
        long databaseSizeBeforeTest = recurringOperationRepository.count();

        for (RecurringOperation invalid : new RecurringOperation[] {
            createEntity(em).amount(null),
            createEntity(em).frequency(null),
            createEntity(em).startDate(null),
            createEntity(em).bankAccount(null),
        }) {
            restRecurringOperationMockMvc
                .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(invalid)))
                .andExpect(status().isBadRequest());
        }

        assertThat(recurringOperationRepository.count()).isEqualTo(databaseSizeBeforeTest);
    }

    @Test
    @Transactional
    void checkAmountIsNotZero() throws Exception {
        recurringOperation.setAmount(BigDecimal.ZERO);

        restRecurringOperationMockMvc
            .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(recurringOperation)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.zeroamount"));
    }

    @Test
    @Transactional
    void checkEndDateIsNotBeforeStartDate() throws Exception {
        recurringOperation.setEndDate(DEFAULT_START_DATE.minusDays(1));

        restRecurringOperationMockMvc
            .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(recurringOperation)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.daterange"))
            .andExpect(header().string("X-jhipsterSampleApplicationApp-error", "error.daterange"));

        RecurringOperation inserted = insert(recurringOperation.endDate(null));
        RecurringOperation update = createUpdatedEntity(inserted.getBankAccount()).id(inserted.getId());
        update.setEndDate(update.getStartDate().minusDays(1));
        restRecurringOperationMockMvc
            .perform(put(ENTITY_API_URL_ID, inserted.getId()).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(update)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.daterange"));
    }

    @Test
    @Transactional
    void getAllRecurringOperations() throws Exception {
        RecurringOperation inserted = insert(recurringOperation);

        restRecurringOperationMockMvc
            .perform(get(ENTITY_API_URL + "?sort=id,desc"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(header().exists("X-Total-Count"))
            .andExpect(jsonPath("$.[*].id").value(hasItem(inserted.getId().intValue())))
            .andExpect(jsonPath("$.[*].amount").value(hasItem(sameNumber(DEFAULT_AMOUNT))))
            .andExpect(jsonPath("$.[*].description").value(hasItem(DEFAULT_DESCRIPTION)))
            .andExpect(jsonPath("$.[*].frequency").value(hasItem(DEFAULT_FREQUENCY.toString())))
            .andExpect(jsonPath("$.[*].startDate").value(hasItem(DEFAULT_START_DATE.toString())))
            .andExpect(jsonPath("$.[*].endDate").value(hasItem(DEFAULT_END_DATE.toString())))
            .andExpect(jsonPath("$.[*].nextRunDate").value(hasItem(DEFAULT_START_DATE.toString())))
            .andExpect(jsonPath("$.[*].active").value(hasItem(DEFAULT_ACTIVE)));
        restRecurringOperationMockMvc
            .perform(get(ENTITY_API_URL + "?eagerload=false&sort=id,desc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(inserted.getId().intValue())));
    }

    @Test
    @Transactional
    void getRecurringOperation() throws Exception {
        RecurringOperation inserted = insert(recurringOperation);

        restRecurringOperationMockMvc
            .perform(get(ENTITY_API_URL_ID, inserted.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(inserted.getId().intValue()))
            .andExpect(jsonPath("$.amount").value(sameNumber(DEFAULT_AMOUNT)))
            .andExpect(jsonPath("$.frequency").value(DEFAULT_FREQUENCY.toString()))
            .andExpect(jsonPath("$.bankAccount.id").value(inserted.getBankAccount().getId().intValue()))
            .andExpect(jsonPath("$.labels").isArray());
    }

    @Test
    @Transactional
    void getNonExistingRecurringOperation() throws Exception {
        restRecurringOperationMockMvc.perform(get(ENTITY_API_URL_ID, Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    @Transactional
    void putExistingRecurringOperation() throws Exception {
        RecurringOperation inserted = insert(recurringOperation);
        long databaseSizeBeforeUpdate = recurringOperationRepository.count();

        RecurringOperation updated = createUpdatedEntity(inserted.getBankAccount()).id(inserted.getId());
        restRecurringOperationMockMvc
            .perform(put(ENTITY_API_URL_ID, updated.getId()).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(updated)))
            .andExpect(status().isOk());

        assertThat(recurringOperationRepository.count()).isEqualTo(databaseSizeBeforeUpdate);
        em.flush();
        em.clear();
        RecurringOperation persisted = recurringOperationRepository.findById(inserted.getId()).orElseThrow();
        assertRecurringOperationUpdatableFieldsEquals(updated, persisted);
        // no period posted yet: nextRunDate follows the new start date
        assertThat(persisted.getNextRunDate()).isEqualTo(UPDATED_START_DATE);
    }

    @Test
    @Transactional
    void putKeepsNextRunDateOnceAPeriodWasPosted() throws Exception {
        RecurringOperation inserted = insert(recurringOperation.nextRunDate(LocalDate.ofEpochDay(1)));
        operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.EPOCH)
                .amount(DEFAULT_AMOUNT)
                .bankAccount(inserted.getBankAccount())
                .recurringOperation(inserted)
                .periodDate(DEFAULT_START_DATE)
        );

        RecurringOperation updated = createUpdatedEntity(inserted.getBankAccount()).id(inserted.getId());
        restRecurringOperationMockMvc
            .perform(put(ENTITY_API_URL_ID, updated.getId()).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(updated)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nextRunDate").value(LocalDate.ofEpochDay(1).toString()));
    }

    @Test
    @Transactional
    void putNonExistingRecurringOperation() throws Exception {
        recurringOperation.setId(longCount.incrementAndGet());

        restRecurringOperationMockMvc
            .perform(
                put(ENTITY_API_URL_ID, recurringOperation.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(recurringOperation))
            )
            .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void putWithIdMismatchRecurringOperation() throws Exception {
        recurringOperation.setId(longCount.incrementAndGet());

        restRecurringOperationMockMvc
            .perform(
                put(ENTITY_API_URL_ID, longCount.incrementAndGet())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(recurringOperation))
            )
            .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void partialUpdateRecurringOperationWithPatch() throws Exception {
        RecurringOperation inserted = insert(recurringOperation);

        RecurringOperation partial = new RecurringOperation();
        partial.setId(inserted.getId());
        partial.setActive(null);
        partial.description(UPDATED_DESCRIPTION).amount(UPDATED_AMOUNT);

        restRecurringOperationMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, partial.getId()).contentType("application/merge-patch+json").content(om.writeValueAsBytes(partial))
            )
            .andExpect(status().isOk());

        em.flush();
        em.clear();
        RecurringOperation persisted = recurringOperationRepository.findById(inserted.getId()).orElseThrow();
        assertRecurringOperationUpdatableFieldsEquals(createUpdateProxyForBean(partial, inserted), persisted);
        assertThat(persisted.getFrequency()).isEqualTo(DEFAULT_FREQUENCY);
    }

    @Test
    @Transactional
    void patchNonExistingRecurringOperation() throws Exception {
        RecurringOperation partial = new RecurringOperation().id(longCount.incrementAndGet()).description(UPDATED_DESCRIPTION);

        restRecurringOperationMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, partial.getId()).contentType("application/merge-patch+json").content(om.writeValueAsBytes(partial))
            )
            .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void deleteRecurringOperationKeepsGeneratedOperations() throws Exception {
        RecurringOperation inserted = insert(recurringOperation);
        Operation generated = operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.EPOCH)
                .amount(DEFAULT_AMOUNT)
                .bankAccount(inserted.getBankAccount())
                .recurringOperation(inserted)
                .periodDate(DEFAULT_START_DATE)
        );
        em.clear();
        long databaseSizeBeforeDelete = recurringOperationRepository.count();

        restRecurringOperationMockMvc
            .perform(delete(ENTITY_API_URL_ID, inserted.getId()).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNoContent());

        em.flush();
        em.clear();
        assertThat(recurringOperationRepository.count()).isEqualTo(databaseSizeBeforeDelete - 1);
        Operation kept = operationRepository.findById(generated.getId()).orElseThrow();
        assertThat(kept.getRecurringOperation()).isNull();
        assertThat(kept.getPeriodDate()).isEqualTo(DEFAULT_START_DATE);
    }

    @Test
    @Transactional
    @WithMockUser(username = OWNER_A)
    void ownerSeesOnlyOwnSchedulesAndGets404OnOthers() throws Exception {
        User userA = createUser(OWNER_A);
        User userB = createUser(OWNER_B);
        BankAccount accountA = bankAccountRepository.saveAndFlush(new BankAccount().name("A").balance(BigDecimal.TEN).user(userA));
        BankAccount accountB = bankAccountRepository.saveAndFlush(new BankAccount().name("B").balance(BigDecimal.TEN).user(userB));
        RecurringOperation mine = insert(createEntity(em).bankAccount(accountA));
        RecurringOperation theirs = insert(createEntity(em).bankAccount(accountB));

        restRecurringOperationMockMvc
            .perform(get(ENTITY_API_URL + "?sort=id,desc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(mine.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(theirs.getId().intValue()))));
        restRecurringOperationMockMvc.perform(get(ENTITY_API_URL_ID, mine.getId())).andExpect(status().isOk());
        restRecurringOperationMockMvc.perform(get(ENTITY_API_URL_ID, theirs.getId())).andExpect(status().isNotFound());

        RecurringOperation update = createUpdatedEntity(accountB).id(theirs.getId());
        restRecurringOperationMockMvc
            .perform(put(ENTITY_API_URL_ID, theirs.getId()).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(update)))
            .andExpect(status().isNotFound());
        restRecurringOperationMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, theirs.getId())
                    .contentType("application/merge-patch+json")
                    .content(om.writeValueAsBytes(new RecurringOperation().id(theirs.getId()).description("x")))
            )
            .andExpect(status().isNotFound());
        restRecurringOperationMockMvc.perform(delete(ENTITY_API_URL_ID, theirs.getId())).andExpect(status().isNotFound());

        // moving my schedule to their account, or creating one there, is refused too
        RecurringOperation moved = createUpdatedEntity(accountB).id(mine.getId());
        restRecurringOperationMockMvc
            .perform(put(ENTITY_API_URL_ID, mine.getId()).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(moved)))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("error.accountnotfound"));
        restRecurringOperationMockMvc
            .perform(
                post(ENTITY_API_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(createEntity(em).bankAccount(accountB)))
            )
            .andExpect(status().isNotFound());

        em.flush();
        em.clear();
        assertThat(recurringOperationRepository.findById(theirs.getId()).orElseThrow().getDescription()).isEqualTo(DEFAULT_DESCRIPTION);
        assertThat(recurringOperationRepository.findById(mine.getId()).orElseThrow().getBankAccount().getId()).isEqualTo(accountA.getId());
    }

    @Test
    @Transactional
    void adminSeesAllSchedules() throws Exception {
        User userA = createUser(OWNER_A);
        User userB = createUser(OWNER_B);
        RecurringOperation a = insert(
            createEntity(em).bankAccount(
                bankAccountRepository.saveAndFlush(new BankAccount().name("A").balance(BigDecimal.TEN).user(userA))
            )
        );
        RecurringOperation b = insert(
            createEntity(em).bankAccount(
                bankAccountRepository.saveAndFlush(new BankAccount().name("B").balance(BigDecimal.TEN).user(userB))
            )
        );

        restRecurringOperationMockMvc
            .perform(get(ENTITY_API_URL + "?sort=id,desc&size=1000"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItems(a.getId().intValue(), b.getId().intValue())));
        restRecurringOperationMockMvc.perform(get(ENTITY_API_URL_ID, b.getId())).andExpect(status().isOk());
    }
}
