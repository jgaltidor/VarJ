# Phase 1 spike: weaving VarJ into ExtendJ `java11`

Date: 2026-11-30. Branch: `extendj-port`. Recommendation: **go** (see the end).

> **Update (Phase 2):** `spike/` has been deleted. Its patches were applied to `src/main/jastadd/` in commit `5faedd9`, and the root build reproduces the results below: from the repo root, `./gradlew generateAst` passes and `./gradlew compileJava` reports the same 72 errors. Paths under `spike/` below are historical.

## Setup

- ExtendJ: git submodule `extendj/`, pinned at `18cb131` (2026-11-13, master).
- Build: `spike/extendj-weave/` (throwaway; Phase 2 replaces it). It uses Gradle 8.14.5 (ExtendJ's wrapper), the `org.jastadd` plugin 1.15.0, `jastadd:2.3.5`, and a JDK 8 toolchain, the same as ExtendJ. Its single JastAdd module `varj` imports `java11 frontend`.
- Gradle must run on JDK ≤ 24, because Gradle 8.14 can't run on 25+. JDK 21 runs Gradle, and Gradle finds Zulu 8 through SDKMAN for compiling.
- VarJ's aspects are compiled from a **copy** in `spike/extendj-weave/varj/`, so `src/VarJFrontend/` is unchanged. All spike edits to that copy are in `spike/extendj-weave/spike-patches.diff` (9 files, +47/−41 lines).
- Not compiled in the spike: `ui/` (Scala; Phase 4 rewrites it in Java), JCommander, `backend/logging/Tester.java`.
- Run: `cd spike/extendj-weave && JAVA_HOME=<JDK 21> ./gradlew compileJava`.

How ExtendJ's templates use it: `analysis-template` and `extension-base` are on **Bitbucket** (`bitbucket.org/extendj/…`), not in the GitHub ExtendJ org. Both are from 2018 (Gradle 4.4.1, plugin 1.13.3). Both add ExtendJ as a git submodule at `extendj/`, `include("extendj/jastadd_modules")`, declare one module that imports an ExtendJ frontend module, and add `extendj/src/frontend-main` to the Java sources. The spike follows the same pattern with the current versions.

## Results

### Stage 1: JastAdd weaving (fixed in the spike; it now passes)

| # | Category | Example | Spike fix |
|---|---|---|---|
| 1 | Class is now plain Java, not an AST class | `Options` (`BetterOptions.jrag`) | Dropped the aspect; `Options.options()` is unused |
| 2 | Renamed AST classes (the declarator refactoring) | `VariableDeclaration` → `VariableDeclarator`, `FieldDeclaration` → `FieldDeclarator`, `AbstractDot` → `Dot` | Mechanical rename (26 occurrences) |
| 3 | `FieldDeclarator` is no longer a `BodyDecl`; `FieldDecl` (one per declaration, holding several declarators) is | `BodyDecl.varBounds`, `isPrivateThis`, `structurallyContains`, `typedefClosure`, `passesToGeneric`, `isFieldDeclaration` | Moved the equations to `FieldDecl`; `varBounds` collects over the declarators |
| 4 | Clashes with attributes ExtendJ now defines itself | `ASTNode.program()` (identical, dropped); `Access.isWildcard()` (**different meaning**, see risks) | Renamed VarJ's version to `isUnboundedWildcard()` |
| 5 | JastAdd interface quirks | `Variable extends InfluenceNode` doesn't pass default equations to implementors, and the 2014 workaround (also listing the classes as `implements`) now causes duplicates | Dropped `Variable extends InfluenceNode`; kept explicit `implements` on the three classes |
| 6 | New `Variable` implementors | `EnumConstant`, `CatchParameterDeclaration` (multi-catch), `InferredParameterDeclaration` (lambda) | Added `fullName`/`isFromSource` equations; `sourceDecl` only on the three influence-node classes |

### Stage 2: javac on the woven code (not fixed; counted)

Out of 440 errors, 369 came from the old `AST` package name: the generated package is now `org.extendj.ast`, and a single `import static AST.ASTNode.*` broke every class. With that fixed, **72 errors** remain:

| Count | Category | Notes |
|---|---|---|
| 44 | `ParTypeDecl.getArgument(i)` / `getNumArgument()` removed | Now `getParameterization().args` (a `List<TypeDecl>`, not `Access` nodes). 22 errors each in `ParClassDecl` and `ParInterfaceDecl`, which share the same aspect code (about 23 source lines call these methods) |
| 11 | `sourceVariableDecl()` / `sourceMethodDecl()` / `sourceDecl()` removed | Re-implement in VarJ with `getOriginal()` on `*Substituted` and `genericDecl()` |
| 6 | `Variable` is not an `InfluenceNode` (a consequence of fix 5) | `VarAccess.decl()`, `accessedVarDecls()`, etc. return `Variable`; filter or cast to `InfluenceNode` |
| 3 | Iterator APIs replaced by `Iterable`s | `interfacesIterator()`, `superinterfacesIterator()`, `localMethodsIterator()` → `superInterfaces()`, `localMethods()` |
| 3 | Frontend/driver API | `Frontend` is abstract; `process(args, BytecodeParser, JavaParser)` → `run(args, Program.defaultBytecodeReader(), Program.defaultJavaParser())`; `parser.JavaParser` → `org.extendj.parser.JavaParser`. Modeled on `JavaChecker` (about 40 lines) |
| 2 | Abstract `varBounds(TypeVariable, MethodBodyAnalysis)` missing on `GenericClassDecl`/`GenericInterfaceDecl` | Probably a knock-on effect of the `ParTypeDecl` / substituted-type changes |
| 1 | `EnumConstant` missing `isFromSource()` | Add an equation |
| 1 | `EnhancedForStmt.getVariableDeclaration()` | Renamed to `getVariableDecl()` (now a `VariableDeclarator`) |
| 1 | `Access.toString(StringBuffer)` removed | Pretty-printing API change (`prettyPrint()`) |

There are no refine conflicts, and nothing in the circular attributes fails to compile.

## Risks that compiling won't reveal

1. **Declarator semantics.** `int a, b;` is now one `FieldDecl` or `VarDeclStmt` with two declarators, where JastAddJ R9401 rewrote it into separate declarations. `VarAccess.decl()` now returns a `FieldDeclarator`, not a `BodyDecl`, so code that compares declarations with members (e.g., `quantifiesWithNonThis(MemberDecl)` in `AnalyzeSig.jrag`) compiles but may silently stop matching. The spike's own fix 3 has this problem: `FieldDecl.isPrivateThis()` passes the `FieldDecl` to `quantifiesWithNonThis`, which compares it with `VarAccess.decl()` (a `FieldDeclarator`), so it never matches and every private field counts as private-this. The rewriter's text offsets for multi-declarator fields also need checking.
2. **`isWildcard()` meaning.** If VarJ's version had been merged into ExtendJ's, bounded wildcards would count as unbounded. The spike renames it. Phase 3 must check that no VarJ code calls ExtendJ's `isWildcard()` expecting VarJ's meaning.
3. **Circular attributes.** JastAdd 2.3 compares with `Object.equals`; check `equals`/`hashCode` on `Value`, `VExpr`, and the set results (as already planned for Phase 3).
4. **Lambdas.** JastAdd warns that `hierarchyParams`/`overridingParams` (in `VirtualMethods.jrag`) have no equation for a `ParameterDeclaration` inside `DeclaredLambdaParameters`. Analyzing Java 8+ code with typed lambda parameters will probably crash at run time until equations are added.
5. **Class library.** ExtendJ falls back to the running JVM's system class loader when there's no `-bootclasspath`, so the old `rt.jar` workaround may be unnecessary. That depends on ExtendJ's bytecode reader accepting the running JDK's class files (version 52 for JDK 8). Test on JDK 8 first.

## Recommendation: go

The port is small and well understood. Weaving needed about 90 changed lines. The 72 javac errors fall into 9 categories, and most are mechanical renames or API substitutions with clear replacements. Nothing structural blocks it: the circular-attribute solver, the variance-expression model, and the strategy classes compile unchanged.

The real work is semantic, not compiling (risks 1, 2 and 4), and Phase 6's diff against `experiments/baseline-legacy/` is what will catch it. So Phase 3 should make the code compile quickly, then get `test.sh`'s cases running under JUnit early, rather than polishing aspects before anything runs.

Suggested order for Phases 2–3:
1. Phase 2 build (standard layout, `git mv` the aspects).
2. Apply `spike-patches.diff` and fix the 72 javac errors.
3. Port the driver (`VarFrontend` on ExtendJ's `Frontend.run`).
4. Run the jpaul analysis and diff it against the baseline before tackling the semantic risks.
