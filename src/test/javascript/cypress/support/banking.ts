/* eslint-disable @typescript-eslint/no-namespace */

// ***********************************************
// API helpers for the banking e2e specs (transfer, statement, import, recurring operation)
// ***********************************************

export interface BankAccountRef {
  id: number;
  name: string;
}

Cypress.Commands.add('createBankAccount', (name: string, balance: number, overdraftLimit = 0) => {
  return cy
    .authenticatedRequest({ method: 'POST', url: '/api/bank-accounts', body: { name, balance, overdraftLimit } })
    .then(({ body }): BankAccountRef => ({ id: body.id, name: body.name }));
});

Cypress.Commands.add('createOperation', (accountId: number, date: string, amount: number, description: string, labelIds: number[] = []) => {
  return cy
    .authenticatedRequest({
      method: 'POST',
      url: '/api/operations',
      body: { date, amount, description, bankAccount: { id: accountId }, labels: labelIds.map(id => ({ id })) },
    })
    .its('body');
});

/**
 * Deletes an account with its recurring operations and operations: the account cannot be deleted while they reference it.
 */
Cypress.Commands.add('deleteBankAccountCascade', (accountId: number) => {
  cy.authenticatedRequest({ url: '/api/recurring-operations?size=1000' }).then(({ body }) => {
    (body as { id: number; bankAccount?: { id: number } }[])
      .filter(recurring => recurring.bankAccount?.id === accountId)
      .forEach(recurring => {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/recurring-operations/${recurring.id}` });
      });
  });
  cy.authenticatedRequest({ url: '/api/operations?size=1000' }).then(({ body }) => {
    (body as { id: number; bankAccount?: { id: number } }[])
      .filter(operation => operation.bankAccount?.id === accountId)
      .forEach(operation => {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/operations/${operation.id}` });
      });
  });
  return cy.authenticatedRequest({ method: 'DELETE', url: `/api/bank-accounts/${accountId}` });
});

Cypress.Commands.add('accountOperations', (accountId: number) => {
  return cy
    .authenticatedRequest({ url: '/api/operations?size=1000' })
    .then(({ body }) => (body as { bankAccount?: { id: number } }[]).filter(operation => operation.bankAccount?.id === accountId));
});

declare global {
  namespace Cypress {
    interface Chainable {
      createBankAccount(name: string, balance: number, overdraftLimit?: number): Cypress.Chainable<BankAccountRef>;
      createOperation(accountId: number, date: string, amount: number, description: string, labelIds?: number[]): Cypress.Chainable;
      deleteBankAccountCascade(accountId: number): Cypress.Chainable;
      accountOperations(accountId: number): Cypress.Chainable<unknown[]>;
    }
  }
}

// Convert this to a module instead of a script (allows import/export)
export {};
