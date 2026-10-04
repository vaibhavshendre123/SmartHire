import { api } from './axios'

/**
 * POST /api/v1/auth/register
 * body: { email, password, role }   role: "CANDIDATE" | "RECRUITER"
 * 201 -> plain string "User registered successfully"
 * 409 -> "Email already registered"
 * 400 -> "email, password and role are required"
 */
export function register(data) {
  return api.post('/api/v1/auth/register', data)
}

/**
 * POST /api/v1/auth/login
 * body: { email, password }
 * 200 -> { token, email, role }
 */
export async function login(data) {
  const res = await api.post('/api/v1/auth/login', data)
  return res.data
}
