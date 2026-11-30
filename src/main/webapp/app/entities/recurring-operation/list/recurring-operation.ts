import { HttpHeaders, HttpResponse } from '@angular/common/http';
import { Component, effect, inject, signal, untracked } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Data, ParamMap, Router, RouterLink } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { NgbPagination } from '@ng-bootstrap/ng-bootstrap/pagination';
import { combineLatest, filter, map, tap } from 'rxjs';

import { DEFAULT_SORT_DATA, ITEMS_PER_PAGE, ITEM_DELETED_EVENT, PAGE_HEADER, SORT, TOTAL_COUNT_RESPONSE_HEADER } from 'app/config';
import { IBankAccount } from 'app/entities/bank-account/bank-account.model';
import { BankAccountService } from 'app/entities/bank-account/service/bank-account.service';
import { Alert, AlertError } from 'app/shared/alert';
import { FormatMediumDatePipe } from 'app/shared/date';
import { TranslateDirective } from 'app/shared/language';
import { ItemCount } from 'app/shared/pagination';
import { SortByDirective, SortDirective, SortService, type SortState, sortStateSignal } from 'app/shared/sort';
import { RecurringOperationDeleteDialog } from '../delete/recurring-operation-delete-dialog';
import { IRecurringOperation } from '../recurring-operation.model';
import { RecurringOperationService } from '../service/recurring-operation.service';

export const BANK_ACCOUNT_FILTER = 'bankAccountId';

@Component({
  selector: 'jhi-recurring-operation',
  templateUrl: './recurring-operation.html',
  imports: [
    RouterLink,
    FormsModule,
    FontAwesomeModule,
    AlertError,
    Alert,
    SortDirective,
    SortByDirective,
    TranslateDirective,
    FormatMediumDatePipe,
    NgbPagination,
    ItemCount,
  ],
})
export class RecurringOperation {
  readonly recurringOperations = signal<IRecurringOperation[]>([]);
  readonly bankAccounts = signal<IBankAccount[]>([]);
  readonly bankAccountId = signal<number | null>(null);

  sortState = sortStateSignal({});

  readonly itemsPerPage = signal(ITEMS_PER_PAGE);
  readonly totalItems = signal(0);
  readonly page = signal(1);

  readonly router = inject(Router);
  protected readonly recurringOperationService = inject(RecurringOperationService);
  protected readonly bankAccountService = inject(BankAccountService);
  // eslint-disable-next-line @typescript-eslint/member-ordering
  readonly isLoading = this.recurringOperationService.recurringOperationsResource.isLoading;
  protected readonly activatedRoute = inject(ActivatedRoute);
  protected readonly activatedRouteState = toSignal(
    combineLatest([this.activatedRoute.queryParamMap, this.activatedRoute.data]).pipe(
      map(([queryParamMap, data]) => ({ queryParamMap, data })),
    ),
    { initialValue: { queryParamMap: this.activatedRoute.snapshot.queryParamMap, data: this.activatedRoute.snapshot.data } },
  );
  protected readonly sortService = inject(SortService);
  protected modalService = inject(NgbModal);

  constructor() {
    effect(() => {
      const headers = this.recurringOperationService.recurringOperationsResource.headers();
      if (headers) {
        this.fillComponentAttributesFromResponseHeader(headers);
      }
    });
    effect(() => {
      this.recurringOperations.set([...this.recurringOperationService.recurringOperations()]);
    });
    effect(() => {
      const activatedRouteState = this.activatedRouteState();
      untracked(() => {
        // Only watch for route changes. Other signals should be ignored.
        this.fillComponentAttributeFromRoute(activatedRouteState.queryParamMap, activatedRouteState.data);
        this.load();
      });
    });
    this.bankAccountService
      .query({ size: 1000 })
      .pipe(map((res: HttpResponse<IBankAccount[]>) => res.body ?? []))
      .subscribe(accounts => this.bankAccounts.set(accounts));
  }

  trackId = (item: IRecurringOperation): number => this.recurringOperationService.getRecurringOperationIdentifier(item);

  delete(recurringOperation: IRecurringOperation): void {
    const modalRef = this.modalService.open(RecurringOperationDeleteDialog, { size: 'lg', backdrop: 'static' });
    modalRef.componentInstance.recurringOperation = recurringOperation;
    // unsubscribe not needed because closed completes on modal close
    modalRef.closed
      .pipe(
        filter(reason => reason === ITEM_DELETED_EVENT),
        tap(() => this.load()),
      )
      .subscribe();
  }

  /** Pauses or resumes a schedule. Resuming does not back-fill skipped periods (server rule). */
  toggleActive(recurringOperation: IRecurringOperation): void {
    this.recurringOperationService
      .partialUpdate({ id: recurringOperation.id, active: !recurringOperation.active })
      .subscribe(() => this.load());
  }

  load(): void {
    this.queryBackend();
  }

  navigateToWithComponentValues(event: SortState): void {
    this.handleNavigation(this.page(), event, this.bankAccountId());
  }

  navigateToPage(page: number): void {
    this.handleNavigation(page, this.sortState(), this.bankAccountId());
  }

  filterByBankAccount(bankAccountId: number | null): void {
    this.handleNavigation(1, this.sortState(), bankAccountId);
  }

  protected fillComponentAttributeFromRoute(params: ParamMap, data: Data): void {
    const page = params.get(PAGE_HEADER);
    this.page.set(+(page ?? 1));
    const bankAccountId = params.get(BANK_ACCOUNT_FILTER);
    this.bankAccountId.set(bankAccountId ? +bankAccountId : null);
    this.sortState.set(this.sortService.parseSortParam(params.get(SORT) ?? data[DEFAULT_SORT_DATA]));
  }

  protected fillComponentAttributesFromResponseHeader(headers: HttpHeaders): void {
    this.totalItems.set(Number(headers.get(TOTAL_COUNT_RESPONSE_HEADER)));
  }

  protected queryBackend(): void {
    const queryObject: Record<string, string | number | string[]> = {
      page: this.page() - 1,
      size: this.itemsPerPage(),
      sort: this.sortService.buildSortParam(this.sortState()),
    };
    const bankAccountId = this.bankAccountId();
    if (bankAccountId !== null) {
      queryObject[BANK_ACCOUNT_FILTER] = bankAccountId;
    }
    this.recurringOperationService.recurringOperationsParams.set(queryObject);
  }

  protected handleNavigation(page: number, sortState: SortState, bankAccountId: number | null): void {
    const queryParamsObj: Record<string, string | number | string[] | null> = {
      page,
      size: this.itemsPerPage(),
      sort: this.sortService.buildSortParam(sortState),
      [BANK_ACCOUNT_FILTER]: bankAccountId,
    };

    this.router.navigate(['./'], {
      relativeTo: this.activatedRoute,
      queryParams: queryParamsObj,
    });
  }
}
