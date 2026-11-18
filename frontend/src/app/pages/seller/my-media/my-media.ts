import { Component, inject, signal } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { RouterLink } from '@angular/router';
import { toApiError } from '../../../core/http/api-error';
import { Product } from '../../../core/models/product';
import { AuthService } from '../../../core/services/auth';
import { ProductService } from '../../../core/services/product';
import { ProductImages } from '../product-images/product-images';

// Media management view (R-FE-08): the images of all the seller's products in one place
@Component({
  selector: 'app-my-media',
  imports: [RouterLink, MatIconModule, ProductImages],
  templateUrl: './my-media.html',
  styleUrl: './my-media.scss',
})
export class MyMedia {
  private readonly productService = inject(ProductService);
  private readonly auth = inject(AuthService);

  protected readonly products = signal<Product[]>([]);
  protected readonly loading = signal(true);
  protected readonly errorMessage = signal('');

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
}
