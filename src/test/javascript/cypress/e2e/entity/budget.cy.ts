import {
  entityConfirmDeleteButtonSelector,
  entityCreateButtonSelector,
  entityCreateCancelButtonSelector,
  entityCreateSaveButtonSelector,
  entityDeleteButtonSelector,
  entityDetailsBackButtonSelector,
  entityDetailsButtonSelector,
  entityEditButtonSelector,
  entityTableSelector,
} from '../../support/entity';

const budgetUsageSelector = '[data-cy="budgetUsage"]';
const budgetUsageBarSelector = '[data-cy="budgetUsageBar"]';
const budgetUsageTextSelector = '[data-cy="budgetUsageText"]';

describe('Budget e2e test', () => {
  const budgetPageUrl = '/budget';
  const currentMonth = new Date().toISOString().slice(0, 7);
  let username: string;
  let password: string;

  let label: { id: number; label: string } | undefined;
  let bankAccount: { id: number } | undefined;
  let budget: { id: number } | undefined;
  let operationIds: number[] = [];

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    // exact pathname, so the per-budget usage requests are not counted as list requests
    cy.intercept({ method: 'GET', pathname: '/api/budgets' }).as('entitiesRequest');
    cy.intercept('POST', '/api/budgets').as('postEntityRequest');
    cy.intercept('PUT', '/api/budgets/*').as('putEntityRequest');
    cy.intercept('DELETE', '/api/budgets/*').as('deleteEntityRequest');
    cy.intercept('GET', '/api/budgets/*/usage').as('usageRequest');
  });

  beforeEach(() => {
    cy.authenticatedRequest({
      method: 'POST',
      url: '/api/labels',
      body: { label: `budget-e2e-${Date.now()}` },
    }).then(({ body }) => {
      label = body;
    });
  });

  afterEach(() => {
    if (budget) {
      cy.authenticatedRequest({ method: 'DELETE', url: `/api/budgets/${budget.id}`, failOnStatusCode: false }).then(() => {
        budget = undefined;
      });
    }
    cy.then(() => {
      for (const id of operationIds) {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/operations/${id}`, failOnStatusCode: false });
      }
      operationIds = [];
    });
    cy.then(() => {
      if (bankAccount) {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/bank-accounts/${bankAccount.id}`, failOnStatusCode: false }).then(() => {
          bankAccount = undefined;
        });
      }
    });
    cy.then(() => {
      if (label) {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/labels/${label.id}`, failOnStatusCode: false }).then(() => {
          label = undefined;
        });
      }
    });
  });

  const createBudgetThroughApi = (limitAmount: number): void => {
    cy.authenticatedRequest({
      method: 'POST',
      url: '/api/budgets',
      body: { month: currentMonth, limitAmount, label: { id: label!.id } },
    }).then(({ body }) => {
      budget = body;
    });
  };

  const addOperationThroughApi = (amount: number): void => {
    cy.authenticatedRequest({
      method: 'POST',
      url: '/api/operations',
      body: {
        date: new Date().toISOString(),
        description: 'budget e2e',
        amount,
        bankAccount: { id: bankAccount!.id },
        labels: [{ id: label!.id }],
      },
    }).then(({ body }) => {
      operationIds.push(body.id);
    });
  };

  const budgetRow = (): Cypress.Chainable => cy.contains(entityTableSelector, label!.label);

  /** The bar label without the template's surrounding whitespace. */
  const shouldShowPercent = (expected: string): void => {
    budgetRow()
      .find(budgetUsageBarSelector)
      .invoke('text')
      .should((text: string) => expect(text.replace(/[\s\u00a0]+/g, '')).to.equal(expected));
  };

  it('Budgets menu should load Budgets page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('budget');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('Budget').should('exist');
    cy.location('pathname').should('eq', budgetPageUrl);
  });

  describe('Budget page', () => {
    it('should have translated page title', () => {
      cy.visit(budgetPageUrl);
      cy.getEntityHeading('Budget').should('not.contain', 'jhipsterSampleApplicationApp.budget.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(budgetPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create Budget page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${budgetPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('Budget');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        createBudgetThroughApi(100);
        cy.visit(budgetPageUrl);
        cy.wait('@entitiesRequest');
        budgetRow().should('exist');
      });

      it('detail button click should load details Budget page with its usage', () => {
        budgetRow().find(entityDetailsButtonSelector).click();
        cy.getEntityDetailsHeading('budget');
        cy.get('[data-cy="budgetUsagePanel"]').should('exist');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetPageUrl);
      });

      it('edit button click should load edit Budget page and go back', () => {
        budgetRow().find(entityEditButtonSelector).click();
        cy.getEntityCreateUpdateHeading('Budget');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetPageUrl);
      });

      it('edit button click should load edit Budget page and save', () => {
        budgetRow().find(entityEditButtonSelector).click();
        cy.getEntityCreateUpdateHeading('Budget');
        cy.get(`[data-cy="label"]`).find('option:selected').should('have.text', label!.label);
        cy.get(`[data-cy="month"]`).should('have.value', currentMonth);
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@putEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetPageUrl);
      });

      it('delete button click should delete instance of Budget', () => {
        budgetRow().find(entityDeleteButtonSelector).click();
        cy.getEntityDeleteDialogHeading('budget').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetPageUrl);
        cy.contains(entityTableSelector, label!.label).should('not.exist');

        budget = undefined;
      });
    });
  });

  describe('new Budget page', () => {
    beforeEach(() => {
      cy.visit(budgetPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('Budget');
    });

    it('should show validation messages and keep Save disabled', () => {
      cy.get(entityCreateSaveButtonSelector).should('be.disabled');

      cy.get(`[data-cy="month"]`).focus();
      cy.get(`[data-cy="month"]`).blur();
      cy.get(`[data-cy="month"]`).parent().find('small.text-danger').should('contain', 'This field is required.');

      cy.get(`[data-cy="limitAmount"]`).focus();
      cy.get(`[data-cy="limitAmount"]`).blur();
      cy.get(`[data-cy="limitAmount"]`).parent().find('small.text-danger').should('contain', 'This field is required.');

      cy.get(`[data-cy="limitAmount"]`).type('0');
      cy.get(`[data-cy="limitAmount"]`).blur();
      cy.get(`[data-cy="limitAmount"]`).parent().find('small.text-danger').should('contain', 'Limit must be greater than 0.');

      cy.get(`[data-cy="label"]`).select(label!.label);
      cy.get(`[data-cy="month"]`).type(currentMonth);
      cy.get(entityCreateSaveButtonSelector).should('be.disabled');

      cy.get(`[data-cy="limitAmount"]`).clear();
      cy.get(`[data-cy="limitAmount"]`).type('10');
      cy.get(`[data-cy="limitAmount"]`).parent().find('small.text-danger').should('not.exist');
      cy.get(entityCreateSaveButtonSelector).should('not.be.disabled');
    });
  });

  describe('budget usage', () => {
    beforeEach(() => {
      cy.authenticatedRequest({ method: 'GET', url: '/api/account' }).then(({ body: account }) => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/api/bank-accounts',
          body: { name: 'budget e2e account', balance: 1000, user: { id: account.id, login: account.login } },
        }).then(({ body }) => {
          bankAccount = body;
        });
      });
    });

    it('should create a budget and see its usage update after adding operations', () => {
      // create the budget through the UI
      cy.visit(budgetPageUrl);
      cy.wait('@entitiesRequest');
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('Budget');
      cy.get(`[data-cy="label"]`).select(label!.label);
      cy.get(`[data-cy="month"]`).type(currentMonth);
      cy.get(`[data-cy="month"]`).should('have.value', currentMonth);
      cy.get(`[data-cy="limitAmount"]`).type('100');
      cy.get(entityCreateSaveButtonSelector).click();
      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        expect(response?.body.user.login).to.equal(username);
        budget = response?.body;
      });
      cy.wait('@entitiesRequest');
      cy.location('pathname').should('eq', budgetPageUrl);

      // nothing spent yet
      budgetRow().find(budgetUsageSelector).should('have.attr', 'aria-valuenow', '0');
      shouldShowPercent('0%');
      budgetRow().find(budgetUsageBarSelector).should('have.class', 'bg-success');
      budgetRow().find(budgetUsageTextSelector).should('contain', '0.00 / 100.00').and('contain', '100.00 left');

      // 85 spent: amber
      addOperationThroughApi(85);
      cy.reload();
      cy.wait('@usageRequest');
      budgetRow().find(budgetUsageSelector).should('have.attr', 'aria-valuenow', '85');
      shouldShowPercent('85%');
      budgetRow().find(budgetUsageBarSelector).should('have.class', 'bg-warning');
      budgetRow().find(budgetUsageTextSelector).should('contain', '85.00 / 100.00').and('contain', '15.00 left');
      cy.screenshot('budget-usage-85-percent');

      // 115 spent: red, bar capped at full width
      addOperationThroughApi(30);
      cy.reload();
      cy.wait('@usageRequest');
      budgetRow().find(budgetUsageSelector).should('have.attr', 'aria-valuenow', '115');
      budgetRow()
        .find(budgetUsageBarSelector)
        .should('have.class', 'bg-danger')
        .and($bar => expect($bar[0].style.width).to.equal('100%'));
      shouldShowPercent('115%');
      budgetRow().find('[data-cy="budgetOverBy"]').should('contain', 'over by').and('contain', '15.00');
      cy.screenshot('budget-usage-over-limit');
    });
  });
});
