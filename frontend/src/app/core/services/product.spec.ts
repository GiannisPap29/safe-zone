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
    service.getProductsOf('s1').subscribe();
    http.expectOne('/api/products?userId=s1').flush([]);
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
