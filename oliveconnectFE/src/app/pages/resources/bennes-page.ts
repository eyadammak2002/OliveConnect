import { TranslatePipe, TranslateEnumPipe, LocaleNumberPipe } from '../../i18n/i18n.pipes';
import { translate } from '../../i18n/i18n.service';
import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';

import { BenneService } from '../../services/benne.service';
import {
  Benne,
  BenneRequest,
  BenneType,
  BENNE_TYPES
} from '../../models/benne.model';

@Component({
  selector: 'app-bennes-page',
  standalone: true,
  imports: [TranslatePipe, TranslateEnumPipe, LocaleNumberPipe, CommonModule, FormsModule, ReactiveFormsModule],
  templateUrl: './bennes-page.html',
  styleUrl: './resources-shared.css',
})
export class BennesPage implements OnInit {
  bennes: Benne[] = [];
  benneTypes = BENNE_TYPES;
  loading = false;
  saving = false;
  errorMessage = '';
  successMessage = '';

  editingId: string | null = null;
  filterAvailable: string = 'all';

  form;

  constructor(
    private benneService: BenneService,
    private fb: FormBuilder
  ) {
    this.form = this.fb.group({
      reference: ['', Validators.required],
      type: ['', Validators.required],
      capacity: [null as number | null, [Validators.required, Validators.min(1)]],
      registrationNumber: [''],
      available: [true],
    });
  }

  ngOnInit(): void {
    this.loadBennes();
  }
  toggleAvailability(benne: Benne): void {
    this.errorMessage = '';

    this.benneService.update(benne.id, {
      reference: benne.reference,
      type: benne.type,
      capacity: benne.capacity,
      registrationNumber: benne.registrationNumber ?? '',
      available: !benne.available,
    }).subscribe({
      next: () => this.loadBennes(),
      error: () => {
        this.errorMessage = 'res.bennes.toggleErr';
      },
    });
  }
  loadBennes(): void {
    this.loading = true;
    this.errorMessage = '';

    this.benneService.findAll().subscribe({
      next: (data) => {
        this.bennes = data;
        this.loading = false;
      },
      error: () => {
        this.errorMessage = 'res.bennes.loadErr';
        this.loading = false;
      },
    });
  }

  get filteredBennes(): Benne[] {
    if (this.filterAvailable === 'all') {
      return this.bennes;
    }

    const available = this.filterAvailable === 'true';

    return this.bennes.filter((benne) => benne.available === available);
  }

  get availableCount(): number {
    return this.bennes.filter((benne) => benne.available).length;
  }

  get unavailableCount(): number {
    return this.bennes.filter((benne) => !benne.available).length;
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    const request: BenneRequest = {
      reference: this.form.value.reference!.trim(),
      type: this.form.value.type!.trim() as BenneType,
      capacity: Number(this.form.value.capacity),
      registrationNumber: this.form.value.registrationNumber?.trim() || null,
      available: this.form.value.available ?? true,
    };

    this.saving = true;
    this.errorMessage = '';
    this.successMessage = '';

    if (this.editingId) {
      this.benneService.update(this.editingId, request).subscribe({
        next: () => {
          this.successMessage = 'res.bennes.updated';
          this.resetForm();
          this.loadBennes();
          this.saving = false;
        },
        error: () => {
          this.errorMessage = 'res.bennes.updateErr';
          this.saving = false;
        },
      });
    } else {
      this.benneService.create(request).subscribe({
        next: () => {
          this.successMessage = 'res.bennes.added';
          this.resetForm();
          this.loadBennes();
          this.saving = false;
        },
        error: () => {
          this.errorMessage = 'res.bennes.addErr';
          this.saving = false;
        },
      });
    }
  }

  editBenne(benne: Benne): void {
    this.editingId = benne.id;
    this.successMessage = '';
    this.errorMessage = '';

    this.form.patchValue({
      reference: benne.reference,
      type: benne.type,
      capacity: benne.capacity,
      registrationNumber: benne.registrationNumber ?? '',
      available: benne.available,
    });
  }

  deleteBenne(benne: Benne): void {
    if (!confirm(translate('res.bennes.confirmDelete', { ref: benne.reference }))) {
      return;
    }

    this.errorMessage = '';
    this.successMessage = '';

    this.benneService.delete(benne.id).subscribe({
      next: () => {
        this.successMessage = 'res.bennes.deleted';

        if (this.editingId === benne.id) {
          this.resetForm();
        }

        this.loadBennes();
      },
      error: () => {
        this.errorMessage = 'res.bennes.deleteErr';
      },
    });
  }

  resetForm(): void {
    this.editingId = null;

    this.form.reset({
      reference: '',
      type: '',
      capacity: null,
      registrationNumber: '',
      available: true,
    });
  }
}