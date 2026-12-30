# Resource Directory (ES5 + TypeScript + Babel + Webpack)

Lightweight, dependency-minimal resource directory page compiled directly from TypeScript to an ES5 UMD bundle (`dist/resource-directory.min.js`) via Babel and Webpack.

## How the Toolchain Works

- **`tsconfig.json` (`tsc --noEmit` & VS Code):** Handles type-checking and editor IntelliSense against TypeScript 7 (`ES2025` target, `isolatedModules: true`). It does not emit intermediate `.js` files.
- **`webpack.config.js` (`babel-loader`):** Loads `./src/resource-directory.ts` directly, strips TypeScript annotations with `@babel/preset-typescript`, and transpiles everything down to ES5 with `@babel/preset-env` (`forceAllTransforms: true`, `ie: "9"`, `ios: "6"`).
- **Mustache.js:** Renders card HTML templates without modern template literal syntax or `unsafe-eval` compilation.

## Quick Start

1. Install dependencies:

   ```bash
   npm install
   ```

2. Type-check and build the minified ES5 bundle:

   ```bash
   npm run build
   ```

   - `npm run typecheck` runs `tsc --noEmit` to verify types.
   - `npm run bundle` runs `webpack --config webpack.config.js` and outputs `dist/resource-directory.min.js`.

3. The test data, without html-service: build with the stub tier, then serve the directory over HTTP:

   ```bash
   npm run build:dev
   python3 -m http.server 8080
   ```

   Then open `http://127.0.0.1:8080/dist/index.html`. `npm run build` again before packing (jserv-album's tasks.py does).

## The update list

The page asks html-service's port `updates.less` (doctree.jserv's `io.oz.sdoc.htmlsrv.UpdatesTier`, a ServPort6, no
session) with `@anclient/semantier`, as every jserv client does (`src/updates-tier.ts`: `UpdatesReq`, `UpdatesResp`,
`UpdatesTier`, on an `Inseclient` at the page's origin). The answer is an `io.oz.sdoc.htmlsrv.UpdateList`:

```json
{"type": "io.oz.sdoc.htmlsrv.UpdateList",
 "since":   "2026-11-30",
 "months":  ["2026-11:3", "2026-10:7"],
 "updates": [{"type": "io.oz.sdoc.htmlsrv.UpdateItem", "id": "...", "category": "doc | story",
              "title": "...", "summary": "...", "creator": "...", "url": "/pub/er3cou/",
              "image": "...", "tags": [], "updatedAt": "2026-12-28 17:32:00"}],
 "total":   42,
 "writtenAt": "2026-12-30 12:55:00"}
```

- `UpdatesReq.A.list`, no month: the first page, the pages updated in the last 30 days (since `since`), and `months`,
  the older months with updates, `yyyy-MM:count`. html-service answers it with `index.json` of this folder,
  which it writes (ResPathsTier) as pages are published.
- `UpdatesReq.A.list`, a month (a click on a month): the month's list, asked of the synode; its pages not shown yet are added.

Released, this is `web-dist/update/` of the synode's package (jserv-album's tasks.py packs `dist/*`). `dist/index.json`
is the empty list packed, `{"type": "io.oz.sdoc.htmlsrv.UpdateList", "updates": []}`, until html-service writes it.
The test data are `test/index.json` and `test/months/2026-10.json`, served by `test/stub-tier.ts` in a dev build.

## ES5 & Legacy Browser Notes

- `@anclient/semantier` is published as TypeScript sources and compiled to ES5 with the page (webpack.config.js). The
  runtime APIs it uses are added by the build, for the same targets: `Promise`, `Object.assign`, `Object.entries` ...
  of core-js, by babel-plugin-polyfill-corejs3 (`@babel/preset-env` only rewrites syntax); `fetch` and
  `AbortController`, which core-js hasn't, by semantier's `legacy.ts` (`import "@anclient/semantier/legacy"`,
  first in `src/resource-directory.ts`, semantier 1.1.5+), with XMLHttpRequest, only if the browser lacks them.
  The same as semantier's example, `test/legacy` of @anclient/semantier.

- Keep templates in normal single/double-quoted string arrays (`[...].join("\n")`) rather than ES2015 template literals so older WebKit engines never encounter uncompiled backticks.
- Do not rely on ES6+ built-in globals (`Promise`, `Map`, `Set`, `Array.prototype.includes`, `Object.assign`) unless you explicitly include a polyfill, as `@babel/preset-env` without `useBuiltIns` transforms syntax rather than global runtime APIs.

## Why ES5 Is Needed

- **Legacy browser & device compatibility:**

  Targeting older clients such as iOS 6+ and legacy desktop browsers requires ES5 syntax so older WebKit/JavaScript engines can parse and execute the bundle without syntax errors.

   ```
   AI: Babel Alone Won't Make Modern React + MUI Work on ES5
   ```

- **Safe UMD/script-tag consumption:**

  Emitting an ES5 bundle with `target: ["web", "es5"]` and `library.type: "umd"` lets the page load `dist/...min.js` directly via a standard `<script>` tag without assuming modern ES modules or newer runtime syntax.

- **Separation of type-checking and transpilation:**

  TypeScript 7 (`tsc`) does not support `--target es5`, so keeping `tsconfig.json` on `ES2025` for type-checking while `@babel/preset-env` handles ES5 downleveling lets you use modern TypeScript tooling and editor support while still producing ES5 output.

