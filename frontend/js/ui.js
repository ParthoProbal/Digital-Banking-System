const submitBtn = document.getElementById("submit-btn");
const statusBanner = document.getElementById("status-banner");
const errorBox = document.getElementById("error-box");
const resultBox = document.getElementById("result-box");

export function showPaymentStatus(isSuccess, message) {
  statusBanner.textContent = message;
  statusBanner.className = isSuccess
    ? "text-xs rounded-lg p-3 border bg-emerald-950/60 border-emerald-800 text-emerald-200"
    : "text-xs rounded-lg p-3 border bg-red-950/60 border-red-800 text-red-200";
}

export function setLoading(isLoading) {
  submitBtn.disabled = isLoading;
  submitBtn.textContent = isLoading ? "Creating Order..." : "Create Payment Order";
}

export function showError(message) {
  resultBox.classList.add("hidden");
  errorBox.textContent = message;
  errorBox.classList.remove("hidden");
}

export function clearMessages() {
  errorBox.classList.add("hidden");
  errorBox.textContent = "";
}

export function showOrderResult(data) {
  errorBox.classList.add("hidden");

  document.getElementById("res-status").textContent = data.status || "CREATED";
  document.getElementById("res-payment-id").textContent = data.paymentId || "-";
  document.getElementById("res-tran-id").textContent = data.sslcommerzTranId || "-";
  document.getElementById("res-amount").textContent = `${data.amount} ${data.currency || "BDT"}`;

  const gatewayLink = document.getElementById("gateway-link");
  gatewayLink.href = data.gatewayUrl || "#";

  resultBox.classList.remove("hidden");
}
