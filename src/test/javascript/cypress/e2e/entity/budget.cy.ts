import { entityCreateButtonSelector, entityCreateSaveButtonSelector, entityTableSelector } from '../../support/entity';

const currentUtcMonth = (): string => new Date().toISOString().slice(0, 7);

describe('Budget e2e test', () => {
  const budgetPageUrl = '/budget';
  let username: string;
  let password: string;

  let label: { id: number; label: string } | undefined;
  let bankAccount: { id: number } | undefined;
  let budgets: number[] = [];
  let operations: number[] = [];

  const rowFor = (labelText: string): Cypress.Chainable => cy.contains(entityTableSelector, labelText);

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/api/budgets+(?*|)').as('entitiesRequest');
    cy.intercept('GET', '/api/budgets/*/usage').as('usageRequest');
    cy.intercept('POST', '/api/budgets').as('postEntityRequest');

    // Fresh label and bank account (owned by the current user) for every test.
    const labelText = `e2e-budget-${Date.now()}`;
    cy.authenticatedRequest({ method: 'POST', url: '/api/labels', body: { label: labelText } }).then(({ body }) => {
      label = body;
    });
    cy.authenticatedRequest({ method: 'GET', url: '/api/account' }).then(({ body: account }) => {
      cy.authenticatedRequest({
        method: 'POST',
        url: '/api/bank-accounts',
        body: { name: `e2e-account-${Date.now()}`, balance: 1000, user: { id: account.id, login: account.login } },
      }).then(({ body }) => {
        bankAccount = body;
      });
    });
  });

  afterEach(() => {
    // FK-safe order: operations, budgets, bank account, label.
    operations.forEach(id => {
      cy.authenticatedRequest({ method: 'DELETE', url: `/api/operations/${id}`, failOnStatusCode: false });
    });
    budgets.forEach(id => {
      cy.authenticatedRequest({ method: 'DELETE', url: `/api/budgets/${id}`, failOnStatusCode: false }).then(({ status }) => {
        expect(status).to.be.oneOf([204, 404]);
      });
    });
    cy.then(() => {
      operations = [];
      budgets = [];
      if (bankAccount) {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/bank-accounts/${bankAccount.id}`, failOnStatusCode: false });
      }
    });
    cy.then(() => {
      bankAccount = undefined;
      if (label) {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/labels/${label.id}`, failOnStatusCode: false });
      }
    });
    cy.then(() => {
      label = undefined;
    });
  });

  const addOperation = (amount: number): void => {
    cy.authenticatedRequest({
      method: 'POST',
      url: '/api/operations',
      body: {
        date: new Date().toISOString(),
        description: 'e2e budget usage',
        amount,
        bankAccount: { id: bankAccount!.id },
        labels: [{ id: label!.id, label: label!.label }],
      },
    }).then(({ status, body }) => {
      expect(status).to.equal(201);
      operations.push(body.id);
    });
  };

  it('should create a budget through the UI', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('budget');
    cy.location('pathname').should('eq', budgetPageUrl);
    cy.wait('@entitiesRequest');

    cy.get(entityCreateButtonSelector).click();
    cy.location('pathname').should('eq', `${budgetPageUrl}/new`);
    cy.getEntityCreateUpdateHeading('Budget');

    cy.then(() => {
      cy.get('[data-cy="label"]').select(label!.label);
    });
    cy.get('[data-cy="month"]').should('have.value', currentUtcMonth());
    cy.get('[data-cy="month"]').clear();
    cy.get('[data-cy="month"]').type(currentUtcMonth());
    cy.get('[data-cy="month"]').should('have.value', currentUtcMonth());

    // Limit 0 is rejected with an inline message and Save stays disabled.
    cy.get('[data-cy="limitAmount"]').type('0');
    cy.get('[data-cy="limitAmount"]').blur();
    cy.get('[data-cy="limitAmountMinError"]').should('be.visible').and('contain.text', 'Limit must be greater than 0');
    cy.get(entityCreateSaveButtonSelector).should('be.disabled');

    cy.get('[data-cy="limitAmount"]').clear();
    cy.get('[data-cy="limitAmount"]').type('100');
    cy.get('[data-cy="limitAmountMinError"]').should('not.exist');
    cy.get(entityCreateSaveButtonSelector).should('not.be.disabled').click();

    cy.wait('@postEntityRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(201);
      expect(response?.body.user.login).to.equal(username);
      budgets.push(response?.body.id);
    });
    cy.location('pathname').should('eq', budgetPageUrl);

    cy.then(() => {
      rowFor(label!.label).within(() => {
        cy.contains(currentUtcMonth());
        cy.contains('100.00');
        cy.get('[data-cy="budgetSpent"]').should('contain.text', '0.00');
        cy.get('[data-cy="budgetProgress"]').should('have.class', 'bg-success');
      });
    });
  });

  it('should update the usage after adding an operation', () => {
    cy.then(() => {
      cy.authenticatedRequest({
        method: 'POST',
        url: '/api/budgets',
        body: { label: { id: label!.id }, month: currentUtcMonth(), limitAmount: 100 },
      }).then(({ status, body }) => {
        expect(status).to.equal(201);
        budgets.push(body.id);
      });
    });

    cy.visit(budgetPageUrl);
    cy.wait('@entitiesRequest');
    cy.then(() => {
      rowFor(label!.label).within(() => {
        cy.get('[data-cy="budgetSpent"]').should('contain.text', '0.00');
        cy.get('[data-cy="budgetRemaining"]').should('contain.text', '100.00');
        cy.get('[data-cy="budgetProgress"]').should('have.class', 'bg-success');
        cy.get('[data-cy="budgetPercent"]').should('have.text', '0%');
      });
    });

    // 85 of 100 spent: amber.
    addOperation(85);
    cy.visit(budgetPageUrl);
    cy.wait('@entitiesRequest');
    cy.then(() => {
      rowFor(label!.label).within(() => {
        cy.get('[data-cy="budgetSpent"]').should('contain.text', '85.00');
        cy.get('[data-cy="budgetRemaining"]').should('contain.text', '15.00').and('not.have.class', 'text-danger');
        cy.get('[data-cy="budgetProgress"]').should('have.class', 'bg-warning').and('have.attr', 'style').and('contain', 'width: 85%');
        cy.get('[data-cy="budgetPercent"]').should('have.text', '85%');
      });
    });

    // 30 more (115 of 100): red, bar capped at 100% while the text shows the real value.
    addOperation(30);
    cy.get('[data-cy="entityTable"]').should('exist');
    cy.contains('button', 'Refresh list').click();
    cy.wait('@entitiesRequest');
    cy.then(() => {
      rowFor(label!.label).within(() => {
        cy.get('[data-cy="budgetSpent"]').should('contain.text', '115.00');
        cy.get('[data-cy="budgetRemaining"]').should('contain.text', '-15.00').and('have.class', 'text-danger');
        cy.get('[data-cy="budgetProgress"]').should('have.class', 'bg-danger').and('have.attr', 'style').and('contain', 'width: 100%');
        cy.get('[data-cy="budgetPercent"]').should('have.text', '115%').and('have.class', 'text-danger');
      });
    });
    cy.screenshot('budget-usage-over-limit');
  });
});
