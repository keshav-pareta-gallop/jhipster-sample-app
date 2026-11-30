package io.github.jhipster.sample.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jhipster.sample.IntegrationTest;
import io.github.jhipster.sample.domain.BankAccount;
import io.github.jhipster.sample.domain.Operation;
import io.github.jhipster.sample.repository.BankAccountRepository;
import io.github.jhipster.sample.repository.OperationRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * Integration tests for {@link OperationPostingService}: balance maintenance and the overdraft rule.
 */
@IntegrationTest
@Transactional
class OperationPostingServiceIT {

    @Autowired
    private OperationPostingService postingService;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private OperationRepository operationRepository;

    @Autowired
    private EntityManager em;

    private BankAccount account(String balance, String overdraftLimit) {
        return bankAccountRepository.saveAndFlush(
            new BankAccount().name("posting-it").balance(new BigDecimal(balance)).overdraftLimit(new BigDecimal(overdraftLimit))
        );
    }

    private static Operation op(BankAccount account, String amount) {
        return new Operation()
            .date(Instant.parse("2026-11-15T10:00:00Z"))
            .description("posting-it")
            .amount(new BigDecimal(amount))
            .bankAccount(account);
    }

    private BigDecimal balanceOf(BankAccount account) {
        em.flush();
        em.clear();
        return bankAccountRepository.findById(account.getId()).orElseThrow().getBalance();
    }

    @Test
    void creditIsPostedAndAdjustsBalance() {
        BankAccount account = account("10.00", "0");
        Operation saved = postingService.post(op(account, "25.50"));
        assertThat(saved.getId()).isNotNull();
        assertThat(balanceOf(account)).isEqualByComparingTo("35.50");
    }

    @Test
    void debitWithinOverdraftLimitMayGoNegative() {
        BankAccount account = account("20.00", "100.00");
        postingService.post(op(account, "-120.00"));
        assertThat(balanceOf(account)).isEqualByComparingTo("-100.00");
    }

    @Test
    void debitBeyondOverdraftLimitIsRejectedAndNothingChanges() {
        BankAccount account = account("20.00", "100.00");
        long operationsBefore = operationRepository.count();

        assertThatThrownBy(() -> postingService.post(op(account, "-140.00"))).isInstanceOfSatisfying(
            InsufficientFundsException.class,
            e -> {
                assertThat(e.getAvailable()).isEqualByComparingTo("120.00");
                assertThat(e.getResultingBalance()).isEqualByComparingTo("-120.00");
                assertThat(e.getOverdraftLimit()).isEqualByComparingTo("100.00");
                assertThat(e.getMessage()).isEqualTo(
                    "Insufficient funds: this operation would take the balance to -120.00, below the overdraft limit of 100.00."
                );
            }
        );

        assertThat(operationRepository.count()).isEqualTo(operationsBefore);
        assertThat(balanceOf(account)).isEqualByComparingTo("20.00");
    }

    @Test
    void creditIsAlwaysAllowedEvenBelowTheLimit() {
        // Seed data can be below the limit; a credit must still be accepted.
        BankAccount account = account("-50.00", "0");
        postingService.post(op(account, "10.00"));
        assertThat(balanceOf(account)).isEqualByComparingTo("-40.00");
    }

    @Test
    void operationWithoutAccountSkipsBalance() {
        Operation saved = postingService.post(op(null, "-1000.00"));
        assertThat(operationRepository.findById(saved.getId())).isPresent();
    }

    @Test
    void updateAppliesOnlyTheDelta() {
        BankAccount account = account("100.00", "0");
        Operation saved = postingService.post(op(account, "-30.00"));
        assertThat(balanceOf(account)).isEqualByComparingTo("70.00");

        Operation existing = operationRepository.findById(saved.getId()).orElseThrow();
        postingService.update(existing, o -> o.setAmount(new BigDecimal("-50.00")));
        assertThat(balanceOf(account)).isEqualByComparingTo("50.00");
    }

    @Test
    void updateBeyondLimitIsRejected() {
        BankAccount account = account("100.00", "0");
        Operation saved = postingService.post(op(account, "-30.00"));
        em.flush();

        Operation existing = operationRepository.findById(saved.getId()).orElseThrow();
        assertThatThrownBy(() -> postingService.update(existing, o -> o.setAmount(new BigDecimal("-130.01")))).isInstanceOf(
            InsufficientFundsException.class
        );
    }

    @Test
    void updateMovingToAnotherAccountRevertsAndPosts() {
        BankAccount first = account("100.00", "0");
        BankAccount second = account("5.00", "0");
        Operation saved = postingService.post(op(first, "-40.00"));
        assertThat(balanceOf(first)).isEqualByComparingTo("60.00");

        Operation existing = operationRepository.findById(saved.getId()).orElseThrow();
        BankAccount target = bankAccountRepository.findById(second.getId()).orElseThrow();
        // second only has 5.00, so moving a 40.00 debit there must be rejected
        assertThatThrownBy(() -> postingService.update(existing, o -> o.setBankAccount(target))).isInstanceOf(
            InsufficientFundsException.class
        );
    }

    @Test
    void updateMovingCreditToAnotherAccount() {
        BankAccount first = account("100.00", "0");
        BankAccount second = account("5.00", "0");
        Operation saved = postingService.post(op(first, "40.00"));
        assertThat(balanceOf(first)).isEqualByComparingTo("140.00");

        Operation existing = operationRepository.findById(saved.getId()).orElseThrow();
        BankAccount target = bankAccountRepository.findById(second.getId()).orElseThrow();
        postingService.update(existing, o -> o.setBankAccount(target));
        assertThat(balanceOf(first)).isEqualByComparingTo("100.00");
        assertThat(balanceOf(second)).isEqualByComparingTo("45.00");
    }

    @Test
    void deleteRevertsTheAmount() {
        BankAccount account = account("100.00", "0");
        Operation saved = postingService.post(op(account, "-30.00"));
        em.flush();
        postingService.delete(operationRepository.findById(saved.getId()).orElseThrow());
        assertThat(balanceOf(account)).isEqualByComparingTo("100.00");
        assertThat(operationRepository.findById(saved.getId())).isEmpty();
    }

    @Test
    void deletingACreditThatWasAlreadySpentIsRejected() {
        BankAccount account = account("0.00", "0");
        Operation credit = postingService.post(op(account, "50.00"));
        postingService.post(op(account, "-50.00"));
        em.flush();

        Operation existing = operationRepository.findById(credit.getId()).orElseThrow();
        assertThatThrownBy(() -> postingService.delete(existing)).isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void lockAccountSeesTheCurrentRowState() {
        BankAccount account = account("10.00", "0");
        // Simulate a stale instance in the persistence context
        em.createQuery("update BankAccount b set b.balance = 99 where b.id = :id").setParameter("id", account.getId()).executeUpdate();
        assertThat(postingService.lockAccount(account.getId()).getBalance()).isEqualByComparingTo("99");
    }

    @Test
    void lockingAnUnknownAccountIsNotFound() {
        assertThatThrownBy(() -> postingService.lockAccount(Long.MAX_VALUE)).isInstanceOf(ResourceNotFoundException.class);
    }
}
