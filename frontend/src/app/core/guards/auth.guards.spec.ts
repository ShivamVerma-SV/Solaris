import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { adminGuard, authGuard, homeownerGuard, publicOnlyGuard } from './auth.guards';

@Component({ template: '' })
class RoutePage {}

function setSession(role: 'ADMIN' | 'HOMEOWNER'): void {
  localStorage.setItem('solaris.auth', JSON.stringify({ accessToken: 'access', refreshToken: 'refresh', role }));
}

describe('Authentication guards', () => {
  beforeEach(() => {
    localStorage.removeItem('solaris.auth');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideRouter([
          { path: 'login', component: RoutePage, canActivate: [publicOnlyGuard] },
          { path: 'admin', component: RoutePage, canActivate: [authGuard, adminGuard] },
          { path: 'homeowner', component: RoutePage, canActivate: [authGuard, homeownerGuard] },
        ]),
      ],
    });
  });

  afterEach(() => localStorage.removeItem('solaris.auth'));

  it('retains the requested destination when sending a signed-out visitor to login', async () => {
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/admin');
    const router = TestBed.inject(Router);
    expect(router.url).toBe('/login?returnUrl=%2Fadmin');
  });

  it('sends a homeowner away from admin pages and the login form', async () => {
    setSession('HOMEOWNER');
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/admin');
    expect(TestBed.inject(Router).url).toBe('/homeowner');
    await harness.navigateByUrl('/login');
    expect(TestBed.inject(Router).url).toBe('/homeowner');
  });

  it('sends an administrator away from homeowner pages', async () => {
    setSession('ADMIN');
    const harness = await RouterTestingHarness.create();
    await harness.navigateByUrl('/homeowner');
    expect(TestBed.inject(Router).url).toBe('/admin');
  });
});
