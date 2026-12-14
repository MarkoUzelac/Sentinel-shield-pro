import { readFile } from "node:fs/promises";

const accountId = process.env.CLOUDFLARE_ACCOUNT_ID;
const apiToken = process.env.CLOUDFLARE_API_TOKEN;
const openCellIdKey = process.env.OPENCELLID_API_KEY;
const firebaseConfigRaw = process.env.FIREBASE_CONFIG_JSON;

if (!accountId || !apiToken || !openCellIdKey || !firebaseConfigRaw) {
  throw new Error("Missing required deployment configuration: CLOUDFLARE_ACCOUNT_ID, CLOUDFLARE_API_TOKEN, OPENCELLID_API_KEY or FIREBASE_CONFIG_JSON.");
}

const firebaseConfig = JSON.parse(firebaseConfigRaw);
const packageName = "com.uzylabs.sentinelshield.prosec";
const projectNumber = String(firebaseConfig.project_info && firebaseConfig.project_info.project_number || "");
const client = Array.isArray(firebaseConfig.client)
  ? firebaseConfig.client.find(function (item) {
      return item.client_info &&
        item.client_info.android_client_info &&
        item.client_info.android_client_info.package_name === packageName;
    })
  : null;
const appId = client && client.client_info && client.client_info.mobilesdk_app_id;

if (!projectNumber || !/^\d+$/.test(projectNumber) || !appId) {
  throw new Error("Firebase config does not contain a matching project number and Android app ID for Sentinel Shield PRO.");
}

const scriptName = "sentinel-opencellid-api";
const apiBase = "https://api.cloudflare.com/client/v4";
const headers = { "Authorization": "Bearer " + apiToken };

async function checkResponse(response, operation) {
  let payload;
  try {
    payload = await response.json();
  } catch {
    throw new Error(operation + " returned a non-JSON response (HTTP " + response.status + ").");
  }
  if (!response.ok || !payload.success) {
    const details = Array.isArray(payload.errors)
      ? payload.errors.map(function (item) { return item.message; }).join("; ")
      : "Unknown Cloudflare API error";
    throw new Error(operation + " failed (HTTP " + response.status + "): " + details);
  }
  return payload;
}

const workerSource = await readFile(new URL("../workers/opencellid/worker.js", import.meta.url), "utf8");
const metadata = {
  main_module: "worker.js",
  compatibility_date: "2026-12-12",
  bindings: [
    { type: "plain_text", name: "FIREBASE_PROJECT_NUMBER", text: projectNumber },
    { type: "plain_text", name: "FIREBASE_APP_ID", text: appId }
  ],
  observability: {
    enabled: true,
    logs: { enabled: true, invocation_logs: true, head_sampling_rate: 1 },
    traces: { enabled: true, head_sampling_rate: 0.1 }
  }
};

const form = new FormData();
form.set("metadata", new Blob([JSON.stringify(metadata)], { type: "application/json" }));
form.set("worker.js", new Blob([workerSource], { type: "application/javascript+module" }), "worker.js");

const scriptPath = "/accounts/" + accountId + "/workers/scripts/" + scriptName;
await checkResponse(
  await fetch(apiBase + scriptPath, { method: "PUT", headers: headers, body: form }),
  "Upload OpenCellID Worker"
);

await checkResponse(
  await fetch(apiBase + scriptPath + "/secrets", {
    method: "PUT",
    headers: { ...headers, "Content-Type": "application/json" },
    body: JSON.stringify({
      name: "OPENCELLID_API_KEY",
      type: "secret_text",
      text: openCellIdKey
    })
  }),
  "Bind OpenCellID API secret"
);

await checkResponse(
  await fetch(apiBase + scriptPath + "/subdomain", {
    method: "POST",
    headers: { ...headers, "Content-Type": "application/json" },
    body: JSON.stringify({ enabled: true, previews_enabled: false })
  }),
  "Enable Worker workers.dev endpoint"
);

console.log("OpenCellID Worker deployed. Firebase App Check validation is enabled; API key remains in the Worker secret store.");
console.log("Endpoint: https://sentinel-opencellid-api.nexora-global.workers.dev/v1/cell/lookup");
