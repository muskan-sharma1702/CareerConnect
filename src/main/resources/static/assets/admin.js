import { api, actions, badge, bindForm, button, closeDialog, esc, empty, form, label, modal, toast } from "./common.js";
import { installOtp, otpField } from "./student.js";

const base = "/api/admin/workspace";
const center = "/api/recruiter/verification-center";
const platform = "/api/platform";
const approval = ["APPROVED","REJECTED","PENDING"];
const cases = ["SUBMITTED","PAYMENT_PENDING","UNDER_REVIEW","ADDITIONAL_INFORMATION_REQUIRED",
    "VIDEO_VERIFICATION_SCHEDULED","APPROVED","REJECTED","SUSPENDED","REVOKED"];
const checks = ["EMAIL","PHONE","COMPANY","WEBSITE","DOMAIN","ADDRESS","DOCUMENTS","HR_AUTHORIZATION","VIDEO_OR_ALTERNATIVE","PAYMENT"];
const assets = [["photo","Profile photo","file",{accept:"image/png,image/jpeg"}]];
const words = (key,title,max=140,required=true,type="text") => [key,title,type,{max,required}];
const pick = (key,title,choices) => [key,title,"select",{choices,required:true}];
const reason = words("reason","Reason",1000,true,"textarea");
const secret = ["password","Current password","password",{required:true,max:72,autocomplete:"current-password"}];
const file = (key,title,accept,required=false) => [key,title,"file",{accept,required}];
const yes = value => value === true || value === 1;
const rupees = paise => new Intl.NumberFormat("en-IN",{style:"currency",currency:"INR"}).format(Number(paise)/100);
const when = value => value ? String(value).replace("T"," ").slice(0,19) : "—";
const link = (caption,route) => `<a class="widget-link" href="#${route}">${caption} ↗</a>`;
const section = (title,body,tools="") => `<section class="card admin-card"><header class="widget-heading"><h2>${esc(title)}</h2>${tools}</header>${body}</section>`;
const heading = (title,text,controls="") => `<div class="section-head"><div><h1 tabindex="-1">${esc(title)}</h1><p>${esc(text)}</p></div>${controls}</div>`;
const selectStatus = (key, choices) => pick(key, "Status", choices);
const privateLink = (path,caption) => `<a class="button outline" href="${path}">${caption}</a>`;

function dialog(title,fields,state,caption,submit) {
    const node=modal(title,form(fields,state,caption));
    bindForm(node.querySelector("form"),submit);
    return node;
}
async function save(path,method,body,message,reload) {
    const result=await api(path,method,body);
    closeDialog();
    toast(message);
    if(reload) await reload();
    return result;
}

const grids = {
    students:["Photo","Name","Email","Phone","Qualification","Skills","Education","Experience","Completion","Certifications","Resume","Email verification","Registered","Applications","Enabled"],
    recruiters:["Logo","Name","Company name","Email","Phone","Website","Location","Verified","Verification status","Payment status","Active jobs","Applicants","Registered","Enabled"],
    jobs:["Title","Company name","Recruiter","Verified","Location","Employment","Salary","Skills","Eligibility","Deadline","Applicants","Approval","Activity","Submitted"],
    applications:["Student","Title","Company name","Qualification","Stage","Applied","Updated","Interview time"],
    verification:["Company name","Recruiter","Email","State","Payment state","Created"],
    payments:["Company name","Recruiter","Reference","Amount","Paid at","Payment state","Method"],
    announcements:["Title","Company name","Category","Approval","Created","Archived"],
    interviews:["Type","Candidate","Company name","Mode","Starts at","State"],
    complaints:["Category","Subject","Reporter","Target reference","Priority","Status","Created"],
    support:["Subject","Company name","Status","Created","Response"],
    audit:["Administrator","Action","Target type","Target id","Previous status","Updated status","Reason","Created"]
};
const headingKey = {Registered:"created_at",Submitted:"created_at",Created:"created_at",Applied:"created_at",Updated:"updated_at",Amount:"amount_minor",Activity:"closed"};
const keyFor = caption => headingKey[caption] || caption.toLowerCase().replaceAll(" ","_");
const statusKeys = new Set(["stage","status","state","payment_state","approval","priority","category"]);
function displayValue(row,caption){
    const key=keyFor(caption), value=row[key];
    if(caption==="Completion") return esc(value)+"%";
    if(caption==="Photo"&&yes(value)) return '<img class="recruitment-avatar" alt="" src="'+base+'/students/'+row.id+'/photo">';
    if(caption==="Logo"&&yes(value)&&yes(row.enabled)) return '<img class="recruitment-avatar" alt="" src="/api/public/companies/'+row.recruiter_id+'/logo">';
    if(caption==="Activity") return badge(yes(value)?"CLOSED":String(row.deadline)<new Date().toISOString().slice(0,10)?"EXPIRED":"OPEN");
    if(key==="amount_minor") return rupees(value);
    if(statusKeys.has(key)) return value?badge(value):"—";
    if(["enabled","photo","logo","resume","verified","archived"].includes(key)) return yes(value)?"Yes":"No";
    if(key.endsWith("_at")||key==="interview_time") return esc(when(value));
    return esc(value??"—");
}
function grid(headers,rows){
    return rows.length ? `<div class="admin-table-wrap" tabindex="0" role="region" aria-label="Scrollable data table"><table class="recruitment-table admin-table">
    <thead><tr>${headers.map(key=>`<th scope="col">${esc(key)}</th>`).join("")}</tr></thead>
    <tbody>${rows.map(row=>`<tr>${row.map(value=>`<td>${value}</td>`).join("")}</tr>`).join("")}</tbody></table></div>` : empty("No records match this view.");
}
const tableTitles={students:"Student management",recruiters:"Recruiter management",jobs:"Job management",applications:"Applications",
    verification:"Recruiter verification",payments:"Payments and transactions",announcements:"Public announcements",
    interviews:"Interview monitoring",complaints:"Complaints and reports",support:"Support requests",audit:"Audit logs"};

const editable = new Set(["students","recruiters","jobs","verification","payments","announcements","complaints","support"]);
function rowsFor(name,rows,headers=grids[name]){
    return grid(["ID",...headers,...(editable.has(name)?["Actions"]:[])],rows.map(row=>[
        row.id,...headers.map(key=>displayValue(row,key)),...(editable.has(name)?[button("Review","row",row.id)]:[])
    ]));
}

function chart(title, pairs) {
    const max=Math.max(1,...pairs.map(item=>Number(item[1])));
    return section(title,pairs.length?`<div class="admin-bars">${pairs.slice(-15).map(([name,count])=>`<div>
      <span>${esc(name)}</span><progress aria-label="${esc(name)}" value="${count}" max="${max}"></progress><strong>${count}</strong>
      </div>`).join("")}</div>`:empty("No records for this period."));
}
const pairs=(rows,key,count="count")=>rows.map(row=>[row[key],Number(row[count])]);

async function overview(display,ctx){
    const data=await api(base);
    const stats=Object.entries(data.counts).map(([name,value],index)=>`<article class="card admin-stat">
        <span aria-hidden="true" class="admin-stat-icon">${["◈","◎","▣","✓","↗","◷"][index%6]}</span>
        <strong>${name.includes("(paise)")?rupees(value):value}</strong><p>${esc(name.replace(" (paise)",""))}</p></article>`).join("");
    const widgetNames={students:"Recent student registrations",recruiters:"Recent recruiter registrations",jobs:"Recent jobs",
        applications:"Recent applications",verification:"Recent verification requests",payments:"Recent demo payments",
        complaints:"Recent complaints",audit:"Platform activity"};
    const widgets=Object.entries(widgetNames).map(([key,title])=>section(title,
        grid(["Record","Status"],data.widgets[key].map(row=>[
            esc(row.title||row.subject||row.name||row.company_name||row.action||row.student||("#"+row.id)),
            esc(label(row.approval||row.stage||row.state||row.payment_state||row.status||row.action||"Registered"))
        ])),link("View all",key))).join("");
    display(heading("Administration overview","Monitor campus placement operations, trust reviews and platform activity.",link("Pending approvals","pending"))+
        `<div class="admin-stat-grid">${stats}</div><div class="admin-grid admin-space">
        ${chart("Application pipeline",pairs(data.insights.pipeline,"stage").map(([title,count])=>[label(title),count]))}
        ${section("Registration growth",grid(["Role","Last 24 hours","Last 7 days","Last 30 days"],data.growth.map(row=>[label(row.role),row.day,row.week,row.month])))}
        ${chart("Top hiring companies",pairs(data.insights.companies,"company_name"))}
        ${chart("Job categories",pairs(data.insights.employment,"employment").map(([title,count])=>[label(title),count]))}
        ${chart("Applicant locations",Object.entries(data.insights.cities))}
        ${section("Pending approvals",`<p>${data.counts["Pending job approvals"]} jobs and ${data.counts["Pending verifications"]} verification requests awaiting action.</p>`,link("Open queue","pending"))}
        ${widgets}</div>`);
}
async function listPage(name,display,ctx){
    const rows=await api(base+"/table/"+name);
    const options=[...new Set(rows.map(row=>row.state||row.approval||row.stage||row.payment_state||row.status).filter(Boolean))];
    const extra=name==="applications" ? '<label>Applied from<input type="date" name="from"></label><label>Applied to<input type="date" name="to"></label>' : "";
    const downloadable=name==="payments"?`<div class="actions">${privateLink(base+"/export/csv?section=payments","Export CSV")}${privateLink(base+"/export/pdf?section=payments","Export PDF")}</div>`:"";
    if(!display(heading(tableTitles[name],"Search, filter and review live platform records.",downloadable)+section(tableTitles[name],
        `<form class="recruitment-filters" data-filter-form><label>Search<input name="query" type="search" placeholder="Name, job, company or other field"></label>
        <label>Status<select name="state"><option value="">All statuses</option>${options.map(value=>`<option value="${esc(value)}">${esc(label(value))}</option>`).join("")}</select></label>
        ${extra}</form><div data-admin-rows></div><div class="actions" data-page-actions></div>`))) return;
    const filter=ctx.main.querySelector("[data-filter-form]");
    filter.elements.query.value=new URLSearchParams(location.hash.split("?")[1]||"").get("q")||"";
    let page=0;
    const draw=()=>{
        const {query,state,from,to}=Object.fromEntries(new FormData(filter));
        const trimmed=query.toLowerCase().trim();
        const filtered=rows.filter(row=>(!state||state===(row.state||row.approval||row.stage||row.payment_state||row.status))&&
            (!from||String(row.created_at).slice(0,10)>=from)&&(!to||String(row.created_at).slice(0,10)<=to)&&
            (!trimmed||Object.values(row).some(value=>String(value??"").toLowerCase().includes(trimmed))));
        ctx.main.querySelector("[data-admin-rows]").innerHTML=rowsFor(name,filtered.slice(page*15,page*15+15));
        ctx.main.querySelector("[data-page-actions]").innerHTML=`<span>${filtered.length} records · Page ${page+1}</span>
           ${page?button("Previous","previous"):""}${filtered.length>(page+1)*15?button("Next","next"):""}`;
    };
    filter.onsubmit=e=>e.preventDefault();
    filter.oninput=()=>{page=0;draw();};
    draw();
    actions(ctx.main,{previous:()=>{page--;draw();},next:()=>{page++;draw();},row:id=>reviewRow(name,rows.find(item=>item.id===Number(id)),ctx)});
}

async function pending(display,ctx){
    const [jobs,announcements,verification]=await Promise.all(["jobs","announcements","verification"].map(key=>api(base+"/table/"+key)));
    if(display(heading("Pending approvals","Review job submissions, public announcements and company verification.")+
        `<div class="admin-grid">${section("Job submissions",rowsFor("jobs",jobs.filter(row=>row.approval==="PENDING").slice(0,8),["Title","Company name","Verified","Approval"]),link("View all","jobs"))}
        ${section("Public announcements",rowsFor("announcements",announcements.filter(row=>row.approval==="PENDING"&&!yes(row.archived)).slice(0,8),["Title","Company name","Approval"]),link("View all","announcements"))}
        ${section("Recruiter verification",rowsFor("verification",verification.filter(row=>!["APPROVED","REJECTED","REVOKED","SUSPENDED"].includes(row.state)).slice(0,8),["Company name","State","Payment state"]),link("View all","verification"))}</div>`)){
        const sections={jobs,announcements,verification};
        ctx.main.querySelectorAll(".admin-card").forEach((node,index)=>{
            const name=Object.keys(sections)[index];
            actions(node,{row:id=>reviewRow(name,sections[name].find(row=>row.id===Number(id)),ctx)});
        });
    }
}
function details(row){
    return `<dl class="metrics">${Object.entries(row).filter(([,value])=>value!==null && typeof value!=="object")
        .map(([key,value])=>`<div><dt>${esc(label(key))}</dt><dd class="preline">${esc(value)}</dd></div>`).join("")}</dl>`;
}

async function reviewRow(name,item,ctx){
    if(!item)return;
    if(name==="verification"){location.hash="verification/"+item.id;return;}
    let content=details(item), controls={};
    const open=(title,fields,body,callback)=>dialog(title,fields,body,"Save",callback);
    const reload=ctx.render;
    if(name==="students"||name==="recruiters"){
        const enabled=yes(item.enabled);
        if(name==="students"){
            const student=await api(base+"/students/"+item.id);
            content=(yes(item.photo)?`<img class="recruitment-avatar large" src="${base}/students/${item.id}/photo" alt="">`:"")+content+
                `<p>Profile completion ${student.portfolio.completion}% · Profile strength ${student.portfolio.strength.percent}/100</p>
                <p class="preline">${esc(student.bio)}</p><p>${esc(student.certifications.map(entry=>entry.title).join(", "))}</p>`;
        } else if(yes(item.logo)){
            content=`<img class="recruitment-avatar large" src="/api/public/companies/${item.recruiter_id}/logo" alt="">`+content;
        }
        content+=`<div class="actions">${button(enabled?"Suspend account":"Reactivate account","access")}
            ${button("Send message","contact")}${button(name==="students"?"Application history":"Company jobs","related")}
            ${name==="recruiters"?button("Verification cases","verification"):""}</div>`;
        controls={
            access:()=>open("Confirm account status change",[reason,secret],{},body=>save(base+"/accounts/"+item.id,"PUT",
                {...body,enabled:!enabled},"Account updated.",reload)),
            contact:()=>compose(ctx,item.id),
            verification:()=>{closeDialog();location.hash="verification?q="+encodeURIComponent(item.email);},
            related:async()=>{
                const rows=(await api(base+"/table/"+(name==="students"?"applications":"jobs"))).filter(row=>
                    name==="students"?row.account_id===item.id:row.recruiter_id===item.recruiter_id);
                modal(name==="students"?"Application history":"Company jobs",
                    rowsFor(name==="students"?"applications":"jobs",rows).replace(/<button[^>]+data-action="row"[^>]*>Review<\/button>/g,""));
            }
        };
    }else if(["jobs","announcements"].includes(name)){
        if(name==="announcements"&&yes(item.image))content=`<img class="recruitment-announcement-image" src="/api/admin/recruitment/announcements/${item.id}/image" alt="Announcement attachment">`+content;
        content+=`<div class="actions">${button("Review decision","moderate")}
            ${button(name==="jobs"?"Close job":"Archive announcement","close-entry","","danger")}
            ${name==="jobs"?button("View applicants","applicants"):""}</div>`;
        controls={
            moderate:()=>open("Moderation decision",[pick("decision","Decision (Pending requests changes)",approval),reason],{decision:"APPROVED"},
                body=>save(base+"/"+name+"/"+item.id,"PUT",body,"Moderation saved.",reload)),
            "close-entry":()=>open("Confirm moderation action",[reason],{},body=>save(
                base+"/"+name+"/"+item.id+(name==="jobs"?"/close":"/archive"),"POST",body,"Listing updated.",reload)),
            applicants:async()=>modal("Job applicants",rowsFor("applications",(await api(base+"/table/applications")).filter(row=>row.job_id===item.id)))
        };
    }else if(name==="complaints"){
        if(yes(item.evidence))content+=privateLink(base+"/complaints/"+item.id+"/evidence","Download evidence");
        content+=`<div class="actions">${button("Review complaint","resolve")}${item.reporter_id?button("Contact reporter","contact"):""}</div>`;
        controls={
            resolve:()=>open("Complaint decision",[selectStatus("status",["OPEN","UNDER_INVESTIGATION","RESOLVED","DISMISSED"]),
                pick("priority","Priority",["NORMAL","HIGH","URGENT"]),reason],item,
                body=>save(base+"/complaints/"+item.id,"PUT",body,"Complaint updated.",reload)),
            contact:()=>compose(ctx,item.reporter_id)
        };
    }else if(name==="support"){
        content+=button("Send response","respond");
        controls.respond=()=>open("Support response",[words("response","Response",3000,true,"textarea")],item,
            body=>save("/api/admin/recruitment/support/"+item.id,"PUT",body,"Response sent.",reload));
    }else if(name==="payments"){
        const transitions={PENDING:["FAILED","CANCELLED"],NOT_INITIATED:["FAILED","CANCELLED"],
            SUCCESSFUL:["REFUND_PENDING"],REFUND_PENDING:["REFUNDED"]};
        const options=transitions[item.payment_state]||[];
        content+=`<p>Local demo transaction. This action does not transfer or refund real money.</p>
          ${options.length?button("Update demo transaction","payment"):""}${link("Review verification","verification/"+item.id)}
          ${item.reference?privateLink(base+"/payments/"+item.id+"/receipt","Download demo receipt"):""}`;
        controls.payment=()=>open("Confirm demo transaction update",[selectStatus("state",options),reason,secret],{state:options[0]},
            body=>save(base+"/payments/"+item.id,"PUT",body,"Demo transaction updated.",reload));
    }
    const node=modal(item.title||item.subject||item.company_name||item.name||"Record review",content);
    node.querySelectorAll("a[href^='#']").forEach(a=>a.onclick=closeDialog);
    actions(node,controls);
}

const companyFields=[
    ["legalName","Company legal name"],["displayName","Company display name"],["industry","Industry"],["size","Company size"],
    ["year","Established year"],["description","Company description",1500,true,"textarea"],
    ["registration","Business registration number",100,false],["taxId","GSTIN, CIN or applicable registration",100,false],
    ["website","Official website",500,false,"url"],["domain","Official email domain"],["linkedin","LinkedIn company page",500,false,"url"],
    ["careers","Careers page",500,false,"url"],["social","Professional social URL",500,false,"url"],["hrName","HR representative"],
    ["designation","Designation"],["contactEmail","Official business email",254,true,"email"],["phone","Business phone",32,true,"tel"],
    ["alternativePhone","Alternative contact",32,false,"tel"],["registeredAddress","Registered address"],["officeAddress","Office address"],
    ["city","City"],["state","State"],["country","Country"],["pin","PIN / postal code"],["officeLink","Office location URL",500,false,"url"]
].map(args=>words(...args));

const safeLink=value=>typeof value==="string" && /^https:\/\/[^\s]+$/i.test(value);
const external=(url,caption)=>safeLink(url)?`<a class="button outline" target="_blank" rel="noopener noreferrer" href="${esc(url)}">${caption}</a>`:"";

function appointmentTable(list,admin){
    return grid(["Time (UTC)","State","Notes","Meeting","Action"],list.map(item=>[
        esc(when(item.starts_at)),badge(item.state),esc(item.notes||"—"),
        ["PROPOSED","ACCEPTED","RESCHEDULE_REQUESTED"].includes(item.state)?external(item.meeting_url,"Join meeting"):"—",
        ["PROPOSED","ACCEPTED","RESCHEDULE_REQUESTED"].includes(item.state)?button(admin?"Record outcome":"Respond","appointment-reply",item.id):"—"
    ]));
}

async function caseReview(display,ctx){
    const id=Number(location.hash.split("/")[1]);
    if(!id)return listPage("verification",display,ctx);
    const path=base+"/verification/"+id;
    const record=await api(path);
    const company=record.companyData||{};
    const complete=record.checks.filter(item=>["VERIFIED","NOT_APPLICABLE"].includes(item.status)).length;
    const controls=`<div class="actions">${button("Update verification status","case-status","","primary")}
        ${button("Schedule verification call","schedule")}${button("Contact recruiter","contact")}</div>`;
    const companyLinks=["website","linkedin","careers","social","officeLink"].map(key=>external(company[key],"Open "+label(key))).join("");
    const attachments=record.files.map(item=>[
        esc(item.label),badge(item.status),esc(item.note||"—"),
        item.media_type==="video/webm"?button("Play evidence","play",item.id):
          externalFile(path+"/files/"+item.id+"?preview=true")+privateLink(path+"/files/"+item.id,"Download"),
        button("Review","file-review",item.id)
    ]);
    if(!display(heading("Verification case #"+id,record.company_name,link("All cases","verification"))+
        `<div class="admin-grid">
        ${section("Case status",`<p>${badge(record.state)} ${badge(record.payment_state)}</p><p>${esc(record.state_note||"")}</p>${controls}`)}
        ${section("Company and contact",details(company)+`<p>Local email OTP: ${esc(record.contactOtp||"No code confirmed")}</p>
            <div class="actions">${companyLinks}
            ${company.contactEmail?`<a class="button outline" href="mailto:${esc(company.contactEmail)}">Email contact</a>`:""}
            ${company.phone?`<a class="button outline" href="tel:${esc(company.phone)}">Call contact</a>`:""}</div>`)}
        ${section("Verification checklist",`<p>${complete} of ${checks.length} completed</p><progress value="${complete}" max="${checks.length}" aria-label="Verification completion"></progress>`+
            grid(["Check","Status","Reviewer","Notes","Action"],checks.map((key,index)=>{
                const item=record.checks.find(row=>row.check_key===key);
                return [esc(label(key)),badge(item?.status||"PENDING"),esc(item?.reviewer||"—"),esc(item?.notes||"—"),button("Review","check",index)];
            })))}
        ${section("Private evidence",grid(["Document","Status","Notes","File","Action"],attachments)+
            privateLink("/api/admin/recruitment/verification/"+id+"/document","Initial company document"))}
        ${section("Verification appointments",appointmentTable(record.appointments,true))}
        ${section("Status history",grid(["Action","Previous","Updated","Reason"],record.stateHistory.map(item=>[
            esc(label(item.action)),esc(item.previous_status||"—"),esc(item.updated_status||"—"),esc(item.reason||"—")])))}
        </div>`))return;
    actions(ctx.main,{
        "case-status":()=>dialog("Change verification status",[selectStatus("state",cases),reason,
            ["password","Current password for approval, rejection, suspension or revocation","password",{max:72,autocomplete:"current-password"}]],
            {state:record.state},"Update status",body=>save(path,"PUT",body,"Verification status updated.",ctx.render)),
        check:index=>{
            const key=checks[Number(index)];
            const item=record.checks.find(row=>row.check_key===key);
            dialog("Review "+label(key),[selectStatus("status",["PENDING","VERIFIED","REJECTED","NOT_APPLICABLE"]),
                words("notes","Manual findings or alternative",1000,false,"textarea")],item||{status:"PENDING"},"Save check",
                body=>save(path+"/checks/"+key,"PUT",body,"Checklist saved.",ctx.render));
        },
        "file-review":fileId=>{
            const item=record.files.find(row=>row.id===Number(fileId));
            dialog("Review "+item.label,[selectStatus("status",["PENDING","VERIFIED","REJECTED","REPLACEMENT_REQUIRED"]),
                words("notes","Feedback",1000,false,"textarea")],{status:item.status,notes:item.note},"Save file review",
                body=>save(path+"/files/"+fileId,"PUT",body,"Evidence review saved.",ctx.render));
        },
        play:fileId=>modal("Private video evidence",`<video class="admin-video" controls preload="metadata" src="${path}/files/${fileId}"></video>`),
        schedule:()=>dialog("Schedule verification appointment",[
            ["startsAt","Date and time (local)","datetime-local",{required:true}],
            words("meetingUrl","HTTPS meeting link",500,true,"url"),words("notes","Instructions",1000,false,"textarea")
        ],{},"Schedule",body=>save(path+"/appointments","POST",{...body,startsAt:new Date(body.startsAt).toISOString()},"Appointment scheduled.",ctx.render)),
        "appointment-reply":slot=>appointmentResponse(path,slot,true,ctx),
        contact:()=>compose(ctx,record.account_id)
    });
}
function appointmentResponse(path,slot,admin,ctx){
    const options=admin?["COMPLETED","CANCELLED"]:["ACCEPTED","RESCHEDULE_REQUESTED"];
    dialog("Appointment response",[selectStatus("state",options),words("notes","Notes",1000,false,"textarea")],
        {state:options[0]},"Save",body=>save(path+"/appointments/"+slot,"PUT",body,"Appointment updated.",ctx.render));
}
const externalFile=path=>`<a class="button outline" href="${path}" target="_blank" rel="noopener noreferrer">View</a>`;

async function companyVerification(display,ctx){
    const id=Number(location.hash.split("/")[1]);
    const list=await api(center);
    if(!id){
        const cards=list.map(item=>[esc(item.company_name),badge(item.state),badge(item.payment_state),link("Open case","verification-center/"+item.id)]);
        display(heading("Company verification","Review requirements, documents, contact and appointments.",link("Payments and requests","payments"))+
            section("Your verification requests",grid(["Company","Verification","Payment","Details"],cards)));
        return;
    }
    const path=center+"/"+id;
    const record=await api(path);
    const company=record.companyData||{};
    const editable=!["APPROVED","REVOKED","SUSPENDED"].includes(record.state);
    if(!display(heading("Company verification #"+id,record.company_name,link("All requests","verification-center"))+
        `<div class="admin-grid">
        ${section("Case progress",`<p>${badge(record.state)} ${badge(record.payment_state)}</p>
            <p>${esc(record.state_note||"")}</p><p>Contact OTP: ${record.contactOtp?"Confirmed in local demo":"Not confirmed"}</p>
            <div class="actions">${editable?button("Edit company and contact","edit-company","","primary"):""}
              ${company.contactEmail && editable?button("Verify company email","contact-otp"):""}${link("Payments","payments")}</div>`)}
        ${section("Documents and video",grid(["File","Status","Feedback"],record.files.map(item=>[
            esc(item.label),badge(item.status),esc(item.note||"—")]))+
            (editable?`<div class="actions">${button("Upload document","upload-doc")}${button("Record optional video","record")}</div>`:""))}
        ${section("Review checks",grid(["Check","Status","Notes"],record.checks.map(item=>[esc(label(item.check_key)),badge(item.status),esc(item.notes||"—")])))}
        ${section("Verification appointments",appointmentTable(record.appointments,false))}
        </div>`))return;
    actions(ctx.main,{
        "edit-company":()=>dialog("Company and business contact",companyFields,{...company,displayName:company.displayName||record.company_name},
            "Submit details",fields=>save(path,"PUT",{fields},"Company details saved.",ctx.render)),
        "contact-otp":()=>{
            const node=dialog("Verify company email",[words("email","Official email",254,true,"email"),otpField],
                {email:company.contactEmail},"Verify code",body=>save(path+"/otp","PUT",body,"Local OTP confirmed.",ctx.render));
            installOtp(node.querySelector("form"),path+"/otp");
        },
        "upload-doc":()=>dialog("Private verification document",[words("label","Document name",90),file("file","PDF or image",".pdf,image/png,image/jpeg",true)],
            {},"Upload document",(_body,node)=>save(path+"/files","POST",new FormData(node),"Document uploaded.",ctx.render)),
        record:()=>recordVideo(path,ctx),
        "appointment-reply":slot=>appointmentResponse(path,slot,false,ctx)
    });
}
function recordVideo(path,ctx){
    const node=modal("Optional camera evidence",`<p>Explain your company and role in up to 15 seconds. You can submit documents or use a scheduled call instead.</p>
        <label><input type="checkbox" data-consent> I consent to recording my camera and microphone for private manual review.</label>
        <video class="admin-video" data-preview autoplay muted playsinline></video><p data-record-status role="status"></p>
        <div class="actions">${button("Start recording","record-start")}${button("Stop","record-stop")}
            ${button("Upload reviewed recording","record-upload","","primary")}</div>`);
    const preview=node.querySelector("[data-preview]");
    const status=node.querySelector("[data-record-status]");
    let stream,recorder,blob,objectUrl,timer;
    const upload=node.querySelector('[data-action="record-upload"]');
    upload.hidden=true;
    const clean=()=>{
        clearInterval(timer);
        stream?.getTracks().forEach(track=>track.stop());
        stream=null;
        if(objectUrl)URL.revokeObjectURL(objectUrl);
    };
    const parent=node.closest("dialog");
    parent.addEventListener("close",clean,{once:true});
    const stop=()=>{if(recorder?.state==="recording")recorder.stop();};
    actions(node,{
        "record-start":async()=>{
            if(!node.querySelector("[data-consent]").checked)throw Error("Give consent before recording.");
            if(!navigator.mediaDevices?.getUserMedia||!window.MediaRecorder||!MediaRecorder.isTypeSupported("video/webm"))
                throw Error("WebM camera recording is unavailable in this browser.");
            clean();upload.hidden=true;blob=null;
            stream=await navigator.mediaDevices.getUserMedia({video:{width:{ideal:480},height:{ideal:360}},audio:true});
            if(!parent.open){clean();return;}
            preview.src="";preview.srcObject=stream;preview.muted=true;preview.controls=false;
            recorder=new MediaRecorder(stream,{mimeType:"video/webm",videoBitsPerSecond:340000,audioBitsPerSecond:64000});
            const chunks=[];
            recorder.ondataavailable=event=>{if(event.data.size)chunks.push(event.data);};
            recorder.onstop=()=>{
                clean();
                if(!parent.open)return;
                blob=new Blob(chunks,{type:"video/webm"});
                objectUrl=URL.createObjectURL(blob);preview.srcObject=null;preview.src=objectUrl;preview.controls=true;preview.muted=false;
                upload.hidden=false;status.textContent="Review the recording. Start again to retake it.";
            };
            let elapsed=0;
            recorder.start();status.textContent="Recording · 0 seconds";
            timer=setInterval(()=>{elapsed++;status.textContent="Recording · "+elapsed+" seconds";if(elapsed>=15)stop();},1000);
        },
        "record-stop":stop,
        "record-upload":async()=>{
            if(!blob||!node.querySelector("[data-consent]").checked)throw Error("Record and review a video with consent first.");
            const body=new FormData();body.set("label","Optional recruiter video evidence");body.set("consent","true");
            body.set("file",blob,"evidence.webm");
            await save(path+"/files","POST",body,"Video submitted for manual review.",ctx.render);
        }
    });
}

async function analytics(display,ctx){
    const values=new URLSearchParams(location.hash.split("?")[1]||"");
    const query=new URLSearchParams([...values].filter(([key,value])=>["from","to"].includes(key)&&value));
    const data=await api(base+"/analytics?"+query);
    const fields=[
        ["from","From","date",{}],["to","To","date",{}]
    ];
    const totals=[["Student registration",data.users.filter(row=>row.role==="STUDENT"),"day"],
        ["Recruiter registration",data.users.filter(row=>row.role==="RECRUITER"),"day"],
        ["Job postings",data.jobs,"day"],["Approval outcomes",data.approval,"approval"],
        ["Applications received",data.applications,"day"],["Placement pipeline",data.pipeline,"stage"],
        ["Top hiring companies",data.companies,"company_name"],["Job categories",data.employment,"employment"],
        ["Demo fee revenue (paise)",data.revenue,"day","amount_minor"],["Verification completion",data.verification,"state"],
        ["Complaint resolution",data.complaints,"status"],["Demo payment outcomes",data.transactions,"state"],
        ["Verified and unverified recruiters",data.trust,"label"]];
    if(!display(heading("Reports and analytics","Explore live recruitment and platform data.")+
        section("Reporting period",form(fields,Object.fromEntries(values),"Apply date range")+
          `<div class="actions">${privateLink(base+"/export/csv?"+query,"Export CSV")}${privateLink(base+"/export/pdf?"+query,"Export PDF")}</div>`)+
        `<div class="admin-grid admin-space">${totals.map(([title,rows,key,count])=>chart(title,pairs(rows,key,count))) .join("")}
        ${chart("Applicant city counts",Object.entries(data.cities))}${chart("Applicant state counts",Object.entries(data.states))}</div>`))return;
    bindForm(ctx.main.querySelector("form"),body=>{
        const params=new URLSearchParams(Object.entries(body).filter(([,value])=>value));
        location.hash="analytics?"+params;
    });
}

async function compose(ctx,recipient){
    const isAdmin=ctx.user.role==="ADMIN";
    const contacts=isAdmin?[...(await api(base+"/table/students")),...(await api(base+"/table/recruiters"))].filter(row=>yes(row.enabled))
        :await api(platform+"/contacts");
    const recipients=contacts.map(row=>`<option value="${row.id}" ${row.id===recipient?"selected":""}>${esc(row.name)}${row.email?" · "+esc(row.email):""}</option>`).join("");
    const html=form([words("subject","Subject"),words("body","Message",3000,true,"textarea"),
        file("attachment","Optional private evidence",".pdf,image/png,image/jpeg")],{},"Send message")
        .replace("<form class=\"form-grid\">",`<form class="form-grid"><label class="wide">Recipient<select name="recipient" required>${recipients}</select></label>`);
    const node=modal("Administrative message",html);
    bindForm(node.querySelector("form"),(_body,element)=>save(platform+"/messages","POST",new FormData(element),"Message sent.",ctx.render));
}

export async function platformMessages(display,ctx){
    const entries=await api(platform+"/messages");
    if(!display(heading("Administrative messages","Communicate with placement administration.",
        button("Compose","compose","","primary"))+
        section("Inbox and sent messages",`<div class="recruitment-filters"><label>Search<input type="search" data-mail-search></label>
        <label>Folder<select data-mail-folder><option value="">All messages</option><option value="inbox">Inbox</option>
        <option value="sent">Sent</option></select></label></div><div data-admin-mail></div>`)))return;
    const search=ctx.main.querySelector("[data-mail-search]"),folder=ctx.main.querySelector("[data-mail-folder]");
    const draw=()=>{
        const query=search.value.toLowerCase();
        ctx.main.querySelector("[data-admin-mail]").innerHTML=grid(["Subject","Sender","Recipient","Date","Status","Action"],
          entries.filter(item=>(!folder.value||(folder.value==="sent")===yes(item.outgoing))&&
              [item.subject,item.body,item.sender,item.recipient].some(value=>String(value||"").toLowerCase().includes(query)))
            .map(item=>[esc(item.subject),esc(item.sender),esc(item.recipient),esc(when(item.created_at)),
                item.read_at?badge("READ"):badge("UNREAD"),button("Open","open-mail",item.id)]));
    };
    search.oninput=draw;folder.onchange=draw;draw();
    actions(ctx.main,{compose:()=>compose(ctx), "open-mail":async id=>{
        const item=entries.find(row=>row.id===Number(id));
        if(!yes(item.outgoing)&&!item.read_at){
            await api(platform+"/messages/"+id+"/read","POST");item.read_at="read";draw();
            if(ctx.user.role==="ADMIN")refreshAdminHeader().catch(()=>{});
        }
        const node=modal(item.subject,`<p>From ${esc(item.sender)} · ${esc(when(item.created_at))}</p><p class="preline">${esc(item.body)}</p>
            ${yes(item.attachment)?privateLink(platform+"/messages/"+id+"/attachment","Download attachment"):""}
            ${item.sender_id&&!yes(item.outgoing)?button("Reply","reply"):""}`);
        actions(node,{reply:()=>compose(ctx,item.sender_id)});
    }});
}

export function submitComplaint(display,ctx){
    if(!display(heading("Report a concern","Send a job, company, account or safety concern to the placement administrator.")+
        section("Confidential report",form([
            pick("category","Category",["FAKE_JOB","SUSPICIOUS_RECRUITER","PAYMENT","ANNOUNCEMENT","HARASSMENT","ACCOUNT"]),
            words("subject","Subject"),words("targetReference","Listing ID or account reference",250,false),
            words("description","Describe the concern",3000,true,"textarea"),file("evidence","Optional evidence",".pdf,image/png,image/jpeg")
        ],{category:"FAKE_JOB"},"Submit report"))))return;
    bindForm(ctx.main.querySelector("form"),async(_body,node)=>{
        await api(platform+"/complaints","POST",new FormData(node));node.reset();toast("Your report was sent to the administrator.");
    });
}

async function notifications(display,ctx){
    const list=await api(base+"/notifications");
    if(!display(heading("Notifications","Recent verification, payments, jobs, support, and reports.",
      button("Mark all as read","read-all"))+
      section("Platform activity",grid(["Record","Activity","State","Actions"],list.map((item,index)=>[
          esc(item.title),esc(item.message),item.unread?badge("UNREAD"):badge("READ"),
          link("Open section",item.key.split(":")[0])+(item.unread?button("Mark read","read",index):"")
      ])))))return;
    actions(ctx.main,{"read-all":()=>save(base+"/notifications/read","POST",undefined,"Notifications marked as read.",ctx.render),
        read:index=>save(base+"/notifications/read?key="+encodeURIComponent(list[Number(index)].key),"POST",undefined,"Notification marked as read.",ctx.render)});
}
async function account(display,ctx){
    const state=await api(base+"/preferences");
    const fields=[words("name","Administrator name",100),words("phone","Phone",32,false,"tel"),
        pick("theme","Theme",["DARK","LIGHT"]),pick("notifyEnabled","Unread notification badges",["ENABLED","DISABLED"])];
    if(!display(heading("Account settings","Manage profile, theme, alerts and sign-in credentials.")+
      `<div class="admin-grid">${section("Administrator profile",`<p>${esc(state.email)}</p><div data-preference>${form(fields,
          {...state,notifyEnabled:yes(state.notify_enabled)?"ENABLED":"DISABLED"},"Save settings")}</div>`)}
      ${section("Profile photo",`<div data-admin-photo-form>${form([file("file","PNG or JPEG","image/png,image/jpeg",true)],{},"Upload photo",true)}</div>`)}
      ${section("Sign-in credentials",`<div class="actions">${button("Change email","email")}${button("Change password","password")}</div>`)}</div>`))return;
    bindForm(ctx.main.querySelector("[data-preference] form"),body=>save(base+"/preferences","PUT",
        {...body,notifyEnabled:body.notifyEnabled==="ENABLED"},"Settings saved.",ctx.render));
    bindForm(ctx.main.querySelector("[data-admin-photo-form] form"),(_body,node)=>save(base+"/photo","POST",new FormData(node),"Photo saved.",ctx.render));
    actions(ctx.main,{
        email:()=>{
            const node=dialog("Change admin email",[words("email","New email",254,true,"email"),otpField,
                ["currentPassword","Current password","password",{required:true,max:72}]],{},"Change email",async body=>{
                await api(base+"/email","PUT",body);location.assign("/login.html?account=email");
            });
            installOtp(node.querySelector("form"),base+"/email/otp");
        },
        password:()=>dialog("Change password",[
            ["currentPassword","Current password","password",{required:true,max:72,autocomplete:"current-password"}],
            ["newPassword","New password","password",{required:true,min:10,max:72,autocomplete:"new-password"}]
        ],{},"Change password",async body=>{await api("/api/auth/password","POST",body);location.assign("/login.html?password=updated");})
    });
}

async function platformSettings(display,ctx){
    const value=await api(base+"/platform");
    const fields=[["feeMinor","Demo verification fee (paise)","number",{required:true,max:10000000}],
        words("supportEmail","Platform support email",254,true,"email"),
        ["retentionDays","Retention for closed-case video evidence (days)","number",{required:true,min:1,max:3650}],secret];
    if(!display(heading("Platform settings","Manage demo fee, support contact and sensitive evidence retention.")+
        section("Platform configuration",form(fields,{feeMinor:value.fee_minor,supportEmail:value.support_email,retentionDays:value.retention_days},"Save configuration"))+
        section("Apply evidence retention","<p>Removes expired video files from closed verification cases. This operation is audited.</p>"+
            button("Purge expired video evidence","purge","","danger"))))return;
    bindForm(ctx.main.querySelector("form"),body=>save(base+"/platform","PUT",body,"Platform settings saved.",ctx.render));
    actions(ctx.main,{purge:()=>dialog("Permanently remove expired video evidence?",[reason,secret],{},"Apply retention",async body=>{
        const result=await api(base+"/platform/purge-video","POST",body);closeDialog();toast(result.removed+" video files removed.");
    })});
}
export const adminViews={
    overview,pending,verification:caseReview,analytics,notifications,account,settings:platformSettings,messages:platformMessages,
    ...Object.fromEntries(Object.keys(grids).filter(key=>key!=="verification").map(key=>[key,(show,ctx)=>listPage(key,show,ctx)]))
};
export const administratorLinks={
    overview:"Dashboard overview",pending:"Pending approvals",students:"Student management",recruiters:"Recruiter management",
    verification:"Recruiter verification",jobs:"Job management",announcements:"Public announcements",applications:"Applications",
    interviews:"Interview monitoring",payments:"Payments and transactions",analytics:"Reports and analytics",complaints:"Complaints and reports",
    messages:"Messages",notifications:"Notifications",support:"Support requests",audit:"Audit logs",account:"Account settings",settings:"Platform settings"
};
export const recruiterVerificationView=companyVerification;

let headerInstalled=false;
export async function refreshAdminHeader(){
    if(!headerInstalled)return;
    const [prefs,notices,inbox]=await Promise.all([api(base+"/preferences"),api(base+"/notifications"),api(platform+"/messages")]);
    document.body.dataset.adminTheme=prefs.theme.toLowerCase();
    document.querySelector("#user-name").textContent=prefs.name;
    const avatar=document.querySelector("#avatar");
    if(prefs.photo && !avatar.querySelector("img")){
        const img=document.createElement("img");img.src=base+"/photo";img.alt="";avatar.append(img);
    }
    for(const [selector,count,caption] of [
        ["[data-admin-notice]",notices.filter(item=>item.unread).length,"Notifications"],
        ["[data-admin-inbox]",inbox.filter(item=>!yes(item.outgoing)&&!item.read_at).length,"Messages"]
    ]){
        const element=document.querySelector(selector);
        element.setAttribute("aria-label",caption+(count?", "+count+" unread":""));
        element.querySelector("small").textContent=yes(prefs.notify_enabled)&&count?count:"";
    }
}
export async function adminHeader(ctx){
    document.body.classList.add("admin-workspace");
    const node=document.createElement("div");
    node.className="admin-toolbar";
    node.innerHTML=`<form data-admin-search role="search"><input type="search" name="q" maxlength="150"
        aria-label="Search administration records" placeholder="Search people, jobs, payments…"></form>
        <a class="admin-control" href="#notifications" data-admin-notice aria-label="Notifications"><span class="bell-shape" aria-hidden="true"></span><small></small></a>
        <a class="admin-control" href="#messages" data-admin-inbox aria-label="Messages">✉<small></small></a>
        ${button("Refresh","refresh")}${button("Theme","theme")}
        <details class="recruitment-menu"><summary>Profile</summary><div><a href="#account">Account settings</a>
        ${button("Sign out","logout")}</div></details>`;
    document.querySelector(".identity").before(node);
    actions(node,{
        refresh:()=>ctx.render(),
        theme:async()=>{
            const state=await api(base+"/preferences");
            const next=state.theme==="DARK"?"LIGHT":"DARK";
            await api(base+"/preferences","PUT",{name:state.name,phone:state.phone,theme:next,notifyEnabled:yes(state.notify_enabled)});
            await refreshAdminHeader();
        },
        logout:()=>document.querySelector("#logout").click()
    });
    node.querySelector("form").onsubmit=async event=>{
        event.preventDefault();
        const term=new FormData(event.target).get("q").trim();if(!term)return;
        try{
            const found=await api(base+"/search?q="+encodeURIComponent(term));
            const box=modal("Search results",Object.entries(found).map(([key,rows])=>`<h3>${esc(tableTitles[key])}</h3>
                ${rows.map(row=>`<p>${link(esc(row.name||row.title||row.company_name||row.student||row.reference||("#"+row.id)),
                    key==="verification"?"verification/"+row.id:key+"?q="+encodeURIComponent(term))}</p>`).join("")||empty("No results.")}`).join(""));
            box.querySelectorAll("a").forEach(a=>a.onclick=closeDialog);
        }catch(error){toast(error.message,true);}
    };
    headerInstalled=true;
    await refreshAdminHeader();
    setInterval(()=>{if(document.visibilityState==="visible")refreshAdminHeader().catch(()=>{});},45000);
}
