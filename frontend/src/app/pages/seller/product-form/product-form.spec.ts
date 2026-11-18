import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { MediaService } from '../../../core/services/media';
import { ProductService } from '../../../core/services/product';
import { ProductForm } from './product-form';

describe('ProductForm', () => {
  let fixture: ComponentFixture<ProductForm>;
  let element: HTMLElement;
  const service = { getProduct: vi.fn(), create: vi.fn(), update: vi.fn() };

  async function render(id: string | null): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [ProductForm],
      providers: [
        provideRouter([]),
        { provide: ProductService, useValue: service },
        { provide: MediaService, useValue: { getProductImages: () => of([]) } },
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
        {
          provide: ActivatedRoute,
          useValue: { snapshot: { paramMap: convertToParamMap(id ? { id } : {}) } },
        },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(ProductForm);
    element = fixture.nativeElement;
    await fixture.whenStable();
  }

  function type(selector: string, value: string): void {
    const input = element.querySelector<HTMLInputElement | HTMLTextAreaElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  function submit(): void {
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  beforeEach(() => Object.values(service).forEach((fn) => fn.mockReset()));

  it('shows the validation rules and does not call the API', async () => {
    await render(null);
    type('input[formControlName="name"]', '   ');
    type('input[formControlName="price"]', '0');
    type('input[formControlName="quantity"]', '-1');
    submit();

    expect(service.create).not.toHaveBeenCalled();
    expect(element.textContent).toContain('Name is required');
    expect(element.textContent).toContain('Price must be greater than 0');
    expect(element.textContent).toContain("Quantity can't be negative");
  });

  it('creates a product and opens its edit page to add images', async () => {
    await render(null);
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    service.create.mockReturnValue(of({ id: 'p1' }));

    type('input[formControlName="name"]', ' Lamp ');
    type('textarea[formControlName="description"]', 'LED lamp');
    type('input[formControlName="price"]', '19.99');
    type('input[formControlName="quantity"]', '3');
    submit();

    expect(service.create).toHaveBeenCalledWith({
      name: 'Lamp',
      description: 'LED lamp',
      price: 19.99,
      quantity: 3,
    });
    expect(navigate).toHaveBeenCalledWith(['/seller/products', 'p1', 'edit']);
  });

  it('loads the product when editing and saves with PUT', async () => {
    service.getProduct.mockReturnValue(
      of({
        id: 'p1',
        name: 'Lamp',
        description: null,
        price: 20,
        quantity: 2,
        userId: 's1',
        imageUrls: [],
      }),
    );
    service.update.mockReturnValue(of({ id: 'p1' }));
    await render('p1');
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);

    expect(element.querySelector<HTMLInputElement>('input[formControlName="name"]')!.value).toBe(
      'Lamp',
    );
    type('input[formControlName="price"]', '25');
    submit();

    expect(service.update).toHaveBeenCalledWith('p1', {
      name: 'Lamp',
      description: '',
      price: 25,
      quantity: 2,
    });
    expect(navigate).toHaveBeenCalledWith('/seller/products');
  });

  it("explains when the product can't be edited (404)", async () => {
    service.getProduct.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    await render('missing');

    expect(element.querySelector('[role="alert"]')?.textContent).toContain('does not exist');
    expect(element.querySelector('form')).toBeNull();
  });
});
