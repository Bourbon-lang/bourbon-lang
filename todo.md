# Bourbon Compiler TODO

## M0 — Scanner, Diagnostics & CLI

### Priority A
- [ ] Refactor `Diagnostic` to `Finding` across compiler, finding effect, and test engine parsers *(2026-09-18)* `#compiler` `#m0`
- [ ] Implement character literal scanning in `Scanner` and enable `04_character_literals.bourbon.txt` *(2026-09-18)* `#scanner` `#m0`
- [ ] Implement single-line, multiline, and raw string literal scanning with escape sequences *(2026-09-18)* `#scanner` `#m0`
- [ ] Implement string interpolation token scanning *(2026-09-18)* `#scanner` `#m0`
- [ ] Add `NOTHING` to `TokenType` and scan boolean (`true`, `false`), `null`, and `nothing` literals with identifier fallback *(2026-09-18)* `#scanner` `#m0`

### Priority B
- [ ] Wire `Scanner` into CLI REPL and verify multiline entry handling *(2026-09-18)* `#cli` `#m0`
- [ ] Run full scanner test suite under `bazel test` and tag M0 *(2026-09-18)* `#m0` `#qa`

## Effects & Runtime Architecture (Priority C)

- [ ] Move `org.bourbon.compiler.effects` into a separate `bourbon.runtime.effects` module *(2026-09-18)* `#runtime` `#effects` `#architecture`
- [ ] Infer effect handler interface from handler instance in `Effects.handle().with(handler)` to eliminate class-instance pairs *(2026-09-18)* `#effects` `#architecture`
- [ ] Implement lazy-loaded default effect resolution using `ServiceLoader.Provider` and on-demand caching in `EffectContext` *(2026-09-18)* `#effects` `#jpms` `#architecture`
- [ ] Extract core platform effect interfaces (`PrintWriter`, `Terminal`, `Clock`, `Environment`) into `bourbon.runtime.platform` *(2026-09-18)* `#runtime` `#effects` `#architecture`
- [ ] Provide default JVM implementations for platform effects via `module-info` `provides` directives *(2026-09-18)* `#runtime` `#effects` `#architecture`
- [ ] Add strict mode to `Effects.handle` to reject `ServiceLoader` fallback in hermetic test runs *(2026-09-18)* `#effects` `#testing`
- [ ] Document platform effect taxonomy and JVM service provider integration in `docs/` *(2026-09-18)* `#docs` `#effects`

## M1 — Expressions & Evaluator (Priority D)

- [ ] Define AST nodes for arithmetic expressions and literal values *(2026-09-18)* `#ast` `#m1`
- [ ] Implement recursive descent expression parser for arithmetic operators (`+`, `-`, `*`, `/`, `%`, `^`) *(2026-09-18)* `#parser` `#m1`
- [ ] Implement tree-walk evaluator with constant folding for pure expressions *(2026-09-18)* `#eval` `#m1`

## Future Milestones

- [ ] **Milestone M2**: Implement statements, variable bindings (`value`, `variable`), control flow (`if`/`else`, loops), and pure functions *(2026-09-18)* `#m2`
- [ ] **Milestone M3**: Implement set-theoretic types (union/intersection), subtyping (`satisfies`), and flow-sensitive type narrowing (`is`, `exists`) *(2026-09-18)* `#m3`
- [ ] **Milestone M4**: Implement first-class algebraic effect declarations (`performs`), handlers (`handle`/`with`), and delimited continuations *(2026-09-18)* `#m4` `#runtime`

## Future Refactorings

- [ ] Emit a contiguous lossless token stream from `Scanner` (including whitespace, comments, and `ERROR` tokens) while keeping `Finding.Handler` effects, and simplify `.bourbon.txt` scanner test expectations to rely on token order without `---` line markers or `@ <column>` annotations `#scanner` `#testengine` `#architecture`

## Completed

- [x] Implement `testDescriptorById` and `createDescriptorForResource` in `ScannerTestDiscovery` *(done 2026-10-19, added 2026-09-18)* `#testengine` `#m0`
- [x] Add classpath resource scanning to `ScannerTestDiscovery` when no selectors are specified *(done 2026-10-19, added 2026-09-18)* `#testengine` `#m0`
- [x] Implement token assertion evaluation and failure reporting in `BourbonEngineExecutionContext` *(done 2026-10-19, added 2026-09-18)* `#testengine` `#m0`
- [x] Register `BourbonTestEngine` in `META-INF/services/org.junit.platform.engine.TestEngine` *(done 2026-10-19, added 2026-09-18)* `#testengine` `#m0`
- [x] Wire `compiler/test-engine` and `compiler/tests` test targets into Bazel *(done 2026-10-19, added 2026-09-18)* `#bazel` `#m0`
- [x] Run existing test cases (`00_empty_source` through `03_numeric_literals`, `10_errors`) via `BourbonTestEngine` *(done 2026-10-19, added 2026-09-18)* `#testengine` `#m0`
