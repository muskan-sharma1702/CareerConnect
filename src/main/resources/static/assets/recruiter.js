import { api, actions, badge, bindForm, button, confirmAction, date, editor, empty, esc, form, jobDetail,
    label, modal, closeDialog, toast } from "./common.js";
import { installOtp, otpField } from "./student.js";

const root = "/api/recruiter/workspace";
const stageNames = ["APPLIED", "UNDER_REVIEW", "SHORTLISTED", "INTERVIEW_SCHEDULED", "SELECTED", "REJECTED"];
const review = "/api/admin/recruitment";
const field = (name, title, max, type = "text", required = true) => [name, title, type, { max, required }];
const select = (name, title, choices) => [name, title, "select", { required: true, choices }];
const upload = (title, accept, required = true, name = "file") => [name, title, "file", { accept, required }];
const password = ["currentPassword", "Current password", "password", { required: true, max: 72, autocomplete: "current-password" }];
const heading = (title, sub, control = "") => `<div class="section-head"><div><h1 tabindex="-1">${title}</h1><p>${sub}</p></div>${control}</div>`;
const section = (title, content, link = "") => `<section class="card recruitment-panel"><header class="widget-heading"><h2>${title}</h2>${link}</header>${content}</section>`;
const go = (title, route) => `<a class="widget-link" href="#${route}">${title} ↗</a>`;
const postJob = '<a class="button primary" href="#jobs/new">Post a new job ↗</a>';
const localDateTime = value => value ? new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" }).format(new Date(value)) : "—";
const yes = value => value === true || value === 1;
const stages = values => stageNames.map(stage => [stage, Number(values[stage] || 0)]);

async function change(path, method, body, message, reload) {
    await api(path, method, body);
    closeDialog();
    toast(message);
    if (reload) await reload();
}

function formDialog(title, fields, values, caption, handler) {
    const node = modal(title, form(fields, values, caption));
    bindForm(node.querySelector("form"), handler);
    return node;
}

function table(headers, rows, emptyMessage = "No records to show.") {
    return rows.length ? `<div class="recruitment-table-wrap" tabindex="0" role="region" aria-label="${esc(headers[0])} table">
        <table class="recruitment-table"><thead><tr>${headers.map(head => `<th scope="col">${esc(head)}</th>`).join("")}</tr></thead>
        <tbody>${rows.map(row => `<tr>${row.map(cell => `<td>${cell}</td>`).join("")}</tr>`).join("")}</tbody></table></div>` : empty(emptyMessage);
}

function bars(items, names = ["Count"], limit = 12) {
    const values = items.slice(0, limit);
    if (!values.length) return empty("No activity recorded yet.");
    const max = Math.max(1, ...values.flatMap(item => item.slice(1)));
    return `<div class="recruitment-bars"><p>${names.map((name, index) => `<span class="chart-key key-${index}">${esc(name)}</span>`).join("")}</p>
        ${values.map(([caption, ...metrics]) => `<div class="recruitment-bar-row"><strong>${esc(caption)}</strong><div>
            ${metrics.map((count, index) => `<div class="bar-metric">
                <progress class="series-${index}" value="${count}" max="${max}" aria-label="${esc(caption)}: ${esc(names[index])}">${count}</progress>
                <span>${count}</span></div>`).join("")}</div></div>`).join("")}</div>`;
}

function sourceChart(source) {
    const total = Object.values(source).reduce((sum, count) => sum + count, 0);
    return bars(Object.entries(source).sort((a, b) => b[1] - a[1])
        .map(([key, count]) => [label(key) + " · " + Math.round(count * 100 / total) + "%", count]), ["Applicants"]);
}

function employmentLocations(candidates) {
    const cities = new Map();
    const states = new Map();
    const knownStates = ["Delhi", "Haryana", "Punjab", "Rajasthan", "Gujarat", "Madhya Pradesh", "Uttar Pradesh",
        "Maharashtra", "Bihar", "West Bengal", "Odisha", "Chhattisgarh", "Telangana", "Karnataka",
        "Andhra Pradesh", "Tamil Nadu", "Kerala", "Assam", "Goa", "Jharkhand", "Uttarakhand",
        "Himachal Pradesh", "Jammu and Kashmir", "Meghalaya", "Manipur", "Nagaland", "Tripura",
        "Mizoram", "Arunachal Pradesh", "Sikkim"];
    for (const candidate of candidates) {
        const chunks = String(candidate.location || "").split(",").map(part => part.trim());
        const city = chunks[0];
        if (city && /^[\p{L} .'-]{2,45}$/u.test(city) && !/\b(road|street|lane|apartment|flat|floor)\b/i.test(city)) {
            cities.set(city.toLowerCase(), { place: cities.get(city.toLowerCase())?.place || city,
                count: (cities.get(city.toLowerCase())?.count || 0) + 1 });
        }
        const state = knownStates.find(place => chunks.some(part => part.toLowerCase() === place.toLowerCase()));
        if (state) states.set(state, (states.get(state) || 0) + 1);
    }
    const grid = [
        ["Jammu and Kashmir", "Himachal Pradesh", "Uttarakhand", "", "Arunachal Pradesh"],
        ["Punjab", "Haryana", "Delhi", "Uttar Pradesh", "Assam"],
        ["Rajasthan", "Madhya Pradesh", "Chhattisgarh", "Bihar", "West Bengal"],
        ["Gujarat", "Maharashtra", "Telangana", "Jharkhand", "Odisha"],
        ["Goa", "Karnataka", "Andhra Pradesh", "", ""],
        ["", "Kerala", "Tamil Nadu", "", ""]
    ];
    const map = `<div class="region-map" aria-label="Schematic India state tile map">${grid.flat().map(state => state
        ? `<div class="region-tile ${states.has(state) ? "populated" : ""}" title="${esc(state)}">
            <span>${esc(state)}</span><strong>${states.get(state) || 0}</strong></div>` : "<i></i>").join("")}</div>`;
    const cityRows = [...cities.values()].sort((a, b) => b.count - a.count).map(item => [item.place, item.count]);
    return map + `<p class="muted">State tiles are schematic. Counts use city and state voluntarily entered in candidate profiles.</p>
        <div class="recruitment-grid"><div><h3>City counts</h3>${bars(cityRows, ["Applicants"])}</div>
        <div><h3>State counts</h3>${bars([...states].sort((a,b) => b[1]-a[1]), ["Applicants"])}</div></div>`;
}

function hiresTable(items, action = true) {
    const rows = items.map(item => [
        `<strong>${esc(item.name)}</strong>`, esc(item.job_title), date(item.applied_at), badge(item.stage),
        ...(action ? [button("Open", "candidate", item.id)] : [])
    ]);
    return table(["Candidate", "Applied for", "Applied", "Stage", ...(action ? ["Actions"] : [])], rows, "No applications have been received yet.");
}

function listings(items) {
    return table(["Job", "Availability", "Approval", "Deadline", "Applicants"], items.map(item => [
        `<a href="#jobs">${esc(item.title)}</a>`, badge(item.availability), badge(item.approval), date(item.deadline), item.applicants
    ]), "No postings in this view.");
}

async function workspaceOverview(display, ctx) {
    const [data, interviews] = await Promise.all([api(root), api("/api/recruiter/hiring/interviews")]);
    const cards = Object.entries(data.stats).map(([name, value], index) => `<article class="card recruitment-stat">
        <span class="tile-icon" aria-hidden="true">${["◇","▣","◎","✓","◷","↗","★"][index]}</span>
        <p>${name}</p><strong>${value}</strong>
        ${Object.hasOwn(data.weekly, name) ? `<small>+${data.weekly[name]} this week</small>` : ""}</article>`).join("");
    const open = data.jobs.filter(job => job.approval === "APPROVED" && job.availability === "OPEN");
    const upcoming = interviews.filter(item => !yes(item.cancelled) && new Date(item.starts_at) > new Date()).slice(0, 4);
    const compared = data.jobs.slice().sort((a,b) => b.views - a.views || b.applicants - a.applicants)
        .map(job => [job.title, Number(job.views), Number(job.applicants)]);
    if (!display(`<div class="recruitment-stack">${heading("Overview", "See how your jobs, candidates and interviews are moving.", postJob)}
        <div class="recruitment-stats">${cards}</div>
        <div class="recruitment-overview">
            <div class="recruitment-stack">
                ${section("Job engagement", bars(compared, ["Job views", "Applications"], 6), go("Analytics", "analytics"))}
                ${section("Recent applicants", hiresTable(data.recent), go("All candidates", "candidates"))}
                ${section("Active job listings", listings(open), go("My jobs", "jobs"))}
            </div>
            <div class="recruitment-stack">
                ${section("Upcoming interviews", interviewList(upcoming, true, false), go("Calendar", "interviews"))}
                ${section("Hiring progress", bars(stages(data.stages).map(([name, count]) => [label(name), count]), ["Candidates"]), go("Pipeline", "pipeline"))}
                ${section("Applicant sources", sourceChart(data.sources))}
                ${section("Pending approvals", listings(data.jobs.filter(job => job.approval === "PENDING")), go("My jobs", "jobs"))}
                ${section("Geographical insights", employmentLocations(data.locations.map(location => ({ location }))), go("Analytics", "analytics"))}
            </div>
        </div></div>`)) return;
    actions(ctx.main, { candidate: id => candidateProfile(id, ctx) });
}

async function candidateProfile(id, ctx) {
    const profile = await api("/api/recruiter/applications/" + id + "/profile");
    const info = profile.portfolio;
    const photo = info.photo ? `<img class="recruitment-avatar large" src="${root}/candidates/${id}/photo" alt="">` : "";
    modal(profile.account.name, `${photo}<p>${esc([profile.account.email, profile.phone, profile.location, profile.qualification].filter(Boolean).join(" · "))}</p>
        <p class="preline">${esc(profile.bio)}</p><p>Profile strength <strong>${info.strength.percent}/100</strong> ·
        Completion <strong>${info.completion}%</strong></p><p class="preline">${esc(info.experience)}</p>
        ${["skills","education","projects","certifications"].map(key => `<h3>${label(key)}</h3><p>${esc(profile[key].map(item =>
            item.title + " · " + item.detail).join(" | ") || "No entries.")}</p>`).join("")}
        <div class="actions">${info.resume ? `<a class="button outline" href="${root}/candidates/${id}/resume">Download resume</a>` : ""}
        <a class="button primary" href="#messages/${id}" data-close-route>Message candidate</a></div>`)
        .querySelector("[data-close-route]").addEventListener("click", closeDialog);
}

function candidateRow(item) {
    const id = item.id;
    return [item.photo ? `<img class="recruitment-avatar" src="${root}/candidates/${id}/photo" alt="">` : '<span aria-hidden="true">◎</span>',
        esc(item.name), esc(item.job_title), esc(item.email), esc(item.phone || "—"), esc(item.location || "—"),
        esc(item.skills.join(", ") || "—"), esc(item.qualification || "—"), esc(item.experience || "—"),
        item.experienceRating + "/100", item.completion + "%", item.strength + "/100",
        item.resume ? `<a href="${root}/candidates/${id}/resume">Download</a>` : "—",
        item.ats == null ? "—" : item.ats + "/100", item.match + "%", date(item.applied_at), badge(item.stage),
        button("Actions", "candidate-actions", id)];
}

const candidateHeaders = ["Photo","Candidate","Applied for","Email","Phone","Location","Skills","Qualification",
    "Experience","Experience rating","Completion","Profile strength","Resume","ATS","Job match","Applied","Stage","Actions"];

function chooseStage(id, current, ctx) {
    editor("Update application stage", [select("stage", "Stage", stageNames)], { stage: current || "APPLIED" }, "Save stage",
        body => change("/api/recruiter/applications/" + id + "/stage", "PUT", body, "Stage updated.", ctx.render));
}

function candidateActions(id, item, ctx) {
    const node = modal(item.name, `<p>${esc(item.job_title)} · ${esc(label(item.stage))}</p><div class="actions">
        ${button("View profile", "profile")}${button("Change stage", "stage")}${button("Shortlist", "shortlist")}
        ${button("Reject", "reject", "", "danger")}${button("Schedule interview", "schedule")}
        <a class="button outline" href="#messages/${id}" data-close-route>Message</a>
        ${item.resume ? `<a class="button outline" href="${root}/candidates/${id}/resume">Download resume</a>` : ""}</div>`);
    node.querySelector("[data-close-route]").addEventListener("click", closeDialog);
    actions(node, {
        profile: () => candidateProfile(id, ctx), stage: () => chooseStage(id, item.stage, ctx),
        schedule: () => scheduleInterview(id, null, ctx), shortlist: () =>
            change("/api/recruiter/applications/" + id + "/stage", "PUT", { stage: "SHORTLISTED" }, "Candidate shortlisted.", ctx.render),
        reject: async () => {
            if (await confirmAction("Reject candidate?", "This application will move to Rejected.", "Reject candidate")) {
                await change("/api/recruiter/applications/" + id + "/stage", "PUT", { stage: "REJECTED" }, "Candidate rejected.", ctx.render);
            }
        }
    });
}

function candidateFilters(items, query, stage, location, sorting) {
    const term = query.trim().toLowerCase();
    const place = location.trim().toLowerCase();
    const matches = items.filter(item => (!stage || item.stage === stage) && (!place || (item.location || "").toLowerCase().includes(place))
        && (!term || [item.name, item.job_title, item.email, item.skills.join(" "), item.qualification].some(text =>
            String(text || "").toLowerCase().includes(term))));
    if (sorting === "match") matches.sort((a,b) => b.match - a.match);
    if (sorting === "name") matches.sort((a,b) => a.name.localeCompare(b.name));
    return matches;
}

async function candidates(display, ctx) {
    const list = await api(root + "/candidates");
    const keyword = new URLSearchParams(location.hash.split("?")[1] || "").get("q") || "";
    if (!display(heading("All candidates", "Search or filter applications across your own job postings.") +
        section("Candidates database", `<form class="recruitment-filters"><label>Search<input name="query" value="${esc(keyword)}"></label>
        <label>Location<input name="place" placeholder="City or state"></label>
        <label>Stage<select name="stage"><option value="">All stages</option>${stageNames.map(stage =>
            `<option value="${stage}">${label(stage)}</option>`).join("")}</select></label>
        <label>Sort by<select name="sort"><option value="recent">Most recent</option><option value="match">Highest job match</option>
        <option value="name">Candidate name</option></select></label></form><div data-candidates></div>`))) return;
    const filters = ctx.main.querySelector("form");
    const update = () => {
        const value = new FormData(filters);
        const found = candidateFilters(list, value.get("query"), value.get("stage"), value.get("place"), value.get("sort"));
        ctx.main.querySelector("[data-candidates]").innerHTML = `<p>${found.length} application${found.length === 1 ? "" : "s"}</p>`
            + table(candidateHeaders, found.map(candidateRow), "No candidates match these filters.");
    };
    filters.oninput = update;
    filters.onsubmit = event => event.preventDefault();
    update();
    actions(ctx.main, { "candidate-actions": id => candidateActions(id, list.find(item => item.id === Number(id)), ctx) });
}

async function pipeline(display, ctx) {
    const list = await api(root + "/candidates");
    const columns = stageNames.map(stage => {
        const lane = list.filter(item => item.stage === stage);
        return `<section class="card pipeline-lane"><h2>${label(stage)} <span class="badge">${lane.length}</span></h2>
            ${lane.map(item => `<article><strong>${esc(item.name)}</strong><p>${esc(item.job_title)}</p>
                ${button("Move or review", "candidate-actions", item.id)}</article>`).join("") || empty("No candidates.")}</section>`;
    }).join("");
    if (display(heading("Hiring pipeline", "Review candidates and move them between application stages.") +
        `<div class="pipeline-board">${columns}</div>`)) {
        actions(ctx.main, { "candidate-actions": id => candidateActions(id, list.find(item => item.id === Number(id)), ctx) });
    }
}

async function screening(display, ctx) {
    const rows = await api(root + "/candidates");
    const sorted = rows.slice().sort((a,b) => b.match - a.match);
    const filters = `<div class="recruitment-filters"><label>Posting<select data-screen-job><option value="">All jobs</option>
        ${[...new Map(rows.map(row => [row.job_id, row.job_title]))].map(([id, name]) =>
            `<option value="${id}">${esc(name)}</option>`).join("")}</select></label>
        <label>Results<select data-screen-qualified><option value="">All applicants</option>
        <option value="qualified">Qualified only</option></select></label></div>`;
    if (!display(heading("Smart screening", "Rule-based decision support. Recruiters make every hiring decision.") +
        section("Candidate matching", '<p>Job match weights skills at 60%, qualification at 25% and experience at 15%. Qualified means at least 70% plus a qualification match.</p>'
            + filters + '<div data-screen-list></div>') +
        section("Compare candidates", `<div class="recruitment-filters">${["a","b"].map(key =>
            `<label>Candidate ${key.toUpperCase()}<select data-compare="${key}"><option value="">Choose candidate</option>
            ${sorted.map(row => `<option value="${row.id}">${esc(row.name)} · ${esc(row.job_title)}</option>`).join("")}</select></label>`
        ).join("")}</div><div data-comparison></div>`))) return;
    const renderRows = () => {
        const job = ctx.main.querySelector("[data-screen-job]").value;
        const qualified = ctx.main.querySelector("[data-screen-qualified]").value;
        const filtered = sorted.filter(row => (!job || Number(job) === row.job_id) && (!qualified || row.qualified));
        ctx.main.querySelector("[data-screen-list]").innerHTML = table(["Candidate","Job","Job match","ATS","Recommendation","Actions"],
            filtered.map(row => [esc(row.name), esc(row.job_title), row.match + "%", row.ats ?? "—",
                row.qualified ? "Review as a qualified match" : "Review missing requirements", button("Explain score", "explain", row.id)]));
    };
    ctx.main.querySelectorAll("[data-screen-job],[data-screen-qualified]").forEach(input => input.onchange = renderRows);
    renderRows();
    const compare = () => {
        const chosen = [...ctx.main.querySelectorAll("[data-compare]")].map(input => sorted.find(item => item.id === Number(input.value))).filter(Boolean);
        ctx.main.querySelector("[data-comparison]").innerHTML = table(["Candidate","Job match","ATS","Profile strength","Experience rating","Matched","Missing"],
            chosen.map(row => [esc(row.name), row.match + "%", row.ats ?? "—", row.strength + "/100", row.experienceRating + "/100",
                esc(row.matched.join(", ") || "—"), esc(row.missing.join(", ") || "—")]), "Choose candidates to compare their scores.");
    };
    ctx.main.querySelectorAll("[data-compare]").forEach(input => input.onchange = compare);
    compare();
    actions(ctx.main, { explain: async id => {
        const row = sorted.find(item => item.id === Number(id));
        const ats = row.resume ? await api(root + "/candidates/" + id + "/ats") : null;
        modal("Screening · " + row.name, `<p><strong>${row.match}% job match</strong> for ${esc(row.job_title)}</p>
            <p>Matched skills: ${esc(row.matched.join(", ") || "None recorded")}</p><p>Missing skills: ${esc(row.missing.join(", ") || "None")}</p>
            <p>Qualification: ${row.qualificationMatch ? "Matches" : "No match found"} · Experience: ${row.experienceRequired ?
                row.experienceMatch ? "Profile experience provided" : "No profile experience supplied" : "No explicit experience requirement detected"}</p>
            <p>Profile strength ${row.strength}/100 · Experience rating ${row.experienceRating}/100</p>
            ${ats ? `<h3>Resume ATS checklist · ${ats.score}/100</h3><ul>${ats.feedback.map(item => `<li>${esc(item)}</li>`).join("")}</ul>
                <a class="button outline" href="${root}/candidates/${id}/resume">Download resume</a>` : "<p>No resume provided.</p>"}`);
    } });
}

async function analytics(display, ctx) {
    const [data, people] = await Promise.all([api(root), api(root + "/candidates")]);
    const performance = data.jobs.slice().sort((a,b) => b.applicants-a.applicants || b.views-a.views);
    const rate = (numerator, denominator) => denominator ? Math.round(100 * numerator / denominator) + "%" : "—";
    const total = data.stats["Total applicants"];
    const snapshots = [
        ["Shortlisted", data.stages.SHORTLISTED], ["Interview scheduled", data.stages.INTERVIEW_SCHEDULED],
        ["Selected", data.stages.SELECTED], ["Rejected", data.stages.REJECTED]
    ];
    if (!display(heading("Recruitment analytics", "Measurements from job detail views and submitted applications.") +
        `<div class="recruitment-stack">
        ${section("Applications received", '<div class="recruitment-filters"><label>Group by<select data-period><option value="DAY">Daily</option><option value="WEEK">Weekly</option><option value="MONTH">Monthly</option></select></label></div><div data-trend></div>')}
        ${section("Job performance and engagement", bars(performance.map(job => [job.title, Number(job.views), Number(job.applicants)]), ["Views", "Applications"])
            + table(["Job","Views","Applications","Applications / views"], performance.map(job => [
                esc(job.title),job.views,job.applicants,rate(job.applicants, job.views)])))}
        <div class="recruitment-grid">${section("Hiring conversion", table(["Current stage","Candidates","Share of applications"],
            snapshots.map(([name, count]) => [name, count, rate(count, total)])))}
            ${section("Approval breakdown", bars(["APPROVED","PENDING","REJECTED"].map(status =>
                [label(status), data.jobs.filter(job => job.approval === status).length]), ["Postings"]))}
            ${section("Applicant sources", sourceChart(data.sources))}
        </div>${section("Geographical insights", employmentLocations(people))}</div>`)) return;
    const picker = ctx.main.querySelector("[data-period]");
    const draw = () => {
        const byDate = new Map();
        const bucket = day => {
            if (picker.value === "MONTH") return day.slice(0,7);
            if (picker.value === "WEEK") {
                const date = new Date(day + "T12:00:00Z");
                date.setUTCDate(date.getUTCDate() - (date.getUTCDay() + 6) % 7);
                return date.toISOString().slice(0,10);
            }
            return day;
        };
        const add = (day, index, count) => {
            const key = bucket(day);
            const values = byDate.get(key) || [0, 0];
            values[index] += Number(count);
            byDate.set(key, values);
        };
        for (const [day, count] of Object.entries(data.trend)) add(day, 1, count);
        for (const entry of data.views) add(entry.day, 0, entry.count);
        ctx.main.querySelector("[data-trend]").innerHTML = bars([...byDate].sort((a,b) => b[0].localeCompare(a[0]))
            .map(([key, values]) => [key, ...values]), ["Views", "Applications"]);
    };
    picker.onchange = draw;
    draw();
}

function interviewList(items, recruiter, controls = true) {
    return items.map(item => `<article class="interview-entry"><div><strong>${esc(item.job_title)}</strong>
        <p>${esc(item.contact)} · ${esc(localDateTime(item.starts_at))}</p>
        <small>${label(item.mode)} ${yes(item.cancelled) ? "· Cancelled" : item.mode === "OFFLINE" ? "· " + esc(item.venue) : ""}</small></div>
        <div class="actions">${item.mode === "ONLINE" && !yes(item.cancelled) ?
            `<a class="button outline" href="${esc(item.venue)}" target="_blank" rel="noopener noreferrer">Join interview</a>` : ""}
        ${recruiter && controls ? button(yes(item.cancelled) ? "Schedule again" : "Reschedule", "reschedule", item.application_id) : ""}
        ${recruiter && controls && !yes(item.cancelled) ? button("Cancel", "cancel-interview", item.application_id, "danger") : ""}</div></article>`
    ).join("") || empty("No interviews scheduled.");
}

function scheduleInterview(id, interview, ctx) {
    let startsAt = "";
    if (interview) {
        const time = new Date(interview.starts_at);
        startsAt = new Date(time.getTime() - time.getTimezoneOffset() * 60_000).toISOString().slice(0,16);
    }
    editor(interview ? "Reschedule interview" : "Schedule interview", [
        ["startsAt", "Date and time (your local time)", "datetime-local", { required: true }],
        select("mode", "Interview type", ["ONLINE","OFFLINE"]),
        field("venue", "HTTPS meeting link or interview location", 500)
    ], { startsAt, mode: interview?.mode || "ONLINE", venue: interview?.venue }, "Save interview", body =>
        change("/api/recruiter/hiring/interviews/" + id, "PUT", { ...body, startsAt: new Date(body.startsAt).toISOString() },
            "Interview saved. The candidate has been notified.", ctx.render));
}

async function interviews(display, ctx) {
    const recruiter = ctx.user.role === "RECRUITER";
    const list = await api("/api/" + (recruiter ? "recruiter" : "student") + "/hiring/interviews");
    const groups = new Map();
    const history = [];
    for (const item of list) {
        if (yes(item.cancelled) || new Date(item.starts_at) <= new Date()) {
            history.push(item);
            continue;
        }
        const day = new Intl.DateTimeFormat("en-IN", { dateStyle: "full" }).format(new Date(item.starts_at));
        if (!groups.has(day)) groups.set(day, []);
        groups.get(day).push(item);
    }
    if (!display(heading("Interview schedule", "Upcoming interviews and past schedule changes, shown in your local time.",
        recruiter ? go("Schedule from a candidate", "candidates") : "") +
        `<div class="recruitment-stack">${[...groups].map(([day, entries]) => section(day, interviewList(entries, recruiter))).join("") ||
            section("Upcoming interviews", empty("There are no upcoming interviews."))}
        ${section("Past and cancelled interviews", interviewList(history, recruiter))}</div>`)) return;
    if (recruiter) actions(ctx.main, {
        reschedule: id => scheduleInterview(id, list.find(item => item.application_id === Number(id)), ctx),
        "cancel-interview": async id => {
            if (await confirmAction("Cancel interview?", "The candidate will receive a cancellation message.", "Cancel interview")) {
                await change("/api/recruiter/hiring/interviews/" + id, "DELETE", undefined, "Interview cancelled.", ctx.render);
            }
        }
    });
}

async function messages(display, ctx) {
    const role = ctx.user.role.toLowerCase();
    const endpoint = "/api/" + role + "/hiring/threads";
    const threads = await api(endpoint);
    const selection = Number(location.hash.split("/")[1]);
    const thread = threads.find(item => item.id === selection);
    const current = thread ? await api(endpoint + "/" + selection) : [];
    if (thread && thread.unread) await api(endpoint + "/" + selection + "/read", "POST");
    const links = threads.map(item => `<a class="message-thread ${item.id === selection ? "current" : ""}" href="#messages/${item.id}">
        <strong>${esc(item.contact)}</strong><small>${esc(item.title)}</small>
        <p>${esc(item.latest || "Start a conversation.")}</p>${item.unread && item.id !== selection ? `<span class="badge">${item.unread} unread</span>` : ""}</a>`).join("");
    const conversation = thread ? `<div class="recruitment-filters"><label>Show<select data-message-scope>
        <option value="">Conversation history</option><option value="received">Inbox</option><option value="sent">Sent</option></select></label></div>
        <div data-messages aria-live="polite"></div>${form([field("body", "Message", 2500, "textarea")], {}, "Send message", true)}` :
        empty("Choose an application to view or send messages.");
    if (!display(heading("Messages", "Private conversations linked to job applications.") +
        `<div class="recruitment-inbox">${section("Application threads", links || empty("No application threads yet."))}
        ${section(thread ? esc(thread.contact) : "Conversation", conversation)}</div>`)) return;
    if (thread) {
        const picker = ctx.main.querySelector("[data-message-scope]");
        const draw = () => {
            const belongs = item => item.sender.toLowerCase() === role;
            const entries = current.filter(item => !picker.value || (picker.value === "sent" ? belongs(item) : !belongs(item)));
            ctx.main.querySelector("[data-messages]").innerHTML = entries.map(item => `<article class="message-entry ${belongs(item) ? "outgoing" : ""}">
                <small>${belongs(item) ? "You" : esc(thread.contact)} · ${esc(localDateTime(item.created_at))}</small><p class="preline">${esc(item.body)}</p></article>`
            ).join("") || empty("No messages in this view.");
        };
        picker.onchange = draw;
        draw();
        bindForm(ctx.main.querySelector("form"), body =>
            change(endpoint + "/" + selection, "POST", body, "Message sent.", ctx.render));
    }
}

async function announcements(display, ctx) {
    const list = await api(root + "/announcements");
    const descriptions = list.map(item => [esc(item.title), badge(item.category), yes(item.archived) ? badge("ARCHIVED") : badge(item.approval),
        date(item.created_at), esc(item.review_note || "—"), yes(item.archived) ? "—" :
            button("Edit", "edit-post", item.id) + button("Archive", "archive-post", item.id, "danger")]);
    if (!display(heading("Public announcements", "Publish company news and hiring notices after administrator review.",
        button("Create announcement", "add-post", "", "primary")) +
        section("Your posts", table(["Title","Category","Status","Created","Review note","Actions"], descriptions)))) return;
    const edit = item => formDialog(item ? "Edit announcement" : "Create announcement", [
        field("title","Title",140), select("category","Category",["HIRING","WALK_IN","INTERNSHIP","COMPANY_UPDATE","CANDIDATE_NOTICE"]),
        field("content","Announcement",5000,"textarea"), upload("Optional PNG or JPEG image", "image/png,image/jpeg", false, "image")
    ], item || { category:"HIRING" }, "Submit for review", (_body, node) =>
        change(root + "/announcements" + (item ? "/" + item.id : ""), "POST", new FormData(node), "Announcement submitted.", ctx.render));
    actions(ctx.main, { "add-post": () => edit(null), "edit-post": id => edit(list.find(item => item.id === Number(id))),
        "archive-post": async id => {
            if (await confirmAction("Archive announcement?", "It will be removed from the public feed.", "Archive")) {
                await change(root + "/announcements/" + id, "DELETE", undefined, "Announcement archived.", ctx.render);
            }
        }
    });
}

async function payments(display, ctx) {
    const [history, company, config] = await Promise.all([api(root + "/verification"), api(root + "/identity"), api("/api/platform/config")]);
    const fee = amount => new Intl.NumberFormat("en-IN", { style:"currency", currency:"INR" }).format(amount / 100);
    const latest = history[0];
    const status = latest?.status || "NOT_INITIATED";
    const eligible = !latest || status === "REJECTED" || (status === "VERIFIED" && !yes(company.verified));
    const records = history.map(row => [esc(row.submitted_company), badge(row.status), esc(row.reference || "—"), row.paid_at ?
        esc(localDateTime(row.paid_at)) : "—", esc(row.review_note || "—"),
        row.reference ? `<a href="${root}/verification/${row.id}/receipt">Download demo receipt</a>` : "—"]);
    if (!display(heading("Payments and verification", "Submit a company document and track an independent administrator review.", go("Verification cases","verification-center")) +
        `<div class="recruitment-stack">${section("Verification status", `<p>${badge(status)} ${yes(company.verified) ? '<span class="badge good">Verified recruiter</span>' : ""}</p>
            <p>Local demo fee: ${fee(latest?.amount_minor ?? config.fee_minor)}. No money is transferred and no payment details are collected.</p>
            <p>An administrator can approve the badge after reviewing the company document.</p>
            <div class="actions">${eligible ? button("Get verified", "start-verification", "", "primary") : ""}
                ${status === "PENDING" ? button("Record demo payment", "demo-pay", latest.id, "primary") : ""}</div>`)}
            ${section("Transaction history", table(["Submitted company","Status","Reference","Recorded","Review note","Receipt"], records))}</div>`)) return;
    actions(ctx.main, {
        "start-verification": () => formDialog("Submit company verification", [upload("Company verification document (PDF)", ".pdf")],
            {}, "Submit document", (_body,node) =>
                change(root + "/verification", "POST", new FormData(node), "Verification request submitted.", ctx.render)),
        "demo-pay": async id => {
            if (await confirmAction("Record a demo payment?", "This records " + fee(latest.amount_minor) + " without a money transfer.", "Record demo payment")) {
                await change(root + "/verification/" + id + "/pay", "POST", undefined, "Demo payment recorded.", ctx.render);
            }
        }
    });
}

async function notifications(display, ctx) {
    const list = await api(root + "/notifications");
    if (!display(heading("Notifications", "Keep track of applications, job reviews, announcements, interviews and verification.",
        button("Mark all as read", "notice-read")) +
        section("Recruitment activity", list.map(item => `<div class="student-line"><div><strong>${esc(item.title)}</strong>
            <p>${esc(item.message)}</p></div>${item.unread ? '<span class="badge">New</span>' : ""}</div>`
        ).join("") || empty("No activity yet.")))) return;
    actions(ctx.main, { "notice-read": () => change(root + "/notifications/read", "POST", undefined, "Notifications marked as read.", ctx.render) });
}

export function companyControls(company) {
    return section("Public company identity", `<div class="company-identity">${company.logo ?
        `<img src="/api/public/companies/${company.id}/logo" alt="">` : '<span class="tile-icon" aria-hidden="true">▣</span>'}
        <div><strong>${esc(company.company_name)}</strong><p>${yes(company.verified) ? badge("VERIFIED") : go("Get verified", "payments")}</p></div></div>
        <div data-company-logo>${form([upload("Company logo (PNG or JPEG)", "image/png,image/jpeg")], {}, "Upload logo", true)}</div>`);
}

export function bindCompanyControls(main, reload) {
    bindForm(main.querySelector("[data-company-logo] form"), (_body, node) =>
        change(root + "/logo", "POST", new FormData(node), "Company logo updated.", reload));
}

async function recruiterSettings(display, ctx) {
    const settings = await api(root + "/settings");
    const fields = [field("phone","Contact phone",32,"tel",false),
        ["notifyEnabled","Top bar notification badges","select",{ choices:["ENABLED","DISABLED"] }]];
    if (!display(heading("Account settings", "Manage account credentials and notification preferences.") +
        `<div class="recruitment-stack">${section("Contact and preferences",
            `<p>${esc(ctx.user.email)}</p><div data-preferences>${form(fields, { ...settings,
                notifyEnabled: yes(settings.notify_enabled) ? "ENABLED" : "DISABLED" }, "Save preferences")}</div>`)}
        ${section("Sign-in credentials", `<div class="actions">${button("Change email", "change-email")}${button("Change password", "change-password")}</div>`)}
        ${section("Delete recruiter account", `<p>Closes your jobs and removes your login, posts and private company files. Past applications stay visible to candidates.</p>
            ${button("Delete account", "delete-recruiter", "", "danger")}`)}</div>`)) return;
    bindForm(ctx.main.querySelector("[data-preferences] form"), body =>
        change(root + "/settings", "PUT", { ...body, notifyEnabled: body.notifyEnabled === "ENABLED" }, "Preferences saved.", ctx.render));
    actions(ctx.main, {
        "change-email": () => {
            const node = formDialog("Change email address", [field("email", "New email", 254, "email"), otpField, password], {},
                "Change email", async body => { await api(root + "/email", "PUT", body); location.assign("/login.html?account=email"); });
            installOtp(node.querySelector("form"), root + "/email/otp");
        },
        "change-password": () => formDialog("Change password", [password, ["newPassword","New password","password",
            { required: true, min: 10, max: 72, autocomplete: "new-password" }]], {}, "Change password", async body => {
            await api("/api/auth/password", "POST", body); location.assign("/login.html?password=updated");
        }),
        "delete-recruiter": () => formDialog("Permanently delete recruiter account?", [
            field("confirmation","Type DELETE to confirm",6), password
        ], {}, "Delete account permanently", async body => {
            await api(root + "/account", "DELETE", body); location.assign("/login.html?account=recruiter-deleted");
        })
    });
}

function help(display) {
    display(heading("Help center", "Guidance for the recruiter workspace.") +
        ['How do I publish a job?|Create it under My Jobs. Approved jobs appear to students until the deadline or closure.',
         'Where are candidate resumes?|Open All Candidates and use the Resume column or candidate actions.',
         'How is a qualified candidate identified?|Smart Screening labels an application qualified when its rule-based match is at least 70% with a qualification match.',
         'Can I pay a real verification fee?|This installation records demo payments. Verification requires a separate admin review.',
         'How do I contact support?|Submit a request under Support and check that view for the administrator reply.'].map(pair => {
        const [question,answer] = pair.split("|");
        return `<details class="card"><summary>${question}</summary><p>${answer}</p></details>`;
    }).join(""));
}

async function support(display, ctx) {
    const list = await api(root + "/support");
    if (!display(heading("Support", "Send a request to the placement administrator.") + section("New request",
        form([field("subject","Subject",140),field("body","How can we help?",3000,"textarea")], {}, "Submit request")) +
        section("Your requests", table(["Subject","Request","Status","Administrator response"], list.map(item =>
            [esc(item.subject),esc(item.body),badge(item.status),esc(item.response || "—")]))))) return;
    bindForm(ctx.main.querySelector("form"), body => change(root + "/support", "POST", body, "Support request sent.", ctx.render));
}

async function adminModeration(display, ctx) {
    const [posts, payment, tickets] = await Promise.all([api(review + "/announcements"), api(review + "/verification"), api(review + "/support")]);
    if (!display(heading("Recruitment moderation", "Review public announcements, verify companies, and answer recruiter support requests.") +
        `<div class="recruitment-stack">${section("Public announcements",table(["Title","Company","Status","View"],posts.map(item =>
            [esc(item.title),esc(item.company_name),badge(item.approval), yes(item.archived) ? "Archived" : button("Review","review-post",item.id)])))}
        ${section("Verification requests",table(["Company","Status","Demo payment","Documents","Review"],payment.map(item =>
            [esc(item.submitted_company),badge(item.status),esc(item.reference || "—"),
             `<a href="${review}/verification/${item.id}/document">Company PDF</a>`,button("Review","review-verification",item.id)])))}
        ${section("Support requests",table(["Subject","Company","Status","View"],tickets.map(item =>
            [esc(item.subject),esc(item.company_name),badge(item.status),button("Respond","respond-support",item.id)])))}</div>`)) return;
    const moderation = (title, path, item, approvalAllowed) => formDialog(title, [
        select("decision","Decision",approvalAllowed ? ["APPROVED","REJECTED"] : ["REJECTED"]),
        field("note","Review note (optional)",500,"textarea",false)
    ], {decision:approvalAllowed ? "APPROVED" : "REJECTED",note:item.review_note}, "Save decision",
        body => change(path,"PUT",body,"Review saved.",ctx.render));
    actions(ctx.main,{
        "review-post": id => {
            const item = posts.find(row => row.id === Number(id));
            const node = moderation("Review · " + item.title,review + "/announcements/" + id,item,true);
            const text = document.createElement("p");text.className = "preline";text.textContent = item.content;
            node.querySelector("form").before(text);
            if (item.image) {
                const image = document.createElement("img");
                image.src = review + "/announcements/" + id + "/image";
                image.className = "recruitment-announcement-image";
                image.alt = "Announcement attachment";
                text.after(image);
            }
        },
        "review-verification": id => {
            const item = payment.find(row => row.id === Number(id));
            const node = moderation("Review · " + item.submitted_company,review + "/verification/" + id,item,item.status === "PAID");
            const link = document.createElement("a");link.href = review + "/verification/" + id + "/document";
            link.textContent = "Download and review company document";node.querySelector("form").before(link);
        },
        "respond-support": id => {
            const item = tickets.find(row => row.id === Number(id));
            const node = formDialog(item.subject,[field("response","Response",3000,"textarea")],item,"Send response",
                body => change(review + "/support/" + id,"PUT",body,"Response saved.",ctx.render));
            const text = document.createElement("p");text.className = "preline";text.textContent = item.body;
            node.querySelector("form").before(text);
        }
    });
}

export const recruiterViews = { overview: workspaceOverview, candidates, pipeline, screening, analytics, interviews,
    messages, announcements, payments, notifications, account: recruiterSettings, help, support };
export const studentHiringViews = { messages, interviews };
export const recruitmentModeration = adminModeration;

export async function recruiterHeader(ctx) {
    const top = document.querySelector(".dash-header");
    document.body.classList.add("recruiter-workspace");
    const widget = document.createElement("div");
    widget.className = "recruitment-header-tools";
    widget.innerHTML = `<form role="search" data-recruiter-search><input type="search" name="query" aria-label="Search jobs and candidates" placeholder="Search jobs and candidates…"></form>
        <a class="recruitment-control" href="#notifications" aria-label="Notifications" data-recruitment-notify><span class="bell-shape" aria-hidden="true"></span></a>
        <a class="recruitment-control" href="#messages" aria-label="Messages" data-recruitment-inbox>✉</a>
        <details class="recruitment-menu"><summary>Account</summary><div><a href="#profile">Company profile</a>
        <a href="#account">Account settings</a><button class="button outline" type="button" data-recruitment-signout>Sign out</button></div></details>`;
    top.querySelector(".identity").before(widget);
    widget.querySelector("[data-recruitment-signout]").onclick = () => document.querySelector("#logout").click();
    widget.querySelector(".recruitment-menu").addEventListener("click", event => {
        if (event.target.closest("a")) widget.querySelector(".recruitment-menu").open = false;
    });
    const search = widget.querySelector("form");
    search.onsubmit = async event => {
        event.preventDefault();
        const query = new FormData(search).get("query").trim();
        if (!query) return;
        try {
            const [jobs, applicants] = await Promise.all([api("/api/recruiter/jobs"), api(root + "/candidates")]);
            const matchingJobs = jobs.filter(job => [job.title,job.location].some(value => value.toLowerCase().includes(query.toLowerCase())));
            const matches = candidateFilters(applicants,query,"","","").slice(0,8);
            const display = modal("Search results", `<h3>Jobs</h3>${matchingJobs.length ?
                matchingJobs.slice(0,8).map(job => `<p><a href="#jobs/${job.id}" data-close-route>${esc(job.title)}</a></p>`).join("") : empty("No matching jobs.")}
                <h3>Candidates</h3>${matches.length ? matches.map(row => `<p>${button(row.name + " · " + row.job_title,"profile",row.id)}</p>`).join("") : empty("No matching candidates.")}`);
            display.querySelectorAll("[data-close-route]").forEach(link => link.onclick = closeDialog);
            actions(display,{profile: id => candidateProfile(id,ctx)});
        } catch(error) { toast(error.message,true); }
    };
    await refreshRecruiterHeader();
    window.setInterval(() => {
        if (document.visibilityState === "visible") refreshRecruiterHeader().catch(() => {});
    }, 45_000);
}

export async function refreshRecruiterHeader() {
    const [company, settings, notifications, threads] = await Promise.all([api(root + "/identity"),api(root + "/settings"),
        api(root + "/notifications"),api("/api/recruiter/hiring/threads")]);
    const count = yes(settings.notify_enabled) ? notifications.filter(item => item.unread).length : 0;
    const unread = yes(settings.notify_enabled) ? threads.reduce((sum,item) => sum + Number(item.unread),0) : 0;
    for (const [selector, icon, name, value] of [["[data-recruitment-notify]","","Notifications",count],
        ["[data-recruitment-inbox]","✉","Messages",unread]]) {
        const node = document.querySelector(selector);
        if (!node) continue;
        node.setAttribute("aria-label", value ? name + ", " + value + " unread" : name);
        node.innerHTML = `<span class="${icon ? "" : "bell-shape"}" aria-hidden="true">${icon}</span>${value ? `<small>${value}</small>` : ""}`;
    }
    const labelNode = document.querySelector("#role-label");
    labelNode.innerHTML = `<span class="recruitment-brandmark">${yes(company.logo) ?
        `<img src="/api/public/companies/${company.id}/logo" alt="">` : '<span aria-hidden="true">▣</span>'}</span>
        <span>${esc(company.company_name)}${yes(company.verified) ? '<small>✓ Verified recruiter</small>' : ""}</span>`;
}
