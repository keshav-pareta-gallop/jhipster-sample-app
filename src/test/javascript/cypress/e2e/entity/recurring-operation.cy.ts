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
import { createBankAccount, deleteAccountsWithData, uniqueName } from '../../support/banking';

describe('RecurringOperation e2e test', () => {
  const recurringOperationPageUrl = '/recurring-operation';
  const accountName = uniqueName('cy recurring account');
  let username: string;
  let password: string;
  let bankAccount;
  let recurringOperation;

  const today = (): string => {
    const now = new Date();
    return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`;
  };

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  before(() => {
    cy.login(username, password);
    createBankAccount(accountName).then(account => {
      bankAccount = account;
    });
  });

  beforeEach(() => {
    cy.login(username, password);
    cy.intercept('GET', '/api/recurring-operations+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/api/recurring-operations').as('postEntityRequest');
    cy.intercept('PUT', '/api/recurring-operations/*').as('putEntityRequest');
    cy.intercept('DELETE', '/api/recurring-operations/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (recurringOperation) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/api/recurring-operations/${recurringOperation.id}`,
        failOnStatusCode: false,
      }).then(() => {
        recurringOperation = undefined;
      });
    }
  });

  after(() => {
    cy.login(username, password);
    cy.then(() => deleteAccountsWithData([bankAccount?.id]));
  });

  it('RecurringOperations menu should load RecurringOperations page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('recurring-operation');
    cy.wait('@entitiesRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('recurringOperation').should('exist').and('not.contain', 'jhipsterSampleApplicationApp');
    cy.location('pathname').should('eq', recurringOperationPageUrl);
  });

  it('Banking menu should open the RecurringOperations page', () => {
    cy.visit('/');
    cy.get('[data-cy="navbar"] [data-cy="banking"]').click();
    cy.get('[data-cy="bankingRecurringOperations"]').click();
    cy.wait('@entitiesRequest');
    cy.location('pathname').should('eq', recurringOperationPageUrl);
  });

  it('should create a monthly recurring operation through the form', () => {
    const description = uniqueName('cy rent');
    cy.visit(recurringOperationPageUrl);
    cy.wait('@entitiesRequest');
    cy.get(entityCreateButtonSelector).click();
    cy.location('pathname').should('eq', `${recurringOperationPageUrl}/new`);
    cy.getEntityCreateUpdateHeading('RecurringOperation');

    cy.get('[data-cy="bankAccount"]').select(accountName);
    cy.get('[data-cy="amount"]').type('-12.5');
    cy.get('[data-cy="amount"]').should('have.value', '-12.5');
    cy.get('[data-cy="description"]').type(description);
    cy.get('[data-cy="frequency"]').select('MONTHLY');
    cy.get('[data-cy="startDate"]').clear();
    cy.get('[data-cy="startDate"]').type(today());
    cy.get('[data-cy="startDate"]').should('have.value', today());
    cy.get('[data-cy="pastOccurrencesWarning"]').should('not.exist');
    cy.get('[data-cy="active"]').should('be.checked');

    cy.get(entityCreateSaveButtonSelector).should('not.be.disabled');
    cy.get(entityCreateSaveButtonSelector).click();

    cy.wait('@postEntityRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(201);
      recurringOperation = response.body;
      expect(response.body.frequency).to.equal('MONTHLY');
      expect(response.body.startDate).to.equal(today());
      expect(response.body.nextRunDate).to.equal(today());
      expect(response.body.bankAccount.id).to.equal(bankAccount.id);
    });
    cy.wait('@entitiesRequest').its('response.statusCode').should('eq', 200);
    cy.location('pathname').should('eq', recurringOperationPageUrl);
  });

  it('should keep save disabled when the end date is before the start date', () => {
    cy.visit(`${recurringOperationPageUrl}/new`);
    cy.get('[data-cy="bankAccount"]').select(accountName);
    cy.get('[data-cy="amount"]').type('10');
    cy.get('[data-cy="description"]').type('invalid range');
    cy.get('[data-cy="startDate"]').clear();
    cy.get('[data-cy="startDate"]').type('2030-05-10');
    cy.get('[data-cy="endDate"]').clear();
    cy.get('[data-cy="endDate"]').type('2030-05-01');
    cy.get(entityCreateSaveButtonSelector).should('be.disabled');
    cy.get(entityCreateCancelButtonSelector).click();
  });

  describe('with existing value', () => {
    const description = uniqueName('cy subscription');

    beforeEach(() => {
      cy.authenticatedRequest({
        method: 'POST',
        url: '/api/recurring-operations',
        body: {
          bankAccount: { id: bankAccount.id },
          amount: -9.99,
          description,
          frequency: 'WEEKLY',
          startDate: '2099-01-01',
          active: true,
        },
      }).then(({ status, body }) => {
        expect(status).to.equal(201);
        recurringOperation = body;
      });
      cy.visit(recurringOperationPageUrl);
      cy.wait('@entitiesRequest');
      cy.get('[data-cy="recurringOperationAccountFilter"]').select(accountName);
      cy.wait('@entitiesRequest');
      cy.contains(entityTableSelector, description).should('exist');
    });

    it('detail button click should load details RecurringOperation page', () => {
      cy.contains(entityTableSelector, description).find(entityDetailsButtonSelector).click();
      cy.getEntityDetailsHeading('recurringOperation');
      cy.get('[data-cy="description"]').should('have.text', description);
      cy.get(entityDetailsBackButtonSelector).click();
      cy.wait('@entitiesRequest').its('response.statusCode').should('eq', 200);
      cy.location('pathname').should('eq', recurringOperationPageUrl);
    });

    it('edit button click should load edit RecurringOperation page and save', () => {
      cy.contains(entityTableSelector, description).find(entityEditButtonSelector).click();
      cy.getEntityCreateUpdateHeading('RecurringOperation');
      cy.get('[data-cy="nextRunDate"]').should('have.value', '2099-01-01');
      cy.get('[data-cy="amount"]').clear();
      cy.get('[data-cy="amount"]').type('-19.99');
      cy.get(entityCreateSaveButtonSelector).click();
      cy.wait('@putEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
        expect(response?.body.amount).to.equal(-19.99);
      });
      cy.wait('@entitiesRequest').its('response.statusCode').should('eq', 200);
      cy.location('pathname').should('eq', recurringOperationPageUrl);
    });

    it('delete button click should delete instance of RecurringOperation', () => {
      cy.contains(entityTableSelector, description).find(entityDeleteButtonSelector).click();
      cy.getEntityDeleteDialogHeading('recurringOperation').should('exist');
      cy.get(entityConfirmDeleteButtonSelector).click();
      cy.wait('@deleteEntityRequest').its('response.statusCode').should('eq', 204);
      cy.wait('@entitiesRequest').its('response.statusCode').should('eq', 200);
      cy.location('pathname').should('eq', recurringOperationPageUrl);
      cy.contains(description).should('not.exist');
      recurringOperation = undefined;
    });
  });
});
