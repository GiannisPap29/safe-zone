import { HttpClient } from '@angular/common/http';
import { inject, Service } from '@angular/core';
import { Observable } from 'rxjs';
import { UpdateProfileRequest, User } from '../models/auth';

@Service()
export class UserProfileService {
  private readonly http = inject(HttpClient);
  private readonly apiUrl = '/api/me';

  getProfile(): Observable<User> {
    return this.http.get<User>(this.apiUrl);
  }

  updateProfile(request: UpdateProfileRequest): Observable<User> {
    return this.http.put<User>(this.apiUrl, request);
  }
}
