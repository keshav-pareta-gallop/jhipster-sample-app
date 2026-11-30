import { createBankAccount, createOperation, deleteAccountsWithData, previousMonth, uniqueName } from '../../support/banking';

describe('Statement e2e test', () => {
  const accountName = uniqueName('cy statement account');
  const labelName = uniqueName('cy-salary');
  const { month, day } = previousMonth();
  let username: string;
  let password: string;
  let account;
  let label;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  before(() => {
    cy.login(username, password);
    createBankAccount(accountName).then(created => {
      account = created;
    });
    cy.authenticatedRequest({ method: 'POST', url: '/api/labels', body: { label: labelName } }).then(({ status, body }) => {
      expect(status).to.equal(201);
      label = body;
    });
    cy.then(() =>
      createOperation({
        date: `${day(10)}T12:00:00Z`,
        description: 'cy salary',
        amount: 200,
        bankAccount: { id: account.id },
        labels: [{ id: label.id }],
      }),
    );
    cy.then(() =>
      createOperation({ date: `${day(12)}T12:00:00Z`, description: 'cy groceries', amount: -30, bankAccount: { id: account.id } }),
    );
  });

  beforeEach(() => {
    cy.login(username, password);
    cy.intercept('GET', '/api/bank-accounts/*/statement?*').as('statementRequest');
    cy.intercept('GET', '/api/bank-accounts/*/statement.csv*').as('csvRequest');
  });

  after(() => {
    cy.login(username, password);
    cy.then(() => deleteAccountsWithData([account?.id]));
    cy.then(() => {
      if (label) {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/labels/${label.id}`, failOnStatusCode: false });
      }
    });
  });

  it('should show opening/closing balances, the per-label breakdown and the operations of the month', () => {
    cy.visit(`/statement?account=${account.id}&month=${month}`);
    cy.wait('@statementRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
      expect(response?.body.openingBalance).to.equal(0);
      expect(response?.body.closingBalance).to.equal(170);
    });

    cy.get('[data-cy="statementAccount"]').find('option:selected').should('have.text', accountName);
    cy.get('[data-cy="statementMonth"]').should('have.value', month);
    cy.get('[data-cy="statementOpening"]').should('contain', '0.00');
    cy.get('[data-cy="statementCredits"]').should('contain', '200.00');
    cy.get('[data-cy="statementDebits"]').should('contain', '-30.00');
    cy.get('[data-cy="statementClosing"]').should('contain', '170.00');

    cy.get('[data-cy="labelBreakdown"] [data-cy="labelBreakdownRow"]').should('have.length', 2);
    cy.contains('[data-cy="labelBreakdownRow"]', labelName).should('contain', '+200.00');
    cy.get('[data-cy="statementOperation"]').should('have.length', 2);
  });

  it('should move to the next month and keep it in the URL', () => {
    cy.visit(`/statement?account=${account.id}&month=${month}`);
    cy.wait('@statementRequest');
    cy.get('[data-cy="statementNext"]').click();
    cy.wait('@statementRequest').its('response.statusCode').should('eq', 200);
    cy.location('search').should('contain', `account=${account.id}`).and('not.contain', `month=${month}`);
    // Nothing was posted after the statement month, so the next month opens where the previous one closed.
    cy.get('[data-cy="statementOpening"]').should('contain', '170.00');
    cy.get('[data-cy="statementOperation"]').should('not.exist');
  });

  it('should export the statement as CSV', () => {
    cy.visit(`/statement?account=${account.id}&month=${month}`);
    cy.wait('@statementRequest');
    cy.get('[data-cy="exportCsv"]').should('not.be.disabled').click();
    cy.wait('@csvRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
      expect(response?.headers['content-type']).to.contain('text/csv');
      expect(response?.headers['content-disposition']).to.contain(`statement-${account.id}-${month}.csv`);
    });
    cy.authenticatedRequest({ url: `/api/bank-accounts/${account.id}/statement.csv?month=${month}` }).then(({ body }) => {
      const lines = (body as string).trim().split(/\r?\n/);
      expect(lines[0]).to.equal('date;description;amount;labels');
      expect(lines).to.include(`${day(10)};cy salary;200.00;${labelName}`);
      expect(lines).to.include(`${day(12)};cy groceries;-30.00;`);
    });
  });
});
