package io.github.jhipster.sample.domain;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonIncludeProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;

/**
 * A Operation.
 */
@Entity
@Table(name = "operation")
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
@SuppressWarnings("common-java:DuplicatedBlocks")
public class Operation implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    @Column(name = "id")
    private Long id;

    @NotNull
    @Column(name = "date", nullable = false)
    private Instant date;

    @Column(name = "description")
    private String description;

    @NotNull
    @Column(name = "amount", precision = 21, scale = 2, nullable = false)
    private BigDecimal amount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JsonIgnoreProperties(value = { "user", "operations" }, allowSetters = true)
    private BankAccount bankAccount;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
        name = "rel_operation__label",
        joinColumns = @JoinColumn(name = "operation_id"),
        inverseJoinColumns = @JoinColumn(name = "label_id")
    )
    @Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
    @JsonIgnoreProperties(value = { "operations" }, allowSetters = true)
    private Set<Label> labels = new HashSet<>();

    /**
     * The schedule that generated this operation, if any. Exposed as {"id": ...} only and never written by clients.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JsonIncludeProperties({ "id" })
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private RecurringOperation recurringOperation;

    /**
     * The schedule period this operation was posted for; unique per recurring operation.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Column(name = "period_date")
    private LocalDate periodDate;

    /**
     * Shared UUID pairing the debit and credit of a transfer.
     */
    @Size(max = 36)
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Column(name = "transfer_ref", length = 36)
    private String transferRef;

    /**
     * SHA-256 of accountId|UTC day|amount|normalised description, used for duplicate detection on import.
     */
    @JsonIgnore
    @Size(max = 64)
    @Column(name = "import_hash", length = 64)
    private String importHash;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public Operation id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Instant getDate() {
        return this.date;
    }

    public Operation date(Instant date) {
        this.setDate(date);
        return this;
    }

    public void setDate(Instant date) {
        this.date = date;
    }

    public String getDescription() {
        return this.description;
    }

    public Operation description(String description) {
        this.setDescription(description);
        return this;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public BigDecimal getAmount() {
        return this.amount;
    }

    public Operation amount(BigDecimal amount) {
        this.setAmount(amount);
        return this;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public BankAccount getBankAccount() {
        return this.bankAccount;
    }

    public void setBankAccount(BankAccount bankAccount) {
        this.bankAccount = bankAccount;
    }

    public Operation bankAccount(BankAccount bankAccount) {
        this.setBankAccount(bankAccount);
        return this;
    }

    public Set<Label> getLabels() {
        return this.labels;
    }

    public void setLabels(Set<Label> labels) {
        this.labels = labels;
    }

    public Operation labels(Set<Label> labels) {
        this.setLabels(labels);
        return this;
    }

    public Operation addLabel(Label label) {
        this.labels.add(label);
        return this;
    }

    public Operation removeLabel(Label label) {
        this.labels.remove(label);
        return this;
    }

    public RecurringOperation getRecurringOperation() {
        return this.recurringOperation;
    }

    public void setRecurringOperation(RecurringOperation recurringOperation) {
        this.recurringOperation = recurringOperation;
    }

    public Operation recurringOperation(RecurringOperation recurringOperation) {
        this.setRecurringOperation(recurringOperation);
        return this;
    }

    public LocalDate getPeriodDate() {
        return this.periodDate;
    }

    public Operation periodDate(LocalDate periodDate) {
        this.setPeriodDate(periodDate);
        return this;
    }

    public void setPeriodDate(LocalDate periodDate) {
        this.periodDate = periodDate;
    }

    public String getTransferRef() {
        return this.transferRef;
    }

    public Operation transferRef(String transferRef) {
        this.setTransferRef(transferRef);
        return this;
    }

    public void setTransferRef(String transferRef) {
        this.transferRef = transferRef;
    }

    public String getImportHash() {
        return this.importHash;
    }

    public Operation importHash(String importHash) {
        this.setImportHash(importHash);
        return this;
    }

    public void setImportHash(String importHash) {
        this.importHash = importHash;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Operation)) {
            return false;
        }
        return getId() != null && getId().equals(((Operation) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "Operation{" +
            "id=" + getId() +
            ", date='" + getDate() + "'" +
            ", description='" + getDescription() + "'" +
            ", amount=" + getAmount() +
            ", periodDate='" + getPeriodDate() + "'" +
            ", transferRef='" + getTransferRef() + "'" +
            "}";
    }
}
