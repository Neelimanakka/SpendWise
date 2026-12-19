"use strict";
let currencyOptions = [];
let previewTimer;
let previewVersion = 0;
const currencyRegions = {
    INR: "IN", USD: "US", EUR: "EU", GBP: "GB", AED: "AE", CAD: "CA", AUD: "AU",
    SGD: "SG", JPY: "JP", SAR: "SA", CHF: "CH", CNY: "CN", NZD: "NZ", QAR: "QA",
    KWD: "KW", BHD: "BH", OMR: "OM", HKD: "HK", KRW: "KR", THB: "TH", MYR: "MY",
    IDR: "ID", PHP: "PH", PKR: "PK", BDT: "BD", LKR: "LK", NPR: "NP", ZAR: "ZA",
    BRL: "BR", MXN: "MX", SEK: "SE", NOK: "NO", DKK: "DK", PLN: "PL", TRY: "TR",
    EGP: "EG", ILS: "IL", TWD: "TW", VND: "VN"
};
const regionNames = new Intl.DisplayNames(["en"], { type: "region" });
function currencyRegion(code) {
    return currencyRegions[code] ? regionNames.of(currencyRegions[code]) : "";
}

async function loadCurrencyOptions() {
    currencyOptions = await api("/currencies");
    const list = $("#currency-options");
    list.replaceChildren(...currencyOptions.map(c => {
        const option = document.createElement("option");
        option.value = c.code;
        option.label = c.name + " · " + c.symbol + " · " + currencyRegion(c.code);
        return option;
    }));
}
function currencyField(id, title, value, name) {
    return '<div class="field"><label for="' + id + '">' + title + '</label><input id="' + id +
        '" name="' + name + '" list="currency-options" value="' + escapeText(value) +
        '" autocomplete="off" required placeholder="Search code or country"></div>';
}
document.addEventListener("change", event => {
    const input = event.target;
    if (!(input instanceof HTMLInputElement) || input.getAttribute("list") !== "currency-options") return;
    const text = input.value.trim().toLowerCase();
    const match = currencyOptions.find(c => [c.code, c.name, currencyRegion(c.code)].some(v => v.toLowerCase() === text));
    if (match) input.value = match.code;
});
function rateAttribution() {
    return '<p class="rate-credit">Rates by <a href="https://www.exchangerate-api.com" target="_blank" rel="noopener noreferrer">Exchange Rate API</a></p>';
}
function quoteText(quote) {
    return "1 " + quote.from + " = " + quote.rate + " " + quote.to +
        " · " + quote.date + " · " + quote.source + " · Converted " + quote.converted + " " + quote.to;
}
function bindConversionPreview() {
    const form = $("#edit-form");
    const preview = $("#conversion-preview");
    const refresh = () => {
        clearTimeout(previewTimer);
        const version = ++previewVersion;
        preview.textContent = "Enter an amount and currency to preview conversion.";
        const from = $("#edit-currency")?.value.trim().toUpperCase();
        const amount = $("#edit-amount")?.value;
        if (!from || !amount || !currencyOptions.some(c => c.code === from)) return;
        previewTimer = setTimeout(async () => {
            try {
                const quote = await api("/currencies/quote", { method: "POST",
                    body: JSON.stringify({ from, to: state.currency, amount }) });
                if (version === previewVersion && preview.isConnected) preview.textContent = quoteText(quote);
            } catch (error) {
                if (version === previewVersion && preview.isConnected) preview.textContent = error.message;
            }
        }, 350);
    };
    form.oninput = refresh;
    refresh();
}
async function currencySettings() {
    const rates = await api("/currencies/manual");
    const rows = rates.map(r => '<li>' + escapeText(r.from + " → " + r.to + " · " + r.rate + " · " + r.date) + '</li>').join("");
    return '<section class="panel"><div class="panel-heading"><div><h2>Currency preferences</h2>' +
        '<p class="panel-subtitle">Your base currency is used for totals and reports.</p></div></div>' +
        '<form id="currency-preference" class="profile-form">' +
        currencyField("base-currency", "Base currency", state.currency, "currency") +
        '<button class="primary-button">Save currency</button></form></section>' +
        '<section class="panel"><h2>Manual exchange rates</h2><p class="panel-subtitle">A saved rate is used only when the rate service is unavailable. Enter the target units for one source unit.</p>' +
        '<form id="manual-rate" class="profile-form">' +
        currencyField("manual-from", "From", "", "from") + currencyField("manual-to", "To", state.currency, "to") +
        '<div class="field"><label for="manual-value">Rate</label><input id="manual-value" name="rate" type="number" min="0.0000000000000001" step="any" required></div>' +
        '<div class="field"><label for="manual-date">Rate date</label><input id="manual-date" name="date" type="date" value="' + localDate() + '" max="' + localDate() + '" required></div>' +
        '<button class="secondary-button">Save manual rate</button></form>' +
        (rows ? '<ul class="manual-list">' + rows + '</ul>' : "") + rateAttribution() + '</section>';
}
function converterPanel() {
    return '<section class="panel"><h2>Currency converter</h2><p class="panel-subtitle">Compare currencies using the latest available rate.</p>' +
        '<form id="converter-form" class="profile-form">' +
        currencyField("convert-from", "From currency", state.currency, "from") +
        '<button type="button" id="swap-currencies" class="secondary-button">Swap currencies ⇅</button>' +
        currencyField("convert-to", "To currency", state.currency === "USD" ? "INR" : "USD", "to") +
        '<div class="field"><label for="convert-amount">Amount</label><input id="convert-amount" name="amount" type="number" min="0.0001" step="any" required></div>' +
        '<button class="primary-button">Convert</button></form><p id="converter-result" class="conversion-preview" role="status"></p>' +
        rateAttribution() + '</section>';
}
function bindCurrencyPage() {
    const swap = $("#swap-currencies");
    if (swap) swap.onclick = () => {
        const from = $("#convert-from"), to = $("#convert-to");
        [from.value, to.value] = [to.value, from.value];
        $("#converter-result").textContent = "";
    };
}
document.addEventListener("submit", async event => {
    const form = event.target;
    if (!["currency-preference", "manual-rate", "converter-form"].includes(form.id)) return;
    event.preventDefault();
    const data = Object.fromEntries(new FormData(form));
    const button = form.querySelector('button[type="submit"], button:not([type])');
    if (button) button.disabled = true;
    try {
        if (form.id === "currency-preference") {
            const result = await api("/currencies/preference", { method: "PUT", body: JSON.stringify(data) });
            state.currency = result.currency;
            toast("Base currency saved.");
            render();
        } else if (form.id === "manual-rate") {
            await api("/currencies/manual", { method: "PUT", body: JSON.stringify(data) });
            toast("Manual rate saved."); render();
        } else {
            const result = await api("/currencies/quote", { method: "POST", body: JSON.stringify(data) });
            $("#converter-result").textContent = quoteText(result);
        }
    } catch (error) { toast(error.message, true); }
    finally { if (button) button.disabled = false; }
});
initialize();
