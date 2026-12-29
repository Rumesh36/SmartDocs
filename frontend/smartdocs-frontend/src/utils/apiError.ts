import axios from 'axios';
import type { ApiErrorResponse } from '../types/invoice';

export interface ParsedApiError {
  message: string;
  fieldErrors: Record<string, string>;
  status?: number;
}

export function extractApiError(error: unknown, fallback = 'An unexpected error occurred.'): ParsedApiError {
  if (axios.isAxiosError(error)) {
    const status = error.response?.status;
    const data = error.response?.data as Partial<ApiErrorResponse> | undefined;

    if (data && typeof data === 'object' && typeof data.message === 'string' && data.message.trim()) {
      return {
        message: data.message,
        fieldErrors: data.fieldErrors && typeof data.fieldErrors === 'object' ? data.fieldErrors : {},
        status,
      };
    }

    if (error.code === 'ECONNABORTED') {
      return {
        message: 'The request timed out. Please verify the backend is responding and try again.',
        fieldErrors: {},
        status,
      };
    }

    if (!error.response) {
      return {
        message: 'Unable to reach the backend API. Confirm the server is running and VITE_API_BASE_URL is configured correctly.',
        fieldErrors: {},
      };
    }

    if (status === 413) {
      return {
        message: 'The uploaded file exceeds the maximum allowed size.',
        fieldErrors: {},
        status,
      };
    }

    return {
      message: error.message || fallback,
      fieldErrors: {},
      status,
    };
  }

  if (error instanceof Error && error.message.trim()) {
    return { message: error.message, fieldErrors: {} };
  }

  return { message: fallback, fieldErrors: {} };
}
