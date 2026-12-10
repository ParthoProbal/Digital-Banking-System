import { DEFAULT_API_BASE_URL } from "./config.js";
import { createPaymentOrder } from "./api.js";
import { clearMessages, setLoading, showError, showOrderResult } from "./ui.js";

const form = document.getElementById("payment-form");
const baseUrlSelect = document.getElementById("apiBaseUrl");

baseUrlSelect.value = DEFAULT_API_BASE_URL;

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
