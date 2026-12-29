import { env } from '../config/env';
import type { HealthResponse } from '../types/health';
import { apiClient } from './apiClient';

export async function fetchHealthStatus(signal?: AbortSignal): Promise<HealthResponse> {
  if (!env.apiBaseUrl) {
    throw new Error('VITE_API_BASE_URL is not configured.');
  }
  const response = await apiClient.get<HealthResponse>('/health', { signal });
  return response.data;
}
