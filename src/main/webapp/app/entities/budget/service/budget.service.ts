import { HttpClient, HttpResponse, httpResource } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';

import { Observable } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { createRequestOption } from 'app/core/request';
import { IBudget, IBudgetUsage, NewBudget } from '../budget.model';

export type PartialUpdateBudget = Partial<IBudget> & Pick<IBudget, 'id'>;

@Service()
export class BudgetsService {
  readonly budgetsParams = signal<Record<string, string | number | boolean | readonly (string | number | boolean)[]> | undefined>(
    undefined,
  );
  readonly budgetsResource = httpResource<IBudget[]>(() => {
    const params = this.budgetsParams();
    if (!params) {
      return undefined;
    }
    return { url: this.resourceUrl, params };
  });
  /**
   * This signal holds the list of budget that have been fetched. It is updated when the budgetsResource emits a new value.
   * In case of error while fetching the budgets, the signal is set to an empty array.
   */
  readonly budgets = computed(() => (this.budgetsResource.hasValue() ? this.budgetsResource.value() : []));
  protected readonly resourceUrl = `${serverApiUrl}api/budgets`;
}

@Service()
export class BudgetService extends BudgetsService {
  protected readonly http = inject(HttpClient);

  create(budget: NewBudget): Observable<IBudget> {
    return this.http.post<IBudget>(this.resourceUrl, budget);
  }

  update(budget: IBudget): Observable<IBudget> {
    return this.http.put<IBudget>(`${this.resourceUrl}/${encodeURIComponent(this.getBudgetIdentifier(budget))}`, budget);
  }

  partialUpdate(budget: PartialUpdateBudget): Observable<IBudget> {
    return this.http.patch<IBudget>(`${this.resourceUrl}/${encodeURIComponent(this.getBudgetIdentifier(budget))}`, budget);
  }

  find(id: number): Observable<IBudget> {
    return this.http.get<IBudget>(`${this.resourceUrl}/${encodeURIComponent(id)}`);
  }

  query(req?: any): Observable<HttpResponse<IBudget[]>> {
    const options = createRequestOption(req);
    return this.http.get<IBudget[]>(this.resourceUrl, { params: options, observe: 'response' });
  }

  delete(id: number): Observable<undefined> {
    return this.http.delete<undefined>(`${this.resourceUrl}/${encodeURIComponent(id)}`);
  }

  getUsage(id: number): Observable<IBudgetUsage> {
    return this.http.get<IBudgetUsage>(`${this.resourceUrl}/${encodeURIComponent(id)}/usage`);
  }

  getBudgetIdentifier(budget: Pick<IBudget, 'id'>): number {
    return budget.id;
  }

  compareBudget(o1: Pick<IBudget, 'id'> | null, o2: Pick<IBudget, 'id'> | null): boolean {
    return o1 && o2 ? this.getBudgetIdentifier(o1) === this.getBudgetIdentifier(o2) : o1 === o2;
  }

  addBudgetToCollectionIfMissing<Type extends Pick<IBudget, 'id'>>(
    budgetCollection: Type[],
    ...budgetsToCheck: (Type | null | undefined)[]
  ): Type[] {
    const budgets: Type[] = budgetsToCheck.filter(budgetItem => budgetItem !== null && budgetItem !== undefined);
    if (budgets.length > 0) {
      const budgetCollectionIdentifiers = budgetCollection.map(budgetItem => this.getBudgetIdentifier(budgetItem));
      const budgetsToAdd = budgets.filter(budgetItem => {
        const budgetIdentifier = this.getBudgetIdentifier(budgetItem);
        if (budgetCollectionIdentifiers.includes(budgetIdentifier)) {
          return false;
        }
        budgetCollectionIdentifiers.push(budgetIdentifier);
        return true;
      });
      return [...budgetsToAdd, ...budgetCollection];
    }
    return budgetCollection;
  }
}
