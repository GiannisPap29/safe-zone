import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ProductService } from './product';

describe('ProductService', () => {
  let service: ProductService;
  let http: HttpTestingController;
  const body = { name: 'Lamp', description: 'LED', price: 20, quantity: 2 };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(ProductService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists one seller’s products with ?userId=', () => {
    const lamp = { id: 'p1', ...body, userId: 's1', imageUrls: [] };
    let products: unknown;
    service.getProductsOf('s1').subscribe((result) => (products = result));
    http.expectOne('/api/products?userId=s1').flush([lamp]);
    expect(products).toEqual([lamp]);
  });

  it('creates, updates and deletes with POST, PUT and DELETE', () => {
    service.create(body).subscribe();
    const create = http.expectOne('/api/products');
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual(body);
    create.flush({});

    service.update('p1', body).subscribe();
    expect(http.expectOne('/api/products/p1').request.method).toBe('PUT');

    service.delete('p1').subscribe();
    expect(http.expectOne('/api/products/p1').request.method).toBe('DELETE');
  });
});
