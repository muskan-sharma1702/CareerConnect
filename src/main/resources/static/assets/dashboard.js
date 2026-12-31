import { api, actions, badge, bindForm, button, closeDialog, confirmAction, date, editor, empty, esc,
    form, jobCard, jobDetail, label, modal, report, toast } from "./common.js";
import { bindPortfolio, bindStudentAccount, installStudentHeader, phoneField, portfolioMarkup,
    refreshStudentHeader, strengthCard, studentAccountMarkup, studentOverview } from "./student.js";
import { bindCompanyControls, companyControls, recruiterHeader, recruiterViews, recruitmentModeration,
    refreshRecruiterHeader, studentHiringViews } from "./recruiter.js";
import { administratorLinks, adminHeader, adminViews, platformMessages, recruiterVerificationView,
    refreshAdminHeader, submitComplaint } from "./admin.js";

const main = document.querySelector("#dashboard-main");
const sidebar = document.querySelector("#sidebar");
const nav = document.querySelector("#dashboard-nav");
const menu = document.querySelector("#menu-toggle");
const links = {
    STUDENT: { overview: "Overview", profile: "My profile", jobs: "Explore jobs", applications: "Applications",
        interviews: "Interview schedule", messages: "Messages", adminmail: "Admin messages", report: "Report a concern", account: "Account" },
    RECRUITER: { overview: "Overview", profile: "Company profile", jobs: "My jobs", candidates: "All candidates",
        pipeline: "Hiring pipeline", interviews: "Interview schedule", messages: "Messages", announcements: "Public announcements",
        screening: "Smart screening", analytics: "Recruitment analytics", payments: "Payments and verification",
        "verification-center":"Verification case", adminmail:"Admin messages", report:"Report a concern",
        notifications: "Notifications", account: "Account settings", help: "Help center", support: "Support" },
    ADMIN: administratorLinks
};
const icons = { overview: "◈", profile: "◎", jobs: "◇", students: "◎", recruiters: "▣", applications: "↗", account: "⚙" };
const employment = ["INTERNSHIP", "FULL_TIME", "PART_TIME", "CONTRACT"];
const stages = ["APPLIED", "UNDER_REVIEW", "SHORTLISTED", "INTERVIEW_SCHEDULED", "SELECTED", "REJECTED"];
const sections = [
    ["skills", "Skills", "Skill", "Proficiency", 100],
    ["education", "Education", "Degree or qualification", "Institution", 160, "Graduation year"],
    ["projects", "Projects", "Project name", "Description", 1200],
    ["certifications", "Certifications", "Certification", "Issuer", 160, "Year earned"]
];
const field = (name, title, max, required = false, type = "text") => [name, title, type, { max, required }];
const studentFields = [field("name", "Full name", 100, true), phoneField,
    field("location", "City, state (optional)", 120), field("qualification", "Qualification", 120), field("bio", "About you", 1500, false, "textarea")];
const companyFields = [field("name", "Recruiter name", 100, true), field("companyName", "Company name", 140, true),
    field("location", "Location", 120), field("website", "Website", 255, false, "url"),
    field("description", "Company description", 2000, false, "textarea")];
const jobFields = [field("title", "Job title", 140, true), field("companyName", "Company name", 140, true),
    field("location", "Location", 120, true), ["employment", "Employment type", "select", { required: true, choices: employment }],
    field("qualification", "Qualification", 120, true), field("skills", "Required skills", 1000, true),
    field("salary", "Salary (optional)", 120), ["deadline", "Application deadline", "date", { required: true }],
    field("description", "Job description", 6000, true, "textarea"), field("eligibility", "Eligibility criteria", 1500, true, "textarea")];
let user;
let base;
let version = 0;

const heading = (title, caption, control = "") =>
    `<div class="section-head"><div><h1 tabindex="-1">${esc(title)}</h1><p>${esc(caption)}</p></div>${control}</div>`;
const card = content => `<section class="card">${content}</section>`;

function identity(name) {
    user.name = name;
    document.querySelector("#user-name").textContent = name;
    document.querySelector("#avatar").textContent = name.split(/\s+/).slice(0, 2).map(part => part[0]).join("").toUpperCase();
}

async function mutation(path, method, data, message, refresh = render) {
    await api(path, method, data);
    closeDialog();
    toast(message);
    await refresh();
}

async function ask(title, message, caption, path, method, data, success, refresh) {
    if (await confirmAction(title, message, caption)) await mutation(path, method, data, success, refresh);
}

async function overview(display) {
    const stats = await api(base + "/overview");
    const cards = Object.entries(stats).sort(([a], [b]) => a.localeCompare(b)).map(([key, value]) =>
        `<article class="card stat"><strong>${Number(value)}</strong><p>${esc(key)}</p></article>`).join("");
    display(`${heading("Overview", "Welcome, " + user.name + ".", `<a class="button primary" href="#jobs">${links[user.role].jobs} ↗</a>`)}
        <div class="stat-grid">${cards}</div>`);
}

function readProfile(profile, editable) {
    return sections.filter(([key]) => !editable || key !== "certifications").map(([key, title]) => {
        const controls = item => editable ? `<div class="actions">${button("Edit", "edit-" + key, item.id)}
            ${button("Remove", "delete-" + key, item.id, "danger")}</div>` : "";
        const rows = profile[key].map(item => `<div class="list-row"><div><strong>${esc(item.title)}</strong>
            <p class="preline">${esc(item.detail)}${item.year ? " · " + item.year : ""}</p></div>${controls(item)}</div>`).join("");
        return card(`<div class="list-row"><h3>${title}</h3>${editable ? button("Add", "add-" + key) : ""}</div>
            ${rows || empty("No " + title.toLowerCase() + " added yet.")}`);
    }).join("");
}

async function profile(display) {
    const current = await api(base + "/profile");
    const student = user.role === "STUDENT";
    const company = student ? null : await api(base + "/workspace/identity");
    const title = student ? "My profile" : "Company profile";
    if (!display(`${heading(title, student ? "Manage the profile recruiters can see when you apply." : "Manage your recruiter and company information.")}
        <div class="stack">${card(`<h3>${student ? "Personal information" : "Company information"}</h3>
            <p>${esc(current.account.email)}</p>${form(student ? studentFields : companyFields,
                { ...current, name: current.account.name }, "Save changes")}`)}
        ${student ? portfolioMarkup(current) + readProfile(current, true) : companyControls(company)}</div>`)) return;
    bindForm(main.querySelector("form"), async data => {
        const result = await api(base + "/profile", "PUT", data);
        identity(result.account.name);
        toast("Profile saved.");
        if (!student) await render();
    });
    if (!student) {
        bindCompanyControls(main, render);
        return;
    }
    bindPortfolio(main, current, render);
    const anchor = location.hash.split("/")[1];
    if (anchor) document.getElementById(anchor)?.scrollIntoView({ block: "start" });

    const handlers = {};
    for (const [key, title, itemTitle, detailTitle, max, year] of sections) {
        if (key === "certifications") continue;
        const path = base + "/profile/" + key.toUpperCase();
        const fields = [field("title", itemTitle, 160, true), field("detail", detailTitle, max, true, "textarea")];
        if (year) fields.push(["year", year, "number", { min: 1900, max: 2200 }]);
        const edit = id => editor(id ? "Edit " + itemTitle.toLowerCase() : "Add to " + title.toLowerCase(),
            fields, current[key].find(item => item.id === Number(id)) ?? {}, "Save item",
            data => mutation(id ? path + "/" + id : path, id ? "PUT" : "POST", data, "Profile item saved."));
        handlers["add-" + key] = edit;
        handlers["edit-" + key] = edit;
        handlers["delete-" + key] = id => ask("Remove this item?", "The item will be removed from your profile.",
            "Remove item", path + "/" + id, "DELETE", undefined, "Profile item removed.");
    }
    actions(main, handlers);
}

async function account(display) {
    const fields = [
        ["currentPassword", "Current password", "password", { required: true, autocomplete: "current-password" }],
        ["newPassword", "New password", "password", { required: true, min: 10, max: 72, autocomplete: "new-password" }]
    ];
    if (!display(`${heading("Account", "Manage your sign-in details.")}${card(`<h3>${esc(user.email)}</h3>
        <p>Changing your password signs you out of this session.</p>${form(fields, {}, "Change password")}`)}
        ${user.role === "STUDENT" ? studentAccountMarkup() : ""}`)) return;
    if (user.role === "STUDENT") bindStudentAccount(main);
    bindForm(main.querySelector("form"), async data => {
        await api("/api/auth/password", "POST", data);
        location.assign("/login.html?password=updated");
    });
}

async function studentJobs(display) {
    const applied = new Set((await api(base + "/applications")).map(entry => entry.jobId));
    const filters = [field("title", "Job title", 160), field("company", "Company", 160), field("location", "Location", 160),
        field("skills", "Skill", 160), ["employment", "Employment type", "select", { choices: ["", ...employment] }]];
    if (!display(`${heading("Explore jobs", "Find approved opportunities by role, company, location or skill.")}
        <div class="stack">${card(form(filters, {}, "Search jobs"))}<div class="job-grid" data-results aria-live="polite"></div>
        <div class="actions" data-pagination></div></div>`)) return;
    const results = main.querySelector("[data-results]");
    const pagination = main.querySelector("[data-pagination]");
    let parameters = {};
    let page = 0;
    let revision = 0;

    async function search(next) {
        const current = ++revision;
        results.innerHTML = '<p class="loading">Searching openings…</p>';
        pagination.replaceChildren();
        const query = new URLSearchParams(Object.entries(parameters).filter(([, value]) => value.trim()));
        query.set("page", next);
        query.set("size", 12);
        let jobs;
        try {
            jobs = await api("/api/jobs?" + query);
        } catch (error) {
            if (current === revision) results.innerHTML = empty("Opportunities could not be loaded.");
            throw error;
        }
        if (current !== revision || !results.isConnected) return;
        if (!jobs.length && next > 0) return search(next - 1);
        page = next;
        results.innerHTML = jobs.map(job => jobCard(job, applied.has(job.id) ? badge("APPLIED") : "",
            button("View details", "details", job.id))).join("") || empty("No open jobs match your search.");
        pagination.innerHTML = `${page ? button("Previous", "previous") + "<span>Page " + (page + 1) + "</span>" : ""}
            ${jobs.length === 12 ? button("Next", "next") : ""}`;
    }

    actions(results, { details: async id => {
        const job = await api("/api/jobs/" + id);
        const region = modal(job.title, `${jobDetail(job)}${applied.has(job.id) ? badge("APPLIED")
            : button("Apply for this job", "apply", id, "primary")}`);
        actions(region, { apply: () => ask("Submit application?", "The recruiter will be able to review your profile.",
            "Submit application", base + "/jobs/" + id + "/applications", "POST", undefined, "Application submitted.",
            () => { applied.add(job.id); return search(page); }) });
    } });
    actions(pagination, { previous: () => search(page - 1), next: () => search(page + 1) });
    bindForm(main.querySelector("form"), data => { parameters = data; return search(0); });
    await search(0);
}

async function applications(display) {
    const admin = user.role === "ADMIN";
    const entries = await api(base + "/applications");
    const content = entries.map(entry => `<div class="list-row"><div><strong>${esc(entry.jobTitle)}</strong>
        <p>${esc(entry.companyName)}${admin ? " · " + esc(entry.studentName) : ""}</p>
        <small>Applied ${date(entry.createdAt)} · Updated ${date(entry.updatedAt)}</small></div>${badge(entry.stage)}</div>`).join("");
    display(`${heading("Applications", admin ? "Monitor placement applications across the platform."
        : "Follow the progress of each job application.")}${card(content || empty("There are no applications to show yet."))}`);
}

async function applicants(job) {
    const entries = await api(base + "/jobs/" + job.id + "/applications");
    const rows = entries.map(entry => `<div class="list-row"><div><strong>${esc(entry.studentName)}</strong>
        <p>Applied ${date(entry.createdAt)}</p>${badge(entry.stage)}</div><div class="actions">
        ${button("View profile", "profile", entry.id)}${button("Update status", "stage", entry.id)}</div></div>`).join("");
    const region = modal("Applicants · " + job.title, rows || empty("This job has no applicants yet."));
    actions(region, {
        profile: async id => {
            const student = await api(base + "/applications/" + id + "/profile");
            const details = [student.account.email, student.phone, student.location, student.qualification].filter(Boolean).map(esc).join(" · ");
            const content = modal(student.account.name, `<p>${details}</p><p class="preline">${esc(student.bio)}</p>
                <div class="stack">${strengthCard(student.portfolio)}${readProfile(student, false)}${button("Back to applicants", "back")}</div>`);
            actions(content, { back: () => applicants(job) });
        },
        stage: id => {
            const entry = entries.find(item => item.id === Number(id));
            editor("Update status · " + entry.studentName, [["stage", "Application status", "select", { required: true, choices: stages }]],
                entry, "Save status", data => mutation(base + "/applications/" + id + "/stage", "PUT", data,
                    "Application status updated.", () => applicants(job)));
        }
    });
}

async function managedJobs(display) {
    const admin = user.role === "ADMIN";
    const jobs = await api(base + "/jobs");
    const company = admin ? {} : await api(base + "/profile");
    const create = admin ? "" : button("Create job", "create", "", "primary");
    const filter = '<label>Approval status<select data-filter><option value="">All postings</option><option value="PENDING">Pending review</option><option value="APPROVED">Approved</option><option value="REJECTED">Rejected</option></select></label>';
    if (!display(`${heading(links[user.role].jobs, admin ? "Review submissions and manage listings."
        : "Create jobs, track approval, and review applicants.", create)}
        <div class="stack">${filter}<div class="job-grid" data-jobs></div></div>`)) return;
    const select = main.querySelector("[data-filter]");
    const grid = main.querySelector("[data-jobs]");
    const loadCards = () => {
        grid.innerHTML = jobs.filter(job => !select.value || job.approval === select.value).map(job =>
            jobCard(job, badge(job.approval) + badge(job.availability),
                button(admin ? "Review details" : "View details", "details", job.id) +
                (admin ? "" : button("Applicants", "applicants", job.id)))).join("") || empty("There are no postings in this view.");
    };
    select.onchange = loadCards;
    loadCards();

    const edit = job => editor(job ? "Edit job" : "Create job", jobFields,
        job ?? { employment: "FULL_TIME", companyName: company.companyName }, "Submit for review",
        data => mutation(base + "/jobs" + (job ? "/" + job.id : ""), job ? "PUT" : "POST", data, "Job submitted for review."));
    const find = id => jobs.find(job => job.id === Number(id));
    actions(main, {
        create: () => edit(null),
        applicants: id => applicants(find(id)),
        details: id => {
            const job = find(id);
            const endpoint = base + "/jobs/" + id;
            let controls = "";
            if (job.availability !== "CLOSED") {
                controls += button("Close listing", "close", id, "danger");
                if (!admin) controls += button("Edit job", "edit");
                if (admin && job.availability === "OPEN" && job.approval !== "APPROVED") controls += button("Approve", "approve", "", "primary");
                if (admin && job.approval !== "REJECTED") controls += button("Reject", "reject");
            }
            const region = modal(job.title, `<div class="actions">${badge(job.approval)}${badge(job.availability)}</div>
                ${jobDetail(job)}<div class="actions">${controls}
                ${!admin && job.approval === "APPROVED" && job.availability === "OPEN" ?
                    `<a class="button outline" href="/jobs.html?id=${id}&source=DIRECT" target="_blank" rel="noopener">Public referral link</a>` : ""}
                </div>`);
            function decide(approval, verb) {
                editor(verb + " listing", [field("note", "Review note (optional)", 500, false, "textarea")],
                    {}, verb, ({ note }) => mutation(endpoint + "/approval", "PUT", { approval, note }, "Review decision saved."));
            }
            actions(region, {
                edit: () => edit(job), approve: () => decide("APPROVED", "Approve"), reject: () => decide("REJECTED", "Reject"),
                close: () => ask("Close this listing?", "The job will stop accepting new applications.",
                    "Close listing", endpoint + "/close", "POST", undefined, "Listing closed.")
            });
        }
    });
    const requested = location.hash.split("/")[1];
    if (!admin && requested === "new") {
        history.replaceState(null, "", "#jobs");
        edit(null);
    } else if (!admin && /^\d+$/.test(requested || "") && find(requested)) {
        history.replaceState(null, "", "#jobs");
        grid.querySelector(`[data-action="details"][data-id="${requested}"]`)?.click();
    }
}

async function accounts(display, role) {
    const entries = await api(base + "/accounts?role=" + role);
    const rows = entries.map(entry => `<div class="list-row"><div><strong>${esc(entry.name)}</strong>
        <p>${esc(entry.email)}</p><small>Joined ${date(entry.createdAt)}</small></div><div class="actions">
        ${badge(entry.enabled ? "ENABLED" : "DISABLED")}${button(entry.enabled ? "Disable" : "Enable",
            "toggle", entry.id, entry.enabled ? "danger" : "outline")}</div></div>`).join("");
    if (!display(`${heading(role === "STUDENT" ? "Students" : "Recruiters", "Review registered accounts and manage access.")}
        ${card(rows || empty("No accounts have registered in this role yet."))}`)) return;
    actions(main, { toggle: id => {
        const entry = entries.find(item => item.id === Number(id));
        const verb = entry.enabled ? "Disable" : "Enable";
        const message = entry.enabled ? "The account will lose dashboard access." : "The account will be able to sign in again.";
        return ask(verb + " this account?", message, verb, base + "/accounts/" + id, "PUT", { enabled: !entry.enabled }, "Account access updated.");
    } });
}

async function render() {
    const current = ++version;
    const requested = location.hash.slice(1).split(/[/?]/)[0];
    const navigation = links[user.role];
    const route = Object.hasOwn(navigation, requested) ? requested : "overview";
    nav.querySelectorAll("a").forEach(link => {
        if (link.hash === "#" + route) link.setAttribute("aria-current", "page");
        else link.removeAttribute("aria-current");
    });
    sidebar.classList.remove("open");
    menu.setAttribute("aria-expanded", "false");
    document.querySelector("#breadcrumb").textContent = navigation[route];
    main.onclick = null;
    main.innerHTML = '<p class="loading" role="status">Loading dashboard…</p>';
    const display = markup => {
        if (current !== version) return false;
        main.innerHTML = markup;
        main.querySelector("h1")?.focus({ preventScroll: true });
        return true;
    };
    const student = user.role === "STUDENT";
    const context = { main, user, render };
    const views = { overview: student ? show => studentOverview(show, main, user, render, refreshStudentHeader) : overview,
        profile, account, applications, jobs: student ? studentJobs : managedJobs,
        students: show => accounts(show, "STUDENT"), recruiters: show => accounts(show, "RECRUITER") };
    if (student) Object.assign(views, studentHiringViews);
    if (user.role === "RECRUITER") Object.assign(views, recruiterViews, { "verification-center": recruiterVerificationView });
    if (user.role === "ADMIN") Object.assign(views, adminViews);
    else Object.assign(views, {adminmail:platformMessages,report:submitComplaint});
    try {
        await views[route](display, context);
        if (student && route !== "overview" && current === version) {
            const data = await api(base + "/dashboard");
            if (current === version) refreshStudentHeader(data);
        }
        if (user.role === "RECRUITER" && current === version) await refreshRecruiterHeader();
        if (user.role === "ADMIN" && current === version) await refreshAdminHeader();
    } catch (error) {
        if (display(empty("This dashboard view could not load. Refresh to try again."))) report(error);
    }
}

async function start() {
    try {
        user = await api("/api/auth/me");
        base = "/api/" + user.role.toLowerCase();
        identity(user.name);
        if (user.role === "STUDENT") installStudentHeader();
        document.querySelector("#role-label").textContent = label(user.role) + " workspace";
        nav.innerHTML = Object.entries(links[user.role]).map(([path, title]) =>
            `<a href="#${path}"><span aria-hidden="true">${icons[path] || "◇"}</span>${title}</a>`).join("");
        menu.onclick = () => menu.setAttribute("aria-expanded", String(sidebar.classList.toggle("open")));
        document.querySelector("#logout").onclick = async () => {
            try {
                await api("/api/auth/logout", "POST");
                location.assign("/login.html");
            } catch (error) {
                report(error);
            }
        };
        window.addEventListener("hashchange", render);
        if (user.role === "RECRUITER") await recruiterHeader({ main, user, render });
        if (user.role === "ADMIN") await adminHeader({ main, user, render });
        await render();
    } catch (error) {
        main.innerHTML = empty("The dashboard could not load. Refresh to try again.");
        report(error);
    }
}

start();
