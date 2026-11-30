import { DecimalPipe } from '@angular/common';
import { Component, computed, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Data, ParamMap, Router, RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { Subscription, catchError, combineLatest, filter, forkJoin, map, of, tap } from 'rxjs';

import { DEFAULT_SORT_DATA, ITEM_DELETED_EVENT, SORT } from 'app/config';
import { AccountService } from 'app/core/auth';
import { Alert, AlertError } from 'app/shared/alert';
import { Authority } from 'app/shared/jhipster/constants';
import { TranslateDirective } from 'app/shared/language';
import { SortByDirective, SortDirective, SortService, type SortState, sortStateSignal } from 'app/shared/sort';
import { IBudget, IBudgetUsage } from '../budget.model';
import { BudgetDeleteDialog } from '../delete/budget-delete-dialog';
import { BudgetService } from '../service/budget.service';
import { BudgetUsageBar } from '../usage-bar/budget-usage-bar';

@Component({
  selector: 'jhi-budget',
  templateUrl: './budget.html',
  imports: [
    RouterLink,
    FontAwesomeModule,
    AlertError,
    Alert,
    SortDirective,
    SortByDirective,
    TranslateDirective,
    DecimalPipe,
    BudgetUsageBar,
  ],
})
export class Budget {
  readonly budgets = signal<IBudget[]>([]);
  /** Usage of each listed budget, by budget id. */
  readonly usages = signal<Record<number, IBudgetUsage>>({});

  sortState = sortStateSignal({});

  readonly router = inject(Router);
  protected readonly budgetService = inject(BudgetService);
  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly isLoading = this.budgetService.budgetsResource.isLoading;
  protected readonly accountService = inject(AccountService);
  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly isAdmin = computed(() => this.accountService.hasAnyAuthority(Authority.ADMIN));
  protected readonly activatedRoute = inject(ActivatedRoute);
  protected readonly activatedRouteState = toSignal(
    combineLatest([this.activatedRoute.queryParamMap, this.activatedRoute.data]).pipe(
      map(([queryParamMap, data]) => ({ queryParamMap, data })),
    ),
    { initialValue: { queryParamMap: this.activatedRoute.snapshot.queryParamMap, data: this.activatedRoute.snapshot.data } },
  );
  protected readonly sortService = inject(SortService);
  protected modalService = inject(NgbModal);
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

  navigateToWithComponentValues(event: SortState): void {
    this.handleNavigation(event);
  }

  /**
   * Fetches the usage of every listed budget at once.
   * A budget whose usage cannot be loaded simply shows no bar.
   */
  protected loadUsages(budgets: IBudget[]): void {
    this.usageSubscription?.unsubscribe();
    if (budgets.length === 0) {
      this.usages.set({});
      return;
    }
    this.usageSubscription = forkJoin(
      budgets.map(budget => this.budgetService.getUsage(budget.id).pipe(catchError(() => of(null)))),
    ).subscribe(usages => {
      const byId: Record<number, IBudgetUsage> = {};
      for (const usage of usages) {
        if (usage) {
          byId[usage.budgetId] = usage;
        }
      }
      this.usages.set(byId);
    });
  }

  protected fillComponentAttributeFromRoute(params: ParamMap, data: Data): void {
    this.sortState.set(this.sortService.parseSortParam(params.get(SORT) ?? data[DEFAULT_SORT_DATA]));
  }

  protected refineData(data: IBudget[]): IBudget[] {
    const { predicate, order } = this.sortState();
    return predicate && order ? data.sort(this.sortService.startSort({ predicate, order })) : data;
  }

  protected fillComponentAttributesFromResponseBody(data: IBudget[]): IBudget[] {
    return this.refineData(data);
  }

  protected queryBackend(): void {
    const queryObject: any = {
      sort: this.sortService.buildSortParam(this.sortState()),
    };
    this.budgetService.budgetsParams.set(queryObject);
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
