import { DecimalPipe } from '@angular/common';
import { Component, DestroyRef, computed, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Data, ParamMap, Router, RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { Subscription, catchError, combineLatest, filter, forkJoin, map, of, tap } from 'rxjs';

import { DEFAULT_SORT_DATA, ITEM_DELETED_EVENT, SORT } from 'app/config';
import { AccountService } from 'app/core/auth';
import { Alert, AlertError } from 'app/shared/alert';
import { TranslateDirective } from 'app/shared/language';
import { SortByDirective, SortDirective, SortService, type SortState, sortStateSignal } from 'app/shared/sort';
import { IBudget, IBudgetUsage, progressClass, progressWidth } from '../budget.model';
import { BudgetDeleteDialog } from '../delete/budget-delete-dialog';
import { BudgetService } from '../service/budget.service';

export { progressClass, progressWidth } from '../budget.model';

/**
 * Budget list: label, month, limit, then the usage of each budget (spent, remaining, progress bar)
 * loaded from GET /api/budgets/{id}/usage. Admins also see the owner column.
 */
@Component({
  selector: 'jhi-budget',
  templateUrl: './budget.html',
  imports: [RouterLink, FontAwesomeModule, AlertError, Alert, SortDirective, SortByDirective, TranslateDirective, DecimalPipe],
})
export class Budget {
  readonly budgets = signal<IBudget[]>([]);
  /** Usage of each listed budget, keyed by budget id. */
  readonly usages = signal<Record<number, IBudgetUsage | undefined>>({});
  readonly isAdmin = computed(() => this.accountService.hasAnyAuthority('ROLE_ADMIN'));
  readonly progressClass = progressClass;
  readonly progressWidth = progressWidth;

  sortState = sortStateSignal({});

  readonly router = inject(Router);
  protected readonly budgetService = inject(BudgetService);
  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly isLoading = this.budgetService.budgetsResource.isLoading;
  protected readonly activatedRoute = inject(ActivatedRoute);
  protected readonly activatedRouteState = toSignal(
    combineLatest([this.activatedRoute.queryParamMap, this.activatedRoute.data]).pipe(
      map(([queryParamMap, data]) => ({ queryParamMap, data })),
    ),
    { initialValue: { queryParamMap: this.activatedRoute.snapshot.queryParamMap, data: this.activatedRoute.snapshot.data } },
  );
  protected readonly sortService = inject(SortService);
  protected modalService = inject(NgbModal);
  protected readonly accountService = inject(AccountService);
  private usageSubscription?: Subscription;

  constructor() {
    effect(() => {
      const budgets = this.fillComponentAttributesFromResponseBody([...this.budgetService.budgets()]);
      this.budgets.set(budgets);
      untracked(() => this.loadUsages(budgets));
    });
    effect(() => {
      const activatedRouteState = this.activatedRouteState();
      untracked(() => {
        // Only watch for route changes. Other signals should be ignored.
        this.fillComponentAttributeFromRoute(activatedRouteState.queryParamMap, activatedRouteState.data);
        this.load();
      });
    });
    inject(DestroyRef).onDestroy(() => this.usageSubscription?.unsubscribe());
  }

  trackId = (item: IBudget): number => this.budgetService.getBudgetIdentifier(item);

  delete(budget: IBudget): void {
    const modalRef = this.modalService.open(BudgetDeleteDialog, { size: 'lg', backdrop: 'static' });
    modalRef.componentInstance.budget = budget;
    // unsubscribe not needed because closed completes on modal close
    modalRef.closed
      .pipe(
        filter(reason => reason === ITEM_DELETED_EVENT),
        tap(() => this.load()),
      )
      .subscribe();
  }

  load(): void {
    this.queryBackend();
  }

  usageOf(budget: IBudget): IBudgetUsage | undefined {
    return this.usages()[budget.id];
  }

  navigateToWithComponentValues(event: SortState): void {
    this.handleNavigation(event);
  }

  protected fillComponentAttributeFromRoute(params: ParamMap, data: Data): void {
    this.sortState.set(this.sortService.parseSortParam(params.get(SORT) ?? data[DEFAULT_SORT_DATA]));
  }

  protected refineData(data: IBudget[]): IBudget[] {
    const { predicate, order } = this.sortState();
    if (!predicate || !order) {
      return data;
    }
    // Nested predicates such as label.label or user.login are flattened so SortService can compare them.
    const value = (budget: IBudget): unknown =>
      predicate.split('.').reduce<unknown>((acc, key) => (acc as Record<string, unknown> | null | undefined)?.[key], budget);
    const compare = this.sortService.startSort({ predicate: 'value', order });
    return data.sort((a, b) => compare({ value: value(a) }, { value: value(b) }));
  }

  protected fillComponentAttributesFromResponseBody(data: IBudget[]): IBudget[] {
    return this.refineData(data);
  }

  protected queryBackend(): void {
    const queryObject: any = {
      eagerload: true,
      sort: this.sortService.buildSortParam(this.sortState()),
    };
    this.budgetService.budgetsParams.set(queryObject);
  }

  /** Loads the usage of every listed budget in parallel; a failed row simply shows no usage. */
  protected loadUsages(budgets: IBudget[]): void {
    this.usageSubscription?.unsubscribe();
    if (budgets.length === 0) {
      this.usages.set({});
      return;
    }
    this.usageSubscription = forkJoin(
      budgets.map(budget => this.budgetService.usage(budget.id).pipe(catchError(() => of(undefined)))),
    ).subscribe(results => {
      const usages: Record<number, IBudgetUsage | undefined> = {};
      budgets.forEach((budget, index) => (usages[budget.id] = results[index]));
      this.usages.set(usages);
    });
  }

  protected handleNavigation(sortState: SortState): void {
    const queryParamsObj = {
      sort: this.sortService.buildSortParam(sortState),
    };

    this.router.navigate(['./'], {
      relativeTo: this.activatedRoute,
      queryParams: queryParamsObj,
    });
  }
}
