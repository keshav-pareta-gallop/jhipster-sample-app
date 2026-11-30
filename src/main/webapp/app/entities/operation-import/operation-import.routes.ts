import { Routes } from '@angular/router';

import { userRouteAccessService } from 'app/core/auth';

const operationImportRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./operation-import').then(m => m.OperationImport),
    canActivate: [userRouteAccessService],
  },
];

export default operationImportRoute;
