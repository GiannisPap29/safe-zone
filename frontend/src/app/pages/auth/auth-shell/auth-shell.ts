import { Component, input } from '@angular/core';

// Two-column layout of the sign-in and sign-up pages (docs/DESIGN.md → Auth pages):
// a dark panel with the message on the left, the form card (projected content) on the right.
@Component({
  selector: 'app-auth-shell',
  templateUrl: './auth-shell.html',
  styleUrl: './auth-shell.scss',
})
export class AuthShell {
  readonly eyebrow = input.required<string>();
  readonly headline = input.required<string>();
  readonly text = input.required<string>();
  readonly benefits = input<string[]>([]);
}
