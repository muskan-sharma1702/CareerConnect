import { api, actions, badge, button, confirmAction, date, empty, esc, jobDetail, toast } from "./common.js";

const main = document.querySelector("#public-recruitment");
const query = new URLSearchParams(location.search);
const source = query.get("source");
const known = ["CAREERCONNECT","CAMPUS","LINKEDIN","SOCIAL","COMPANY","DIRECT","OTHER","UNKNOWN"];
const numericId = value => /^\d{1,16}$/.test(value || "");
const verified = row => row.verified ? '<span class="badge good">Verified recruiter</span>' : "";
const companyLink = (id, name) => `<a href="/company.html?id=${id}">${esc(name)}</a>`;

function post(post) {
    return `<article class="card stack">${post.image ? `<img class="recruitment-announcement-image"
        src="/api/public/announcements/${post.id}/image" alt="" loading="lazy">` : ""}
        <div class="actions">${badge(post.category)}${verified(post)}</div>
        <h2>${esc(post.title)}</h2><p>${companyLink(post.recruiter_id, post.company_name)} · ${date(post.created_at)}</p>
        <p class="preline">${esc(post.content)}</p></article>`;
}

async function start() {
    const id = query.get("id");
    try {
        if (document.body.dataset.page === "announcements") {
            const posts = await api("/api/public/announcements");
            main.innerHTML = '<h1>Company announcements</h1><p>Hiring notices and updates from CareerConnect recruiters.</p><div class="job-grid">' +
                (posts.map(post).join("") || empty("No reviewed announcements yet.")) + "</div>";
        } else if (!numericId(id)) {
            main.innerHTML = empty("This link is missing a record ID.");
        } else if (document.body.dataset.page === "company") {
            const company = await api("/api/public/companies/" + id);
            const posts = await api("/api/public/announcements");
            main.innerHTML = `<div class="company-identity">${company.logo ?
                `<img src="/api/public/companies/${id}/logo" alt="">` : ""}${verified(company)}</div>
                <h1>${esc(company.company_name)}</h1><p>${esc(company.location)}</p><p class="preline">${esc(company.description)}</p>
                <p>${esc(company.website)}</p><h2>Company announcements</h2><div class="job-grid">${posts.filter(item => String(item.recruiter_id) === id)
                    .map(post).join("") || empty("No reviewed announcements from this company.")}</div>`;
        } else {
            const tag = known.includes(source) ? source : "DIRECT";
            const [job, company, user] = await Promise.all([api("/api/jobs/" + id + "?source=" + tag),
                api("/api/jobs/" + id + "/company"), api("/api/auth/me").catch(() => null)]);
            main.innerHTML = `<p class="actions">${companyLink(company.id, company.company_name)} ${verified(company)}</p>
                <h1>${esc(job.title)}</h1><section class="card">${jobDetail(job)}
                ${user?.role === "STUDENT" ? button("Apply", "apply", id, "primary") :
                !user ? `<a class="button primary" href="/login.html?job=${id}">Sign in to apply</a>` : ""}</section>`;
            actions(main, { apply: async () => {
                if (!await confirmAction("Submit application?", "The recruiter can review your profile after you apply.", "Apply")) return;
                await api("/api/student/jobs/" + id + "/applications", "POST");
                main.querySelector("[data-action=apply]").replaceWith(Object.assign(document.createElement("span"), {textContent: "Application submitted.", className: "badge good"}));
                toast("Application submitted.");
            } });
        }
    } catch (error) {
        main.innerHTML = empty(error.message || "This page is unavailable.");
    }
}
start();
