import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faExchangeAlt } from '@fortawesome/free-solid-svg-icons';
import { provideTranslateService } from '@ngx-translate/core';

import { IBankAccount } from 'app/entities/bank-account/bank-account.model';

import { Transfer } from './transfer';

describe('Transfer Component', () => {
  let fixture: ComponentFixture<Transfer>;
  let comp: Transfer;
  let httpMock: HttpTestingController;

  const accounts: IBankAccount[] = [
    { id: 1, name: 'Main checking', balance: 1240.5, overdraftLimit: 200 },
    { id: 2, name: 'Savings', balance: 8000, overdraftLimit: 0 },
  ];

  const element = (dataCy: string): HTMLElement | null =>
    (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>(`[data-cy="${dataCy}"]`);

  const flushAccounts = (body: IBankAccount[] = accounts): void => {
    httpMock.expectOne({ method: 'GET', url: 'api/bank-accounts' }).flush(body);
    fixture.detectChanges();
  };

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideTranslateService(), provideHttpClientTesting()] });
    TestBed.inject(FaIconLibrary).addIcons(faExchangeAlt);
    httpMock = TestBed.inject(HttpTestingController);
    fixture = TestBed.createComponent(Transfer);
    comp = fixture.componentInstance;
    fixture.detectChanges();
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should load the accounts of the user', () => {
    flushAccounts();

    expect(comp.accounts()).toHaveLength(2);
    expect(fixture.nativeElement.querySelectorAll('[data-cy="transferFrom"] option')).toHaveLength(3);
  });

  it('should show the available amount of the source account (balance + overdraft)', () => {
    flushAccounts();

    comp.transferForm.controls.fromAccountId.setValue(1);
    fixture.detectChanges();

    expect(comp.available()).toBe(1440.5);
    expect(element('transferAvailable')!.textContent).toContain('1,440.50');
  });

  it('should disable the source account in the target list and clear a clashing target', () => {
    flushAccounts();
    comp.transferForm.controls.toAccountId.setValue(1);

    comp.transferForm.controls.fromAccountId.setValue(1);
    fixture.detectChanges();

    expect(comp.transferForm.controls.toAccountId.value).toBeNull();
    const targetOptions: HTMLOptionElement[] = Array.from(fixture.nativeElement.querySelectorAll('[data-cy="transferTo"] option'));
    expect(targetOptions.find(option => option.textContent.includes('Main checking'))!.disabled).toBe(true);
    expect(targetOptions.find(option => option.textContent.includes('Savings'))!.disabled).toBe(false);
  });

  it('should only allow a positive amount with at most 2 decimals', () => {
    flushAccounts();
    const amount = comp.transferForm.controls.amount;

    amount.setValue(0);
    expect(amount.errors?.min).toBeTruthy();
    amount.setValue(1.234);
    expect(amount.errors?.pattern).toBeTruthy();
    amount.setValue(100.5);
    expect(amount.errors).toBeNull();
  });

  it('should post the transfer and show both new balances', () => {
    flushAccounts();
    comp.transferForm.setValue({ fromAccountId: 1, toAccountId: 2, amount: 100, description: '  ' });

    comp.submit();
    expect(comp.isSaving()).toBe(true);
    const req = httpMock.expectOne({ method: 'POST', url: 'api/transfers' });
    expect(req.request.body).toEqual({ fromAccountId: 1, toAccountId: 2, amount: 100, description: null });
    req.flush({
      transferRef: 'ref',
      debit: { id: 10, amount: -100, bankAccount: { id: 1 } },
      credit: { id: 11, amount: 100, bankAccount: { id: 2 } },
      fromBalance: 1140.5,
      toBalance: 8100,
    });
    // balances are reloaded
    flushAccounts([
      { ...accounts[0], balance: 1140.5 },
      { ...accounts[1], balance: 8100 },
    ]);

    expect(comp.isSaving()).toBe(false);
    expect(element('transferSuccess')).not.toBeNull();
    expect(element('transferFromBalance')!.textContent).toBe('1140.5');
    expect(element('transferToBalance')!.textContent).toBe('8100');
  });

  it('should keep the form and show no success when the server rejects the transfer', () => {
    flushAccounts();
    comp.transferForm.setValue({ fromAccountId: 2, toAccountId: 1, amount: 9000, description: null });

    comp.submit();
    httpMock
      .expectOne({ method: 'POST', url: 'api/transfers' })
      .flush(
        { message: 'error.insufficientfunds', detail: 'Operation would take balance of ...' },
        { status: 400, statusText: 'Bad Request' },
      );
    fixture.detectChanges();

    expect(comp.isSaving()).toBe(false);
    expect(comp.result()).toBeNull();
    expect(element('transferSuccess')).toBeNull();
    expect(comp.transferForm.controls.amount.value).toBe(9000);
  });

  it('should clear the amount to make another transfer', () => {
    comp.result.set({ transferRef: 'ref', debit: { id: 1 }, credit: { id: 2 }, fromBalance: 1, toBalance: 2 });
    comp.transferForm.setValue({ fromAccountId: 1, toAccountId: 2, amount: 5, description: 'x' });

    comp.makeAnother();

    expect(comp.result()).toBeNull();
    expect(comp.transferForm.controls.amount.value).toBeNull();
    expect(comp.transferForm.controls.fromAccountId.value).toBe(1);
    flushAccounts();
  });
});
