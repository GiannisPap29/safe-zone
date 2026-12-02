import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from '../services/auth';

// Attaches the token to API calls and reacts to 401 / 403 (R-FE-11).
// - 401 on a request that carried a token: the session is no longer valid → sign out, go to sign-in, come back after.
// - 403: the signed-in user may not do this → a snackbar; the page keeps its own error handling.
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const snackBar = inject(MatSnackBar);

  // Sign-in and sign-up never need a token (a 401 there means "wrong password", not "session expired")
  const isAuthCall = request.url.startsWith('/api/auth/');
  const token = isAuthCall || !request.url.startsWith('/api/') ? null : auth.token();
  const outgoing = token
    ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : request;

  return next(outgoing).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && !isAuthCall) {
        if (error.status === 401 && token) {
          auth.logout();
          snackBar.open('Your session has expired. Please sign in again.', undefined, {
            duration: 5000,
            panelClass: 'snackbar-error',
          });
          void router.navigate(['/login'], { queryParams: { returnUrl: router.url } });
        } else if (error.status === 403) {
          snackBar.open("You don't have permission to do that.", undefined, {
            duration: 5000,
            panelClass: 'snackbar-error',
          });
        }
      }
      return throwError(() => error);
    }),
  );
};
