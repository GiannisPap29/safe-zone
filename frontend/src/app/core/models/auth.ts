// Shapes of user-service's /api/auth endpoints (see docs/API.md).
export type Role = 'CLIENT' | 'SELLER';

export interface RegisterRequest {
  name: string;
  email: string;
  password: string;
  role: Role;
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  userId: string;
  email: string;
  role: Role;
}

export interface User {
  id: string;
  name: string;
  email: string;
  role: Role;
  avatar?: string | null;
}

export interface UpdateProfileRequest {
  name?: string;
  avatar?: string;
}
