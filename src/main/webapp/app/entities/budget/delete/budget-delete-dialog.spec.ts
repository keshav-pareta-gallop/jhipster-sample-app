import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { FaIconLibrary } from '@fortawesome/angular-fontawesome';
import { faBan, faTimes } from '@fortawesome/free-solid-svg-icons';
import { NgbActiveModal } from '@ng-bootstrap/ng-bootstrap/modal';
import { provideTranslateService } from '@ngx-translate/core';
import { of } from 'rxjs';

import { sampleWithFullData } from '../budget.test-samples';
import { BudgetService } from '../service/budget.service';

import { BudgetDeleteDialog } from './budget-delete-dialog';

describe('Budget Management Delete Component', () => {
  let comp: BudgetDeleteDialog;
  let fixture: ComponentFixture<BudgetDeleteDialog>;
  let service: BudgetService;
  let mockActiveModal: NgbActiveModal;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [NgbActiveModal, provideTranslateService()],
    });
    TestBed.inject(FaIconLibrary).addIcons(faBan, faTimes);
    fixture = TestBed.createComponent(BudgetDeleteDialog);
    comp = fixture.componentInstance;
    service = TestBed.inject(BudgetService);
    mockActiveModal = TestBed.inject(NgbActiveModal);
  });

  describe('template', () => {
    it('should name the budget as "label – month"', () => {
      comp.budget = { ...sampleWithFullData };
      fixture.detectChanges();

      const target: HTMLElement = fixture.nativeElement.querySelector('[data-cy="budgetDeleteTarget"]');
      expect(target.textContent.replaceAll(/\s+/g, ' ').trim()).toBe('Transport – 2027-01');
    });

    it('should escape the label text', () => {
      comp.budget = { ...sampleWithFullData, label: { id: 2, label: '<i>bold</i>' } };
      fixture.detectChanges();

      const target: HTMLElement = fixture.nativeElement.querySelector('[data-cy="budgetDeleteTarget"]');
      expect(target.querySelector('i')).toBeNull();
      expect(target.textContent).toContain('<i>bold</i>');
    });

    it('should render nothing without a budget', () => {
      fixture.detectChanges();

      expect(fixture.nativeElement.querySelector('[data-cy="budgetDeleteTarget"]')).toBeNull();
    });
  });

  describe('confirmDelete', () => {
    it('should call delete service on confirmDelete', () => {
      // GIVEN
      vi.spyOn(service, 'delete').mockReturnValue(of(undefined));
      vi.spyOn(mockActiveModal, 'close');

      // WHEN
      comp.confirmDelete(123);

      // THEN
      expect(service.delete).toHaveBeenCalledWith(123);
      expect(mockActiveModal.close).toHaveBeenCalledWith('deleted');
    });
  });

  describe('cancel', () => {
    it('should not call delete service on cancel', () => {
      // GIVEN
      vi.spyOn(service, 'delete');
      vi.spyOn(mockActiveModal, 'close');
      vi.spyOn(mockActiveModal, 'dismiss');

      // WHEN
      comp.cancel();

      // THEN
      expect(service.delete).not.toHaveBeenCalled();
      expect(mockActiveModal.close).not.toHaveBeenCalled();
      expect(mockActiveModal.dismiss).toHaveBeenCalled();
    });
  });
});
