import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter, Router } from '@angular/router';
import { vi } from 'vitest';
import { AuthService } from '../services/auth';
import { fakeJwt } from '../testing/jwt';
import { authInterceptor } from './auth.interceptor';

describe('authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;
  let auth: AuthService;
  const snackOpen = vi.fn();
  const token = fakeJwt(3600);

  beforeEach(() => {
    snackOpen.mockReset();
    localStorage.setItem(
      'market.session',
      JSON.stringify({ token, userId: 'u1', email: 'ana@example.com', role: 'SELLER' }),
    );

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        provideRouter([]),
        { provide: MatSnackBar, useValue: { open: snackOpen } },
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  });

  afterEach(() => {
    backend.verify();
    localStorage.clear();
  });

  it('adds the bearer token to API calls', () => {
    http.get('/api/products').subscribe();

    const call = backend.expectOne('/api/products');
    expect(call.request.headers.get('Authorization')).toBe(`Bearer ${token}`);
    call.flush([]);
  });

  it('never sends the token to sign-in / sign-up', () => {
    http.post('/api/auth/login', {}).subscribe();

    const call = backend.expectOne('/api/auth/login');
    expect(call.request.headers.has('Authorization')).toBe(false);
    call.flush({});
  });

  it('signs out and goes to sign-in when the token is rejected (401)', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);

    http.get('/api/me').subscribe({ error: () => undefined });
    backend
      .expectOne('/api/me')
      .flush({ status: 401 }, { status: 401, statusText: 'Unauthorized' });

    expect(auth.isSignedIn()).toBe(false);
    expect(snackOpen).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith(['/login'], { queryParams: { returnUrl: '/' } });
  });

  it('keeps the session and explains a 403', () => {
    http.post('/api/products', {}).subscribe({ error: () => undefined });
    backend
      .expectOne('/api/products')
      .flush({ status: 403 }, { status: 403, statusText: 'Forbidden' });

    expect(auth.isSignedIn()).toBe(true);
    expect(snackOpen).toHaveBeenCalledWith(
      "You don't have permission to do that.",
      undefined,
      expect.anything(),
    );
  });
});
