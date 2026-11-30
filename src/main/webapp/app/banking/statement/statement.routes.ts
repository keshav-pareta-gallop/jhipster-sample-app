import { Routes } from '@angular/router';

import { userRouteAccessService } from 'app/core/auth';

const statementRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./statement').then(m => m.Statement),
    canActivate: [userRouteAccessService],
  },
];

export default statementRoute;
