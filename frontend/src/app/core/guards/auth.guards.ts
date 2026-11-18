import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Role } from '../models/auth';
import { AuthService } from '../services/auth';

// Route guards (R-FE-10). They only shape the UI: the backend checks the token and role on every request.

// Signed-in users only; others go to sign-in and come back afterwards
export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  if (auth.token()) {
    return true;
  }
  return inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
};

// Signed-in users with one of the given roles, e.g. roleGuard('SELLER') for the seller dashboard
export function roleGuard(...roles: Role[]): CanActivateFn {
  return (_route, state) => {
    const auth = inject(AuthService);
    if (!auth.token()) {
      return inject(Router).createUrlTree(['/login'], { queryParams: { returnUrl: state.url } });
    }
    const role = auth.role();
    return role !== null && roles.includes(role)
      ? true
      : inject(Router).createUrlTree(['/products']);
  };
}

// Sign-in and sign-up pages: a signed-in user goes straight to the products
export const guestGuard: CanActivateFn = () =>
  inject(AuthService).token() ? inject(Router).createUrlTree(['/products']) : true;
