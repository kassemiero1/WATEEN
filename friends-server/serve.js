// The worker on this computer at http://127.0.0.1:8791, forgotten when it stops. For tests.
import { fileURLToPath } from "node:url";
import { Miniflare } from "miniflare";
const mf = new Miniflare({ modules: true, scriptPath: fileURLToPath(new URL("worker.js", import.meta.url)), compatibilityDate: "2025-10-01", d1Databases: ["DB"], host: "127.0.0.1", port: 8791 });
await mf.ready;
