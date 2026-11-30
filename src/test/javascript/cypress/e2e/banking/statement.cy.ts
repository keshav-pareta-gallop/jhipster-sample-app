import { BankAccountRef } from '../../support/banking';

describe('Statement e2e test', () => {
  let username: string;
  let password: string;
  let account: BankAccountRef;
  const labelIds: number[] = [];
  const suffix = Date.now();

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  before(() => {
    cy.login(username, password);
    cy.authenticatedRequest({ method: 'POST', url: '/api/labels', body: { label: `e2e-food-${suffix}` } }).then(({ body }) =>
      labelIds.push(body.id),
    );
    cy.authenticatedRequest({ method: 'POST', url: '/api/labels', body: { label: `e2e-home-${suffix}` } }).then(({ body }) =>
      labelIds.push(body.id),
    );
    cy.createBankAccount(`E2E statement ${suffix}`, 1000).then(created => {
      account = created;
      // October 2026: +500 (food), -200 (food + home), -50 (no label); then -100 in November
      cy.createOperation(account.id, '2026-10-05T10:00:00Z', 500, 'E2E salary', [labelIds[0]]);
      cy.createOperation(account.id, '2026-10-10T10:00:00Z', -200, 'E2E groceries', labelIds);
      cy.createOperation(account.id, '2026-10-20T10:00:00Z', -50, 'E2E cash');
      cy.createOperation(account.id, '2026-11-02T10:00:00Z', -100, 'E2E later');
    });
  });

  beforeEach(() => {
    cy.login(username, password);
    cy.intercept('GET', '/api/bank-accounts/*/statement?*').as('statementRequest');
  });

  after(() => {
    cy.login(username, password);
    cy.deleteBankAccountCascade(account.id);
    labelIds.forEach(id => {
      cy.authenticatedRequest({ method: 'DELETE', url: `/api/labels/${id}` });
    });
  });

  it('should show the summary cards, the running balance and the label breakdown', () => {
    cy.visit(`/bank-account/${account.id}/statement?month=2026-10`);
    cy.wait('@statementRequest').its('response.statusCode').should('eq', 200);

    cy.get('[data-cy="statementMonth"]').should('have.value', '2026-10');
    // closing = 1150 - (-100 after the month) = 1250; opening = 1250 - 250 = 1000
    cy.get('[data-cy="statementOpening"]').should('have.text', '1,000.00');
    cy.get('[data-cy="statementCredits"]').should('contain', '500.00');
    cy.get('[data-cy="statementDebits"]').should('contain', '-250.00');
    cy.get('[data-cy="statementClosing"]').should('have.text', '1,250.00');

    cy.get('[data-cy="statementOperation"]').should('have.length', 3);
    cy.get('[data-cy="statementRunningBalance"]').last().should('contain', '1,250.00');

    cy.get('[data-cy="statementLabelTotal"]').should('have.length', 3);
    cy.contains('[data-cy="statementLabelTotal"]', `e2e-food-${suffix}`)
      .find('td')
      .then(cells => {
        // Label, Count, Credits, Debits (shown as a positive magnitude), Net
        expect(cells.eq(1).text().trim()).to.equal('2');
        expect(cells.eq(2).text().trim()).to.equal('500.00');
        expect(cells.eq(3).text().trim()).to.equal('200.00');
        expect(cells.eq(4).text().trim()).to.equal('300.00');
      });
    cy.contains('[data-cy="statementLabelTotal"]', `e2e-home-${suffix}`).find('[data-cy="statementDebitShare"]').should('exist');
    cy.get('[data-cy="statementLabelTotal"]').last().should('contain', 'Unlabelled').and('contain', '-50.00');
    cy.screenshot('statement-october');
  });

  it('should keep the month in the URL when navigating with the arrows', () => {
    cy.visit(`/bank-account/${account.id}/statement?month=2026-10`);
    cy.wait('@statementRequest');

    cy.get('[data-cy="statementPreviousMonth"]').click();
    cy.location('search').should('eq', '?month=2026-09');
    cy.wait('@statementRequest');
    cy.get('[data-cy="statementMonth"]').should('have.value', '2026-09');
    cy.get('[data-cy="statementEmpty"]').should('exist');
    cy.get('[data-cy="statementClosing"]').should('have.text', '1,000.00');

    cy.get('[data-cy="statementNextMonth"]').click();
    cy.get('[data-cy="statementNextMonth"]').click();
    cy.location('search').should('eq', '?month=2026-11');
    cy.get('[data-cy="statementOperation"]').should('have.length', 1);
    cy.get('[data-cy="statementClosing"]').should('have.text', '1,150.00');
  });

  it('should export the statement as CSV', () => {
    cy.visit(`/bank-account/${account.id}/statement?month=2026-10`);
    cy.wait('@statementRequest');
    cy.intercept('GET', '/api/bank-accounts/*/statement/export?*').as('exportRequest');

    cy.get('[data-cy="statementExport"]').click();

    cy.wait('@exportRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
      expect(response?.headers['content-type']).to.contain('text/csv');
    });
  });
});
