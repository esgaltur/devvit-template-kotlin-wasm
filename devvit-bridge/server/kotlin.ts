/**
 * devvit-bridge: Kotlin code on the Devvit server, such as the game's own rules, so they exist once.
 *
 * Kotlin compiles a `wasmJs` module with `binaries.executable()` and `nodejs()` to `<name>.wasm` and
 * `<name>.import-object.mjs` (task `compileProductionExecutableKotlinWasmJsOptimize`). Kotlin's own
 * start file reads the `.wasm` from disk, which a one-file server bundle cannot; so esbuild embeds the
 * bytes (`loader: { '.wasm': 'binary' }`) and this starts them. See README.md.
 */

/** What this uses of WebAssembly, which TypeScript describes for web pages only. */
declare const WebAssembly: {
  Module: new (bytes: Uint8Array, options: object) => object;
  Instance: new (module: object, importObject: object) => { exports: unknown };
};

/** Starts the module and returns what it exports (`@JsExport` functions). Takes about 50 ms, so do it on first use. */
export function instantiateKotlinWasm<Exports>(bytes: Uint8Array, importObject: object): Exports {
  // The same options as Kotlin's own start file: strings use the JS string builtins of WebAssembly.
  const module = new WebAssembly.Module(bytes, { builtins: ['js-string'], importedStringConstants: "'" });
  return new WebAssembly.Instance(module, importObject).exports as Exports;
}
