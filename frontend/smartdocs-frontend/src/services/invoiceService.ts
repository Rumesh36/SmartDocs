import { env } from '../config/env';
import type {
  InvoiceResponse,
  InvoiceReviewStatus,
  InvoiceSummaryResponse,
  InvoiceUpdateRequest,
} from '../types/invoice';
import { apiClient } from './apiClient';

function assertApiBaseUrl(): void {
  if (!env.apiBaseUrl) {
    throw new Error('VITE_API_BASE_URL is not configured.');
  }
}

export async function listInvoices(
  status?: InvoiceReviewStatus,
  signal?: AbortSignal
): Promise<InvoiceSummaryResponse[]> {
  assertApiBaseUrl();
  const response = await apiClient.get<InvoiceSummaryResponse[]>('/invoices', {
    params: status ? { status } : undefined,
    signal,
  });
  return response.data;
}

export async function getInvoice(
  id: string,
  signal?: AbortSignal
): Promise<InvoiceResponse> {
  assertApiBaseUrl();
  const response = await apiClient.get<InvoiceResponse>(`/invoices/${id}`, {
    signal,
  });
  return response.data;
}

export async function uploadInvoice(
  file: File,
  onUploadProgress?: (percent: number) => void
): Promise<InvoiceResponse> {
  assertApiBaseUrl();
  const formData = new FormData();
  formData.append('file', file);

  const response = await apiClient.post<InvoiceResponse>('/invoices', formData, {
    headers: {
      // Let the browser set multipart/form-data with the proper boundary
      'Content-Type': undefined,
    },
    timeout: 60_000,
    onUploadProgress: (progressEvent) => {
      if (!onUploadProgress) {
        return;
      }
      if (progressEvent.total && progressEvent.total > 0) {
        const percent = Math.min(
          100,
          Math.round((progressEvent.loaded * 100) / progressEvent.total)
        );
        onUploadProgress(percent);
      }
    },
  });

  return response.data;
}

export async function updateInvoice(
  id: string,
  payload: InvoiceUpdateRequest
): Promise<InvoiceResponse> {
  assertApiBaseUrl();
  const response = await apiClient.put<InvoiceResponse>(`/invoices/${id}`, payload);
  return response.data;
}

export async function deleteInvoice(id: string): Promise<void> {
  assertApiBaseUrl();
  await apiClient.delete(`/invoices/${id}`);
}
