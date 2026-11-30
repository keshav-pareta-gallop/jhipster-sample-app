import { MockInstance, afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faEye, faPencilAlt, faPlus, faSort, faSortDown, faSortUp, faSync, faTimes } from '@fortawesome/free-solid-svg-icons';
import { NgbModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { provideTranslateService } from '@ngx-translate/core';
import { Subject, of } from 'rxjs';

import { sampleWithRequiredData } from '../recurring-operation.test-samples';
import { RecurringOperationService } from '../service/recurring-operation.service';

import { RecurringOperation } from './recurring-operation';

vi.useFakeTimers();

describe('RecurringOperation Management Component', () => {
  let httpMock: HttpTestingController;
  let comp: RecurringOperation;
  let fixture: ComponentFixture<RecurringOperation>;
  let service: RecurringOperationService;
  let routerNavigateSpy: MockInstance;

  const flushAccounts = (): void => {
    httpMock.expectOne(req => req.url.endsWith('api/bank-accounts')).flush([{ id: 7, name: 'Current account' }]);
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            data: of({
              defaultSort: 'id,asc',
            }),
            queryParamMap: of(
              convertToParamMap({
                page: '1',
                size: '1',
                sort: 'id,desc',
                bankAccountId: '7',
              }),
            ),
            snapshot: {
              queryParams: {},
              queryParamMap: convertToParamMap({
                page: '1',
                size: '1',
                sort: 'id,desc',
                bankAccountId: '7',
              }),
            },
          },
        },
      ],
    });

    fixture = TestBed.createComponent(RecurringOperation);
    comp = fixture.componentInstance;
    service = TestBed.inject(RecurringOperationService);
    routerNavigateSpy = vi.spyOn(comp.router, 'navigate');

    const library = TestBed.inject(FaIconLibrary);
    library.addIcons(faEye, faPencilAlt, faPlus, faSort, faSortDown, faSortUp, faSync, faTimes);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    // the account filter options are requested once on construction
    httpMock.match(r => r.url.endsWith('api/bank-accounts')).forEach(r => r.flush([]));
    TestBed.resetTestingModule();
    httpMock.verify();
  });

  it('should call load all on init and load the account filter options', async () => {
    // WHEN
    TestBed.tick();
    flushAccounts();
    const req = httpMock.expectOne(r => r.url.endsWith('api/recurring-operations'));
    req.flush([{ id: 13822, startDate: '2026-01-31' }], { headers: { 'X-Total-Count': '1' } });
    await vi.runAllTimersAsync();

    // THEN
    expect(comp.isLoading()).toEqual(false);
    expect(comp.recurringOperations()[0]).toEqual(expect.objectContaining({ id: 13822 }));
    expect(comp.recurringOperations()[0].startDate?.format('YYYY-MM-DD')).toEqual('2026-01-31');
    expect(comp.totalItems()).toEqual(1);
    expect(comp.bankAccounts()).toEqual([{ id: 7, name: 'Current account' }]);
  });

  it('should send the bank account filter, page and sort to the backend', () => {
    // WHEN
    TestBed.tick();
    flushAccounts();
    const req = httpMock.expectOne(r => r.url.endsWith('api/recurring-operations'));

    // THEN
    expect(req.request.params.get('bankAccountId')).toEqual('7');
    expect(req.request.params.get('page')).toEqual('0');
    expect(service.recurringOperationsParams()).toMatchObject({ sort: ['id,desc'], bankAccountId: 7 });
  });

  describe('trackId', () => {
    it('should forward to recurringOperationService', () => {
      const entity = { id: 13822 };
      vi.spyOn(service, 'getRecurringOperationIdentifier');
      const id = comp.trackId(entity);
      expect(service.getRecurringOperationIdentifier).toHaveBeenCalledWith(entity);
      expect(id).toBe(entity.id);
    });
  });

  it('should calculate the sort attribute for a non-id attribute', () => {
    // WHEN
    comp.navigateToWithComponentValues({ predicate: 'non-existing-column', order: 'asc' });

    // THEN
    expect(routerNavigateSpy).toHaveBeenLastCalledWith(
      expect.anything(),
      expect.objectContaining({
        queryParams: expect.objectContaining({
          sort: ['non-existing-column,asc'],
        }),
      }),
    );
  });

  it('should navigate to a page keeping the filter', () => {
    TestBed.tick();
    httpMock.expectOne(r => r.url.endsWith('api/recurring-operations'));
    comp.navigateToPage(2);
    expect(routerNavigateSpy).toHaveBeenLastCalledWith(
      expect.anything(),
      expect.objectContaining({ queryParams: expect.objectContaining({ page: 2, bankAccountId: 7 }) }),
    );
  });

  it('should reset to page 1 when the account filter changes', () => {
    comp.filterByBankAccount(null);
    expect(routerNavigateSpy).toHaveBeenLastCalledWith(
      expect.anything(),
      expect.objectContaining({ queryParams: expect.objectContaining({ page: 1, bankAccountId: null }) }),
    );
  });

  it('should toggle active through a PATCH and reload', () => {
    vi.spyOn(service, 'partialUpdate').mockReturnValue(of({ id: 5, active: false }));
    vi.spyOn(comp, 'load');

    comp.toggleActive({ id: 5, active: true });

    expect(service.partialUpdate).toHaveBeenCalledWith({ id: 5, active: false });
    expect(comp.load).toHaveBeenCalled();
  });

  describe('delete', () => {
    let ngbModal: NgbModal;
    let deleteModalMock: any;

    beforeEach(() => {
      deleteModalMock = { componentInstance: {}, closed: new Subject() };
      // NgbModal is not a singleton using TestBed.inject.
      ngbModal = (comp as unknown as { modalService: NgbModal }).modalService;
      vi.spyOn(ngbModal, 'open').mockReturnValue(deleteModalMock);
    });

    it('on confirm should call load', () => {
      // GIVEN
      vi.spyOn(comp, 'load');

      // WHEN
      comp.delete(sampleWithRequiredData);
      deleteModalMock.closed.next('deleted');

      // THEN
      expect(ngbModal.open).toHaveBeenCalled();
      expect(comp.load).toHaveBeenCalled();
    });

    it('on dismiss should call load', () => {
      // GIVEN
      vi.spyOn(comp, 'load');

      // WHEN
      comp.delete(sampleWithRequiredData);
      deleteModalMock.closed.next();

      // THEN
      expect(ngbModal.open).toHaveBeenCalled();
      expect(comp.load).not.toHaveBeenCalled();
    });
  });
});
