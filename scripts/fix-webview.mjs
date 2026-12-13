// Converte o bundle inline de "module" para script clássico e move
// os scripts para o fim do <body>, para funcionar em WebView Android
// via file:// (sem CORS de módulos) e garantir que o DOM já exista.
import { readFileSync, writeFileSync } from "fs";

const file = "dist/index.html";
let html = readFileSync(file, "utf8");

// 1. Remove type="module" e crossorigin de qualquer tag <script>
html = html.replace(/<script([^>]*)>/g, (m, attrs) => {
  const cleaned = attrs
    .replace(/\s+type\s*=\s*"module"/gi, "")
    .replace(/\s+type\s*=\s*'module'/gi, "")
    .replace(/\s+crossorigin(\s*=\s*("[^"]*"|'[^']*'|[^\s>]+))?/gi, "");
  return `<script${cleaned}>`;
});

// 2. Extrai todos os <script>...</script> do <head> e guarda o conteúdo
const scripts = [];
html = html.replace(/<script[^>]*>[\s\S]*?<\/script>/gi, (m) => {
  // ignora scripts com src externo
  if (/<script[^>]*\ssrc=/.test(m)) return m;
  scripts.push(m);
  return "";
});

// 3. Reinsere os scripts logo antes de </body>
if (scripts.length) {
  const idx = html.lastIndexOf("</body>");
  if (idx === -1) throw new Error("</body> não encontrado");
  html = html.slice(0, idx) + scripts.join("\n") + "\n" + html.slice(idx);
}

writeFileSync(file, html);
console.log(
  `Scripts convertidos e movidos para o fim do body (${scripts.length} script(s) inline)`,
);
