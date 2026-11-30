import { Routes } from '@angular/router';

const routes: Routes = [
  {
    path: 'user-management',
    title: 'userManagement.home.title',
    loadChildren: () => import('./admin/user-management/user-management.routes'),
  },
  {
    path: 'authority',
    title: 'jhipsterSampleApplicationApp.adminAuthority.home.title',
    loadChildren: () => import('./admin/authority/authority.routes'),
  },
  {
    path: 'bank-account',
    title: 'jhipsterSampleApplicationApp.bankAccount.home.title',
    loadChildren: () => import('./bank-account/bank-account.routes'),
  },
  {
    path: 'label',
    title: 'jhipsterSampleApplicationApp.label.home.title',
    loadChildren: () => import('./label/label.routes'),
  },
  {
    path: 'operation',
    title: 'jhipsterSampleApplicationApp.operation.home.title',
    loadChildren: () => import('./operation/operation.routes'),
  },
  {
    path: 'recurring-operation',
    title: 'jhipsterSampleApplicationApp.recurringOperation.home.title',
    loadChildren: () => import('./recurring-operation/recurring-operation.routes'),
  },
  {
    path: 'transfer',
    title: 'banking.transfer.title',
    loadChildren: () => import('app/banking/transfer/transfer.routes'),
  },
  {
    path: 'statement',
    title: 'banking.statement.title',
    loadChildren: () => import('app/banking/statement/statement.routes'),
  },
  {
    path: 'import',
    title: 'banking.import.title',
    loadChildren: () => import('app/banking/csv-import/csv-import.routes'),
  },
  // jhipster-needle-add-entity-route - JHipster will add entity modules routes here
];

export default routes;
