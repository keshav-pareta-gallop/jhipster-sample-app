import { createBankAccount, createOperation, deleteAccountsWithData, previousMonth, uniqueName } from '../../support/banking';

describe('CSV import e2e test', () => {
  const accountName = uniqueName('cy import account');
  const { day } = previousMonth();
  let username: string;
  let password: string;
  let account;

  const chooseFile = (csv: string): void => {
    cy.get('[data-cy="importFile"]').selectFile({ contents: Cypress.Buffer.from(csv), fileName: 'ops.csv', mimeType: 'text/csv' });
    cy.get('[data-cy="importPreview"]').should('not.be.disabled').click();
  };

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
    cy.then(() =>
      createOperation({ date: `${day(1)}T12:00:00Z`, description: 'cy funding', amount: 100, bankAccount: { id: account.id } }),
    );
  });

  beforeEach(() => {
    cy.login(username, password);
    cy.intercept('POST', '/api/bank-accounts/*/operations/import/preview*').as('previewRequest');
    cy.intercept('POST', '/api/bank-accounts/*/operations/import/confirm').as('confirmRequest');
    cy.visit(`/import?account=${account.id}`);
    cy.get('[data-cy="importAccount"]').find('option:selected').should('have.text', accountName);
  });

  after(() => {
    cy.login(username, password);
    cy.then(() => deleteAccountsWithData([account?.id]));
  });

  it('should be reachable from the Banking menu', () => {
    cy.get('[data-cy="navbar"] [data-cy="banking"]').click();
    cy.get('[data-cy="bankingImport"]').click();
    cy.location('pathname').should('eq', '/import');
    cy.get('[data-cy="importFile"]').should('exist');
  });

  it('should flag invalid and duplicate rows in the preview and block confirmation', () => {
    chooseFile(
      [
        'date;description;amount;labels',
        `${day(3)};cy coffee;-4.50;`,
        `${day(1)};cy funding;100.00;`,
        `${day(4)};cy bad amount;12.345;`,
        '2999-01-01;cy future;10.00;',
      ].join('\n'),
    );

    cy.wait('@previewRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
      expect(response?.body.validCount).to.equal(1);
      expect(response?.body.duplicateCount).to.equal(1);
      expect(response?.body.invalidCount).to.equal(2);
    });
    cy.get('[data-cy="importPreviewTable"]').should('be.visible');
    cy.get('[data-cy="importRowStatus"]').then(badges => {
      expect([...badges].map(b => b.textContent?.trim())).to.deep.equal(['VALID', 'DUPLICATE', 'INVALID', 'INVALID']);
    });
    cy.get('[data-cy="importRowErrors"]').should('have.length.at.least', 2);
    cy.get('[data-cy="importInvalidCount"]').should('contain', '2');
    cy.get('[data-cy="importInvalidMessage"]').should('be.visible');
    cy.get('[data-cy="importConfirm"]').should('be.disabled');

    // The preview wrote nothing.
    cy.authenticatedRequest({ url: `/api/bank-accounts/${account.id}` })
      .its('body.balance')
      .should('eq', 100);
  });

  it('should import the valid rows after confirmation', () => {
    chooseFile(['date;description;amount;labels', `${day(3)};cy coffee;-4.50;`, `${day(6)};cy refund;20.00;`].join('\n'));

    cy.wait('@previewRequest').its('response.statusCode').should('eq', 200);
    cy.get('[data-cy="importRowStatus"]')
      .should('have.length', 2)
      .each(badge => expect(badge.text().trim()).to.equal('VALID'));
    cy.get('[data-cy="importProjectedBalance"]').should('contain', '115.50');
    cy.get('[data-cy="importConfirm"]').should('not.be.disabled').click();

    cy.wait('@confirmRequest').then(({ request, response }) => {
      expect(request.body.rows).to.have.length(2);
      expect(response?.statusCode).to.equal(201);
      expect(response?.body.imported).to.equal(2);
      expect(response?.body.newBalance).to.equal(115.5);
    });
    cy.get('[data-cy="importResult"]').should('be.visible').and('contain', '2');
    cy.authenticatedRequest({ url: `/api/bank-accounts/${account.id}` })
      .its('body.balance')
      .should('eq', 115.5);
  });
});
