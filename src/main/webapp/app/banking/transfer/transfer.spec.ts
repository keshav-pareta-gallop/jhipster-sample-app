import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faArrowDown, faCircleCheck, faCircleExclamation, faPaperPlane, faRightLeft } from '@fortawesome/free-solid-svg-icons';
import { TranslateService, provideTranslateService } from '@ngx-translate/core';

import { Transfer } from './transfer';

describe('Transfer Component', () => {
  let comp: Transfer;
  let fixture: ComponentFixture<Transfer>;
  let httpMock: HttpTestingController;

  const accounts = [
    { id: 1, name: 'Current account', balance: 100, overdraftLimit: 50 },
    { id: 2, name: 'Savings', balance: 1000, overdraftLimit: 0 },
    { id: 3, name: 'Holiday pot', balance: 10, overdraftLimit: 0 },
  ];

  const flushAccounts = (body = accounts): void => {
    httpMock.expectOne(req => req.method === 'GET' && req.url.endsWith('api/bank-accounts')).flush(body);
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideTranslateService(), provideHttpClientTesting()],
    });
    httpMock = TestBed.inject(HttpTestingController);
    TestBed.inject(FaIconLibrary).addIcons(faArrowDown, faCircleCheck, faCircleExclamation, faPaperPlane, faRightLeft);
    fixture = TestBed.createComponent(Transfer);
    comp = fixture.componentInstance;
  });

  afterEach(() => httpMock.verify());

  it('should load my accounts, preselect the first as source and exclude it from targets', () => {
    flushAccounts();

    expect(comp.accounts()).toHaveLength(3);
    expect(comp.form.controls.fromAccountId.value).toBe(1);
    expect(comp.toAccounts().map(a => a.id)).toEqual([2, 3]);
    expect(comp.available(comp.fromAccount())).toBe(150);
  });

  it('should clear the target when the same account is chosen as source', () => {
    flushAccounts();
    comp.form.controls.toAccountId.setValue(2);

    comp.form.controls.fromAccountId.setValue(2);

    expect(comp.form.controls.toAccountId.value).toBeNull();
    expect(comp.toAccounts().map(a => a.id)).toEqual([1, 3]);
  });

  it('should validate the amount (> 0, at most 2 decimals)', () => {
    flushAccounts();
    const amount = comp.form.controls.amount;
    amount.setValue(0);
    expect(amount.valid).toBe(false);
    amount.setValue(12.345);
    expect(amount.valid).toBe(false);
    amount.setValue(12.34);
    expect(amount.valid).toBe(true);
  });

  it('should not submit an invalid form', () => {
    flushAccounts();
    comp.submit();
    httpMock.expectNone({ method: 'POST' });
    expect(comp.form.controls.toAccountId.touched).toBe(true);
  });

  it('should post the transfer, show the result with new balances and reset the form', () => {
    flushAccounts();
    comp.form.patchValue({ toAccountId: 2, amount: 40, description: 'Savings' });

    comp.submit();

    const req = httpMock.expectOne({ method: 'POST' });
    expect(req.request.body).toEqual({ fromAccountId: 1, toAccountId: 2, amount: 40, description: 'Savings' });
    req.flush(
      {
        transferRef: 'ref-1',
        debitOperation: { id: 9, amount: -40 },
        creditOperation: { id: 10, amount: 40 },
        fromBalance: 60,
        toBalance: 1040,
      },
      { status: 201, statusText: 'Created' },
    );
    // balances are refreshed after a successful transfer
    flushAccounts();

    expect(comp.success()?.result.transferRef).toBe('ref-1');
    expect(comp.success()?.from.name).toBe('Current account');
    expect(comp.error()).toBeNull();
    expect(comp.form.controls.amount.value).toBeNull();
    expect(comp.form.controls.toAccountId.value).toBeNull();
    expect(comp.form.controls.fromAccountId.value).toBe(1);
    expect(comp.isSaving()).toBe(false);

    fixture.detectChanges();
    const alert: HTMLElement = fixture.nativeElement.querySelector('[data-cy="transferResult"]');
    expect(alert.classList).toContain('alert-success');
    expect(alert.textContent).toContain('ref-1');
  });

  it('should show the translated server error and keep the form on failure', () => {
    const translate = TestBed.inject(TranslateService);
    translate.setTranslation('en', { error: { insufficientfunds: 'Insufficient funds.' } });
    translate.use('en');
    flushAccounts();
    comp.form.patchValue({ toAccountId: 2, amount: 500 });

    comp.submit();

    httpMock
      .expectOne({ method: 'POST' })
      .flush(
        { message: 'error.insufficientfunds', detail: 'Balance would be -400.00, below the overdraft limit of 50.00.', available: 150 },
        { status: 422, statusText: 'Unprocessable Entity' },
      );

    expect(comp.success()).toBeNull();
    expect(comp.error()).toEqual({
      message: 'Insufficient funds.',
      detail: 'Balance would be -400.00, below the overdraft limit of 50.00.',
    });
    expect(comp.form.controls.amount.value).toBe(500);

    fixture.detectChanges();
    const alert: HTMLElement = fixture.nativeElement.querySelector('[data-cy="transferResult"]');
    expect(alert.classList).toContain('alert-danger');
    expect(alert.textContent).toContain('Insufficient funds.');
  });

  it('should fall back to the problem detail when the message key is not translated', () => {
    flushAccounts();
    comp.form.patchValue({ toAccountId: 3, amount: 1 });

    comp.submit();
    httpMock
      .expectOne({ method: 'POST' })
      .flush({ message: 'error.sameaccount', detail: 'Source and target must differ' }, { status: 400, statusText: 'Bad Request' });

    expect(comp.error()?.message).toBe('Source and target must differ');
  });
});
