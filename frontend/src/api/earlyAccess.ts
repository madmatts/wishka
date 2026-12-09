import type { EarlyAccessConfig, EarlyAccessSignUpRequest } from '@/types/api'
import { http } from './http'

/** Public early-access endpoints (backend EarlyAccessController, Phase 3b). */
export const earlyAccessApi = {
  config: () => http.get<EarlyAccessConfig>('/api/public/early-access/config'),
  /** Always 202 for a valid request: the answer never reveals whether the address was already signed up. */
  signUp: (body: EarlyAccessSignUpRequest) => http.post<void>('/api/public/early-access', body),
  confirm: (token: string) => http.post<void>('/api/public/early-access/confirm', { token }),
  unsubscribe: (token: string) =>
    http.post<void>('/api/public/early-access/unsubscribe', { token }),
}
