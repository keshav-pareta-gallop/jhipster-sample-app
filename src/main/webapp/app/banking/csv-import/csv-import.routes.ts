import { Routes } from '@angular/router';

import { userRouteAccessService } from 'app/core/auth';

const csvImportRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./csv-import').then(m => m.CsvImport),
    canActivate: [userRouteAccessService],
  },
];

export default csvImportRoute;
