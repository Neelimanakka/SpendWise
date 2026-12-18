"use strict";
const form = document.querySelector("#auth-form");
const notice = document.querySelector("#notice");
const resetToken = new URLSearchParams(location.search).get("reset");
if (resetToken) history.replaceState(null, "", "/");
let mode = resetToken ? "reset" : "login";

function csrf() {
    return document.cookie.split("; ").find(c => c.startsWith("XSRF-TOKEN="))?.split("=")[1] || "";
}
async function request(path, body, type = "application/json") {
    await fetch("/api/csrf", { cache: "no-store" });
    const response = await fetch(path, { method: "POST", headers: {
        "Content-Type": type, "X-XSRF-TOKEN": decodeURIComponent(csrf())
    }, body });
    if (!response.ok) {
        const data = await response.json().catch(() => ({}));
        throw new Error(data.message || "Request failed. Please try again.");
    }
}
function message(text, error = false) {
    notice.textContent = text;
    notice.classList.toggle("error", error);
    notice.hidden = false;
}
function field(name, title, type, autocomplete) {
    const password = type === "password";
    return '<label for="auth-' + name + '">' + title + '</label><div class="' + (password ? "password" : "input-wrap") +
        '"><input id="auth-' + name + '" name="' + name + '" type="' + type + '" autocomplete="' + autocomplete + '" required' +
        (name === "name" ? ' maxlength="100"' : "") + '>' +
        (password ? '<button type="button" class="reveal" data-reveal="auth-' + name + '" aria-label="Show password">Show</button>' : "") + '</div>';
}
function show(next, success = "") {
    mode = next;
    notice.hidden = true;
    const titles = {
        login: ["Welcome back", "Sign in to open your finance dashboard.", "Sign In"],
        register: ["Create account", "Set up your personal finance workspace.", "Create Account"],
        forgot: ["Forgot password", "Enter your registered email to request a reset link.", "Send reset link"],
        reset: ["Set new password", "Choose a strong password for your account.", "Reset password"]
    };
    const [title, intro, button] = titles[mode];
    document.querySelector("#auth-title").textContent = title;
    document.querySelector("#auth-intro").textContent = intro;
    form.innerHTML = (mode === "register" ? field("name", "Full name", "text", "name") : "") +
        (mode !== "reset" ? field("email", "Email address", "email", "email") : "") +
        (mode !== "forgot" ? field("password", "Password", "password", mode === "login" ? "current-password" : "new-password") : "") +
        (["register", "reset"].includes(mode) ? field("confirm", "Confirm password", "password", "new-password") +
            '<small>Use 10–72 bytes with uppercase, lowercase, a number and a symbol.</small>' : "") +
        (mode === "login" ? '<label class="remember"><input name="remember" type="checkbox"> Remember me on this device</label>' : "") +
        '<button class="submit" type="submit">' + button + '</button>';
    document.querySelector("#auth-links").innerHTML = mode === "login"
        ? '<a href="#forgot" data-mode="forgot">Forgot password?</a><span>Don’t have an account? <a href="#register" data-mode="register">Create Account</a></span>'
        : '<a href="#login" data-mode="login">Back to sign in</a>';
    if (success) message(success);
}
document.addEventListener("click", event => {
    const link = event.target.closest("[data-mode]");
    if (link) { event.preventDefault(); show(link.dataset.mode); return; }
    const reveal = event.target.closest("[data-reveal]");
    if (reveal) {
        const input = document.getElementById(reveal.dataset.reveal);
        const visible = input.type === "password";
        input.type = visible ? "text" : "password";
        reveal.textContent = visible ? "Hide" : "Show";
        reveal.setAttribute("aria-label", visible ? "Hide password" : "Show password");
    }
});
form.addEventListener("submit", async event => {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(form));
    const button = form.querySelector(".submit");
    button.disabled = true;
    try {
        if (mode === "login") {
            data.email = data.email.trim().toLowerCase();
            await request("/api/login", new URLSearchParams(data), "application/x-www-form-urlencoded");
            location.replace("/dashboard.html");
        } else if (mode === "register") {
            await request("/api/account/register", JSON.stringify(data));
            show("login", "Account created. You can now sign in.");
        } else if (mode === "forgot") {
            await request("/api/account/forgot", JSON.stringify(data));
            show("login", "If the account exists, a reset email has been sent.");
        } else {
            await request("/api/account/reset", JSON.stringify({ ...data, token: resetToken }));
            show("login", "Password updated. Please sign in.");
        }
    } catch (error) { message(error.message, true); }
    finally { button.disabled = false; }
});
show(mode);
if (!resetToken) fetch("/api/profile", { cache: "no-store" }).then(r => {
    if (r.ok) location.replace("/dashboard.html");
}).catch(() => {});
