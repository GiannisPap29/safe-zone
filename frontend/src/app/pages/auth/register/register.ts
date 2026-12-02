import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, RouterLink } from '@angular/router';
import { toApiError } from '../../../core/http/api-error';
import { Role } from '../../../core/models/auth';
import { AuthService } from '../../../core/services/auth';
import { AuthShell } from '../auth-shell/auth-shell';

interface RoleOption {
  value: Role;
  icon: string;
  title: string;
  description: string;
}

@Component({
  selector: 'app-register',
  imports: [
    AuthShell,
    ReactiveFormsModule,
    RouterLink,
    MatFormFieldModule,
    MatInputModule,
    MatIconModule,
    MatProgressSpinnerModule,
  ],
  templateUrl: './register.html',
  styleUrl: './register.scss',
})
export class Register {
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly snackBar = inject(MatSnackBar);

  protected readonly roles: RoleOption[] = [
    {
      value: 'CLIENT',
      icon: 'shopping_bag',
      title: 'Client',
      description: 'Browse and discover products',
    },
    {
      value: 'SELLER',
      icon: 'storefront',
      title: 'Seller',
      description: 'Sell products and manage images',
    },
  ];

  // Same rules as user-service's RegisterRequest
  protected readonly form = inject(NonNullableFormBuilder).group({
    name: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(6)]],
    role: ['' as Role | '', Validators.required],
  });

  protected readonly submitting = signal(false);
  protected readonly errorMessage = signal('');
  protected readonly showPassword = signal(false);
  protected readonly shake = signal(false);

  protected submit(): void {
    this.errorMessage.set('');
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.nudge();
      return;
    }

    const { name, email, password, role } = this.form.getRawValue();
    this.submitting.set(true);
    this.authService
      .register({ name: name.trim(), email, password, role: role as Role })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          this.snackBar.open('Account created. Sign in to continue.', undefined, {
            duration: 4000,
            panelClass: 'snackbar-success',
          });
          void this.router.navigate(['/login'], { queryParams: { email } });
        },
        error: (error: unknown) => {
          this.submitting.set(false);
          const apiError = toApiError(error, { 409: 'An account with this email already exists.' });
          // Field errors from the server (400) are shown under their fields
          for (const [field, message] of Object.entries(apiError.fieldErrors)) {
            this.form.get(field)?.setErrors({ server: message });
          }
          if (apiError.status === 409) {
            this.form.controls.email.setErrors({ taken: true });
          }
          this.errorMessage.set(apiError.message);
          this.nudge();
        },
      });
  }

  // Restarts the one-shot shake animation on the form card
  private nudge(): void {
    this.shake.set(false);
    requestAnimationFrame(() => this.shake.set(true));
  }
}
