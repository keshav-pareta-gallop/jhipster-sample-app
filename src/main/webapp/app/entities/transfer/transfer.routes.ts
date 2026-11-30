import { Routes } from '@angular/router';

import { userRouteAccessService } from 'app/core/auth';

const transferRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./transfer').then(m => m.Transfer),
    canActivate: [userRouteAccessService],
  },
];

export default transferRoute;
