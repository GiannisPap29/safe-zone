import { Routes } from '@angular/router';
import { authGuard, guestGuard, roleGuard } from './core/guards/auth.guards';

export const routes: Routes = [
  {
    path: '',
    loadComponent: () => import('./pages/home/home').then((component) => component.Home),
    title: 'Market | Discover products',
  },
  {
    path: 'products',
    loadComponent: () =>
      import('./pages/products/products').then((component) => component.Products),
    title: 'Products | Market',
  },
  {
    path: 'login',
    canActivate: [guestGuard],
    loadComponent: () => import('./pages/auth/login/login').then((component) => component.Login),
    title: 'Sign in | Market',
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    loadComponent: () =>
      import('./pages/auth/register/register').then((component) => component.Register),
    title: 'Create account | Market',
  },
  // Seller dashboard (R-FE-04): sellers only; others go to sign-in or back to the products
  {
    path: 'seller/products',
    canActivate: [roleGuard('SELLER')],
    loadComponent: () =>
      import('./pages/seller/my-products/my-products').then((component) => component.MyProducts),
    title: 'My products | Market',
  },
  // Media management view (R-FE-08): the images of all the seller's products
  {
    path: 'seller/media',
    canActivate: [roleGuard('SELLER')],
    loadComponent: () =>
      import('./pages/seller/my-media/my-media').then((component) => component.MyMedia),
    title: 'My images | Market',
  },
  {
    path: 'seller/products/new',
    canActivate: [roleGuard('SELLER')],
    loadComponent: () =>
      import('./pages/seller/product-form/product-form').then((component) => component.ProductForm),
    title: 'New product | Market',
  },
  {
    path: 'seller/products/:id/edit',
    canActivate: [roleGuard('SELLER')],
    loadComponent: () =>
      import('./pages/seller/product-form/product-form').then((component) => component.ProductForm),
    title: 'Edit product | Market',
  },
  {
    path: 'profile',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/profile/profile').then((component) => component.Profile),
    title: 'My profile | Market',
  },
  {
    path: '**',
    redirectTo: '',
  },
];
