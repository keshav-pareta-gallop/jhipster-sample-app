import { HttpClient, HttpResponse, httpResource } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';

import dayjs from 'dayjs/esm';
import { Observable, map } from 'rxjs';

import { DATE_FORMAT, serverApiUrl } from 'app/config';
import { createRequestOption } from 'app/core/request';
import { IRecurringOperation, NewRecurringOperation } from '../recurring-operation.model';

export type PartialUpdateRecurringOperation = Partial<IRecurringOperation> & Pick<IRecurringOperation, 'id'>;

type RestOf<T extends IRecurringOperation | NewRecurringOperation> = Omit<T, 'startDate' | 'endDate' | 'nextRunDate'> & {
  startDate?: string | null;
  endDate?: string | null;
  nextRunDate?: string | null;
};

export type RestRecurringOperation = RestOf<IRecurringOperation>;

export type NewRestRecurringOperation = RestOf<NewRecurringOperation>;

export type PartialUpdateRestRecurringOperation = RestOf<PartialUpdateRecurringOperation>;

@Service()
export class RecurringOperationsService {
  readonly recurringOperationsParams = signal<
    Record<string, string | number | boolean | readonly (string | number | boolean)[]> | undefined
  >(undefined);
  readonly recurringOperationsResource = httpResource<RestRecurringOperation[]>(() => {
    const params = this.recurringOperationsParams();
    if (!params) {
      return undefined;
    }
    return { url: this.resourceUrl, params };
  });
  /**
   * This signal holds the list of recurringOperation that have been fetched. It is updated when the recurringOperationsResource emits a new value.
   * In case of error while fetching the recurringOperations, the signal is set to an empty array.
   */
  readonly recurringOperations = computed(() =>
    (this.recurringOperationsResource.hasValue() ? this.recurringOperationsResource.value() : []).map(item =>
      this.convertValueFromServer(item),
    ),
  );
  protected readonly resourceUrl = `${serverApiUrl}api/recurring-operations`;

  protected convertValueFromServer(restRecurringOperation: RestRecurringOperation): IRecurringOperation {
    return {
      ...restRecurringOperation,
      startDate: restRecurringOperation.startDate ? dayjs(restRecurringOperation.startDate) : undefined,
      endDate: restRecurringOperation.endDate ? dayjs(restRecurringOperation.endDate) : undefined,
      nextRunDate: restRecurringOperation.nextRunDate ? dayjs(restRecurringOperation.nextRunDate) : undefined,
    };
  }
}

@Service()
export class RecurringOperationService extends RecurringOperationsService {
  protected readonly http = inject(HttpClient);

  create(recurringOperation: NewRecurringOperation): Observable<IRecurringOperation> {
    const copy = this.convertValueFromClient(recurringOperation);
    return this.http.post<RestRecurringOperation>(this.resourceUrl, copy).pipe(map(res => this.convertResponseFromServer(res)));
  }

  update(recurringOperation: IRecurringOperation): Observable<IRecurringOperation> {
    const copy = this.convertValueFromClient(recurringOperation);
    return this.http
      .put<RestRecurringOperation>(
        `${this.resourceUrl}/${encodeURIComponent(this.getRecurringOperationIdentifier(recurringOperation))}`,
        copy,
      )
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  partialUpdate(recurringOperation: PartialUpdateRecurringOperation): Observable<IRecurringOperation> {
    const copy = this.convertValueFromClient(recurringOperation);
    return this.http
      .patch<RestRecurringOperation>(
        `${this.resourceUrl}/${encodeURIComponent(this.getRecurringOperationIdentifier(recurringOperation))}`,
        copy,
      )
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  find(id: number): Observable<IRecurringOperation> {
    return this.http
      .get<RestRecurringOperation>(`${this.resourceUrl}/${encodeURIComponent(id)}`)
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  query(req?: any): Observable<HttpResponse<IRecurringOperation[]>> {
    const options = createRequestOption(req);
    return this.http
      .get<RestRecurringOperation[]>(this.resourceUrl, { params: options, observe: 'response' })
      .pipe(map(res => res.clone({ body: this.convertResponseArrayFromServer(res.body!) })));
  }

  delete(id: number): Observable<undefined> {
    return this.http.delete<undefined>(`${this.resourceUrl}/${encodeURIComponent(id)}`);
  }

  getRecurringOperationIdentifier(recurringOperation: Pick<IRecurringOperation, 'id'>): number {
    return recurringOperation.id;
  }

  compareRecurringOperation(o1: Pick<IRecurringOperation, 'id'> | null, o2: Pick<IRecurringOperation, 'id'> | null): boolean {
    return o1 && o2 ? this.getRecurringOperationIdentifier(o1) === this.getRecurringOperationIdentifier(o2) : o1 === o2;
  }

  addRecurringOperationToCollectionIfMissing<Type extends Pick<IRecurringOperation, 'id'>>(
    recurringOperationCollection: Type[],
    ...recurringOperationsToCheck: (Type | null | undefined)[]
  ): Type[] {
    const recurringOperations: Type[] = recurringOperationsToCheck.filter(
      recurringOperationItem => recurringOperationItem !== null && recurringOperationItem !== undefined,
    );
    if (recurringOperations.length > 0) {
      const recurringOperationCollectionIdentifiers = recurringOperationCollection.map(recurringOperationItem =>
        this.getRecurringOperationIdentifier(recurringOperationItem),
      );
      const recurringOperationsToAdd = recurringOperations.filter(recurringOperationItem => {
        const recurringOperationIdentifier = this.getRecurringOperationIdentifier(recurringOperationItem);
        if (recurringOperationCollectionIdentifiers.includes(recurringOperationIdentifier)) {
          return false;
        }
        recurringOperationCollectionIdentifiers.push(recurringOperationIdentifier);
        return true;
      });
      return [...recurringOperationsToAdd, ...recurringOperationCollection];
    }
    return recurringOperationCollection;
  }

  protected convertValueFromClient<T extends IRecurringOperation | NewRecurringOperation | PartialUpdateRecurringOperation>(
    recurringOperation: T,
  ): RestOf<T> {
    return {
      ...recurringOperation,
      startDate: recurringOperation.startDate?.format(DATE_FORMAT) ?? null,
      endDate: recurringOperation.endDate?.format(DATE_FORMAT) ?? null,
      nextRunDate: recurringOperation.nextRunDate?.format(DATE_FORMAT) ?? null,
    };
  }

  protected convertResponseFromServer(res: RestRecurringOperation): IRecurringOperation {
    return this.convertValueFromServer(res);
  }

  protected convertResponseArrayFromServer(res: RestRecurringOperation[]): IRecurringOperation[] {
    return res.map(item => this.convertValueFromServer(item));
  }
}
