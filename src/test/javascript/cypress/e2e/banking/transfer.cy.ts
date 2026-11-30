import { createBankAccount, createOperation, deleteAccountsWithData, selectOptionContaining, uniqueName } from '../../support/banking';

describe('Transfer e2e test', () => {
  const fromName = uniqueName('cy transfer from');
  const toName = uniqueName('cy transfer to');
  let username: string;
  let password: string;
  let fromAccount;
  let toAccount;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  before(() => {
    cy.login(username, password);
    createBankAccount(fromName, 0, 50).then(account => {
      fromAccount = account;
    });
    createBankAccount(toName).then(account => {
      toAccount = account;
    });
    // Fund the source account through a credit operation so its balance is maintained by the posting service.
    cy.then(() =>
      createOperation({ date: new Date().toISOString(), description: 'cy funding', amount: 100, bankAccount: { id: fromAccount.id } }),
    );
  });

  beforeEach(() => {
    cy.login(username, password);
    cy.intercept('POST', '/api/transfers').as('transferRequest');
    cy.intercept('GET', '/api/bank-accounts+(?*|)').as('accountsRequest');
    cy.visit('/transfer');
    cy.wait('@accountsRequest');
    selectOptionContaining('[data-cy="transferFrom"]', fromName);
  });

  after(() => {
    cy.login(username, password);
    cy.then(() => deleteAccountsWithData([fromAccount?.id, toAccount?.id]));
  });

  it('should be reachable from the Banking menu', () => {
    cy.visit('/');
    cy.get('[data-cy="navbar"] [data-cy="banking"]').click();
    cy.get('[data-cy="bankingTransfer"]').click();
    cy.location('pathname').should('eq', '/transfer');
    cy.get('[data-cy="transferHeading"]').should('exist');
  });

  it('should move money between two own accounts and show the new balances', () => {
    cy.get('[data-cy="transferTo"] option').should('not.contain', fromName);
    selectOptionContaining('[data-cy="transferTo"]', toName);
    cy.get('[data-cy="transferAvailable"]').should('contain', '150.00');
    cy.get('[data-cy="transferAmount"]').type('40');
    cy.get('[data-cy="transferDescription"]').type('cy savings');
    cy.get('[data-cy="transferSubmit"]').should('not.be.disabled').click();

    cy.wait('@transferRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(201);
      expect(response?.body.fromBalance).to.equal(60);
      expect(response?.body.toBalance).to.equal(40);
      expect(response?.body.debitOperation.transferRef).to.equal(response?.body.creditOperation.transferRef);
    });
    cy.get('[data-cy="transferResult"]').should('have.class', 'alert-success');
    cy.get('[data-cy="transferRef"]')
      .invoke('text')
      .should('match', /^[0-9a-f-]{36}$/);
    cy.get('[data-cy="transferFromBalance"]').should('have.text', '60.00');
    cy.get('[data-cy="transferToBalance"]').should('have.text', '40.00');
    cy.get('[data-cy="transferAmount"]').should('have.value', '');
  });

  it('should show the server error when the amount exceeds balance plus overdraft', () => {
    let fromBefore: number;
    let toBefore: number;
    cy.authenticatedRequest({ url: `/api/bank-accounts/${fromAccount.id}` }).then(({ body }) => {
      fromBefore = body.balance;
    });
    cy.authenticatedRequest({ url: `/api/bank-accounts/${toAccount.id}` }).then(({ body }) => {
      toBefore = body.balance;
    });
    selectOptionContaining('[data-cy="transferTo"]', toName);
    cy.get('[data-cy="transferAmount"]').type('5000');
    cy.get('[data-cy="transferSubmit"]').click();

    cy.wait('@transferRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(422);
      expect(response?.body.message).to.equal('error.insufficientfunds');
    });
    cy.get('[data-cy="transferResult"]').should('have.class', 'alert-danger');
    cy.get('[data-cy="transferError"]').should('not.be.empty').and('not.contain', 'error.insufficientfunds');

    // Nothing was moved: both balances are unchanged.
    cy.authenticatedRequest({ url: `/api/bank-accounts/${fromAccount.id}` }).then(({ body }) => {
      expect(body.balance).to.equal(fromBefore);
    });
    cy.authenticatedRequest({ url: `/api/bank-accounts/${toAccount.id}` }).then(({ body }) => {
      expect(body.balance).to.equal(toBefore);
    });
  });
});
