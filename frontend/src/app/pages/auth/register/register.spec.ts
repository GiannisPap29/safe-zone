import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { MatSnackBar } from '@angular/material/snack-bar';
import { provideRouter, Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { vi } from 'vitest';
import { AuthService } from '../../../core/services/auth';
import { Register } from './register';

describe('Register', () => {
  let fixture: ComponentFixture<Register>;
  let element: HTMLElement;
  const register = vi.fn();

  beforeEach(async () => {
    register.mockReset();

    await TestBed.configureTestingModule({
      imports: [Register],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { register } },
        { provide: MatSnackBar, useValue: { open: vi.fn() } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Register);
    element = fixture.nativeElement;
    await fixture.whenStable();
  });

  function type(selector: string, value: string): void {
    const input = element.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  function fillValidForm(): void {
    // Second radio = SELLER ([value] is a property binding, so there is no value attribute to select on)
    element.querySelectorAll<HTMLInputElement>('input[type="radio"]')[1].click();
    type('input[formControlName="name"]', '  Ana Seller ');
    type('input[formControlName="email"]', 'ana@example.com');
    type('input[formControlName="password"]', 'secret123');
  }

  function submit(): void {
    element.querySelector('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
  }

  it('requires a role and valid fields before calling the API', () => {
    type('input[formControlName="password"]', '123');
    submit();

    expect(register).not.toHaveBeenCalled();
    expect(element.textContent).toContain('Choose client or seller');
    expect(element.textContent).toContain('Name is required');
    expect(element.textContent).toContain('At least 6 characters');
  });

  it('creates the account and goes to sign-in with the email filled in', () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    register.mockReturnValue(
      of({ id: 'u1', name: 'Ana Seller', email: 'ana@example.com', role: 'SELLER' }),
    );

    fillValidForm();
    submit();

    expect(register).toHaveBeenCalledWith({
      name: 'Ana Seller',
      email: 'ana@example.com',
      password: 'secret123',
      role: 'SELLER',
    });
    expect(navigate).toHaveBeenCalledWith(['/login'], {
      queryParams: { email: 'ana@example.com' },
    });
  });

  it('marks the email when it is already registered (409)', () => {
    register.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 409,
            error: { status: 409, message: 'Email already exists' },
          }),
      ),
    );

    fillValidForm();
    submit();

    expect(element.querySelector('[role="alert"]')?.textContent).toContain(
      'An account with this email already exists.',
    );
    expect(element.textContent).toContain('This email is already registered');
  });
});
