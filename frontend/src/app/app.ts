import { Component, computed, inject } from '@angular/core';
import { MatIconModule, MatIconRegistry } from '@angular/material/icon';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/services/auth';

@Component({
  selector: 'app-root',
  imports: [RouterLink, RouterLinkActive, RouterOutlet, MatIconModule],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  protected readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly snackBar = inject(MatSnackBar);

  // First letter of the email, shown in the account badge
  protected readonly initial = computed(
    () => this.auth.currentSession()?.email.charAt(0).toUpperCase() ?? '',
  );

  constructor() {
    // <mat-icon> uses the Material Symbols font loaded in index.html
    inject(MatIconRegistry).setDefaultFontSetClass('material-symbols-outlined');
  }

  protected signOut(): void {
    this.auth.logout();
    this.snackBar.open('You have signed out.', undefined, { duration: 3000 });
    void this.router.navigateByUrl('/');
  }
}
