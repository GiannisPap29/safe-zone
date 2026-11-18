import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { fakeJwt } from '../testing/jwt';
import { AuthService, isExpired } from './auth';

describe('AuthService', () => {
  let http: HttpTestingController;

  function createService(): AuthService {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    http = TestBed.inject(HttpTestingController);
    return TestBed.inject(AuthService);
  }

  beforeEach(() => localStorage.clear());
  afterEach(() => http.verify());

  it('registers with POST /api/auth/register', () => {
    const service = createService();
    const request = {
      name: 'Ana',
      email: 'ana@example.com',
      password: 'secret123',
      role: 'SELLER' as const,
    };
    service.register(request).subscribe();

    const call = http.expectOne('/api/auth/register');
    expect(call.request.method).toBe('POST');
    expect(call.request.body).toEqual(request);
    call.flush({ id: 'u1', name: 'Ana', email: 'ana@example.com', role: 'SELLER' });
  });

  it('keeps the session in localStorage after login and clears it on logout', () => {
    const service = createService();
    const token = fakeJwt(3600);

    service.login({ email: 'ana@example.com', password: 'secret123' }).subscribe();
    http
      .expectOne('/api/auth/login')
      .flush({ token, userId: 'u1', email: 'ana@example.com', role: 'CLIENT' });

    expect(service.isSignedIn()).toBe(true);
    expect(service.role()).toBe('CLIENT');
    expect(service.token()).toBe(token);
    expect(localStorage.getItem('market.session')).toContain(token);

    service.logout();
    expect(service.isSignedIn()).toBe(false);
    expect(localStorage.getItem('market.session')).toBeNull();
  });

  it('restores a valid session after a reload', () => {
    const token = fakeJwt(3600);
    localStorage.setItem(
      'market.session',
      JSON.stringify({ token, userId: 'u1', email: 'ana@example.com', role: 'SELLER' }),
    );

    const service = createService();

    expect(service.isSignedIn()).toBe(true);
    expect(service.role()).toBe('SELLER');
  });

  it('drops an expired or broken session', () => {
    localStorage.setItem(
      'market.session',
      JSON.stringify({
        token: fakeJwt(-60),
        userId: 'u1',
        email: 'ana@example.com',
        role: 'SELLER',
      }),
    );

    const service = createService();

    expect(service.isSignedIn()).toBe(false);
    expect(localStorage.getItem('market.session')).toBeNull();
    expect(isExpired('not-a-jwt')).toBe(true);
  });
});
