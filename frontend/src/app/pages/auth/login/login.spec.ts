import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from '../../../core/services/auth';
import { Login } from './login';

describe('Login', () => {
  let fixture: ComponentFixture<Login>;
  let element: HTMLElement;
  const login = vi.fn();
  const snackOpen = vi.fn();

  beforeEach(async () => {
    login.mockReset();
    snackOpen.mockReset();

    await TestBed.configureTestingModule({
      imports: [Login],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { login } },
        { provide: MatSnackBar, useValue: { open: snackOpen } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Login);
    element = fixture.nativeElement;
    await fixture.whenStable();
  });

  function fill(email: string, password: string): void {
    const inputs = element.querySelectorAll('input');
    inputs[0].value = email;
    inputs[0].dispatchEvent(new Event('input'));
    inputs[1].value = password;
    inputs[1].dispatchEvent(new Event('input'));
  }

  function submit(): void {
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  it('does not call the API and shows field errors when the form is empty', () => {
    submit();

    expect(login).not.toHaveBeenCalled();
    expect(element.textContent).toContain('Email is required');
    expect(element.textContent).toContain('Password is required');
  });

  it('signs in and goes to the products page', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    login.mockReturnValue(
      of({ token: 'jwt', userId: 'u1', email: 'ana@example.com', role: 'CLIENT' }),
    );

    fill('ana@example.com', 'secret123');
    submit();

    expect(login).toHaveBeenCalledWith({ email: 'ana@example.com', password: 'secret123' });
    expect(snackOpen).toHaveBeenCalled();
    expect(navigate).toHaveBeenCalledWith('/products');
  });

  it('shows a clear message for a wrong password', () => {
    login.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 401,
            error: { status: 401, message: 'Invalid credentials' },
          }),
      ),
    );

    fill('ana@example.com', 'wrong-password');
    submit();

    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'Wrong email or password.',
    );
  });

  it('explains the rate limit (429)', () => {
    login.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 429 })));

    fill('ana@example.com', 'secret123');
    submit();

    expect(element.querySelector('[role="alert"]')?.textContent).toContain('Too many attempts');
  });
});
