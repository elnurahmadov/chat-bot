// Thin fetch wrapper for the chatbot REST API (served under /chatbot, proxied by the Vite dev server).

const API_BASE = '/chatbot/api/v1';

/**
 * Error answer of the backend (RFC 9457 ProblemDetail): `code` is the message key, `detail` the localized text.
 */
export class ApiError extends Error {
  constructor(
    readonly status: number,
    readonly code: string | undefined,
    readonly detail: string | undefined,
  ) {
    super(detail ?? `HTTP ${status}`);
  }
}

export interface RequestOptions {
  method?: string;
  json?: unknown;
  form?: FormData;
  headers: Record<string, string>;
}

export async function request<T>(path: string, options: RequestOptions): Promise<T> {
  const headers: Record<string, string> = { 'Accept-Language': 'az', ...options.headers };
  let body: BodyInit | undefined;
  if (options.json !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.json);
  } else if (options.form) {
    body = options.form;
  }
  const response = await fetch(API_BASE + path, { method: options.method ?? 'GET', headers, body });
  await throwIfFailed(response);
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

/**
 * Downloads a file (GET) and returns its content. Errors are thrown as {@link ApiError}, like {@link request}.
 */
export async function requestFile(path: string, headers: Record<string, string>): Promise<Blob> {
  const response = await fetch(API_BASE + path, { headers: { 'Accept-Language': 'az', ...headers } });
  await throwIfFailed(response);
  return response.blob();
}

async function throwIfFailed(response: Response): Promise<void> {
  if (response.ok) {
    return;
  }
  let problem: { code?: string; detail?: string } = {};
  try {
    problem = await response.json();
  } catch {
    // not a ProblemDetail
  }
  throw new ApiError(response.status, problem.code, problem.detail);
}

export function errorText(error: unknown, fallback: string): string {
  return error instanceof ApiError && error.detail ? error.detail : fallback;
}
