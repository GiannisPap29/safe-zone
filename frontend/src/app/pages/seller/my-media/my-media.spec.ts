import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from '../../../core/services/auth';
import { MediaService } from '../../../core/services/media';
import { ProductService } from '../../../core/services/product';
import { MyMedia } from './my-media';

describe('MyMedia', () => {
  let fixture: ComponentFixture<MyMedia>;
  let element: HTMLElement;
  const getProductsOf = vi.fn();
  const getProductImages = vi.fn();

  async function render(): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [MyMedia],
      providers: [
        provideRouter([]),
        { provide: ProductService, useValue: { getProductsOf } },
        { provide: MediaService, useValue: { getProductImages } },
        { provide: AuthService, useValue: { currentSession: () => ({ userId: 's1' }) } },
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(MyMedia);
    element = fixture.nativeElement;
    await fixture.whenStable();
  }

  beforeEach(() => {
    getProductsOf.mockReset();
    getProductImages.mockReset().mockReturnValue(of([]));
  });

  it("shows an image manager for each of the seller's products", async () => {
    getProductsOf.mockReturnValue(
      of([
        {
          id: 'p1',
          name: 'Lamp',
          description: null,
          price: 20,
          quantity: 1,
          userId: 's1',
          imageUrls: [],
        },
        {
          id: 'p2',
          name: 'Chair',
          description: null,
          price: 80,
          quantity: 1,
          userId: 's1',
          imageUrls: [],
        },
      ]),
    );
    await render();

    expect(getProductsOf).toHaveBeenCalledWith('s1');
    const headings = Array.from(element.querySelectorAll('app-product-images h2')).map((h) =>
      h.textContent?.trim(),
    );
    expect(headings).toEqual(['Lamp', 'Chair']);
    expect(getProductImages).toHaveBeenCalledWith('p1');
    expect(getProductImages).toHaveBeenCalledWith('p2');
    // each heading has its own id, so each section is labelled correctly
    const ids = Array.from(element.querySelectorAll('app-product-images h2')).map((h) => h.id);
    expect(new Set(ids).size).toBe(2);
  });

  it('asks to add a product first when the seller has none', async () => {
    getProductsOf.mockReturnValue(of([]));
    await render();

    expect(element.textContent).toContain('Add a product first');
    expect(element.querySelector('a[href="/seller/products/new"]')).not.toBeNull();
  });

  it('shows the error with a retry button', async () => {
    getProductsOf.mockReturnValue(throwError(() => new Error('down')));
    await render();

    expect(element.querySelector('[role="alert"]')).not.toBeNull();
    expect(element.querySelector('[role="alert"] button')?.textContent).toContain('Try again');
  });
});
