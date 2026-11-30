package io.github.jhipster.sample.domain;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;
import jakarta.validation.constraints.*;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import org.hibernate.annotations.Cache;
import org.hibernate.annotations.CacheConcurrencyStrategy;

/**
 * A monthly spending Budget for one Label, owned by one User.
 */
@Entity
@Table(name = "budget")
@Cache(usage = CacheConcurrencyStrategy.READ_WRITE)
@SuppressWarnings("common-java:DuplicatedBlocks")
public class Budget implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public static final String MONTH_PATTERN = "^\\d{4}-(0[1-9]|1[0-2])$";

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    @Column(name = "id")
    private Long id;

    // "month" is a reserved word in H2, hence the column name
    @NotNull
    @Size(max = 7)
    @Pattern(regexp = MONTH_PATTERN)
    @Column(name = "budget_month", length = 7, nullable = false)
    private String month;

    @NotNull
    @DecimalMin(value = "0", inclusive = false)
    @Column(name = "limit_amount", precision = 21, scale = 2, nullable = false)
    private BigDecimal limitAmount;

    @ManyToOne(optional = false)
    @NotNull
    @JsonIgnoreProperties(value = { "operations" }, allowSetters = true)
    private Label label;

    // assigned by the server, so not @NotNull here; the column is NOT NULL
    @ManyToOne(fetch = FetchType.LAZY)
    private User user;

    // jhipster-needle-entity-add-field - JHipster will add fields here

    public Long getId() {
        return this.id;
    }

    public Budget id(Long id) {
        this.setId(id);
        return this;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getMonth() {
        return this.month;
    }

    public Budget month(String month) {
        this.setMonth(month);
        return this;
    }

    public void setMonth(String month) {
        this.month = month;
    }

    public BigDecimal getLimitAmount() {
        return this.limitAmount;
    }

    public Budget limitAmount(BigDecimal limitAmount) {
        this.setLimitAmount(limitAmount);
        return this;
    }

    public void setLimitAmount(BigDecimal limitAmount) {
        this.limitAmount = limitAmount;
    }

    public Label getLabel() {
        return this.label;
    }

    public void setLabel(Label label) {
        this.label = label;
    }

    public Budget label(Label label) {
        this.setLabel(label);
        return this;
    }

    public User getUser() {
        return this.user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Budget user(User user) {
        this.setUser(user);
        return this;
    }

    // jhipster-needle-entity-add-getters-setters - JHipster will add getters and setters here

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Budget)) {
            return false;
        }
        return getId() != null && getId().equals(((Budget) o).getId());
    }

    @Override
    public int hashCode() {
        // see https://vladmihalcea.com/how-to-implement-equals-and-hashcode-using-the-jpa-entity-identifier/
        return getClass().hashCode();
    }

    // prettier-ignore
    @Override
    public String toString() {
        return "Budget{" +
            "id=" + getId() +
            ", month='" + getMonth() + "'" +
            ", limitAmount=" + getLimitAmount() +
            "}";
    }
}
