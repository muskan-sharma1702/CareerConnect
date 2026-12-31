import { api, actions, badge, bindForm, button, closeDialog, confirmAction, date, empty, esc,
    form, jobDetail, label, modal, toast } from "./common.js";

const base = "/api/student";
export const phoneField = ["phone", "Phone number", "tel", { required: true, max: 32, autocomplete: "tel" }];
export const otpField = ["code", "Six-digit verification code", "text", { required: true, max: 6, autocomplete: "one-time-code" }];
const passwordField = ["currentPassword", "Current password", "password", { required: true, max: 72, autocomplete: "current-password" }];
const emailField = ["email", "New email address", "email", { required: true, max: 254 }];
const stages = ["APPLIED", "UNDER_REVIEW", "SHORTLISTED", "INTERVIEW_SCHEDULED", "SELECTED", "REJECTED"];

export function installOtp(node, path) {
    const input = node.elements.namedItem("code");
    input.inputMode = "numeric";
    input.pattern = "[0-9]{6}";
    const controls = document.createElement("div");
    controls.className = "otp-controls wide";
    controls.innerHTML = `${button("Get verification code", "request-otp")}<p data-otp aria-live="polite"></p>`;
    input.closest("label").before(controls);
    actions(controls, { "request-otp": async () => {
        const address = node.elements.namedItem("email");
        if (!address.reportValidity()) return;
        const hint = controls.querySelector("[data-otp]");
        hint.textContent = "Requesting a code…";
        try {
            const delivery = await api(path, "POST", { email: address.value.trim() });
            hint.textContent = "Local demo: open this file on your laptop and enter its six-digit code. It expires in 10 minutes.";
            const file = document.createElement("code");
            file.textContent = delivery.file;
            hint.append(file);
        } catch (error) {
            hint.textContent = error.message;
        }
    } });
}

const widget = (title, detail, content, link = "") => `<section class="card student-widget">
    <header class="widget-heading"><div><h2>${title}</h2><p>${detail}</p></div>${link}</header>${content}</section>`;
const link = (caption, hash) => `<a class="widget-link" href="#${hash}">${caption} <span aria-hidden="true">↗</span></a>`;
const stat = (name, value, icon) => `<article class="card student-stat"><div><p>${name}</p><strong>${value}</strong></div>
    <span class="tile-icon" aria-hidden="true">${icon}</span></article>`;
const meter = (percent, title) => `<progress value="${percent}" max="100" aria-label="${title}">${percent}%</progress>`;

function opportunities(items, deadline = false) {
    return items.map(job => `<article class="student-job"><div><h3>${esc(job.title)}</h3>
        <p>${esc(job.company)} · ${esc(job.location)}</p><div class="actions">${badge(job.type)}
        ${deadline ? `<span class="badge ${job.daysLeft <= 3 ? "bad" : "warn"}">${job.daysLeft === 0 ?
            "Closes today" : job.daysLeft === 1 ? "1 day left" : job.daysLeft + " days left"}</span>` :
            job.matches.length ? `<small class="match">Matches ${esc(job.matches.slice(0, 3).join(", "))}</small>` : ""}</div></div>
        ${button("View role", "student-job", job.id)}</article>`).join("") || empty(deadline
            ? "No open application deadlines in the next 14 days." : "New approved opportunities will appear here.");
}

function applicationRows(items) {
    return items.map(item => `<div class="student-line"><div><strong>${esc(item.jobTitle)}</strong>
        <p>${esc(item.companyName)} · Applied ${date(item.createdAt)}</p></div>${badge(item.stage)}</div>`).join("") ||
        empty("Your recent applications will appear after you apply.");
}

function stageChart(counts) {
    const max = Math.max(1, ...Object.values(counts));
    return `<div class="stage-chart">${stages.map(stage => `<div class="stage-row">
        <span>${label(stage)}</span>${meter(Math.round((counts[stage] || 0) * 100 / max), label(stage) + " relative count")}
        <strong>${counts[stage] || 0}</strong></div>`).join("")}</div>`;
}

function actionsGrid() {
    return `<div class="student-quick">${[
        ["◎", "Complete profile", "profile"], ["◇", "Explore jobs", "jobs"],
        ["⇧", "Upload resume", "profile/resume"], ["▣", "Add certifications", "profile/certifications"],
        ["↗", "View applications", "applications"], ["⚙", "Account settings", "account"]
    ].map(([icon, title, hash]) => `<a href="#${hash}"><span aria-hidden="true">${icon}</span>${title}</a>`).join("")}</div>`;
}

export async function studentOverview(display, main, user, refresh, showState) {
    const data = await api(base + "/dashboard");
    const portfolio = data.portfolio;
    const total = Object.values(data.counts).reduce((sum, number) => sum + number, 0);
    const active = data.counts.UNDER_REVIEW + data.counts.SHORTLISTED + data.counts.INTERVIEW_SCHEDULED;
    if (!display(`<div class="student-overview">
        <div class="student-top">
            <section class="student-hero"><p class="eyebrow">STUDENT DASHBOARD</p>
                <h1 tabindex="-1">Welcome, ${esc(user.name.split(/\s+/)[0])}.</h1>
                <p>Explore opportunities, track your applications, and build your placement profile.</p>
                <div class="actions"><a href="#jobs" class="button student-hero-primary">Explore jobs ↗</a>
                    <a href="#applications" class="button outline light">My applications</a></div></section>
            <section class="card student-completion"><div class="widget-heading"><h2>Profile completion</h2>
                <strong>${portfolio.completion}%</strong></div>
                ${meter(portfolio.completion, "Profile completion")}
                <p>${portfolio.missing.length ? "Next step: " + esc(portfolio.missing[0]) : "Your profile is complete."}</p>
                ${link("Open profile", "profile")}</section>
        </div>
        <div class="student-stats">
            ${stat("Applications sent", total, "↗")}${stat("In progress", active, "◈")}
            ${stat("Interviews", data.counts.INTERVIEW_SCHEDULED, "▣")}${stat("Profile strength", portfolio.strength.percent + "/100", "◎")}
        </div>
        <div class="student-columns">
            <div class="student-stack">
                ${widget("Recommended opportunities", "Matches from your skills, education and interests.",
                    opportunities(data.recommendations), link("All jobs", "jobs"))}
                ${widget("Upcoming deadlines", "Open listings closing within 14 days.", opportunities(data.deadlines, true))}
            </div>
            <div class="student-stack">
                ${widget("Application progress", "Current stage of every application.", stageChart(data.counts))}
                ${widget("Recent applications", "Your latest submissions and their current status.",
                    applicationRows(data.recent), link("View all", "applications"))}
                ${widget("Quick actions", "Manage your profile and placement activity.", actionsGrid())}
            </div>
        </div></div>`)) return;
    showState(data);
    actions(main, { "student-job": async id => {
        const job = await api("/api/jobs/" + id);
        const node = modal(job.title, jobDetail(job) + button("Apply for this job", "apply", id, "primary"));
        actions(node, { apply: async () => {
            if (!await confirmAction("Submit application?", "The recruiter will be able to review your profile.", "Submit application")) return;
            await api(base + "/jobs/" + id + "/applications", "POST");
            toast("Application submitted.");
            await refresh();
        } });
    } });
}

export function refreshStudentHeader(data) {
    const avatar = document.querySelector("#avatar");
    let photo = avatar.querySelector("img");
    if (data.portfolio.photo && !photo) {
        photo = document.createElement("img");
        photo.src = base + "/portfolio/photo";
        photo.alt = "";
        avatar.append(photo);
    }
    const count = data.notices.filter(item => item.unread).length;
    const trigger = document.querySelector("#student-notifications");
    trigger.setAttribute("aria-label", count ? `Notifications, ${count} unread` : "Notifications");
    trigger.querySelector("small").textContent = count || "";
    trigger.querySelector("small").hidden = !count;
}

export function installStudentHeader() {
    document.body.classList.add("student-workspace");
    const trigger = document.createElement("button");
    trigger.id = "student-notifications";
    trigger.className = "student-bell";
    trigger.type = "button";
    trigger.setAttribute("aria-label", "Notifications");
    trigger.innerHTML = '<span class="bell-shape" aria-hidden="true"></span><small hidden></small>';
    document.querySelector(".identity").before(trigger);
    trigger.onclick = async () => {
        try {
            const data = await api(base + "/dashboard");
            refreshStudentHeader(data);
            const items = data.notices.map(item => `<div class="student-line"><div>
                <strong>${esc(item.title)}</strong><p>${esc(item.message)}</p></div>
                ${item.unread ? '<span class="badge">New</span>' : ""}</div>`).join("");
            const node = modal("Notifications", (items || empty("You’re all caught up.")) +
                (data.notices.some(item => item.unread) ? button("Mark all as read", "mark", "", "primary") : ""));
            actions(node, { mark: async () => {
                await api(base + "/notifications/read", "POST");
                refreshStudentHeader(await api(base + "/dashboard"));
                closeDialog();
                toast("Notifications marked as read.");
            } });
        } catch (error) {
            toast(error.message, true);
        }
    };
}

export function strengthCard(portfolio) {
    return `<section class="card student-widget"><div class="widget-heading">
        <div><h2>Profile strength</h2><p>Based on the experience and evidence added to this profile.</p></div>
        <strong>${portfolio.strength.percent}/100</strong></div>
        ${meter(portfolio.strength.percent, "Profile strength")}
        <dl class="metrics">${Object.entries(portfolio.strength.points).map(([key, value]) =>
            `<div><dt>${esc(key)}</dt><dd>${value} points</dd></div>`).join("")}</dl></section>`;
}

function uploadForm(id, caption, accept) {
    return `<div id="${id}">${form([["file", caption, "file", { required: true, accept }]], {}, "Upload", true)}</div>`;
}

export function portfolioMarkup(profile) {
    const data = profile.portfolio;
    const certificates = profile.certifications.map(item => {
        const extra = data.certificates[item.id] || {};
        return `<div class="student-line"><div><strong>${esc(item.title)}</strong>
            <p>${esc(item.detail)}${extra.issueDate ? " · " + date(extra.issueDate) : item.year ? " · " + item.year : ""}</p>
            ${extra.filename ? `<a href="${base}/portfolio/certificates/${item.id}/file">Download PDF</a>` : ""}</div>
            <div class="actions">${button("Edit", "certificate-edit", item.id)}
                ${button("Remove", "certificate-delete", item.id, "danger")}</div></div>`;
    }).join("");
    return `<div class="stack" data-portfolio>
        ${strengthCard(data)}
        <section class="card" id="photo"><h2>Profile photo</h2><p>Upload a PNG or JPEG up to 3 MB.</p>
            ${data.photo ? `<img class="student-profile-photo" src="${base}/portfolio/photo" alt="Your profile photo">` : ""}
            ${uploadForm("photo-upload", "Profile photo", "image/png,image/jpeg")}</section>
        <section class="card" id="resume"><h2>Resume</h2>
            <p>${data.resume ? esc(data.resume) : "Upload a PDF or UTF-8 text resume up to 3 MB."}</p>
            ${data.resume ? `<div class="actions"><a class="button outline" href="${base}/portfolio/resume">Download resume</a>
                ${button("Check ATS compatibility", "ats", "", "primary")}</div>` : ""}
            ${uploadForm("resume-upload", data.resume ? "Replace resume" : "Resume", ".pdf,.txt")}</section>
        <section class="card" id="certifications"><div class="widget-heading"><h2>Certifications</h2>
            ${button("Add certification", "certificate-add", "", "primary")}</div>
            ${certificates || empty("Add a certification and optionally attach its PDF.")}</section>
        <section class="card" id="experience"><h2>Career interests and experience</h2>
            <p>Separate interests with commas. Include work, internships or relevant volunteer experience.</p>
            <div id="student-experience">${form([
                ["interests", "Career interests", "textarea", { max: 500 }],
                ["experience", "Experience", "textarea", { max: 2000 }]
            ], data, "Save career details")}</div></section></div>`;
}

export function bindPortfolio(root, profile, refresh) {
    const area = root.querySelector("[data-portfolio]");
    for (const slot of ["photo", "resume"]) {
        bindForm(area.querySelector("#" + slot + "-upload form"), async (_data, node) => {
            await api(base + "/portfolio/" + slot, "POST", new FormData(node));
            if (slot === "photo") document.querySelector("#avatar img")?.remove();
            toast(slot === "photo" ? "Profile photo saved." : "Resume uploaded.");
            await refresh();
        });
    }
    bindForm(area.querySelector("#student-experience form"), async data => {
        await api(base + "/portfolio/details", "PUT", data);
        toast("Career details saved.");
        await refresh();
    });
    const editCertificate = id => {
        const item = profile.certifications.find(entry => entry.id === Number(id));
        const values = item ? { title: item.title, issuer: item.detail,
            issueDate: profile.portfolio.certificates[id]?.issueDate } : {};
        const fields = [["title", "Title", "text", { required: true, max: 160 }], ["issuer", "Issuer", "text", { required: true, max: 160 }],
            ["issueDate", "Issue date", "date", { required: true }], ["file", "Certificate PDF (optional)", "file", { accept: ".pdf" }]];
        const node = modal(item ? "Edit certification" : "Add certification", form(fields, values, "Save certification"));
        bindForm(node.querySelector("form"), async (_data, submitted) => {
            await api(base + "/portfolio/certificates" + (id ? "/" + id : ""), "POST", new FormData(submitted));
            closeDialog();
            toast("Certification saved.");
            await refresh();
        });
    };
    actions(area, {
        "certificate-add": () => editCertificate(""),
        "certificate-edit": editCertificate,
        "certificate-delete": async id => {
            if (!await confirmAction("Remove certification?", "Its attached file will also be removed.", "Remove certification")) return;
            await api(base + "/profile/CERTIFICATIONS/" + id, "DELETE");
            toast("Certification removed.");
            await refresh();
        },
        ats: async () => {
            const result = await api(base + "/portfolio/resume/ats");
            modal("Resume ATS compatibility", `<p>Local checklist score <strong>${result.score}/100</strong></p>
                ${meter(result.score, "Local ATS score")}<dl class="metrics">${Object.entries(result.points).map(([key, value]) =>
                    `<div><dt>${esc(key)}</dt><dd>${value} points</dd></div>`).join("")}</dl>
                <h3>Feedback</h3><ul>${result.feedback.map(tip => `<li>${esc(tip)}</li>`).join("")}</ul>`);
        }
    });
}

export function studentAccountMarkup() {
    return `<section class="card" data-student-account><h2>Email address</h2>
        <p>Verify the new address and use your current password to confirm the change.</p>
        ${button("Change email", "email")}
        <hr><h2>Delete account</h2><p>Permanently remove your student profile, files and applications.</p>
        ${button("Delete student account", "delete", "", "danger")}</section>`;
}

export function bindStudentAccount(root) {
    actions(root.querySelector("[data-student-account]"), {
        email: () => {
            const node = modal("Change email address", form([emailField, otpField, passwordField], {}, "Change email", true));
            const editor = node.querySelector("form");
            installOtp(editor, base + "/account/email/otp");
            bindForm(editor, async data => {
                await api(base + "/account/email", "PUT", data);
                location.assign("/login.html?account=email");
            });
        },
        delete: () => {
            const node = modal("Permanently delete student account?", `<p>This removes your profile, files and applications.
                Type DELETE and enter your password to confirm.</p>${form([
                ["confirmation", "Type DELETE", "text", { required: true, max: 6 }], passwordField
            ], {}, "Permanently delete account", true)}`);
            const submit = node.querySelector("[type=submit]");
            submit.classList.replace("primary", "danger");
            bindForm(node.querySelector("form"), async data => {
                await api(base + "/account", "DELETE", data);
                location.assign("/login.html?account=deleted");
            });
        }
    });
}
