import { Routes } from '@angular/router';

import { userRouteAccessService } from 'app/core/auth';

/**
 * /statement (the account is chosen on the page); /bank-account/:id/statement is registered in the bank-account routes.
 */
const statementRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./statement').then(m => m.Statement),
    canActivate: [userRouteAccessService],
  },
];

export default statementRoute;
