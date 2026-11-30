import { MockInstance, afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap } from '@angular/router';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faCheck, faEye, faPencilAlt, faPlus, faSort, faSortDown, faSortUp, faSync, faTimes } from '@fortawesome/free-solid-svg-icons';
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
              }),
            ),
            snapshot: {
              queryParams: {},
              queryParamMap: convertToParamMap({
                page: '1',
                size: '1',
                sort: 'id,desc',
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
    library.addIcons(faCheck, faEye, faPencilAlt, faPlus, faSort, faSortDown, faSortUp, faSync, faTimes);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    httpMock.verify();
  });

  it('should call load all on init', async () => {
    // WHEN
    TestBed.tick();
    const req = httpMock.expectOne({ method: 'GET' });
    req.flush([{ id: 13822 }], { headers: { link: '<http://localhost/api/foo?page=1&size=20>; rel="next"' } });
    await vi.runAllTimersAsync();

    // THEN
    expect(comp.isLoading()).toEqual(false);
    expect(comp.recurringOperations()[0]).toEqual(expect.objectContaining({ id: 13822 }));
  });

  it('should render debits in red, a frequency badge and muted inactive rows', async () => {
    // WHEN
    TestBed.tick();
    const req = httpMock.expectOne({ method: 'GET' });
    req.flush([
      { id: 1, amount: -950, frequency: 'MONTHLY', startDate: '2026-11-01', nextRunDate: '2026-12-01', active: true },
      { id: 2, amount: 5, frequency: 'DAILY', startDate: '2026-01-01', endDate: '2026-06-30', nextRunDate: '2026-07-01', active: false },
    ]);
    await vi.runAllTimersAsync();
    fixture.detectChanges();

    // THEN
    const rows: HTMLElement[] = Array.from(fixture.nativeElement.querySelectorAll('[data-cy="entityTable"]'));
    expect(rows).toHaveLength(2);
    expect(rows[0].querySelector('[data-cy="amount"]')!.classList).toContain('text-danger');
    expect(rows[0].querySelector('[data-cy="frequency"]')!.className).toContain('bg-primary');
    expect(rows[0].classList).not.toContain('text-muted');
    expect(rows[1].querySelector('[data-cy="amount"]')!.classList).toContain('text-success');
    expect(rows[1].querySelector('[data-cy="frequency"]')!.className).toContain('bg-secondary');
    expect(rows[1].classList).toContain('text-muted');
  });

  it('should pick the prototype badge colour per frequency', () => {
    expect(comp.frequencyBadgeClass('MONTHLY')).toBe('bg-primary');
    expect(comp.frequencyBadgeClass('WEEKLY')).toBe('bg-info text-dark');
    expect(comp.frequencyBadgeClass('DAILY')).toBe('bg-secondary');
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

  it('should calculate the sort attribute for an id', () => {
    // WHEN
    TestBed.tick();
    httpMock.expectOne({ method: 'GET' });

    // THEN
    expect(service.recurringOperationsParams()).toMatchObject({ sort: ['id,desc'] });
  });

  it('should infinite scroll', async () => {
    // GIVEN
    TestBed.tick();
    let req = httpMock.expectOne({ method: 'GET' });
    req.flush([{ id: 13822 }], { headers: { link: '<http://localhost/api/foo?page=1&size=20>; rel="next"' } });
    await vi.runAllTimersAsync();
    expect(comp.recurringOperations()).toHaveLength(1);
    expect(comp.recurringOperations()[0]).toEqual(expect.objectContaining({ id: 13822 }));

    // WHEN
    comp.loadNextPage();
    TestBed.tick();
    expect(service.recurringOperationsParams()).toMatchObject({ page: '1' });
    req = httpMock.expectOne({ method: 'GET' });
    req.flush([{ id: 5986 }], {
      headers: { link: '<http://localhost/api/foo?page=0&size=20>; rel="prev",<http://localhost/api/foo?page=2&size=20>; rel="next"' },
    });
    await vi.runAllTimersAsync();
    expect(comp.recurringOperations()).toHaveLength(2);
    expect(comp.recurringOperations()[1]).toEqual(expect.objectContaining({ id: 5986 }));

    comp.loadNextPage();
    TestBed.tick();
    expect(service.recurringOperationsParams()).toMatchObject({ page: '2' });
    req = httpMock.expectOne({ method: 'GET' });
    req.flush([{ id: 5986 }], {
      headers: { link: '<http://localhost/api/foo?page=0&size=20>; rel="prev",<http://localhost/api/foo?page=2&size=20>; rel="next"' },
    });
    await vi.runAllTimersAsync();
    expect(comp.recurringOperations()).toHaveLength(2);
    expect(comp.recurringOperations()[1]).toEqual(expect.objectContaining({ id: 5986 }));
  });

  describe('delete', () => {
    let ngbModal: NgbModal;
    let deleteModalMock: any;

    beforeEach(() => {
      deleteModalMock = { componentInstance: {}, closed: new Subject() };
      // NgbModal is not a singleton using TestBed.inject.
      // ngbModal = TestBed.inject(NgbModal);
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
