import { Routes } from '@angular/router';

import { ASC } from 'app/config';
import { userRouteAccessService } from 'app/core/auth';

import BudgetResolve from './route/budget-routing-resolve.service';

const budgetRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./list/budget').then(m => m.Budget),
    data: {
      defaultSort: `id,${ASC}`,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: ':id/view',
    loadComponent: () => import('./detail/budget-detail').then(m => m.BudgetDetail),
    resolve: {
      budget: BudgetResolve,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: 'new',
    loadComponent: () => import('./update/budget-update').then(m => m.BudgetUpdate),
    resolve: {
      budget: BudgetResolve,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: ':id/edit',
    loadComponent: () => import('./update/budget-update').then(m => m.BudgetUpdate),
    resolve: {
      budget: BudgetResolve,
    },
    canActivate: [userRouteAccessService],
  },
];

export default budgetRoute;
