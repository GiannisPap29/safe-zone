import { Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { toApiError } from '../../../core/http/api-error';
import { ProductService } from '../../../core/services/product';
import { ProductImages } from '../product-images/product-images';

// Name must contain something other than spaces (the backend's @NotBlank)
function notBlank(control: AbstractControl): ValidationErrors | null {
  return typeof control.value === 'string' && control.value.trim() === ''
    ? { required: true }
    : null;
}

// Create (/seller/products/new) and edit (/seller/products/:id/edit) a product (R-FE-04, R-FE-06, R-FE-12)
@Component({
  selector: 'app-product-form',
  imports: [
    ProductImages,
    ReactiveFormsModule,
    RouterLink,
    MatFormFieldModule,
    MatInputModule,
    MatIconModule,
    MatProgressSpinnerModule,
  ],
  templateUrl: './product-form.html',
  styleUrl: './product-form.scss',
})
export class ProductForm {
  private readonly productService = inject(ProductService);
  private readonly router = inject(Router);
  private readonly snackBar = inject(MatSnackBar);

  // null when creating a new product
  protected readonly productId = inject(ActivatedRoute).snapshot.paramMap.get('id');

  // Same rules as product-service's ProductRequest
  protected readonly form = inject(NonNullableFormBuilder).group({
    name: ['', [Validators.required, notBlank, Validators.maxLength(100)]],
    description: ['', Validators.maxLength(1000)],
    price: [null as number | null, [Validators.required, Validators.min(0.01)]],
    quantity: [
      null as number | null,
      [Validators.required, Validators.min(0), Validators.pattern(/^\d+$/)],
    ],
  });

  protected readonly loading = signal(this.productId !== null);
  protected readonly loadError = signal('');
  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly shake = signal(false);

  constructor() {
    if (this.productId) {
      this.productService.getProduct(this.productId).subscribe({
        next: (product) => {
          this.form.setValue({
            name: product.name,
            description: product.description ?? '',
            price: product.price,
            quantity: product.quantity,
          });
          this.loading.set(false);
        },
        error: (error: unknown) => {
          this.loadError.set(
            toApiError(error, { 404: 'This product does not exist any more.' }).message,
          );
          this.loading.set(false);
        },
      });
    }
  }

  protected submit(): void {
    this.errorMessage.set('');
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.nudge();
      return;
    }

    const { name, description, price, quantity } = this.form.getRawValue();
    const request = {
      name: name.trim(),
      description: description.trim(),
      price: Number(price),
      quantity: Number(quantity),
    };
    const call = this.productId
      ? this.productService.update(this.productId, request)
      : this.productService.create(request);

    this.submitting.set(true);
    call.subscribe({
      next: (product) => {
        this.submitting.set(false);
        if (this.productId) {
          this.snackBar.open('Product saved.', undefined, {
            duration: 3000,
            panelClass: 'snackbar-success',
          });
          void this.router.navigateByUrl('/seller/products');
        } else {
          // A new product goes to its edit page, where its images are added
          this.snackBar.open('Product created. Now add its images.', undefined, {
            duration: 4000,
            panelClass: 'snackbar-success',
          });
          void this.router.navigate(['/seller/products', product.id, 'edit']);
        }
      },
      error: (error: unknown) => {
        this.submitting.set(false);
        const apiError = toApiError(error, { 404: 'This product does not exist any more.' });
        // Field errors from the server (400) are shown under their fields
        for (const [field, message] of Object.entries(apiError.fieldErrors)) {
          this.form.get(field)?.setErrors({ server: message });
        }
        this.errorMessage.set(apiError.message);
        this.nudge();
      },
    });
  }

  // Restarts the one-shot shake animation on the form card
  private nudge(): void {
    this.shake.set(false);
    requestAnimationFrame(() => this.shake.set(true));
  }
}
