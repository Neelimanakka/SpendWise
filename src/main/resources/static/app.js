"use strict";

const $ = (selector) => document.querySelector(selector);
const page = $("#page");
const editor = $("#editor");
const confirmDialog = $("#confirm-dialog");
const views = {
    overview: ["Dashboard", "Your financial picture, at a glance.", "FINANCE WORKSPACE"],
    transactions: ["Transactions", "Review income and expenses in one ledger.", "TRANSACTION LEDGER"],
    profile: ["My profile", "Manage your account details and password.", "ACCOUNT SETTINGS"],
    settings: ["Settings", "Manage your currency preferences and manual rates.", "ACCOUNT SETTINGS"],
    converter: ["Currency Converter", "Convert amounts using the latest available exchange rates.", "FINANCE TOOLS"],
    income: ["Income", "Track incoming money and review your income history.", "TRANSACTION LEDGER"],
    expenses: ["Expenses", "Track spending and keep your categories organized.", "TRANSACTION LEDGER"],
    budgets: ["Budgets", "Plan monthly spending and monitor your limits.", "MONTHLY PLANNING"],
    reports: ["Reports", "Explore monthly results and filtered transactions.", "FINANCIAL INSIGHTS"]
};
const colors = {
    FOOD: "#43ab95", TRAVEL: "#6681d6", SHOPPING: "#d88a76", EDUCATION: "#9a78ce",
    BILLS: "#d4a04b", HEALTHCARE: "#57a6bd", OTHER: "#8996ab"
};
const statusLabels = { ON_TRACK: "On track", NEAR: "Approaching limit", REACHED: "Limit reached", EXCEEDED: "Over budget" };
const state = {
    view: "overview", month: localMonth(), currency: "USD", categories: [], records: new Map(),
    filters: { from: "", to: "", category: "", type: "" }, version: 0, editing: null, deleting: null
};
let toastTimer;

function localDate() {
    const date = new Date();
    return date.getFullYear() + "-" + String(date.getMonth() + 1).padStart(2, "0") + "-" + String(date.getDate()).padStart(2, "0");
}
function localMonth() { return localDate().slice(0, 7); }
function escapeText(value) {
    return String(value ?? "").replace(/[&<>"']/g, (char) => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[char]);
}
function icon(name) {
    return '<svg class="icon" aria-hidden="true"><use href="#i-' + name + '"/></svg>';
}
function label(value) {
    return value ? value.charAt(0) + value.slice(1).toLowerCase() : "Uncategorized";
}
function money(value) {
    return new Intl.NumberFormat(undefined, { style: "currency", currency: state.currency }).format(Number(value || 0));
}
function compactMoney(value) {
    return new Intl.NumberFormat(undefined, {
        style: "currency", currency: state.currency, notation: "compact", maximumFractionDigits: 1
    }).format(value);
}
function monthLabel(month, short = false) {
    const date = new Date(month + "-01T12:00:00");
    return date.toLocaleDateString(undefined, short ? { month: "short" } : { month: "long", year: "numeric" });
}
function dateLabel(date) {
    return new Date(date + "T12:00:00").toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" });
}
function monthRange(month) {
    const parts = month.split("-").map(Number);
    const end = new Date(parts[0], parts[1], 0).getDate();
    return { from: month + "-01", to: month + "-" + String(end).padStart(2, "0"), category: "", type: "" };
}
async function api(path, options = {}) {
    const token = document.cookie.split("; ").find(c => c.startsWith("XSRF-TOKEN="))?.split("=")[1];
    const response = await fetch("/api" + path, {
        ...options, cache: "no-store", headers: { "Content-Type": "application/json",
            ...(token ? { "X-XSRF-TOKEN": decodeURIComponent(token) } : {}), ...(options.headers || {}) }
    });
    if (response.status === 401) { location.replace("/"); throw new Error("Please sign in again."); }
    if (response.status === 204) return null;
    const body = await response.json().catch(() => ({}));
    if (!response.ok) {
        const fields = body.fields ? Object.entries(body.fields).map(([key, value]) => label(key) + ": " + value).join(" ") : "";
        throw new Error(fields || body.message || "The request could not be completed.");
    }
    return body;
}
function toast(message, error = false) {
    const element = $("#toast");
    element.textContent = message;
    element.classList.toggle("error", error);
    element.hidden = false;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { element.hidden = true; }, 3800);
}
function remember(items, kind) {
    items.forEach((item) => state.records.set(kind + ":" + item.id, item));
}
function categoryOptions(selected = "", all = false) {
    const first = all ? '<option value="">All categories</option>' : '<option value="">Choose a category</option>';
    return first + state.categories.map((category) =>
        '<option value="' + category + '"' + (category === selected ? " selected" : "") + ">" + label(category) + "</option>"
    ).join("");
}
function emptyState(title, description, action = "") {
    return '<div class="empty"><div class="metric-icon tone-blue">' + icon("wallet") + "</div><h3>" +
        escapeText(title) + "</h3><p>" + escapeText(description) + "</p>" + action + "</div>";
}
function metric(title, value, caption, tone, symbol) {
    return '<article class="metric tone-' + tone + '"><div class="metric-icon">' + icon(symbol) +
        '</div><p class="metric-label">' + title + '</p><p class="metric-value">' + escapeText(money(value)) +
        '</p><p class="metric-caption">' + caption + "</p></article>";
}
function metrics(items) { return '<div class="metrics">' + items.join("") + "</div>"; }
function legendItem(title, color) {
    return '<span class="legend-item"><i class="dot" style="--dot:' + color + '"></i>' + title + "</span>";
}
function cashChart(points) {
    const peak = Math.max(0, ...points.flatMap((point) => [Number(point.income), Number(point.expenses)]));
    const raw = peak || 100;
    const magnitude = Math.pow(10, Math.floor(Math.log10(raw)));
    const ceiling = [1, 2, 5, 10].find((step) => step * magnitude >= raw) * magnitude;
    const axis = [1, .75, .5, .25, 0].map((fraction) => "<span>" + escapeText(compactMoney(ceiling * fraction)) + "</span>").join("");
    const bars = points.map((point) => {
        const income = Number(point.income);
        const expense = Number(point.expenses);
        const detail = monthLabel(point.month) + ": income " + money(income) + ", expenses " + money(expense);
        return '<div class="bar-group" title="' + escapeText(detail) + '" aria-label="' + escapeText(detail) + '">' +
            '<div class="bar-pair"><i class="bar income" style="height:' + (income / ceiling * 100) + '%"></i>' +
            '<i class="bar expense" style="height:' + (expense / ceiling * 100) + '%"></i></div>' +
            '<span class="bar-label">' + escapeText(monthLabel(point.month, true)) + "</span></div>";
    }).join("");
    return '<section class="panel"><div class="panel-heading"><div><h2>Cash flow</h2>' +
        '<p class="panel-subtitle">Income and expenses over six months</p></div></div>' +
        '<div class="legend">' + legendItem("Income", "#44af98") + legendItem("Expenses", "#e78877") + "</div>" +
        '<div class="cash-chart" role="img" aria-label="Six month income and expense chart">' +
        '<div class="chart-axis">' + axis + '</div><div class="chart-plot"><div class="grid-lines"><i></i><i></i><i></i><i></i><i></i></div>' +
        bars + "</div></div></section>";
}
function categoryChart(report) {
    const categories = report.categories;
    let position = 0;
    const total = Number(report.expenses);
    const segments = categories.map((entry) => {
        const start = position;
        position += Number(entry.amount) / total * 100;
        return colors[entry.category] + " " + start + "% " + position + "%";
    });
    const ring = segments.length ? "conic-gradient(" + segments.join(",") + ")" : "#e8edf3";
    const rows = categories.map((entry) => '<div class="category-row">' +
        legendItem(label(entry.category), colors[entry.category]) + "<strong>" + escapeText(money(entry.amount)) + "</strong></div>").join("");
    return '<section class="panel"><div class="panel-heading"><div><h2>Spending mix</h2>' +
        '<p class="panel-subtitle">' + escapeText(monthLabel(report.month)) + " by category</p></div></div>" +
        '<div class="donut-wrap"><div class="donut" style="--ring:' + ring + '" role="img" aria-label="Category spending chart">' +
        '<div class="donut-center"><strong>' + escapeText(compactMoney(total)) + '</strong><span>Spent</span></div></div>' +
        (rows ? '<div class="category-list">' + rows + "</div>" : '<p class="panel-subtitle">No expenses for this month.</p>') +
        "</div></section>";
}
function rowActions(id, kind) {
    return '<div class="row-actions"><button class="icon-button" data-action="edit" data-kind="' + kind + '" data-id="' + id +
        '" aria-label="Edit ' + kind + '">' + icon("edit") + '</button><button class="icon-button delete" data-action="delete" data-kind="' +
        kind + '" data-id="' + id + '" aria-label="Delete ' + kind + '">' + icon("trash") + "</button></div>";
}
function transactionTable(items, title, subtitle = "", link = false, showType = false) {
    remember(items, "transaction");
    const rows = items.map((item) => {
        const income = item.type === "INCOME";
        const tone = income ? "green" : "coral";
        return "<tr><td><div class=\"transaction-name\"><span class=\"category-icon tone-" + tone + '">' +
            icon(income ? "in" : "out") + "</span><span>" + escapeText(item.description) +
              '<small class="original-value">' + escapeText(item.currency + " " + item.originalAmount) + "</small>" +
              (item.currency !== item.snapshotCurrency && item.rateDate ? '<small class="original-value">' +
                  escapeText("Recorded rate: 1 " + item.currency + " = " + item.exchangeRate + " " + item.snapshotCurrency + " · " + item.rateDate) +
                  "</small>" : "") + "</span></div></td>" +
            (showType ? "<td>" + (income ? "Income" : "Expense") + "</td>" : "") +
            "<td>" + escapeText(income ? (showType ? "—" : "Income") : label(item.category)) + "</td><td>" + escapeText(dateLabel(item.date)) +
            '</td><td class="amount ' + (income ? "positive" : "negative") + '">' + (income ? "+" : "−") +
            escapeText(money(item.amount)) + "</td><td>" + rowActions(item.id, "transaction") + "</td></tr>";
    }).join("");
    return '<section class="panel"><div class="panel-heading"><div><h2>' + title + "</h2>" +
        (subtitle ? '<p class="panel-subtitle">' + subtitle + "</p>" : "") + "</div>" +
        (link ? '<button class="text-link" data-view="reports">View reports</button>' : "") + "</div>" +
        (rows ? '<div class="table-scroll"><table><thead><tr><th>Description</th>' + (showType ? "<th>Type</th>" : "") +
            '<th>Category</th><th>Date</th><th>Amount</th><th>Actions</th></tr></thead><tbody>' +
            rows + "</tbody></table></div>" : emptyState("No transactions yet", "Add a transaction or adjust your filters to see results.")) +
        "</section>";
}

function filterForm(includeCategory, includeType = false) {
    const filters = state.filters;
    return '<form id="filters" class="filter-form">' +
        '<div class="field"><label for="filter-from">From</label><input id="filter-from" name="from" type="date" value="' + escapeText(filters.from) + '"></div>' +
        '<div class="field"><label for="filter-to">To</label><input id="filter-to" name="to" type="date" value="' + escapeText(filters.to) + '"></div>' +
        (includeType ? '<div class="field"><label for="filter-type">Type</label><select id="filter-type" name="type">' +
            '<option value="">All types</option><option value="INCOME"' + (filters.type === "INCOME" ? " selected" : "") + '>Income</option>' +
            '<option value="EXPENSE"' + (filters.type === "EXPENSE" ? " selected" : "") + '>Expense</option></select></div>' : "") +
        (includeCategory ? '<div class="field"><label for="filter-category">Category</label><select id="filter-category" name="category"' +
            (includeType && filters.type === "INCOME" ? " disabled" : "") + '>' +
            categoryOptions(filters.category, true) + "</select></div>" : "") +
        '<button class="secondary-button" type="submit">' + icon("filter") + ' Apply</button>' +
        '<button class="text-link" type="button" data-action="clear-filters">Reset</button></form>';
}
function transactionQuery(type = "") {
    const params = new URLSearchParams();
    Object.entries(state.filters).forEach(([key, value]) => { if (value) params.set(key, value); });
    if (type) params.set("type", type);
    return "/transactions" + (params.size ? "?" + params.toString() : "");
}
function budgetCards(budgets) {
    remember(budgets, "budget");
    if (!budgets.length) {
        return '<section class="panel">' + emptyState("No budgets for this month",
            "Set a limit for a category to track your spending.",
            '<button class="primary-button" data-action="add-budget">' + icon("plus") + " Set budget</button>") + "</section>";
    }
    return '<div class="budget-grid">' + budgets.map((budget) => {
        const status = budget.status.toLowerCase().replace("_", "-");
        return '<article class="panel budget-card"><div class="panel-heading"><div><p class="eyebrow">CATEGORY</p><h2>' +
            label(budget.category) + '</h2></div>' + rowActions(budget.id, "budget") + "</div>" +
              '<p class="budget-amount">' + escapeText(money(budget.amount)) + '</p><small class="original-value">' +
              escapeText(budget.currency + " " + budget.originalAmount) + '</small><span class="badge ' + status + '">' +
            statusLabels[budget.status] + '</span><div class="progress ' + status + '" role="progressbar" aria-label="Budget used" aria-valuemin="0" aria-valuemax="100" aria-valuenow="' +
            Math.min(budget.percent, 100) + '"><i style="width:' + Math.min(budget.percent, 100) + '%"></i></div>' +
            '<div class="budget-details"><div><span>Spent</span><strong>' + escapeText(money(budget.spent)) +
            '</strong></div><div><span>Remaining</span><strong class="' + (Number(budget.remaining) < 0 ? "negative" : "positive") + '">' +
            escapeText(money(budget.remaining)) + '</strong></div><div><span>Used</span><strong>' + budget.percent + "%</strong></div></div></article>";
    }).join("") + "</div>";
}
function reportMetrics(report) {
    const rate = Number(report.income) ? (Number(report.savings) / Number(report.income) * 100).toFixed(1) + "%" : "—";
    return metrics([
        metric("Monthly income", report.income, "Selected month", "green", "in"),
        metric("Monthly expenses", report.expenses, "Selected month", "coral", "out"),
        metric("Net savings", report.savings, "Income less expenses", "violet", "pig"),
        '<article class="metric tone-blue"><div class="metric-icon">' + icon("report") +
        '</div><p class="metric-label">Savings rate</p><p class="metric-value">' + escapeText(rate) +
        '</p><p class="metric-caption">Share of income saved</p></article>'
    ]);
}
function updateHeading() {
    const [title, subtitle, eyebrow] = views[state.view];
    $("#page-title").textContent = title;
    $("#page-subtitle").textContent = subtitle;
    $("#eyebrow").textContent = eyebrow;
    $("#crumb").textContent = title;
    $("#month-control").hidden = ["income", "expenses", "transactions", "profile", "settings", "converter"].includes(state.view);
    $("#month").value = state.month;
    $("#primary-action").hidden = ["reports", "profile", "settings", "converter"].includes(state.view);
    $("#action-label").textContent = ({
        overview: "Add transaction", transactions: "Add transaction", income: "Add income", expenses: "Add expense",
        budgets: "Set budget", reports: "", profile: "", settings: "", converter: ""
    })[state.view];
    document.querySelectorAll(".nav-item").forEach((button) => {
        button.classList.toggle("active", button.dataset.view === state.view);
        if (button.dataset.view === state.view) button.setAttribute("aria-current", "page");
        else button.removeAttribute("aria-current");
    });
}
async function render() {
    const version = ++state.version;
    state.records.clear();
    updateHeading();
    page.innerHTML = '<div class="loading"><span class="spinner"></span> Loading your workspace…</div>';
    try {
        let html;
        const month = encodeURIComponent(state.month);
        if (state.view === "settings" || state.view === "converter") {
            html = state.view === "settings" ? await currencySettings() : converterPanel();
            if (version !== state.version) return;
            page.innerHTML = html;
            bindCurrencyPage();
            return;
        } else if (state.view === "profile") {
            const profile = await api("/profile");
            if (version !== state.version) return;
            html = '<div class="report-stack"><section class="panel"><h2>Account details</h2>' +
                '<p class="panel-subtitle">Created ' + escapeText(new Date(profile.createdAt).toLocaleDateString()) + '</p>' +
                '<form id="profile-form" class="profile-form"><div class="field"><label for="profile-name">Full name</label>' +
                '<input id="profile-name" name="name" required maxlength="100"></div><div class="field"><label for="profile-email">Email</label>' +
                '<input id="profile-email" name="email" type="email" required></div><button class="primary-button">Save changes</button></form></section>' +
                '<section class="panel"><h2>Change password</h2><form id="password-form" class="profile-form">' +
                '<div class="field"><label for="current-password">Current password</label><input id="current-password" name="currentPassword" type="password" autocomplete="current-password" required></div>' +
                '<div class="field"><label for="new-password">New password</label><input id="new-password" name="password" type="password" autocomplete="new-password" required></div>' +
                '<div class="field"><label for="confirm-password">Confirm password</label><input id="confirm-password" name="confirm" type="password" autocomplete="new-password" required></div>' +
                '<button class="primary-button">Change password</button></form></section>' + await currencySettings() + '</div>';
            page.innerHTML = html;
            $("#profile-name").value = profile.name;
            $("#profile-email").value = profile.email;
            bindCurrencyPage();
            return;
        } else if (state.view === "overview") {
            const [dashboard, report] = await Promise.all([api("/dashboard?month=" + month), api("/reports?month=" + month)]);
            if (version !== state.version) return;
            html = metrics([
                metric("Total income", dashboard.totalIncome, "All transactions", "green", "in"),
                metric("Total expenses", dashboard.totalExpenses, "All transactions", "coral", "out"),
                metric("Current balance", dashboard.balance, "Income less expenses", "blue", "wallet"),
                metric("Monthly savings", dashboard.monthlySavings, monthLabel(state.month), "violet", "pig")
            ]) + '<div class="chart-grid">' + cashChart(dashboard.trend) + categoryChart(report) + "</div>" +
                transactionTable(dashboard.recent, "Recent transactions", "Your five latest entries", true);
        } else if (state.view === "transactions") {
            const items = await api(transactionQuery());
            if (version !== state.version) return;
            html = '<section class="panel"><div class="panel-heading"><div><h2>Filter transactions</h2></div></div>' +
                filterForm(true, true) + "</section><div style=\"height:16px\"></div>" +
                transactionTable(items, "Transaction history", "", false, true);
        } else if (state.view === "income" || state.view === "expenses") {
            const type = state.view === "income" ? "INCOME" : "EXPENSE";
            const items = await api(transactionQuery(type));
            if (version !== state.version) return;
            html = '<section class="panel"><div class="panel-heading"><div><h2>Filter history</h2></div></div>' +
                filterForm(type === "EXPENSE") + "</section><div style=\"height:16px\"></div>" +
                transactionTable(items, type === "INCOME" ? "Income history" : "Expense history");
        } else if (state.view === "budgets") {
            const budgets = await api("/budgets?month=" + month);
            if (version !== state.version) return;
            html = '<div class="panel-heading"><div><h2>Category budgets</h2><p class="panel-subtitle">' +
                escapeText(monthLabel(state.month)) + " · Warnings begin at 80% used.</p></div></div>" + budgetCards(budgets);
        } else {
            const [report, items] = await Promise.all([api("/reports?month=" + month), api(transactionQuery())]);
            if (version !== state.version) return;
            html = '<div class="report-stack"><div>' + reportMetrics(report) + "</div>" +
                categoryChart(report) + '<section class="panel"><div class="panel-heading"><div><h2>Transaction filters</h2>' +
                '<p class="panel-subtitle">Filters apply to the transaction list below.</p></div></div>' + filterForm(true) +
                "</section>" + transactionTable(items, "Filtered transactions") + "</div>";
        }
        page.innerHTML = html;
    } catch (error) {
        if (version !== state.version) return;
        page.innerHTML = '<div class="panel error-box"><p>Could not load the workspace.</p><span>' +
            escapeText(error.message) + '</span><button class="secondary-button" data-action="retry">Try again</button></div>';
    }
}
function navigate(view) {
    if (!views[view]) return;
    state.view = view;
    state.filters = view === "reports" ? monthRange(state.month) : { from: "", to: "", category: "", type: "" };
    closeMenu();
    $(".profile-menu").open = false;
    render();
}
function field(name, title, control) {
    return '<div class="field"><label for="edit-' + name + '">' + title + "</label>" + control + "</div>";
}
function openEditor(kind, item = null) {
    state.editing = { kind, id: item ? item.id : null };
    const form = $("#edit-form");
    form.reset();
    $("#form-error").hidden = true;
    if (kind === "budget") {
        $("#dialog-kicker").textContent = "MONTHLY PLANNING";
        $("#dialog-title").textContent = item ? "Edit budget" : "Set a budget";
        $("#form-fields").innerHTML =
            field("category", "Category", '<select id="edit-category" name="category" required>' + categoryOptions(item?.category) + "</select>") +
            field("month", "Month", '<input id="edit-month" name="month" type="month" required>') +
            field("amount", "Budget amount", '<input id="edit-amount" name="amount" type="number" min="0.0001" step="any" required>');
        form.elements.month.value = item?.month || state.month;
        form.elements.amount.value = item?.originalAmount || "";
    } else {
        $("#dialog-kicker").textContent = "TRANSACTION LEDGER";
        $("#dialog-title").textContent = item ? "Edit transaction" : "Add transaction";
        $("#form-fields").innerHTML =
            field("type", "Type", '<select id="edit-type" name="type"><option value="INCOME">Income</option><option value="EXPENSE">Expense</option></select>') +
            '<div id="category-field">' + field("category", "Category", '<select id="edit-category" name="category">' + categoryOptions(item?.category) + "</select>") + "</div>" +
            field("description", "Description", '<input id="edit-description" name="description" maxlength="250" placeholder="e.g. Monthly salary" required>') +
            field("amount", "Amount", '<input id="edit-amount" name="amount" type="number" min="0.0001" step="any" required>') +
            field("date", "Transaction date", '<input id="edit-date" name="date" type="date" required>');
        form.elements.type.value = item?.type || (state.view === "expenses" ? "EXPENSE" : "INCOME");
        form.elements.description.value = item?.description || "";
        form.elements.amount.value = item?.originalAmount || "";
        form.elements.date.value = item?.date || (state.month === localMonth() ? localDate() : state.month + "-01");
        updateCategoryField();
        form.elements.type.addEventListener("change", updateCategoryField);
    }
    $("#edit-amount").closest(".field").insertAdjacentHTML("afterend",
        currencyField("edit-currency", "Currency", item?.currency || state.currency, "currency") +
        '<p id="conversion-preview" class="conversion-preview" role="status"></p>');
    bindConversionPreview();
    editor.showModal();
}
function updateCategoryField() {
    const form = $("#edit-form");
    const expense = form.elements.type.value === "EXPENSE";
    $("#category-field").hidden = !expense;
    form.elements.category.required = expense;
    form.elements.category.disabled = !expense;
}
function closeMenu() {
    $("#sidebar").classList.remove("open");
    $("#menu-backdrop").hidden = true;
    $("#open-menu").setAttribute("aria-expanded", "false");
}
$("#open-menu").addEventListener("click", () => {
    $("#sidebar").classList.add("open");
    $("#menu-backdrop").hidden = false;
    $("#open-menu").setAttribute("aria-expanded", "true");
});
$("#close-menu").addEventListener("click", closeMenu);
$("#menu-backdrop").addEventListener("click", closeMenu);
document.addEventListener("keydown", (event) => { if (event.key === "Escape") closeMenu(); });
$("#month").addEventListener("change", (event) => {
    if (!event.target.value) return;
    state.month = event.target.value;
    if (state.view === "reports") state.filters = monthRange(state.month);
    render();
});
$("#primary-action").addEventListener("click", () => openEditor(state.view === "budgets" ? "budget" : "transaction"));
$("#close-editor").addEventListener("click", () => editor.close());
$("#cancel-editor").addEventListener("click", () => editor.close());
$("#edit-form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const { kind, id } = state.editing;
    const payload = kind === "budget"
        ? { category: data.get("category"), month: data.get("month"), amount: data.get("amount"), currency: data.get("currency") }
        : { type: data.get("type"), category: data.get("category") || null, description: data.get("description"),
            amount: data.get("amount"), currency: data.get("currency"), date: data.get("date") };
    const button = $("#save-button");
    button.disabled = true;
    button.textContent = "Saving…";
    $("#form-error").hidden = true;
    try {
        await api("/" + (kind === "budget" ? "budgets" : "transactions") + (id ? "/" + id : ""), {
            method: id ? "PUT" : "POST", body: JSON.stringify(payload)
        });
        editor.close();
        toast(id ? "Changes saved." : "Record added.");
        render();
    } catch (error) {
        $("#form-error").textContent = error.message;
        $("#form-error").hidden = false;
    } finally {
        button.disabled = false;
        button.textContent = "Save";
    }
});
$("#close-confirm").addEventListener("click", () => confirmDialog.close());
$("#cancel-delete").addEventListener("click", () => confirmDialog.close());
$("#confirm-delete").addEventListener("click", async () => {
    if (!state.deleting) return;
    const { kind, id } = state.deleting;
    const button = $("#confirm-delete");
    button.disabled = true;
    try {
        await api("/" + (kind === "budget" ? "budgets" : "transactions") + "/" + id, { method: "DELETE" });
        confirmDialog.close();
        toast("Record deleted.");
        render();
    } catch (error) {
        confirmDialog.close();
        toast(error.message, true);
    } finally {
        button.disabled = false;
        state.deleting = null;
    }
});
document.addEventListener("click", (event) => {
    const nav = event.target.closest("[data-view]");
    if (nav) { navigate(nav.dataset.view); return; }
    const action = event.target.closest("[data-action]");
    if (!action) return;
    const { action: name, kind, id } = action.dataset;
    if (name === "retry") { initialize(); return; }
    if (name === "clear-filters") {
        state.filters = { from: "", to: "", category: "", type: "" };
        render();
        return;
    }
    if (name === "add-budget") { openEditor("budget"); return; }
    if (name === "edit") {
        const item = state.records.get(kind + ":" + id);
        if (item) openEditor(kind, item);
    }
    if (name === "delete") {
        state.deleting = { kind, id };
        $("#confirm-text").textContent = "This " + kind + " will be permanently removed.";
        confirmDialog.showModal();
    }
});
document.addEventListener("submit", (event) => {
    if (event.target.id !== "filters") return;
    event.preventDefault();
    const data = new FormData(event.target);
    state.filters = {
        from: data.get("from") || "", to: data.get("to") || "",
        category: data.get("category") || "", type: data.get("type") || ""
    };
    render();
});
document.addEventListener("change", (event) => {
    if (event.target.id !== "filter-type") return;
    const category = $("#filter-category");
    const income = event.target.value === "INCOME";
    category.disabled = income;
    if (income) category.value = "";
});
async function signOut() {
    await api("/logout", { method: "POST" });
    location.replace("/");
}
$("#logout").addEventListener("click", async () => {
    if (!confirm("Sign out of SpendWise?")) return;
    try { await signOut(); } catch (error) { toast(error.message, true); }
});
document.addEventListener("submit", async event => {
    if (!["profile-form", "password-form"].includes(event.target.id)) return;
    event.preventDefault();
    const form = event.target;
    const data = Object.fromEntries(new FormData(form));
    const button = form.querySelector("button");
    button.disabled = true;
    try {
        if (form.id === "profile-form") {
            const old = await api("/profile");
            const updated = await api("/profile", { method: "PUT", body: JSON.stringify(data) });
            if (old.email !== updated.email) { await signOut(); return; }
            setIdentity(updated);
            toast("Profile saved.");
        } else {
            await api("/profile/password", { method: "POST", body: JSON.stringify(data) });
            await signOut();
        }
    } catch (error) { toast(error.message, true); }
    finally { button.disabled = false; }
});
function setIdentity(profile) {
    $("#user-name").textContent = profile.name;
    $("#avatar").textContent = profile.name.trim().split(/\s+/).slice(0, 2).map(part => part[0]).join("").toUpperCase();
}
async function initialize() {
    try {
        const profile = await api("/profile");
        setIdentity(profile);
        await fetch("/api/csrf", { cache: "no-store" });
        const meta = await api("/meta");
        state.currency = meta.currency;
        state.categories = meta.categories;
        await loadCurrencyOptions();
        await render();
    } catch (error) {
        page.innerHTML = '<div class="panel error-box"><p>Could not connect to SpendWise.</p><span>' +
            escapeText(error.message) + '</span><button class="secondary-button" data-action="retry">Try again</button></div>';
    }
}
$("#today").textContent = new Date().toLocaleDateString(undefined, { weekday: "short", month: "short", day: "numeric", year: "numeric" });
