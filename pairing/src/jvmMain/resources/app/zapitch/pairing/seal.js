import { gcm } from "./noble/aes.js";

const NONCE_BYTES = 12;

// The key is in the fragment, which browsers never send to a server.
function readKey() {
  const text = location.hash.slice(1).replace(/-/g, "+").replace(/_/g, "/");
  return Uint8Array.from(atob(text), (c) => c.charCodeAt(0));
}

// Must match SealedMessage.kt.
export function seal(context, message) {
  const nonce = crypto.getRandomValues(new Uint8Array(NONCE_BYTES));
  const sealed = gcm(readKey(), nonce, new TextEncoder().encode(context)).encrypt(message);
  const body = new Uint8Array(nonce.length + sealed.length);
  body.set(nonce);
  body.set(sealed, nonce.length);
  return body;
}
