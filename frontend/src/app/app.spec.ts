import { provideHttpClient } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { fakeJwt } from './core/testing/jwt';

describe('App', () => {
  async function render(): Promise<HTMLElement> {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient()],
    }).compileComponents();
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  afterEach(() => localStorage.clear());

  it('should render the Market brand', async () => {
    const compiled = await render();

    expect(compiled.querySelector('.brand')?.textContent).toContain('Market');
  });

  it('shows sign-in and sign-up when signed out', async () => {
    const compiled = await render();

    expect(compiled.textContent).toContain('Sign in');
    expect(compiled.textContent).toContain('Sign up');
    expect(compiled.querySelector('.signout-button')).toBeNull();
    expect(compiled.querySelector('a[href="/profile"]')).toBeNull();
  });

  it('shows the account and sign-out when signed in', async () => {
    localStorage.setItem(
      'market.session',
      JSON.stringify({
        token: fakeJwt(3600),
        userId: 'u1',
        email: 'ana@example.com',
        role: 'SELLER',
      }),
    );
    const compiled = await render();

    expect(compiled.querySelector('.account-email')?.textContent).toContain('ana@example.com');
    expect(compiled.querySelector('.account-role')?.textContent).toContain('Seller');
    expect(compiled.querySelector('.signout-button')).not.toBeNull();
    expect(compiled.querySelector('a[href="/profile"]')).not.toBeNull();
    expect(compiled.querySelector('a[href="/seller/media"]')).not.toBeNull();
  });
});
