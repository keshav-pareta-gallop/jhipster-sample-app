import { BankAccountRef } from '../../support/banking';

describe('Transfer e2e test', () => {
  let username: string;
  let password: string;
  let source: BankAccountRef;
  let target: BankAccountRef;
  const suffix = Date.now();

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
    cy.createBankAccount(`E2E source ${suffix}`, 300, 50).then(created => (source = created));
    cy.createBankAccount(`E2E target ${suffix}`, 100).then(created => (target = created));
    cy.intercept('GET', '/api/bank-accounts+(?*|)').as('accountsRequest');
    cy.intercept('POST', '/api/transfers').as('transferRequest');
    cy.visit('/transfer');
    cy.wait('@accountsRequest');
  });

  afterEach(() => {
    cy.deleteBankAccountCascade(source.id);
    cy.deleteBankAccountCascade(target.id);
  });

  const fillTransfer = (amount: string): void => {
    cy.get('[data-cy="transferFrom"]').select(`${source.name} — 300.00`);
    cy.get('[data-cy="transferAvailable"]').should('contain', '350.00');
    cy.get('[data-cy="transferTo"]').find('option').contains(source.name).should('be.disabled');
    cy.get('[data-cy="transferTo"]').select(`${target.name} — 100.00`);
    cy.get('[data-cy="transferAmount"]').type(amount);
  };

  it('Banking menu should load the Transfer page', () => {
    cy.visit('/');
    cy.get('[data-cy="banking"]').click();
    cy.get('[data-cy="transferMenuItem"]').click();
    cy.location('pathname').should('eq', '/transfer');
    cy.get('[data-cy="TransferHeading"]').should('not.contain', 'jhipsterSampleApplicationApp.transfer.home.title');
  });

  it('should transfer money and show both new balances', () => {
    fillTransfer('120');
    cy.get('[data-cy="transferSubmit"]').click();

    cy.wait('@transferRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(201);
      expect(response?.body.debit.transferRef).to.equal(response?.body.credit.transferRef);
    });
    cy.get('[data-cy="transferSuccess"]').should('be.visible').and('contain', '180.00').and('contain', '220.00');
    cy.get('[data-cy="transferFromBalance"]').should('have.text', '180');
    cy.get('[data-cy="transferToBalance"]').should('have.text', '220');
    cy.get('[data-cy="transferMakeAnother"]').should('exist');
    cy.screenshot('transfer-success');
  });

  it('should show the insufficient funds error and change nothing', () => {
    fillTransfer('1000');
    cy.get('[data-cy="transferSubmit"]').click();

    cy.wait('@transferRequest').then(({ response }) => {
      expect(response?.statusCode).to.equal(400);
    });
    cy.get('.alert-danger').should('contain', 'Insufficient funds');
    cy.get('[data-cy="transferSuccess"]').should('not.exist');
    cy.screenshot('transfer-insufficient-funds');

    cy.authenticatedRequest({ url: `/api/bank-accounts/${source.id}` })
      .its('body.balance')
      .should('eq', 300);
    cy.authenticatedRequest({ url: `/api/bank-accounts/${target.id}` })
      .its('body.balance')
      .should('eq', 100);
  });
});
