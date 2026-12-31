let csrf;
let timer;

export async function api(path, method = "GET", body, asForm = false) {
    const headers = { Accept: "application/json" };
    if (method !== "GET") {
        csrf ??= await api("/api/auth/csrf");
        headers[csrf.headerName] = csrf.token;
    }
    const multipart = body instanceof FormData;
    if (body !== undefined && !asForm && !multipart) headers["Content-Type"] = "application/json";
    const response = await fetch(path, {
        method, headers, cache: "no-store",
        body: multipart ? body : asForm ? new URLSearchParams(body) : JSON.stringify(body)
    });
    if (!response.ok) {
        if (response.status === 403) csrf = undefined;
        const data = await response.json().catch(() => ({}));
        throw Object.assign(new Error(data.message || "The request could not be completed."), {
            status: response.status, fields: data.fields
        });
    }
    if (/\/(login|logout)$/.test(path)) csrf = undefined;
    return response.status === 204 ? null : response.json();
}

export function esc(value) {
    const entities = { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" };
    return String(value ?? "").replace(/[&<>"']/g, char => entities[char]);
}

export const label = value => String(value ?? "").toLowerCase().replaceAll("_", " ").replace(/\b\w/g, char => char.toUpperCase());
export function date(value) {
    if (!value) return "—";
    const iso = value.length === 10 ? value + "T12:00:00Z" : value;
    return new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeZone: "Asia/Kolkata" }).format(new Date(iso));
}

export function toast(text, error = false) {
    const node = document.querySelector("#toast");
    node.classList.toggle("error", error);
    node.textContent = text;
    node.hidden = false;
    clearTimeout(timer);
    timer = setTimeout(() => { node.hidden = true; }, 3700);
}

export const button = (text, action, id = "", style = "outline") =>
    `<button class="button ${style}" type="button" data-action="${action}" data-id="${id}">${esc(text)}</button>`;
export const empty = text => `<div class="empty">${esc(text)}</div>`;
export function badge(value) {
    const styles = { APPROVED: "good", OPEN: "good", SELECTED: "good", ENABLED: "good", SHORTLISTED: "good",
        REJECTED: "bad", CLOSED: "bad", EXPIRED: "bad", DISABLED: "bad", PENDING: "warn" };
    return `<span class="badge ${styles[value] ?? ""}">${esc(label(value))}</span>`;
}

const dialog = document.querySelector("#dialog");
export const closeDialog = () => dialog.close();
export function modal(title, markup) {
    const region = document.querySelector("#dialog-content");
    region.innerHTML = `<div class="dialog-heading"><h2 id="dialog-title">${esc(title)}</h2>
        <button type="button" class="button outline close-button" data-dismiss>Close</button></div>${markup}`;
    region.onclick = null;
    region.querySelector("[data-dismiss]").onclick = closeDialog;
    dialog.setAttribute("aria-labelledby", "dialog-title");
    if (!dialog.open) dialog.showModal();
    return region;
}

export function confirmAction(title, message, caption) {
    const region = modal(title, `<p>${esc(message)}</p><div class="actions">${button("Cancel", "cancel")}
        ${button(caption, "confirm", "", "primary")}</div>`);
    return new Promise(resolve => {
        let confirmed = false;
        dialog.addEventListener("close", () => resolve(confirmed), { once: true });
        actions(region, {
            cancel: closeDialog,
            confirm: () => { confirmed = true; closeDialog(); }
        });
    });
}

export function report(error) {
    if (error.status === 401 && document.body.dataset.page === "dashboard") location.assign("/login.html");
    else toast(error.message || "Please try again.", true);
}

export function actions(region, handlers) {
    region.onclick = async event => {
        const trigger = event.target.closest("button[data-action]");
        if (!trigger || trigger.disabled || !Object.hasOwn(handlers, trigger.dataset.action)) return;
        trigger.disabled = true;
        try {
            await handlers[trigger.dataset.action](trigger.dataset.id);
        } catch (error) {
            report(error);
        } finally {
            trigger.disabled = false;
        }
    };
}

function field([name, title, type = "text", options = {}], data) {
    const { required, max, min, choices, autocomplete, accept } = options;
    const value = data[name] ?? "";
    const constraints = [required ? "required" : "",
        max ? `${type === "number" ? "max" : "maxlength"}="${max}"` : "",
        min ? `${type === "number" ? "min" : "minlength"}="${min}"` : "",
        autocomplete ? `autocomplete="${autocomplete}"` : "",
        accept ? `accept="${accept}"` : ""].join(" ");
    const attrs = `name="${name}" ${constraints}`;
    let input;
    if (type === "select") {
        input = `<select ${attrs}>${choices.map(choice =>
            `<option value="${esc(choice)}" ${value === choice ? "selected" : ""}>${choice ? label(choice) : "Any type"}</option>`
        ).join("")}</select>`;
    } else if (type === "textarea") input = `<textarea ${attrs}>${esc(value)}</textarea>`;
    else input = `<input ${attrs} type="${type}" value="${esc(value)}">`;
    return `<label class="${type === "textarea" ? "wide" : ""}">${esc(title)}${input}<small class="field-error" hidden></small></label>`;
}

export function form(fields, values, caption, single = false) {
    return `<form class="form-grid${single ? " single" : ""}">${fields.map(spec => field(spec, values)).join("")}
        <p class="form-errors" role="alert" hidden></p><div class="form-actions"><button class="button primary" type="submit">${esc(caption)}</button></div></form>`;
}

export function bindForm(node, handler) {
    node.onsubmit = async event => {
        event.preventDefault();
        const submit = node.querySelector("[type=submit]");
        const errorBox = node.querySelector(".form-errors");
        const caption = submit.textContent;
        submit.disabled = true;
        submit.textContent = "Please wait…";
        errorBox.hidden = true;
        node.querySelectorAll("[aria-invalid]").forEach(input => input.removeAttribute("aria-invalid"));
        node.querySelectorAll(".field-error").forEach(error => { error.hidden = true; });
        try {
            const data = Object.fromEntries(new FormData(node));
            for (const input of node.querySelectorAll("input[type=number]")) {
                data[input.name] = input.value ? Number(input.value) : null;
            }
            await handler(data, node);
        } catch (error) {
            errorBox.textContent = error.message;
            errorBox.hidden = false;
            for (const [key, message] of Object.entries(error.fields ?? {})) {
                const input = node.elements.namedItem(key);
                if (!input) continue;
                input.setAttribute("aria-invalid", "true");
                const detail = input.closest("label").querySelector(".field-error");
                detail.textContent = message;
                detail.hidden = false;
            }
        } finally {
            submit.disabled = false;
            submit.textContent = caption;
        }
    };
}

export function editor(title, fields, values, caption, handler) {
    bindForm(modal(title, form(fields, values, caption)).querySelector("form"), handler);
}

export function jobCard(job, badges, controls) {
    return `<article class="card job-card"><div class="actions">${badge(job.employment)}${badges}</div>
        <h3>${esc(job.title)}</h3><p>${esc(job.companyName)} · ${esc(job.location)}</p>
        <small>Apply by ${date(job.deadline)}</small><div class="actions">${controls}</div></article>`;
}

export function jobDetail(job) {
    const facts = [["Location", job.location], ["Employment", label(job.employment)], ["Deadline", date(job.deadline)],
        ["Salary", job.salary || "See listing"], ["Qualification", job.qualification], ["Required skills", job.skills]];
    return `<p>${esc(job.companyName)}</p><dl class="metrics">${facts.map(([key, value]) =>
        `<div><dt>${key}</dt><dd>${esc(value)}</dd></div>`).join("")}</dl>
        <h3>Role description</h3><p class="preline">${esc(job.description)}</p>
        <h3>Eligibility</h3><p class="preline">${esc(job.eligibility)}</p>
        ${job.reviewNote ? `<h3>Review note</h3><p>${esc(job.reviewNote)}</p>` : ""}`;
}
