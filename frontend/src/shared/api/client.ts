export class ApiError extends Error {
  readonly fields: Record<string, string>;
  status?: number;
  constructor(message: string, fields: Record<string, string> = {}) {
    super(message);
    this.name = 'ApiError';
    this.fields = fields;
  }
}
export function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : 'An unexpected error occurred. Please retry.';
}
export function isAbortError(error: unknown): boolean {
  return error instanceof Error && error.name === 'AbortError';
}
export function errorStatus(error: unknown): number | undefined {
  return error instanceof ApiError ? error.status : undefined;
}
function readFields(value: unknown): Record<string, string> {
  const fields: Record<string, string> = {};
  if (value && typeof value === 'object') {
    for (const [key, message] of Object.entries(value))
      if (typeof message === 'string') fields[key] = message;
  }
  return fields;
}
/** T describes the endpoint contract; callers must not treat TS types as runtime validation. */
export function request<T = unknown>(path: string, options?: RequestInit): Promise<T>;
export async function request(path: string, options: RequestInit = {}): Promise<unknown> {
  let response: Response;
  try {
    response = await fetch(`/api/v1${path}`, options);
  } catch (error) {
    if (isAbortError(error)) throw error;
    throw new ApiError('Cannot reach SpendSense. Check that the backend is running, then retry.');
  }
  if (response.status === 204) return null;
  let data: unknown;
  try {
    const text = await response.text();
    // Keep PostgreSQL NUMERIC money exact before JSON.parse can round a numeric token.
    data = JSON.parse(
      text.replace(/("(?:amount|balance)"\s*:\s*)(-?\d+(?:\.\d+)?)(?=\s*[,}])/g, '$1"$2"'),
    );
  } catch {
    throw new ApiError('The server returned an unexpected response. Please retry.');
  }
  if (!response.ok) {
    const message =
      data && typeof data === 'object' && 'message' in data && typeof data.message === 'string'
        ? data.message
        : `Request failed (${response.status}).`;
    const fields =
      data && typeof data === 'object' && 'fieldErrors' in data ? readFields(data.fieldErrors) : {};
    const error = new ApiError(message, fields);
    error.status = response.status;
    throw error;
  }
  return data;
}
