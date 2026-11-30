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
import { BankAccountRef } from '../../support/banking';

describe('RecurringOperation e2e test', () => {
  const recurringOperationPageUrl = '/recurring-operation';
  let username: string;
  let password: string;
  let account: BankAccountRef;
  const accountName = `E2E recurring ${Date.now()}`;

  let recurringOperation;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  before(() => {
    cy.login(username, password);
    cy.createBankAccount(accountName, 500).then(created => (account = created));
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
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
      }).then(() => {
        recurringOperation = undefined;
      });
    }
  });

  after(() => {
    cy.login(username, password);
    if (account) {
      cy.deleteBankAccountCascade(account.id);
    }
  });

  it('RecurringOperations menu should load RecurringOperations page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('recurring-operation');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('RecurringOperation').should('exist');
    cy.location('pathname').should('eq', recurringOperationPageUrl);
  });

  describe('RecurringOperation page', () => {
    it('should have translated page title', () => {
      cy.visit(recurringOperationPageUrl);
      cy.getEntityHeading('RecurringOperation').should('not.contain', 'jhipsterSampleApplicationApp.recurringOperation.home.title');
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/api/recurring-operations',
          body: {
            bankAccount: { id: account.id },
            amount: -12.5,
            description: 'E2E gym membership',
            frequency: 'MONTHLY',
            startDate: '2099-01-15',
            active: true,
          },
        }).then(({ body }) => {
          recurringOperation = body;
        });

        cy.visit(recurringOperationPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should list it with a red amount and its frequency', () => {
        cy.contains(entityTableSelector, 'E2E gym membership').within(() => {
          cy.get('[data-cy="amount"]').should('have.class', 'text-danger');
          cy.get('[data-cy="frequency"]').should('exist');
        });
      });

      it('detail button click should load details RecurringOperation page', () => {
        cy.contains(entityTableSelector, 'E2E gym membership').find(entityDetailsButtonSelector).click();
        cy.getEntityDetailsHeading('recurringOperation');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', recurringOperationPageUrl);
      });

      it('edit button click should load edit RecurringOperation page and save', () => {
        cy.contains(entityTableSelector, 'E2E gym membership').find(entityEditButtonSelector).click();
        cy.getEntityCreateUpdateHeading('RecurringOperation');
        cy.get(`[data-cy="description"]`).clear();
        cy.get(`[data-cy="description"]`).type('E2E gym membership (edited)');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@putEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
          expect(response?.body.description).to.equal('E2E gym membership (edited)');
        });
        cy.wait('@entitiesRequest');
        cy.location('pathname').should('eq', recurringOperationPageUrl);
        cy.contains(entityTableSelector, 'E2E gym membership (edited)').should('exist');
      });

      it('delete button click should delete instance of RecurringOperation', () => {
        cy.contains(entityTableSelector, 'E2E gym membership').find(entityDeleteButtonSelector).click();
        cy.getEntityDeleteDialogHeading('recurringOperation').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', recurringOperationPageUrl);
        cy.contains('E2E gym membership').should('not.exist');

        recurringOperation = undefined;
      });
    });
  });

  describe('new RecurringOperation page', () => {
    beforeEach(() => {
      cy.visit(recurringOperationPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('RecurringOperation');
    });

    it('should go back on cancel', () => {
      cy.location('pathname').should('eq', `${recurringOperationPageUrl}/new`);
      cy.get(entityCreateCancelButtonSelector).click();
      cy.wait('@entitiesRequest');
      cy.location('pathname').should('eq', recurringOperationPageUrl);
    });

    it('should create an instance of RecurringOperation that appears in the list', () => {
      cy.get(`[data-cy="bankAccount"]`).select(accountName);
      cy.get(`[data-cy="description"]`).type('E2E streaming subscription');
      cy.get(`[data-cy="amount"]`).type('-9.99');
      cy.get(`[data-cy="frequency"]`).select('MONTHLY');
      cy.get(`[data-cy="startDate"]`).clear();
      cy.get(`[data-cy="startDate"]`).type('2099-02-01');
      cy.get(`[data-cy="startDate"]`).blur();
      cy.get(`[data-cy="startDate"]`).should('have.value', '2099-02-01');
      cy.get(`[data-cy="pastStartWarning"]`).should('not.exist');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        expect(response?.body.nextRunDate).to.equal('2099-02-01');
        recurringOperation = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', recurringOperationPageUrl);
      cy.contains(entityTableSelector, 'E2E streaming subscription').should('exist');
    });

    it('should warn that missed periods will be posted for a past start date', () => {
      cy.get(`[data-cy="startDate"]`).clear();
      cy.get(`[data-cy="startDate"]`).type('2020-01-01');
      cy.get(`[data-cy="startDate"]`).blur();
      cy.get(`[data-cy="pastStartWarning"]`).should('be.visible');
    });
  });
});
