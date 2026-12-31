import { api, actions, bindForm, button, empty, form, jobCard, jobDetail, modal, toast } from "./common.js";
import { installOtp, otpField, phoneField } from "./student.js";

const page = document.body.dataset.page;

async function featured() {
    const region = document.querySelector("#featured");
    const search = document.querySelector("#opportunity-search");
    let revision = 0;
    async function load(filters) {
        const current = ++revision;
        const query = new URLSearchParams({ size: "6", ...filters });
        const hasFilter = Object.values(filters).some(Boolean);
        region.innerHTML = '<p class="loading">Loading opportunities…</p>';
        try {
            const jobs = await api("/api/jobs?" + query);
            if (current !== revision) return;
            region.innerHTML = jobs.map(job => jobCard(job, '<span class="badge good">Verified employer</span>',
                button("View details", "details", job.id))).join("") || empty(hasFilter
                    ? "No open roles match this search. Try another title or location."
                    : "There are no open roles right now. Check back for new listings.");
        } catch {
            if (current === revision) region.innerHTML = empty("Opportunities are temporarily unavailable. Try again shortly.");
        }
    }
    actions(region, { details: async id => {
        const job = await api("/api/jobs/" + id);
        modal(job.title, `${jobDetail(job)}<a href="/jobs.html?id=${id}&amp;source=CAREERCONNECT" class="button primary">Open listing</a>`);
    } });
    search.addEventListener("submit", event => {
        event.preventDefault();
        const filters = Object.fromEntries([...new FormData(search)].map(([name, value]) => [name, value.trim()]));
        load(filters);
    });
    await load({});
}

async function platformStats() {
    const stats = document.querySelector("#site-stats");
    try {
        const summary = await api("/api/public/site-summary");
        const format = new Intl.NumberFormat("en-IN");
        for (const element of stats.querySelectorAll("[data-stat]")) {
            const value = summary[element.dataset.stat];
            if (Number.isFinite(value)) element.textContent = format.format(value);
        }
    } catch {
        stats.setAttribute("aria-label", "Platform counts are temporarily unavailable");
    }
}

function authentication() {
    const register = page === "register";
    const query = new URLSearchParams(location.search);
    const role = query.get("role") === "recruiter" ? "recruiter" : "student";
    const fields = [];
    if (register) {
        document.querySelector(`#${role}-choice`).setAttribute("aria-current", "page");
        document.querySelector("#auth-title").textContent = "Create a " + role + " account";
        fields.push(["name", "Full name", "text", { required: true, max: 100, autocomplete: "name" }]);
        if (role === "recruiter") fields.push(["companyName", "Company name", "text", { required: true, max: 140, autocomplete: "organization" }]);
    }
    fields.push(["email", "Email address", "email", { required: true, max: 254, autocomplete: "username" }]);
    fields.push(["password", "Password", "password", {
        required: true, min: register ? 10 : undefined, max: 72,
        autocomplete: register ? "new-password" : "current-password"
    }]);
    if (register && role === "student") fields.push(phoneField, otpField);
    document.querySelector("#auth-form").outerHTML = form(fields, {}, register ? "Create account" : "Sign in", true);
    if (query.get("password") === "updated") toast("Password changed. Sign in with your new password.");
    if (query.get("account") === "email") toast("Email updated. Sign in with your new address.");
    if (query.get("account") === "deleted") toast("Your student account was deleted.");
    if (query.get("account") === "recruiter-deleted") toast("Your recruiter account was deleted.");
    const authForm = document.querySelector(".auth-card form");
    if (register && role === "student") installOtp(authForm, "/api/auth/register/student/otp");
    bindForm(authForm, async data => {
        data.email = data.email.trim();
        if (register) await api("/api/auth/register/" + role, "POST", data);
        await api("/api/auth/login", "POST", { email: data.email, password: data.password }, true);
        const job = query.get("job");
        if (query.get("next") === "support") {
            const user = await api("/api/auth/me");
            location.assign(user.role === "STUDENT" ? "/dashboard.html#adminmail" : "/dashboard.html#support");
        } else {
            location.assign(/^\d{1,16}$/.test(job || "") ? "/jobs.html?id=" + job : "/dashboard.html");
        }
    });
}

if (page === "home") {
    featured();
    platformStats();
}
if (page === "login" || page === "register") authentication();
