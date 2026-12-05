#!/usr/bin/env node
// Adds the Cryndal Software MPL-2.0 header to any source file that is missing it.
// Run by .github/workflows/headers.yml on every push, and safe to run by hand.
// Exits 0 always; prints what it changed so the workflow can decide to commit.

import { readdirSync, readFileSync, writeFileSync, statSync } from "node:fs";
import { join, relative } from "node:path";

const ROOT = process.cwd();
const EXTS = new Set([".kt", ".java", ".kts", ".xml", ".pro"]);
const SKIP_DIRS = new Set([".git", "build", ".gradle", ".kotlin", "node_modules"]);

const C_HEADER = `/*
 * Copyright (c) 2026 Cryndal Software
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
`;

const XML_HEADER = `<!--
  Copyright (c) 2026 Cryndal Software

  This Source Code Form is subject to the terms of the Mozilla Public
  License, v. 2.0. If a copy of the MPL was not distributed with this
  file, You can obtain one at https://mozilla.org/MPL/2.0/.
-->
`;

const PRO_HEADER = `# /*
#  * Copyright (c) 2026 Cryndal Software
#  *
#  * This Source Code Form is subject to the terms of the Mozilla Public
#  * License, v. 2.0. If a copy of the MPL was not distributed with this
#  * file, You can obtain one at https://mozilla.org/MPL/2.0/.
#  */
`;

const MARKER = "Copyright (c) 2026 Cryndal Software";

function walk(dir, out) {
  for (const name of readdirSync(dir)) {
    if (SKIP_DIRS.has(name)) continue;
    const full = join(dir, name);
    const st = statSync(full);
    if (st.isDirectory()) walk(full, out);
    else if (EXTS.has(extname(name))) out.push(full);
  }
}

function extname(name) {
  const i = name.lastIndexOf(".");
  return i === -1 ? "" : name.slice(i);
}

function hasHeader(text) {
  return text.includes(MARKER);
}

function addHeader(text, ext) {
  if (ext === ".xml") {
    // Place the XML comment right after the <?xml ...?> prolog if present.
    const m = text.match(/^(<\?xml[^>]*\?>)/);
    if (m) {
      return m[1] + "\n" + XML_HEADER + text.slice(m[1].length).replace(/^\n/, "");
    }
    return XML_HEADER + text;
  }
  if (ext === ".pro") {
    return PRO_HEADER + text;
  }
  return C_HEADER + text;
}

const files = [];
walk(ROOT, files);

let changed = 0;
for (const file of files) {
  const ext = extname(file);
  let text = readFileSync(file, "utf8");
  if (hasHeader(text)) continue;
  text = addHeader(text, ext);
  writeFileSync(file, text);
  changed++;
  console.log("header added:", relative(ROOT, file));
}

console.log(changed === 0 ? "no files needed a header" : `${changed} file(s) updated`);