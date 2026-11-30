import { BankAccountRef } from '../../support/banking';

describe('Operation import e2e test', () => {
  let username: string;
  let password: string;
  let account: BankAccountRef;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
    cy.createBankAccount(`E2E import ${Date.now()}`, 100).then(created => (account = created));
    cy.intercept('GET', '/api/bank-accounts+(?*|)').as('accountsRequest');
    cy.intercept('POST', '/api/bank-accounts/*/operations/import/preview').as('previewRequest');
    cy.intercept('POST', '/api/bank-accounts/*/operations/import/confirm').as('confirmRequest');
  });

  afterEach(() => {
    cy.deleteBankAccountCascade(account.id);
  });

  const preview = (): void => {
    cy.visit(`/operation-import?accountId=${account.id}`);
    cy.wait('@accountsRequest');
    cy.get('[data-cy="importAccount"]').should('have.value', String(account.id));
    cy.get('[data-cy="importPreview"]').should('be.disabled');
    cy.get('[data-cy="importFile"]').selectFile('src/test/javascript/cypress/fixtures/operations-import.csv');
    cy.get('[data-cy="importPreview"]').click();
    cy.wait('@previewRequest').its('response.statusCode').should('eq', 200);
  };

  it('should preview the file with statuses and counts, then import the valid rows', () => {
    preview();

    cy.get('[data-cy="importRow"]').should('have.length', 5);
    cy.get('[data-cy="importValidCount"]').should('have.text', '2');
    cy.get('[data-cy="importDuplicateCount"]').should('have.text', '1');
    cy.get('[data-cy="importErrorCount"]').should('have.text', '2');
    cy.get('[data-cy="importRow"][data-status="VALID"] [data-cy="importRowStatus"]').should('have.class', 'bg-success');
    cy.get('[data-cy="importRow"][data-status="DUPLICATE"] [data-cy="importRowStatus"]').should('have.class', 'bg-warning');
    cy.get('[data-cy="importRow"][data-status="ERROR"] [data-cy="importRowStatus"]').should('have.class', 'bg-danger');
    cy.get('[data-cy="importRow"][data-status="ERROR"] [data-cy="importRowIssues"]').first().should('contain', 'date');
    // preview never writes
    cy.accountOperations(account.id).should('have.length', 0);

    cy.get('[data-cy="importFilterErrors"]').click();
    cy.get('[data-cy="importRow"]').should('have.length', 2);
    cy.get('[data-cy="importFilterAll"]').click();

    cy.get('[data-cy="importConfirm"]').should('be.enabled').and('contain', '2');
    cy.get('[data-cy="importIncludeDuplicates"]').check();
    cy.get('[data-cy="importConfirm"]').should('contain', '3');
    cy.get('[data-cy="importIncludeDuplicates"]').uncheck();
    cy.screenshot('operation-import-preview');

    cy.get('[data-cy="importConfirm"]').click();
    cy.wait('@confirmRequest').then(({ request, response }) => {
      expect(request.body.includeDuplicates).to.equal(false);
      expect(response?.statusCode).to.equal(201);
    });
    cy.get('[data-cy="importDone"]').should('be.visible');
    cy.get('[data-cy="importImportedCount"]').should('have.text', '2');
    cy.accountOperations(account.id).should('have.length', 2);
    cy.authenticatedRequest({ url: `/api/bank-accounts/${account.id}` })
      .its('body.balance')
      .should('eq', 108.5);
  });

  it('should flag rows already in the account as duplicates on a second import', () => {
    preview();
    cy.get('[data-cy="importConfirm"]').click();
    cy.wait('@confirmRequest');
    cy.get('[data-cy="importAgain"]').click();

    cy.get('[data-cy="importFile"]').selectFile('src/test/javascript/cypress/fixtures/operations-import.csv');
    cy.get('[data-cy="importPreview"]').click();
    cy.wait('@previewRequest');

    cy.get('[data-cy="importValidCount"]').should('have.text', '0');
    cy.get('[data-cy="importDuplicateCount"]').should('have.text', '3');
    cy.get('[data-cy="importConfirm"]').should('be.disabled');
  });
});
