export type Role = 'USER' | 'ADMIN';

export interface User {
  id: number;
  email: string;
  fullName: string;
  roles: Role[];
  enabled: boolean;
  createdAt: string;
  lastLoginAt: string | null;
}

export interface AuthSession {
  accessToken: string;
  tokenType: string;
  /** Seconds until the access token expires. */
  expiresIn: number;
  /** Absent for this client: its refresh token is an HttpOnly cookie. */
  refreshToken?: string | null;
  user: User;
}

export interface RegisterInput {
  email: string;
  password: string;
  fullName: string;
}
