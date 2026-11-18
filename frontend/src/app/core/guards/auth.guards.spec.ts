import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  provideRouter,
  Router,
  RouterStateSnapshot,
  UrlTree,
} from '@angular/router';
import { fakeJwt } from '../testing/jwt';
import { authGuard, guestGuard, roleGuard } from './auth.guards';

describe('auth guards', () => {
  const route = {} as ActivatedRouteSnapshot;
  const state = { url: '/seller/products' } as RouterStateSnapshot;

  function setup(role: 'CLIENT' | 'SELLER' | null): Router {
    localStorage.clear();
    if (role) {
      localStorage.setItem(
        'market.session',
        JSON.stringify({ token: fakeJwt(3600), userId: 'u1', email: 'a@example.com', role }),
      );
    }
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideRouter([])] });
    return TestBed.inject(Router);
  }

  function run<T>(guard: () => T): T {
    return TestBed.runInInjectionContext(guard);
  }

  afterEach(() => localStorage.clear());

  it('authGuard sends signed-out users to sign-in with a return URL', () => {
    const router = setup(null);
    const result = run(() => authGuard(route, state)) as UrlTree;

    expect(router.serializeUrl(result)).toBe('/login?returnUrl=%2Fseller%2Fproducts');
  });

  it('authGuard lets signed-in users through', () => {
    setup('CLIENT');
    expect(run(() => authGuard(route, state))).toBe(true);
  });

  it('roleGuard only lets the given role through', () => {
    const router = setup('CLIENT');
    const result = run(() => roleGuard('SELLER')(route, state)) as UrlTree;

    expect(router.serializeUrl(result)).toBe('/products');
  });

  it('roleGuard lets a seller into seller pages', () => {
    setup('SELLER');
    expect(run(() => roleGuard('SELLER')(route, state))).toBe(true);
  });

  it('guestGuard keeps signed-in users away from sign-in and sign-up', () => {
    const router = setup('SELLER');
    const result = run(() => guestGuard(route, state)) as UrlTree;

    expect(router.serializeUrl(result)).toBe('/products');
  });
});
