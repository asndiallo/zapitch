import { seal } from "./seal.js";

// Both must match LanRestoreHost.kt.
const CONTEXT = "zapitch-restore-1";
const REASONS = { 415: "wrongFile", 422: "wrongCode" };

const byId = (id) => document.getElementById(id);

// The length of the code in one byte, the code, then the file.
function message(code, file) {
  const typed = new TextEncoder().encode(code).slice(0, 100);
  const all = new Uint8Array(1 + typed.length + file.length);
  all[0] = typed.length;
  all.set(typed, 1);
  all.set(file, 1 + typed.length);
  return all;
}

async function start() {
  const form = await (await fetch("form.json")).json();
  byId("title").textContent = form.title;
  byId("file-label").textContent = form.file;
  byId("code-label").textContent = form.code;
  byId("send").textContent = form.send;
  byId("form").hidden = false;
  byId("status").textContent = "";

  byId("form").addEventListener("submit", async (event) => {
    event.preventDefault();
    byId("send").disabled = true;
    byId("status").textContent = "";
    let said = "failed";
    try {
      const file = new Uint8Array(await byId("file").files[0].arrayBuffer());
      const answer = await fetch("submit", { method: "POST", body: seal(CONTEXT, message(byId("code").value, file)) });
      said = answer.ok ? "sent" : (REASONS[answer.status] ?? "failed");
    } catch {
      // Reported below. Nothing of the backup is ever shown or logged.
    }
    byId("status").textContent = form[said];
    byId("form").hidden = said === "sent";
    byId("send").disabled = false;
  });
}

start();
