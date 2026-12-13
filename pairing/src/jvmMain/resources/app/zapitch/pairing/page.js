import { seal } from "./seal.js";

// Must match SealedSubmission.kt.
const CONTEXT = "zapitch-pairing-1";

const byId = (id) => document.getElementById(id);

function showMethods(methods) {
  methods.forEach((method, index) => {
    const label = document.createElement("label");
    const input = document.createElement("input");
    input.type = "radio";
    input.name = "method";
    input.value = method.id;
    input.checked = index === 0;
    input.addEventListener("change", () => showFields(method));
    label.append(input, method.label);
    byId("methods").append(label);
  });
  showFields(methods[0]);
}

function showFields(method) {
  byId("fields").replaceChildren(
    ...method.fields.map((field) => {
      const label = document.createElement("label");
      const input = document.createElement("input");
      // "url" inputs reject addresses without a scheme, which the TV accepts.
      input.type = field.type === "password" ? "password" : "text";
      input.inputMode = field.type === "url" ? "url" : "text";
      input.name = field.id;
      input.required = true;
      input.autocapitalize = "none";
      input.spellcheck = false;
      input.setAttribute("autocorrect", "off");
      label.append(field.label, input);
      return label;
    }),
  );
}

async function start() {
  const form = await (await fetch("form.json")).json();
  byId("title").textContent = form.title;
  byId("send").textContent = form.send;
  showMethods(form.methods);
  byId("form").hidden = false;
  byId("status").textContent = "";

  byId("form").addEventListener("submit", async (event) => {
    event.preventDefault();
    const entries = new FormData(byId("form"));
    const method = entries.get("method");
    entries.delete("method");
    byId("send").disabled = true;
    byId("status").textContent = "";
    let sent = false;
    try {
      const body = seal(CONTEXT, new TextEncoder().encode(JSON.stringify({ method, values: Object.fromEntries(entries) })));
      sent = (await fetch("submit", { method: "POST", body })).ok;
    } catch {
      // Reported below. Nothing typed is ever shown or logged.
    }
    byId("status").textContent = sent ? form.sent : form.failed;
    byId("form").hidden = sent;
    byId("send").disabled = false;
  });
}

start();
