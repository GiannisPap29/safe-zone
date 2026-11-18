import { HttpClient } from '@angular/common/http';
import { computed, inject, Service, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';
import { LoginRequest, LoginResponse, RegisterRequest, Role, User } from '../models/auth';

const STORAGE_KEY = 'market.session';

// Sign-up, sign-in and the session. The session (token + who is signed in) is kept in localStorage, so it
// survives a reload; it is dropped when the token expires (24 h, set by user-service) or on sign-out.
@Service()
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/auth';

  private readonly session = signal<LoginResponse | null>(restoreSession());

  readonly currentSession = this.session.asReadonly();
  readonly isSignedIn = computed(() => this.session() !== null);
  readonly role = computed<Role | null>(() => this.session()?.role ?? null);

  register(request: RegisterRequest): Observable<User> {
    return this.http.post<User>(`${this.apiUrl}/register`, request);
  }

  login(request: LoginRequest): Observable<LoginResponse> {
    return this.http.post<LoginResponse>(`${this.apiUrl}/login`, request).pipe(
      tap((response) => {
        this.session.set(response);
        writeStorage(JSON.stringify(response));
      }),
    );
  }

  logout(): void {
    this.session.set(null);
    writeStorage(null);
  }

  // The token, or null when signed out or expired (an expired session is cleared here)
  token(): string | null {
    const session = this.session();
    if (session && isExpired(session.token)) {
      this.logout();
      return null;
    }
    return session?.token ?? null;
  }
}

function restoreSession(): LoginResponse | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return null;
    }
    const session = JSON.parse(raw) as LoginResponse;
    if (!session.token || isExpired(session.token)) {
      localStorage.removeItem(STORAGE_KEY);
      return null;
    }
    return session;
  } catch {
    // storage blocked or corrupted: start signed out
    return null;
  }
}

function writeStorage(value: string | null): void {
  try {
    if (value === null) {
      localStorage.removeItem(STORAGE_KEY);
    } else {
      localStorage.setItem(STORAGE_KEY, value);
    }
  } catch {
    // storage blocked (private mode): the session lasts until the tab is reloaded
  }
}

// Reads "exp" from the JWT payload. The signature is checked by the backend; this only avoids sending a
// token that is certainly expired. An unreadable token counts as expired.
export function isExpired(token: string): boolean {
  try {
    const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    const { exp } = JSON.parse(atob(payload)) as { exp?: number };
    return typeof exp !== 'number' || exp * 1000 <= Date.now();
  } catch {
    return true;
  }
}
