import { Component, DestroyRef, inject, input, OnInit, signal } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { toApiError } from '../../../core/http/api-error';
import { Media } from '../../../core/models/media';
import { MediaService } from '../../../core/services/media';
import { ALLOWED_IMAGE_TYPES, checkImageFile } from '../../../core/utils/image-file';

// Unique heading id per instance: the media page shows one of these per product
let nextId = 0;

// The images of one product: preview before upload, upload, remove (R-FE-05, R-FE-08, R-FE-09).
// Used on the product's edit page and, once per product, on the media page (/seller/media).
@Component({
  selector: 'app-product-images',
  imports: [MatIconModule, MatProgressSpinnerModule],
  templateUrl: './product-images.html',
  styleUrl: './product-images.scss',
})
export class ProductImages implements OnInit {
  private readonly mediaService = inject(MediaService);
  private readonly snackBar = inject(MatSnackBar);

  readonly productId = input.required<string>();
  readonly heading = input('Images');

  protected readonly titleId = `images-title-${nextId++}`;

  protected readonly accept = ALLOWED_IMAGE_TYPES.join(',');
  protected readonly images = signal<Media[]>([]);
  protected readonly loading = signal(true);
  // The chosen file and its local preview, shown until the seller uploads or cancels
  protected readonly selected = signal<{ file: File; previewUrl: string } | null>(null);
  protected readonly uploading = signal(false);
  protected readonly removingId = signal<string | null>(null);

  constructor() {
    inject(DestroyRef).onDestroy(() => this.clearSelection());
  }

  ngOnInit(): void {
    this.mediaService.getProductImages(this.productId()).subscribe({
      next: (images) => {
        this.images.set(images);
        this.loading.set(false);
      },
      error: (error: unknown) => {
        this.loading.set(false);
        this.showError(toApiError(error).message);
      },
    });
  }

  protected onFileChosen(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = ''; // choosing the same file again still triggers a change
    if (!file) {
      return;
    }
    const problem = checkImageFile(file);
    if (problem) {
      this.showError(problem);
      return;
    }
    this.clearSelection();
    this.selected.set({ file, previewUrl: URL.createObjectURL(file) });
  }

  protected upload(): void {
    const selection = this.selected();
    if (!selection) {
      return;
    }
    this.uploading.set(true);
    this.mediaService.uploadProductImage(selection.file, this.productId()).subscribe({
      next: (media) => {
        this.images.update((list) => [...list, media]);
        this.uploading.set(false);
        this.clearSelection();
        this.snackBar.open('Image uploaded.', undefined, {
          duration: 3000,
          panelClass: 'snackbar-success',
        });
      },
      error: (error: unknown) => {
        this.uploading.set(false);
        this.showError(
          toApiError(error, { 503: 'Image storage is unavailable. Please try again later.' })
            .message,
        );
      },
    });
  }

  protected cancel(): void {
    this.clearSelection();
  }

  protected remove(image: Media): void {
    if (!confirm('Remove this image?')) {
      return;
    }
    this.removingId.set(image.id);
    this.mediaService.delete(image.id).subscribe({
      next: () => {
        this.images.update((list) => list.filter((item) => item.id !== image.id));
        this.removingId.set(null);
        this.snackBar.open('Image removed.', undefined, {
          duration: 3000,
          panelClass: 'snackbar-success',
        });
      },
      error: (error: unknown) => {
        this.removingId.set(null);
        this.showError(toApiError(error).message);
      },
    });
  }

  private clearSelection(): void {
    const selection = this.selected();
    if (selection) {
      URL.revokeObjectURL(selection.previewUrl);
    }
    this.selected.set(null);
  }

  private showError(message: string): void {
    this.snackBar.open(message, 'Close', { duration: 6000, panelClass: 'snackbar-error' });
  }
}
