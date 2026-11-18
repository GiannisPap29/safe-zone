import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { ProductService } from '../../core/services/product';
import { Products } from './products';

describe('Products', () => {
  let component: Products;
  let fixture: ComponentFixture<Products>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Products],
      providers: [
        {
          provide: ProductService,
          useValue: {
            getProducts: () =>
              of([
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
                  description: 'Oak',
                  price: 80,
                  quantity: 0,
                  userId: 's1',
                  imageUrls: [],
                },
              ]),
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Products);
    component = fixture.componentInstance;
    await fixture.whenStable();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('shows the first image of a product, or its initial when it has none', () => {
    const cards: HTMLElement[] = Array.from(
      fixture.nativeElement.querySelectorAll('.product-card'),
    );

    expect(cards.length).toBe(2);
    expect(cards[0].querySelector('img')?.getAttribute('src')).toBe('/api/media/images/m1');
    expect(cards[1].querySelector('img')).toBeNull();
    expect(cards[1].querySelector('.product-initial')?.textContent?.trim()).toBe('C');
  });
});
