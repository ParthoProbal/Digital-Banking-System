import { ENDPOINTS } from "./config.js";

/**
 * Calls POST /api/v1/payments/create-order
 * @param {string} baseUrl
 * @param {{ accountNumber: string, amount: number, description?: string }} payload
 */
export async function createPaymentOrder(baseUrl, payload) {
  const response = await fetch(`${baseUrl}${ENDPOINTS.CREATE_ORDER}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify(payload),
  });

  if (!response.ok) {
    const errorText = await response.text();
    throw new Error(errorText || `Request failed with status ${response.status}`);
  }

  return response.json();
}
