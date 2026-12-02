(() => {
  // Set to an empty string to hide donations on the website.
  const recipient = "79890412@naviaxis";
  if (!recipient) return;

  const section = document.querySelector("#donate");
  const amount = section.querySelector("#donation-amount");
  const payment = section.querySelector("#donation-pay");
  const summary = section.querySelector("#donation-summary");
  section.querySelector("#donation-recipient").textContent = recipient;

  function updateDonation() {
    const input = amount.value.trim();
    const valid = /^[0-9]{1,7}(\.[0-9]{1,2})?$/.test(input) && Number(input) > 0;
    payment.hidden = !valid;
    if (!valid) {
      payment.removeAttribute("href");
      summary.textContent = "Enter a positive amount with up to two decimal places.";
      return;
    }
    const value = Number(input).toFixed(2);
    summary.textContent = "Amount ₹" + value;
    const parameters = new URLSearchParams({pa: recipient, pn: "Moji", am: value, cu: "INR", tn: "Support Moji"});
    payment.href = "upi://pay?" + parameters.toString().replace(/\+/g, "%20");
  }

  amount.addEventListener("input", updateDonation);
  section.querySelector("#donation-copy").addEventListener("click", async () => {
    const status = section.querySelector("#donation-status");
    try {
      await navigator.clipboard.writeText(recipient);
      status.textContent = "UPI ID copied.";
    } catch {
      status.textContent = "Select and copy the recipient ID above.";
    }
  });
  updateDonation();
  section.hidden = false;
})();
