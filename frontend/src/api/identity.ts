// TEMPORARY identity until real authentication (JWT) is integrated: the backend reads these headers in one place
// (HeaderIdentityResolver). Only this file has to change when authentication arrives.

export const CUSTOMER_HEADER = 'X-Customer-Id';
export const OPERATOR_HEADER = 'X-Operator-Username';
export const ADMIN_HEADER = 'X-Admin-Username';

const CUSTOMER_KEY = 'chatbot.customerId';
const OPERATOR_KEY = 'chatbot.operatorUsername';
const ADMIN_KEY = 'chatbot.adminUsername';

/**
 * The bank application opens the chat (WebView or site) with ?customerId=...; it is kept for the browser session.
 */
export function customerId(): string | null {
  const fromUrl = new URLSearchParams(window.location.search).get('customerId');
  if (fromUrl) {
    sessionStorage.setItem(CUSTOMER_KEY, fromUrl);
    return fromUrl;
  }
  return sessionStorage.getItem(CUSTOMER_KEY);
}

export function setCustomerId(id: string) {
  sessionStorage.setItem(CUSTOMER_KEY, id);
}

export const operatorIdentity = {
  get: () => localStorage.getItem(OPERATOR_KEY),
  set: (username: string) => localStorage.setItem(OPERATOR_KEY, username),
  clear: () => localStorage.removeItem(OPERATOR_KEY),
};

export const adminIdentity = {
  get: () => localStorage.getItem(ADMIN_KEY),
  set: (username: string) => localStorage.setItem(ADMIN_KEY, username),
  clear: () => localStorage.removeItem(ADMIN_KEY),
};
