import { Routes } from '@angular/router';

import { ASC } from 'app/config';
import { userRouteAccessService } from 'app/core/auth';

import RecurringOperationResolve from './route/recurring-operation-routing-resolve.service';

const recurringOperationRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./list/recurring-operation').then(m => m.RecurringOperation),
    data: {
      defaultSort: `id,${ASC}`,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: ':id/view',
    loadComponent: () => import('./detail/recurring-operation-detail').then(m => m.RecurringOperationDetail),
    resolve: {
      recurringOperation: RecurringOperationResolve,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: 'new',
    loadComponent: () => import('./update/recurring-operation-update').then(m => m.RecurringOperationUpdate),
    resolve: {
      recurringOperation: RecurringOperationResolve,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: ':id/edit',
    loadComponent: () => import('./update/recurring-operation-update').then(m => m.RecurringOperationUpdate),
    resolve: {
      recurringOperation: RecurringOperationResolve,
    },
    canActivate: [userRouteAccessService],
  },
];

export default recurringOperationRoute;
