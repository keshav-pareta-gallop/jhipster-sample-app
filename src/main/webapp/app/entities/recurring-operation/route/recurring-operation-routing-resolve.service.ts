import { HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, Router } from '@angular/router';

import { EMPTY, Observable, catchError, of } from 'rxjs';

import { IRecurringOperation } from '../recurring-operation.model';
import { RecurringOperationService } from '../service/recurring-operation.service';

const recurringOperationResolve = (route: ActivatedRouteSnapshot): Observable<null | IRecurringOperation> => {
  const { id } = route.params;
  if (id) {
    const router = inject(Router);
    const service = inject(RecurringOperationService);
    return service.find(id).pipe(
      catchError((error: HttpErrorResponse) => {
        if (error.status === 404) {
          router.navigate(['404']);
        } else {
          router.navigate(['error']);
        }
        return EMPTY;
      }),
    );
  }

  return of(null);
};

export default recurringOperationResolve;
