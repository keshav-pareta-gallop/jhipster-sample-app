import { HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, Router } from '@angular/router';

import { EMPTY, Observable, catchError, of } from 'rxjs';

import { IBudget } from '../budget.model';
import { BudgetService } from '../service/budget.service';

const budgetResolve = (route: ActivatedRouteSnapshot): Observable<null | IBudget> => {
  const { id } = route.params;
  if (id) {
    const router = inject(Router);
    const service = inject(BudgetService);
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

export default budgetResolve;
