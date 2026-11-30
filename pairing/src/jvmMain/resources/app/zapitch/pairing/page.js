import { gcm } from "./noble/aes.js";

// Both must match SealedSubmission.kt.
const CONTEXT = new TextEncoder().encode("zapitch-pairing-1");
const NONCE_BYTES = 12;

const byId = (id) => document.getElementById(id);

// The key is in the fragment, which browsers never send to a server.
function readKey() {
  const text = location.hash.slice(1).replace(/-/g, "+").replace(/_/g, "/");
  return Uint8Array.from(atob(text), (c) => c.charCodeAt(0));
}

function seal(key, value) {
  const nonce = crypto.getRandomValues(new Uint8Array(NONCE_BYTES));
  const sealed = gcm(key, nonce, CONTEXT).encrypt(new TextEncoder().encode(JSON.stringify(value)));
  const message = new Uint8Array(nonce.length + sealed.length);
  message.set(nonce);
  message.set(sealed, nonce.length);
  return message;
}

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
      const body = seal(readKey(), { method, values: Object.fromEntries(entries) });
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
