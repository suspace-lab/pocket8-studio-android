import fs from "node:fs";
import path from "node:path";

const SCREENS = ["projects", "code", "sprite", "map", "sfx", "music", "player"];

function parseArgs(values) {
  const result = {};
  for (let index = 0; index < values.length; index += 2) {
    const key = values[index];
    if (!key?.startsWith("--") || values[index + 1] == null) {
      throw new Error(`Invalid argument near ${key ?? "end of command"}`);
    }
    result[key.slice(2)] = path.resolve(values[index + 1]);
  }
  if (!result.current || !result.output || !result.contracts) {
    throw new Error("Required: --current <dir> --output <dir> --contracts <dir> [--baseline <dir>]");
  }
  return result;
}

function readPngSize(filename) {
  if (!fs.existsSync(filename)) return null;
  const header = fs.readFileSync(filename).subarray(0, 24);
  if (header.length < 24 || header.toString("ascii", 1, 4) !== "PNG") return null;
  return { width: header.readUInt32BE(16), height: header.readUInt32BE(20) };
}

function readLayout(filename) {
  if (!fs.existsSync(filename)) return [];
  try {
    const parsed = JSON.parse(fs.readFileSync(filename, "utf8"));
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function readContract(filename) {
  const text = fs.readFileSync(filename, "utf8");
  const marker = text.match(/^\s*ready_marker:\s*(.+?)\s*$/m)?.[1]?.replace(/^['"]|['"]$/g, "") ?? "";
  const title = text.match(/^\s*title:\s*(.+?)\s*$/m)?.[1]?.replace(/^['"]|['"]$/g, "") ?? "";
  const acceptance = [...text.matchAll(/\bid:\s*([^,}\s]+)/g)].map(match => match[1]);
  return { marker, title, acceptance };
}

function hasMarker(layout, marker) {
  if (!marker) return false;
  return layout.some(item => item.text === marker || item["content-desc"] === marker);
}

function relativeUrl(from, filename) {
  return path.relative(from, filename).split(path.sep).join("/");
}

function escapeHtml(value) {
  return String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

const args = parseArgs(process.argv.slice(2));
fs.mkdirSync(args.output, { recursive: true });

const report = SCREENS.map(screen => {
  const currentFile = path.join(args.current, `${screen}.png`);
  const baselineFile = args.baseline ? path.join(args.baseline, `${screen}.png`) : null;
  const layout = readLayout(path.join(args.current, `${screen}-layout.json`));
  const contract = readContract(path.join(args.contracts, `${screen}.yaml`));
  const currentSize = readPngSize(currentFile);
  const baselineSize = baselineFile ? readPngSize(baselineFile) : null;
  const checks = [
    { id: `${screen}.screenshot`, pass: currentSize != null, detail: currentSize ? `${currentSize.width}×${currentSize.height}` : "missing" },
    { id: `${screen}.ready_marker`, pass: hasMarker(layout, contract.marker), detail: contract.marker },
    { id: `${screen}.baseline_dimensions`, pass: baselineSize == null || currentSize?.width === baselineSize.width && currentSize?.height === baselineSize.height,
      detail: baselineSize ? `${baselineSize.width}×${baselineSize.height}` : "no baseline yet" }
  ];
  return {
    screen,
    title: contract.title,
    current: currentSize ? relativeUrl(args.output, currentFile) : null,
    baseline: baselineSize ? relativeUrl(args.output, baselineFile) : null,
    currentSize,
    baselineSize,
    layout,
    acceptance: contract.acceptance,
    checks,
    pass: checks.every(check => check.pass)
  };
});

fs.writeFileSync(path.join(args.output, "report.json"), JSON.stringify({ generatedAt: new Date().toISOString(), screens: report }, null, 2));

const sections = report.map(item => {
  const checks = item.checks.map(check => `<li class="${check.pass ? "pass" : "fail"}"><strong>${escapeHtml(check.id)}</strong><span>${escapeHtml(check.detail)}</span></li>`).join("");
  const elements = item.layout.slice(0, 80).map(element => `<tr><td>${escapeHtml(element.text || element["content-desc"] || "—")}</td><td>${escapeHtml(element.center || "—")}</td><td>${escapeHtml((element.interactions || []).join(", ") || "—")}</td></tr>`).join("");
  const visual = item.current ? item.baseline
    ? `<div class="compare" data-compare><img src="${escapeHtml(item.baseline)}" alt="${escapeHtml(item.screen)} baseline"><div class="current-layer" data-current><img src="${escapeHtml(item.current)}" alt="${escapeHtml(item.screen)} current"></div></div><input class="slider" type="range" min="0" max="100" value="50" aria-label="Current image reveal">`
    : `<div class="single"><img src="${escapeHtml(item.current)}" alt="${escapeHtml(item.screen)} current"></div><p class="notice">No approved baseline yet. Review this capture, then run capture-current.sh with --approve.</p>`
    : `<p class="notice fail">Current screenshot is missing.</p>`;
  return `<section id="${escapeHtml(item.screen)}"><header><div><p class="eyebrow">${escapeHtml(item.screen)}</p><h2>${escapeHtml(item.title)}</h2></div><span class="status ${item.pass ? "pass" : "fail"}">${item.pass ? "CAPTURE OK" : "CHECK FAILED"}</span></header><div class="grid"><div>${visual}</div><aside><h3>Automated checks</h3><ul class="checks">${checks}</ul><h3>Contract acceptance IDs</h3><p class="ids">${item.acceptance.map(escapeHtml).join(" · ")}</p></aside></div><details><summary>Accessibility inventory (${item.layout.length})</summary><table><thead><tr><th>Element</th><th>Center px</th><th>Interactions</th></tr></thead><tbody>${elements}</tbody></table></details></section>`;
}).join("");

const overallPass = report.every(item => item.pass);
const html = `<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Pixtridge UI Review</title>
<style>
:root{color-scheme:dark;--bg:#080a0f;--surface:#10141c;--raised:#151a24;--border:#343d4c;--text:#f1f3f5;--muted:#a7afbd;--accent:#596aa5;--ok:#65d58a;--bad:#ed6170}*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--text);font:14px/1.5 system-ui,sans-serif}nav{position:sticky;top:0;z-index:3;display:flex;gap:8px;padding:12px 20px;background:#080a0fef;border-bottom:1px solid var(--border);backdrop-filter:blur(12px)}nav a{color:var(--muted);text-decoration:none;padding:7px 10px;border-radius:8px}nav a:hover{background:var(--surface);color:var(--text)}main{max-width:1240px;margin:auto;padding:32px 20px 80px}.hero{display:flex;justify-content:space-between;gap:24px;align-items:end;margin-bottom:32px}.hero h1{font-size:30px;margin:0}.hero p{color:var(--muted);margin:6px 0 0}.overall{padding:9px 12px;border-radius:10px;background:var(--surface)}section{margin:24px 0;padding:20px;background:var(--surface);border:1px solid #242b36;border-radius:18px}section header{display:flex;justify-content:space-between;align-items:center;margin-bottom:16px}h2,h3{margin:0}h3{font-size:13px;margin:0 0 10px;color:var(--muted);text-transform:uppercase;letter-spacing:.08em}.eyebrow{margin:0;color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.12em}.status{font-size:11px;font-weight:700;padding:6px 9px;border-radius:999px}.pass{color:var(--ok)}.fail{color:var(--bad)}.status.pass{background:#153523}.status.fail{background:#421921}.grid{display:grid;grid-template-columns:minmax(280px,560px) minmax(240px,1fr);gap:24px;align-items:start}.single,.compare{width:min(100%,540px);aspect-ratio:1080/2424;background:#050609;border:1px solid var(--border);overflow:hidden;position:relative}.single img,.compare img{display:block;width:100%;height:100%;object-fit:contain}.current-layer{position:absolute;inset:0;overflow:hidden;clip-path:inset(0 50% 0 0)}.slider{width:min(100%,540px);accent-color:var(--accent)}.notice{color:var(--muted)}.checks{list-style:none;padding:0;margin:0 0 24px}.checks li{display:flex;justify-content:space-between;gap:12px;padding:8px 0;border-bottom:1px solid #242b36}.checks span,.ids{color:var(--muted)}details{margin-top:18px}summary{cursor:pointer;color:var(--muted)}table{width:100%;border-collapse:collapse;margin-top:12px}th,td{text-align:left;padding:8px;border-bottom:1px solid #242b36}th{color:var(--muted);font-size:11px;text-transform:uppercase}@media(max-width:800px){.grid{grid-template-columns:1fr}.hero{align-items:start;flex-direction:column}}
</style></head><body><nav>${SCREENS.map(screen => `<a href="#${screen}">${screen}</a>`).join("")}</nav><main><div class="hero"><div><h1>Pixtridge UI Review</h1><p>Contracts → implementation → emulator capture → approval.</p></div><strong class="overall ${overallPass ? "pass" : "fail"}">${overallPass ? "ALL CAPTURES READY" : "REVIEW REQUIRED"}</strong></div>${sections}</main><script>document.querySelectorAll('section').forEach(section=>{const slider=section.querySelector('.slider');const current=section.querySelector('[data-current]');if(slider&&current)slider.addEventListener('input',()=>current.style.clipPath='inset(0 '+(100-slider.value)+'% 0 0)')});</script></body></html>`;

fs.writeFileSync(path.join(args.output, "index.html"), html);
console.log(`Wrote ${path.join(args.output, "index.html")}`);
