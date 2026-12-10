import { DEFAULT_API_BASE_URL } from "./config.js";
import { createPaymentOrder } from "./api.js";
import { clearMessages, setLoading, showError, showOrderResult, showPaymentStatus } from "./ui.js";

const form = document.getElementById("payment-form");
const baseUrlSelect = document.getElementById("apiBaseUrl");

baseUrlSelect.value = DEFAULT_API_BASE_URL;

function handlePaymentCallback() {
  const path = window.location.pathname;
  const params = new URLSearchParams(window.location.search);
  const status = params.get("payment") || params.get("status");

  if (path.endsWith("/payments/success") || status === "success") {
    showPaymentStatus(true, "Payment succeeded! Refreshing...");
    setTimeout(() => {
      window.location.href = "/";
    }, 2000);
  } else if (path.endsWith("/payments/fail") || status === "fail") {
    showPaymentStatus(false, "Payment failed! Refreshing...");
    setTimeout(() => {
      window.location.href = "/";
    }, 2000);
  }
}

handlePaymentCallback();

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  clearMessages();

  const baseUrl = baseUrlSelect.value;
  const accountNumber = document.getElementById("accountNumber").value.trim();
  const amount = parseFloat(document.getElementById("amount").value);
  const description = document.getElementById("description").value.trim();

  if (!accountNumber || Number.isNaN(amount) || amount <= 0) {
    showError("Please enter a valid account number and a positive amount.");
    return;
  }

  setLoading(true);
  try {
    const order = await createPaymentOrder(baseUrl, {
      accountNumber,
      amount,
      description,
    });
    showOrderResult(order);
  } catch (err) {
    showError(err.message || "Failed to connect to payment service.");
  } finally {
    setLoading(false);
  }
});
