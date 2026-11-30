// Helpers shared by the banking e2e specs: create/remove the data each spec needs through the REST API.

export interface Entity {
  id: number;
  [key: string]: any;
}

export const uniqueName = (prefix: string): string => `${prefix} ${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`;

/** First day of the previous month as YYYY-MM-DD plus its month (YYYY-MM): always in the past, never at a month edge. */
export const previousMonth = (): { month: string; day: (d: number) => string } => {
  const now = new Date();
  const prev = new Date(Date.UTC(now.getUTCFullYear(), now.getUTCMonth() - 1, 1));
  const month = `${prev.getUTCFullYear()}-${String(prev.getUTCMonth() + 1).padStart(2, '0')}`;
  return { month, day: (d: number) => `${month}-${String(d).padStart(2, '0')}` };
};

export const createBankAccount = (name: string, balance = 0, overdraftLimit = 0): Cypress.Chainable<Entity> =>
  cy
    .authenticatedRequest({ method: 'POST', url: '/api/bank-accounts', body: { name, balance, overdraftLimit } })
    .then(({ status, body }) => {
      expect(status).to.equal(201);
      return body as Entity;
    });

export const createOperation = (body: Record<string, unknown>): Cypress.Chainable<Entity> =>
  cy.authenticatedRequest({ method: 'POST', url: '/api/operations', body }).then(({ status, body: created }) => {
    expect(status).to.equal(201);
    return created as Entity;
  });

/**
 * Deletes every operation and recurring operation of the given accounts, then the accounts themselves.
 * Debits are deleted before credits so no intermediate balance breaks the overdraft rule.
 */
export const deleteAccountsWithData = (accountIds: number[]): void => {
  const ids = accountIds.filter(id => id !== undefined && id !== null);
  if (ids.length === 0) {
    return;
  }
  cy.authenticatedRequest({ method: 'GET', url: '/api/recurring-operations?size=1000' }).then(({ body }) => {
    (body as any[])
      .filter(ro => ids.includes(ro.bankAccount?.id))
      .forEach(ro => {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/recurring-operations/${ro.id}`, failOnStatusCode: false });
      });
  });
  cy.authenticatedRequest({ method: 'GET', url: '/api/operations?size=2000&eagerload=false' }).then(({ body }) => {
    (body as any[])
      .filter(op => ids.includes(op.bankAccount?.id))
      .sort((a, b) => a.amount - b.amount)
      .forEach(op => {
        cy.authenticatedRequest({ method: 'DELETE', url: `/api/operations/${op.id}`, failOnStatusCode: false });
      });
  });
  ids.forEach(id => {
    cy.authenticatedRequest({ method: 'DELETE', url: `/api/bank-accounts/${id}`, failOnStatusCode: false });
  });
};

/** Selects the option of a select whose text contains the given text (options may carry extra text such as balances). */
export const selectOptionContaining = (selector: string, text: string): void => {
  cy.get(selector)
    .find('option')
    .contains(text)
    .then(option => {
      cy.get(selector).select(option.text());
    });
};
