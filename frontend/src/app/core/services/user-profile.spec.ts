import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { User } from '../models/auth';
import { UserProfileService } from './user-profile';

describe('UserProfileService', () => {
  let service: UserProfileService;
  let http: HttpTestingController;

  const user: User = {
    id: 'seller-1',
    name: 'Andreas',
    email: 'seller@example.com',
    role: 'SELLER',
    avatar: null,
  };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });

    service = TestBed.inject(UserProfileService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    http.verify();
  });

  it('loads the current user profile', () => {
    service.getProfile().subscribe((response) => {
      expect(response).toEqual(user);
    });

    const request = http.expectOne('/api/me');

    expect(request.request.method).toBe('GET');
    request.flush(user);
  });

  it('updates the name', () => {
    const updatedUser = { ...user, name: 'Andreas Updated' };

    service.updateProfile({ name: updatedUser.name }).subscribe((response) => {
      expect(response).toEqual(updatedUser);
    });

    const request = http.expectOne('/api/me');

    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ name: updatedUser.name });

    request.flush(updatedUser);
  });

  it('updates the avatar without changing the name', () => {
    const avatar = '/api/media/images/avatar-1';
    const updatedUser = { ...user, avatar };

    service.updateProfile({ avatar }).subscribe((response) => {
      expect(response).toEqual(updatedUser);
    });

    const request = http.expectOne('/api/me');

    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ avatar });

    request.flush(updatedUser);
  });
});
