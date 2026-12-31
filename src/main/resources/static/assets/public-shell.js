const brand = '<a class="brand" href="/" aria-label="CareerConnect home"><span class="brand-icon" aria-hidden="true">↗</span>Career<span>Connect</span></a>';
const navItems = [["/","Home"],["/#opportunities","Opportunities"],["/announcements.html","Announcements"],["/about.html","About"]];
const current = location.pathname === "/index.html" ? "/" : location.pathname;

function links(items) {
    return items.map(([href, name]) => `<a href="${href}"${current === href ? ' aria-current="page"' : ""}>${name}</a>`).join("");
}

for (const node of document.querySelectorAll("site-navigation")) {
    node.innerHTML = `<header class="site-header product-top"><nav class="wrap nav" aria-label="Main navigation">
        ${brand}<div class="nav-links">${links(navItems)}</div>
        <div class="nav-actions"><a class="button ghost" href="/login.html">Sign in</a>
        <a class="button primary nav-join" href="/register.html?role=student">Get started <span aria-hidden="true">↗</span></a></div>
    </nav></header>`;
}

for (const node of document.querySelectorAll("site-footer")) {
    node.innerHTML = `<footer class="site-footer product-footer"><div class="wrap">
        <div class="product-footer-grid"><div>${brand}<p class="footer-tagline">Connecting talent with opportunity.</p>
        <p>A workspace for early-career job discovery and campus hiring.</p></div>
        <div><h2>Explore</h2><nav aria-label="Footer links">${links([["/","Home"],["/#opportunities","Opportunities"],
        ["/about.html","About"],["/achievements.html","Achievements"],["/announcements.html","Announcements"]])}</nav></div>
        <div><h2>Reach us</h2><nav aria-label="Help and contact">${links([["/support.html","Support"],["/support.html#contact","Contact"]])}
        <a href="/login.html?next=support">Send a support request</a><a data-support-email hidden></a><a data-support-phone hidden></a></nav></div></div>
        <div class="product-footer-bottom"><span>CareerConnect</span><span>Crafted to simplify campus hiring.</span></div>
    </div></footer>`;
}

async function showContact() {
    if (!document.querySelector("[data-support-email], [data-support-phone]")) return;
    try {
        const response = await fetch("/api/public/contact", { headers: { Accept: "application/json" } });
        if (!response.ok) return;
        const { email, phone } = await response.json();
        for (const [kind, value, scheme] of [["email", email, "mailto:"], ["phone", phone, "tel:"]]) {
            if (!value) continue;
            for (const node of document.querySelectorAll(`[data-support-${kind}]`)) {
                node.textContent = value;
                node.href = scheme + (kind === "phone" ? value.replace(/[^\d+]/g, "") : value);
                node.hidden = false;
            }
        }
    } catch {
        // In-platform support links remain available.
    }
}
showContact();
