package io.github.jhipster.sample.web.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Label;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.domain.RecurringOperation;
import io.github.jhipster.sample.domain.User;
import io.github.jhipster.sample.domain.enumeration.Frequency;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.LabelRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import io.github.jhipster.sample.repository.RecurringOperationRepository;
import io.github.jhipster.sample.repository.UserRepository;
import io.github.jhipster.sample.security.AuthoritiesConstants;
import io.github.jhipster.sample.service.RecurrenceDates;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for {@link RecurringOperationResource}: CRUD, validation, server-managed next run date and
 * ownership. Accounts are owned by the seeded user {@code user}; another account belongs to {@code admin}.
 */
@IntegrationTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "user")
class RecurringOperationResourceIT {

    private static final String API = "/api/recurring-operations";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    @Autowired
    private RecurringOperationRepository recurringOperationRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private Clock clock;

    @Autowired
    private EntityManager em;

    private LocalDate today;
    private BankAccount own;
    private BankAccount ownSecond;
    private BankAccount others;
    private RecurringOperation othersSchedule;
    private Label label;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        User user = userRepository.findOneByLogin("user").orElseThrow();
        User admin = userRepository.findOneByLogin("admin").orElseThrow();
        own = bankAccountRepository.saveAndFlush(new BankAccount().name("ro-own").balance(new BigDecimal("100.00")).user(user));
        ownSecond = bankAccountRepository.saveAndFlush(new BankAccount().name("ro-own-2").balance(BigDecimal.ZERO).user(user));
        others = bankAccountRepository.saveAndFlush(new BankAccount().name("ro-others").balance(BigDecimal.ZERO).user(admin));
        othersSchedule = saved(others, Frequency.MONTHLY, today.plusDays(5));
        label = labelRepository.saveAndFlush(new Label().label("ro-it-label"));
    }

    private RecurringOperation saved(BankAccount account, Frequency frequency, LocalDate start) {
        return recurringOperationRepository.saveAndFlush(
            new RecurringOperation()
                .bankAccount(account)
                .amount(new BigDecimal("-12.50"))
                .description("rent")
                .frequency(frequency)
                .startDate(start)
                .nextRunDate(start)
                .active(true)
        );
    }

    private Map<String, Object> body(Long accountId, Object amount, LocalDate start, LocalDate end) {
        Map<String, Object> body = new HashMap<>();
        body.put("amount", amount);
        body.put("description", "Gym membership");
        body.put("frequency", "MONTHLY");
        body.put("startDate", start.toString());
        if (end != null) {
            body.put("endDate", end.toString());
        }
        if (accountId != null) {
            body.put("bankAccount", Map.of("id", accountId));
        }
        return body;
    }

    private ResultActions postJson(Object body) throws Exception {
        return mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body)));
    }

    private ResultActions putJson(Long id, Object body) throws Exception {
        return mvc.perform(
            put(API + "/{id}", id)
                .contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(body))
        );
    }

    private Map<String, Object> fullBody(RecurringOperation ro) {
        Map<String, Object> body = body(ro.getBankAccount().getId(), ro.getAmount(), ro.getStartDate(), ro.getEndDate());
        body.put("id", ro.getId());
        body.put("description", ro.getDescription());
        body.put("frequency", ro.getFrequency().name());
        body.put("active", ro.getActive());
        return body;
    }

    private RecurringOperation reload(Long id) {
        em.flush();
        em.clear();
        return recurringOperationRepository.findById(id).orElseThrow();
    }

    // ---- create ---------------------------------------------------------------------------------------------

    @Test
    void createSetsNextRunDateToStartDateAndDefaultsActive() throws Exception {
        long before = recurringOperationRepository.count();
        Map<String, Object> body = body(own.getId(), new BigDecimal("-30.00"), today.minusMonths(2), null);
        body.put("nextRunDate", "2000-01-01"); // server-managed: ignored
        body.put("labels", List.of(Map.of("id", label.getId())));

        postJson(body)
            .andExpect(status().isCreated())
            .andExpect(header().exists("Location"))
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.nextRunDate").value(today.minusMonths(2).toString()))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.amount").value(-30.0))
            .andExpect(jsonPath("$.bankAccount.id").value(own.getId().intValue()))
            .andExpect(jsonPath("$.labels[0].label").value("ro-it-label"))
            .andExpect(jsonPath("$.version").doesNotExist());

        assertThat(recurringOperationRepository.count()).isEqualTo(before + 1);
    }

    @Test
    void createRejectsInvalidAmounts() throws Exception {
        postJson(body(own.getId(), 0, today, null))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.nonzeroamount"));
        postJson(body(own.getId(), new BigDecimal("1.234"), today, null))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.nonzeroamount"));
        Map<String, Object> noAmount = body(own.getId(), null, today, null);
        noAmount.remove("amount");
        postJson(noAmount).andExpect(status().isBadRequest());
    }

    @Test
    void createRejectsEndDateBeforeStartDate() throws Exception {
        postJson(body(own.getId(), BigDecimal.TEN, today, today.minusDays(1)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.invaliddaterange"));
        // end date equal to start date is fine
        postJson(body(own.getId(), BigDecimal.TEN, today, today)).andExpect(status().isCreated());
    }

    @Test
    void createRejectsMissingRequiredFields() throws Exception {
        postJson(body(null, BigDecimal.TEN, today, null)).andExpect(status().isBadRequest());
        Map<String, Object> noDescription = body(own.getId(), BigDecimal.TEN, today, null);
        noDescription.remove("description");
        postJson(noDescription).andExpect(status().isBadRequest());
        Map<String, Object> noFrequency = body(own.getId(), BigDecimal.TEN, today, null);
        noFrequency.remove("frequency");
        postJson(noFrequency).andExpect(status().isBadRequest());
        Map<String, Object> noStart = body(own.getId(), BigDecimal.TEN, today, null);
        noStart.remove("startDate");
        postJson(noStart).andExpect(status().isBadRequest());
        Map<String, Object> withId = body(own.getId(), BigDecimal.TEN, today, null);
        withId.put("id", 1);
        postJson(withId).andExpect(status().isBadRequest());
    }

    @Test
    void createOnAnotherUsersAccountIsNotFound() throws Exception {
        long before = recurringOperationRepository.count();
        postJson(body(others.getId(), BigDecimal.TEN, today, null)).andExpect(status().isNotFound());
        assertThat(recurringOperationRepository.count()).isEqualTo(before);
    }

    // ---- read -----------------------------------------------------------------------------------------------

    @Test
    void userListsOnlyOwnSchedules() throws Exception {
        RecurringOperation mine = saved(own, Frequency.WEEKLY, today);
        mvc.perform(get(API + "?sort=id,desc&size=100"))
            .andExpect(status().isOk())
            .andExpect(header().exists("X-Total-Count"))
            .andExpect(jsonPath("$.[*].id").value(hasItem(mine.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(othersSchedule.getId().intValue()))))
            .andExpect(jsonPath("$.[*].frequency").value(hasItem("WEEKLY")))
            .andExpect(jsonPath("$.[*].bankAccount.name").value(hasItem("ro-own")));
    }

    @Test
    void listFilteredByBankAccount() throws Exception {
        RecurringOperation first = saved(own, Frequency.WEEKLY, today);
        RecurringOperation second = saved(ownSecond, Frequency.DAILY, today);
        mvc.perform(get(API + "?bankAccountId=" + ownSecond.getId()))
            .andExpect(status().isOk())
            .andExpect(header().string("X-Total-Count", "1"))
            .andExpect(jsonPath("$.[*].id").value(hasItem(second.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(not(hasItem(first.getId().intValue()))));
        mvc.perform(get(API + "?bankAccountId=" + others.getId())).andExpect(status().isNotFound());
    }

    @Test
    void getOwnScheduleAndOthersIsNotFound() throws Exception {
        RecurringOperation mine = saved(own, Frequency.WEEKLY, today);
        mine.addLabel(label);
        recurringOperationRepository.saveAndFlush(mine);
        mvc.perform(get(API + "/{id}", mine.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(mine.getId().intValue()))
            .andExpect(jsonPath("$.description").value("rent"))
            .andExpect(jsonPath("$.nextRunDate").value(today.toString()))
            .andExpect(jsonPath("$.labels[0].id").value(label.getId().intValue()));
        mvc.perform(get(API + "/{id}", othersSchedule.getId())).andExpect(status().isNotFound());
        mvc.perform(get(API + "/{id}", Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "admin", authorities = { AuthoritiesConstants.ADMIN, AuthoritiesConstants.USER })
    void adminSeesAllSchedules() throws Exception {
        RecurringOperation usersSchedule = saved(own, Frequency.WEEKLY, today);
        mvc.perform(get(API + "?size=1000"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.[*].id").value(hasItem(usersSchedule.getId().intValue())))
            .andExpect(jsonPath("$.[*].id").value(hasItem(othersSchedule.getId().intValue())));
        mvc.perform(get(API + "/{id}", usersSchedule.getId())).andExpect(status().isOk());
        mvc.perform(get(API + "?bankAccountId=" + own.getId())).andExpect(status().isOk());
    }

    @Test
    @WithUnauthenticatedMockUser
    void unauthenticatedIsRejected() throws Exception {
        mvc.perform(get(API)).andExpect(status().isUnauthorized());
    }

    // ---- update ---------------------------------------------------------------------------------------------

    @Test
    void putChangingAmountKeepsNextRunDate() throws Exception {
        RecurringOperation mine = saved(own, Frequency.MONTHLY, today.minusDays(40));
        Map<String, Object> body = fullBody(mine);
        body.put("amount", new BigDecimal("-99.99"));
        body.put("description", "new rent");
        body.put("labels", List.of(Map.of("id", label.getId())));

        putJson(mine.getId(), body)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.amount").value(-99.99))
            .andExpect(jsonPath("$.nextRunDate").value(today.minusDays(40).toString()));

        RecurringOperation updated = recurringOperationRepository.findOneWithEagerRelationships(reload(mine.getId()).getId()).orElseThrow();
        assertThat(updated.getDescription()).isEqualTo("new rent");
        assertThat(updated.getNextRunDate()).isEqualTo(today.minusDays(40));
        assertThat(updated.getLabels()).extracting(Label::getId).containsExactly(label.getId());
    }

    @Test
    void putChangingStartDateRecomputesNextRunDateToFirstUnpostedPeriodFromToday() throws Exception {
        RecurringOperation mine = saved(own, Frequency.DAILY, today.minusDays(10));
        // today's occurrence of the new schedule is already posted
        operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.now(clock))
                .description("rent")
                .amount(new BigDecimal("-12.50"))
                .bankAccount(own)
                .recurringOperation(mine)
                .occurrenceDate(today)
        );
        Map<String, Object> body = fullBody(mine);
        body.put("startDate", today.minusDays(20).toString());

        putJson(mine.getId(), body)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nextRunDate").value(today.plusDays(1).toString()));
    }

    @Test
    void putChangingFrequencyRecomputesNextRunDate() throws Exception {
        LocalDate start = today.minusDays(10);
        RecurringOperation mine = saved(own, Frequency.DAILY, start);
        Map<String, Object> body = fullBody(mine);
        body.put("frequency", "WEEKLY");

        putJson(mine.getId(), body)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.nextRunDate").value(RecurrenceDates.firstOnOrAfter(start, Frequency.WEEKLY, today).toString()));
    }

    @Test
    void deactivateThenReactivateJumpsToNextFuturePeriodWithoutBackfill() throws Exception {
        LocalDate start = today.minusMonths(3);
        RecurringOperation mine = saved(own, Frequency.MONTHLY, start);

        Map<String, Object> body = fullBody(mine);
        body.put("active", false);
        putJson(mine.getId(), body).andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        assertThat(reload(mine.getId()).getNextRunDate()).isEqualTo(start);

        mvc.perform(
            patch(API + "/{id}", mine.getId())
                .contentType("application/merge-patch+json")
                .content(om.writeValueAsString(Map.of("id", mine.getId(), "active", true)))
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.nextRunDate").value(RecurrenceDates.firstOnOrAfter(start, Frequency.MONTHLY, today).toString()));
    }

    @Test
    void patchUpdatesOnlyGivenFieldsAndValidates() throws Exception {
        RecurringOperation mine = saved(own, Frequency.WEEKLY, today);
        mvc.perform(
            patch(API + "/{id}", mine.getId())
                .contentType("application/merge-patch+json")
                .content(om.writeValueAsString(Map.of("id", mine.getId(), "description", "patched")))
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.description").value("patched"))
            .andExpect(jsonPath("$.amount").value(-12.5))
            .andExpect(jsonPath("$.frequency").value("WEEKLY"));

        mvc.perform(
            patch(API + "/{id}", mine.getId())
                .contentType("application/merge-patch+json")
                .content(om.writeValueAsString(Map.of("id", mine.getId(), "endDate", today.minusDays(1).toString())))
        )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.message").value("error.invaliddaterange"));
    }

    @Test
    void putValidationAndIdChecks() throws Exception {
        RecurringOperation mine = saved(own, Frequency.WEEKLY, today);
        Map<String, Object> zero = fullBody(mine);
        zero.put("amount", 0);
        putJson(mine.getId(), zero).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("error.nonzeroamount"));

        putJson(mine.getId() + 1000, fullBody(mine)).andExpect(status().isBadRequest());
        Map<String, Object> noId = fullBody(mine);
        noId.remove("id");
        putJson(mine.getId(), noId).andExpect(status().isBadRequest());

        // moving it to another user's account
        Map<String, Object> moved = fullBody(mine);
        moved.put("bankAccount", Map.of("id", others.getId()));
        putJson(mine.getId(), moved).andExpect(status().isNotFound());
        assertThat(reload(mine.getId()).getBankAccount().getId()).isEqualTo(own.getId());
    }

    @Test
    void othersScheduleCannotBeChangedOrDeleted() throws Exception {
        Map<String, Object> body = fullBody(othersSchedule);
        body.put("bankAccount", Map.of("id", own.getId()));
        putJson(othersSchedule.getId(), body).andExpect(status().isNotFound());
        mvc.perform(
            patch(API + "/{id}", othersSchedule.getId())
                .contentType("application/merge-patch+json")
                .content(om.writeValueAsString(Map.of("id", othersSchedule.getId(), "description", "hacked")))
        ).andExpect(status().isNotFound());
        mvc.perform(delete(API + "/{id}", othersSchedule.getId())).andExpect(status().isNotFound());

        RecurringOperation unchanged = reload(othersSchedule.getId());
        assertThat(unchanged.getDescription()).isEqualTo("rent");
        assertThat(unchanged.getBankAccount().getId()).isEqualTo(others.getId());
    }

    // ---- delete ---------------------------------------------------------------------------------------------

    @Test
    void deleteKeepsAlreadyPostedOperations() throws Exception {
        RecurringOperation mine = saved(own, Frequency.DAILY, today.minusDays(1));
        mine.addLabel(label);
        recurringOperationRepository.saveAndFlush(mine);
        Operation posted = operationRepository.saveAndFlush(
            new Operation()
                .date(Instant.now(clock))
                .description("rent")
                .amount(new BigDecimal("-12.50"))
                .bankAccount(own)
                .recurringOperation(mine)
                .occurrenceDate(today.minusDays(1))
        );

        mvc.perform(delete(API + "/{id}", mine.getId())).andExpect(status().isNoContent());

        em.flush();
        em.clear();
        assertThat(recurringOperationRepository.findById(mine.getId())).isEmpty();
        Operation kept = operationRepository.findById(posted.getId()).orElseThrow();
        assertThat(kept.getRecurringOperation()).isNull();
        assertThat(kept.getOccurrenceDate()).isEqualTo(today.minusDays(1));
    }
}
