import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from '../../../core/services/auth';
import { ProductService } from '../../../core/services/product';
import { MyProducts } from './my-products';

describe('MyProducts', () => {
  let fixture: ComponentFixture<MyProducts>;
  let element: HTMLElement;
  const getProductsOf = vi.fn();
  const deleteProduct = vi.fn();
  const products = [
    {
      id: 'p1',
      name: 'Lamp',
      description: 'LED',
      price: 20,
      quantity: 2,
      userId: 's1',
      imageUrls: ['/api/media/images/m1'],
    },
    {
      id: 'p2',
      name: 'Chair',
      description: null,
      price: 80,
      quantity: 0,
      userId: 's1',
      imageUrls: [],
    },
  ];

  beforeEach(async () => {
    getProductsOf.mockReset().mockReturnValue(of(products));
    deleteProduct.mockReset();

    await TestBed.configureTestingModule({
      imports: [MyProducts],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { currentSession: () => ({ userId: 's1' }) } },
        { provide: ProductService, useValue: { getProductsOf, delete: deleteProduct } },
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(MyProducts);
    element = fixture.nativeElement;
    await fixture.whenStable();
  });

  afterEach(() => vi.restoreAllMocks());

  it("lists only the signed-in seller's products", () => {
    expect(getProductsOf).toHaveBeenCalledWith('s1');
    expect(element.querySelectorAll('.product-row').length).toBe(2);
    expect(element.textContent).toContain('Lamp');
    // the cover (first linked image) as thumbnail, the initial otherwise
    const rows = element.querySelectorAll('.product-row');
    expect(rows[0].querySelector('img')?.getAttribute('src')).toBe('/api/media/images/m1');
    expect(rows[1].querySelector('.product-initial')?.textContent?.trim()).toBe('C');
  });

  it('deletes a product after confirmation', async () => {
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    deleteProduct.mockReturnValue(of(undefined));

    element.querySelector<HTMLButtonElement>('button[aria-label="Delete Lamp"]')!.click();
    await fixture.whenStable();

    expect(deleteProduct).toHaveBeenCalledWith('p1');
    expect(element.querySelectorAll('.product-row').length).toBe(1);
  });

  it('keeps the product when the deletion is cancelled or fails', async () => {
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false);
    element.querySelector<HTMLButtonElement>('button[aria-label="Delete Lamp"]')!.click();
    expect(deleteProduct).not.toHaveBeenCalled();

    confirmSpy.mockReturnValue(true);
    deleteProduct.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    element.querySelector<HTMLButtonElement>('button[aria-label="Delete Lamp"]')!.click();
    await fixture.whenStable();

    expect(element.querySelectorAll('.product-row').length).toBe(2);
  });
});
