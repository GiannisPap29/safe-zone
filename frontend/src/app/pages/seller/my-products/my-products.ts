import { CurrencyPipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { toApiError } from '../../../core/http/api-error';
import { Product } from '../../../core/models/product';
import { AuthService } from '../../../core/services/auth';
import { ProductService } from '../../../core/services/product';

// Seller dashboard: the signed-in seller's products, with edit and delete (R-FE-04)
@Component({
  selector: 'app-my-products',
  imports: [CurrencyPipe, RouterLink, MatIconModule],
  templateUrl: './my-products.html',
  styleUrl: './my-products.scss',
})
export class MyProducts {
  private readonly productService = inject(ProductService);
  private readonly auth = inject(AuthService);
  private readonly snackBar = inject(MatSnackBar);

  protected readonly products = signal<Product[]>([]);
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');
  // Id of the product being deleted, to disable its button
  protected readonly deletingId = signal<string | null>(null);

  constructor() {
    this.load();
  }

  protected load(): void {
    const userId = this.auth.currentSession()?.userId;
    if (!userId) {
      return;
    }
    this.loading.set(true);
    this.errorMessage.set('');
    this.productService.getProductsOf(userId).subscribe({
      next: (products) => {
        this.products.set(products);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.errorMessage.set(toApiError(error).message);
        this.loading.set(false);
      },
    });
  }

  protected remove(product: Product): void {
    if (!confirm(`Delete "${product.name}"? Its images are deleted too.`)) {
      return;
    }
    this.deletingId.set(product.id);
    this.productService.delete(product.id).subscribe({
      next: () => {
        this.products.update((list) => list.filter((item) => item.id !== product.id));
        this.deletingId.set(null);
        this.snackBar.open('Product deleted.', undefined, {
          duration: 3000,
          panelClass: 'snackbar-success',
        });
      },
      error: (error: unknown) => {
        this.deletingId.set(null);
        this.snackBar.open(toApiError(error).message, undefined, {
          duration: 5000,
          panelClass: 'snackbar-error',
        });
      },
    });
  }
}
