#!/usr/bin/env python3
"""Experiment harness: run VarJ on the libraries analyzed in the paper and
compare variance-inference results across the paper, a saved baseline run,
and the current build.

  scripts/experiments.py run [--lib NAME ...] [--mode sig|bodies|rewrite ...] [--out DIR]
  scripts/experiments.py compare [--current DIR] [--baseline DIR] [--paper FILE] [--lib NAME ...]
  scripts/experiments.py check [--lib NAME ...] [--baseline DIR]
  scripts/experiments.py save-reference --run DIR [--lib NAME ...]

`check` runs the selected libraries (default: JPaul, which takes seconds) into
a temporary directory and exits with status 1 if any result differs from the
baseline run (experiments/baseline-extendj/): any stats value but runningTime,
any per-item line, any rewrite, or the set of new javac errors. The JUnit
test ui.LibraryRegressionTest runs it on each library.

`save-reference` copies a run's results (not its logs or LaTeX tables) into
the reference run, experiments/baseline-extendj/, for the selected libraries
(default: all in the run), with the run's run-info.json in each library's
directory. Use it when a change alters results on purpose, after explaining
the differences in experiments/explained-differences.md.
scripts/analyze-all-libraries.sh runs all libraries, compares, and can save.

`run` writes, for each library, to DIR/<Library>/ (default DIR:
build/experiments/current):
  sig.json, bodies.json          totals (InferStats --json; runningTime is ignored when comparing)
  sig.details.txt, ...           per type parameter and per declaration (InferStats --details)
  rewrite-sig/, rewrite-bodies/  rewriteinfo.txt (RewriteAllSources -m) and compile.json: the
                                 javac errors of the original and of the rewritten sources
  *.log                          console output
and DIR/run-info.json (VarJ commit, class library, JDK).

`compare` prints, per library and mode, `metric: paper -> baseline -> current (delta)`
for the metrics the paper reports, then the per-item differences between the
baseline and current runs (type parameters whose variance changed,
declarations whose new type changed), and the rewrite-then-compile check
(pass if the rewritten sources have no javac errors the originals don't).
The baseline is a run directory in this layout, or experiments/baseline-legacy/
(totals and rewrite logs only, for jpaul and Apache). Known, explained
differences are in experiments/explained-differences.md.

Needs a JDK 8-21 (JAVA8_HOME, else `java` on PATH) and, for classLibrary
"jdk7", JDK 7's rt.jar (JDK7_RT, else tools/fetch-jdk7-rt.sh downloads it).
"""
import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CONFIG = os.path.join(ROOT, "experiments", "libraries.json")
PAPER = os.path.join(ROOT, "experiments", "paper-oopsla2014.json")
LEGACY = os.path.join(ROOT, "experiments", "baseline-legacy")
MODES = ["sig", "bodies"]
CATS = ["clsStats", "intStats"]

# The metrics the paper reports (Figures 7 and 8), in VarStats terms.
METRICS = ["totalPDecls", "totalRewritablePDecls", "totalRewritten",
           "averageFlowsToSize", "averageRewritableFlowsToSize",
           "totalVDecls", "totalRewritableVDecls", "totalRewrittenVDecls"]
# Also compared between runs (the paper doesn't report them).
RUN_METRICS = ["totalMonoTypes", "totalInVar", "totalCoVar", "totalContraVar", "totalBiVar",
               "totalInVarParams", "totalCoVarParams", "totalContraVarParams", "totalBiVarParams",
               "totalRecVar", "totalRecVarParams", "totalUselessWildcards",
               "totalWildCardActuals", "totalOverSpecified", "totalArgActuals"]


def load_config():
    with open(CONFIG) as f:
        return json.load(f)


def java_home():
    home = os.environ.get("JAVA8_HOME")
    if home and os.path.exists(os.path.join(home, "bin", "java")):
        return home
    java = shutil.which("java")
    if not java:
        sys.exit("No JDK found: set JAVA8_HOME or put java on PATH")
    return os.path.dirname(os.path.dirname(os.path.realpath(java)))


def boot_classpath(config):
    if config["classLibrary"] != "jdk7":
        return None   # the running JDK's class library
    rt = os.environ.get("JDK7_RT")
    if not rt:
        rt = subprocess.check_output([os.path.join(ROOT, "tools", "fetch-jdk7-rt.sh")],
                                     text=True).strip()
    if not os.path.isfile(rt):
        sys.exit("JDK7_RT=%s doesn't exist" % rt)
    return rt


def selected_libraries(config, names, quiet=False):
    libs = []
    for lib in config["libraries"]:
        if names and lib["name"].lower() not in [n.lower() for n in names]:
            continue
        if not os.path.isdir(os.path.join(ROOT, lib["sources"])):
            if not lib.get("optional") or names:
                print("Skipping %s: %s doesn't exist" % (lib["name"], lib["sources"]))
            continue
        libs.append(lib)
    return libs


# ---------------------------------------------------------------- run

def run(args):
    config = load_config()
    out = os.path.abspath(args.out)
    os.makedirs(out, exist_ok=True)
    if not args.no_build and not args.classpath:
        subprocess.check_call(["./gradlew", "-q", "installDist"], cwd=ROOT)
    jdk = java_home()
    java = os.path.join(jdk, "bin", "java")
    cp = args.classpath or os.path.join(ROOT, "build", "install", "varj", "lib", "*")
    rt = boot_classpath(config)
    shared = ":".join(os.path.join(ROOT, p) for p in config["sharedClasspath"])

    write_json(os.path.join(out, "run-info.json"), {
        "tool": "VarJ (ExtendJ)",
        "commit": git(["rev-parse", "HEAD"]),
        "dirty": bool(git(["status", "--porcelain", "--untracked-files=no"])),
        "classLibrary": config["classLibrary"],
        "jdk": subprocess.run([java, "-version"], capture_output=True, text=True).stderr.splitlines()[0],
    })

    for lib in selected_libraries(config, args.lib):
        name, src = lib["name"], lib["sources"]
        libout = os.path.join(out, name)
        os.makedirs(libout, exist_ok=True)
        jargs = []
        if rt:
            jargs += ["-j", "-bootclasspath", "-j", rt]
        classpath = shared if lib["sharedClasspath"] else ""
        if classpath:
            jargs += ["-j", "-classpath", "-j", classpath]
        for mode in MODES:
            flag = ["--bodies"] if mode == "bodies" else []
            if mode in args.mode:
                print("%s %s: InferStats" % (name, mode), flush=True)
                tool(java, cp, "InferStats", flag + jargs + [
                    "--texout", os.path.join(libout, mode + ".tex"),
                    "--json", os.path.join(libout, mode + ".json"),
                    "--details", os.path.join(libout, mode + ".details.txt"),
                    "%s:%s" % (src, name)], os.path.join(libout, mode + ".log"))
            if "rewrite" in args.mode:
                print("%s %s: RewriteAllSources, then compile" % (name, mode), flush=True)
                rdir = os.path.join(libout, "rewrite-" + mode)
                shutil.rmtree(rdir, ignore_errors=True)
                os.makedirs(rdir)
                tool(java, cp, "RewriteAllSources", flag + jargs + [
                    "-m", os.path.join(rdir, "rewriteinfo.txt"),
                    "-d", os.path.join(rdir, "sources"), src],
                    os.path.join(rdir, "rewrite.log"))
                check = compile_check(jdk, rt, classpath, os.path.join(ROOT, src),
                                      os.path.join(rdir, "sources", src),
                                      lib.get("encoding", "UTF-8"))
                write_json(os.path.join(rdir, "compile.json"), check)
                print("  %s: %d javac errors in the original, %d in the rewritten sources, %d new"
                      % ("PASS" if not check["newErrors"] else "FAIL", len(check["originalErrors"]),
                         len(check["rewrittenErrors"]), len(check["newErrors"])))
                # The rewritten copy is large and kept only on request.
                if not args.keep_sources:
                    shutil.rmtree(os.path.join(rdir, "sources"))
    print("Results in %s" % out)


def tool(java, cp, name, args, log):
    # Run from the repository root, so paths in the outputs are relative to it.
    with open(log, "w") as f:
        rc = subprocess.call([java, "-Xmx3g", "-ea", "-cp", cp, "ui." + name] + args,
                             cwd=ROOT, stdout=f, stderr=subprocess.STDOUT)
    if rc != 0:
        sys.exit("ui.%s failed (exit %d); see %s" % (name, rc, log))


ERROR = re.compile(r"^(.*\.java):(\d+): error: (.*)$")


def compile_check(jdk, rt, classpath, original, rewritten, encoding):
    """javac both source trees; the rewrite passes if it adds no errors."""
    def errors(srcdir):
        files = []
        for d, _, names in os.walk(srcdir):
            files += [os.path.join(d, n) for n in names if n.endswith(".java")]
        with tempfile.TemporaryDirectory() as tmp:
            argfile = os.path.join(tmp, "files")
            with open(argfile, "w") as f:
                f.write("\n".join(files))
            # shouldStopPolicyIfError=FLOW: keep type-checking after errors. By
            # default javac stops before attribution once a file has a syntax
            # error, which would hide every type error the rewrite introduces
            # (JScience's originals have syntax errors in 6 files). The option is
            # spelled differently in javac 8 and 9+; javac ignores unknown -XD keys.
            cmd = [os.path.join(jdk, "bin", "javac"), "-nowarn", "-Xmaxerrs", "100000",
                   "-XDshouldStopPolicyIfError=FLOW", "-XDshould-stop.ifError=FLOW",
                   # The library's "encoding" in libraries.json, by default UTF-8:
                   # every non-ASCII source file of the committed libraries is UTF-8
                   # (JScience's Greek identifiers, Guava's comments). The optional
                   # JDK 6 source isn't committed, so it couldn't be checked.
                   "-encoding", encoding, "-source", "1.6", "-target", "1.6",
                   "-d", os.path.join(tmp, "classes")]
            if rt:
                cmd += ["-bootclasspath", rt]
            if classpath:
                cmd += ["-classpath", classpath]
            os.makedirs(os.path.join(tmp, "classes"))
            res = subprocess.run(cmd + ["@" + argfile], capture_output=True, text=True,
                                 errors="replace")
        errs = set()
        for line in (res.stdout + res.stderr).splitlines():
            m = ERROR.match(line)
            if m:
                errs.add("%s:%s: %s" % (os.path.relpath(m.group(1), srcdir), m.group(2), m.group(3)))
        return sorted(errs)
    orig, new = errors(original), errors(rewritten)
    return {"originalErrors": orig, "rewrittenErrors": new,
            "newErrors": sorted(set(new) - set(orig))}


def git(args):
    return subprocess.run(["git"] + args, cwd=ROOT, capture_output=True, text=True).stdout.strip()


def write_json(path, obj):
    with open(path, "w") as f:
        json.dump(obj, f, indent=1)
        f.write("\n")


# ---------------------------------------------------------------- compare

def check(args):
    """Runs the libraries and exits 1 if a result differs from the baseline."""
    with tempfile.TemporaryDirectory() as out:
        args.out, args.mode, args.keep_sources = out, ["sig", "bodies", "rewrite"], False
        run(args)
        names = [lib["name"] for lib in selected_libraries(load_config(), args.lib, quiet=True)]
        failed = []
        for name in names:
            base, cur = read_run(args.baseline, name), read_run(out, name)
            if not base:
                sys.exit("No baseline results for %s in %s" % (name, args.baseline))
            for key in sorted(set(base) | set(cur)):
                b, c = base.get(key), cur.get(key)
                if key in MODES:
                    b, c = [dict(x or {}, runningTime=None) for x in (b, c)]
                elif key.startswith("compile-"):
                    b, c = [(x or {}).get("newErrors") for x in (b, c)]
                if b != c:
                    failed.append("%s %s" % (name, key))
        if failed:
            print("\nDifferences from %s: %s\n" % (args.baseline, ", ".join(failed)))
            args.current, args.paper = out, PAPER
            compare(args)
            sys.exit(1)
        print("No differences from %s" % args.baseline)


REFERENCE = os.path.join(ROOT, "experiments", "baseline-extendj")
KEEP = ["sig.json", "bodies.json", "sig.details.txt", "bodies.details.txt",
        "rewrite-sig/rewriteinfo.txt", "rewrite-sig/compile.json",
        "rewrite-bodies/rewriteinfo.txt", "rewrite-bodies/compile.json"]


def save_reference(args):
    """Copies a run's results into the reference run, per library."""
    names = args.lib or sorted(d for d in os.listdir(args.run)
                               if os.path.isdir(os.path.join(args.run, d)))
    info = os.path.join(args.run, "run-info.json")
    for name in names:
        src, dst = os.path.join(args.run, name), os.path.join(REFERENCE, name)
        missing = [f for f in KEEP if not os.path.isfile(os.path.join(src, f))]
        if missing:
            sys.exit("%s: the run lacks %s (run all modes: sig, bodies, rewrite)"
                     % (name, ", ".join(missing)))
        shutil.rmtree(dst, ignore_errors=True)
        for f in KEEP:
            os.makedirs(os.path.dirname(os.path.join(dst, f)), exist_ok=True)
            shutil.copyfile(os.path.join(src, f), os.path.join(dst, f))
        shutil.copyfile(info, os.path.join(dst, "run-info.json"))
        print("Saved %s to %s" % (name, os.path.relpath(dst, ROOT)))


def compare(args):
    config = load_config()
    with open(args.paper) as f:
        paper = {lib["Library"]: lib for lib in json.load(f)["libraries"]}
    names = [l["name"] for l in config["libraries"]
             if not args.lib or l["name"].lower() in [n.lower() for n in args.lib]]
    for name in names:
        cur = read_run(args.current, name)
        base = read_run(args.baseline, name)
        if not cur and not base:
            continue
        print("\n## %s\n" % name)
        for mode in MODES:
            p = paper.get(name, {}).get(mode)
            b, c = base.get(mode), cur.get(mode)
            if not (p or b or c):
                continue
            print("### %s\n" % mode)
            print("| metric | category | paper | baseline | current | current - baseline |")
            print("|---|---|---|---|---|---|")
            for metric in METRICS + RUN_METRICS:
                for cat in CATS:
                    pv = p[cat].get(metric) if p else None
                    bv, cv = value(b, cat, metric), value(c, cat, metric)
                    if metric in RUN_METRICS and bv == cv:
                        continue
                    print("| %s | %s | %s | %s | %s | %s |" % (
                        metric, cat[:3], fmt(pv), fmt(bv), fmt(cv), delta(bv, cv)))
            print()
            diff_details(base.get(mode + ".details"), cur.get(mode + ".details"))
            diff_rewrites(base.get("rewrite-" + mode), cur.get("rewrite-" + mode))
            compile_result(cur.get("compile-" + mode))


def read_run(directory, name):
    """Loads one library's results from a run directory or the legacy baseline."""
    res = {}
    if not directory:
        return res
    legacy = os.path.isdir(os.path.join(directory, "libs"))
    for mode in MODES:
        if legacy:
            stem = os.path.join(directory, "libs", "%s_%s" % (name.lower(), mode))
            files = {mode: stem + ".json", "rewrite-" + mode: stem + "_rewriteinfo.txt"}
        else:
            d = os.path.join(directory, name)
            files = {mode: os.path.join(d, mode + ".json"),
                     mode + ".details": os.path.join(d, mode + ".details.txt"),
                     "rewrite-" + mode: os.path.join(d, "rewrite-" + mode, "rewriteinfo.txt"),
                     "compile-" + mode: os.path.join(d, "rewrite-" + mode, "compile.json")}
        for key, path in files.items():
            if not os.path.isfile(path):
                continue
            with open(path, errors="replace") as f:
                if path.endswith(".json"):
                    data = json.load(f)
                    res[key] = data[0] if isinstance(data, list) else data
                else:
                    res[key] = set(normalize_line(l) for l in f.read().splitlines() if l.strip())
    return res


def normalize_line(line):
    # The legacy runs used paths relative to src/VarJFrontend (../../analyzed_libs/...).
    return re.sub(r"^(\.\./)+", "", line)


def value(stats, cat, metric):
    if not stats:
        return None
    vs = stats[cat]
    if metric in vs:
        return vs[metric]
    if metric == "averageFlowsToSize":
        return ratio(vs["totalFlowsTo"], vs["totalPDecls"])
    if metric == "averageRewritableFlowsToSize":
        return ratio(vs["totalRewritableFlowsTo"], vs["totalRewritablePDecls"])
    return None


def ratio(a, b):
    return round(a / b, 2) if b else None


def fmt(v):
    return "" if v is None else str(v)


def delta(b, c):
    if b is None or c is None or b == c:
        return ""
    d = c - b
    return ("%+.2f" % d) if isinstance(d, float) else ("%+d" % d)


def diff_details(base, cur):
    if base is None or cur is None:
        return
    def index(lines, kind):
        return {l.split("\t")[1]: l.split("\t")[2:] for l in lines if l.startswith(kind + "\t")}
    for kind, what in [("variance", "type parameters"), ("decl", "declarations")]:
        b, c = index(base, kind), index(cur, kind)
        changed = sorted(k for k in set(b) & set(c) if b[k] != c[k])
        only_b, only_c = sorted(set(b) - set(c)), sorted(set(c) - set(b))
        if not (changed or only_b or only_c):
            print("Per-item %s: identical (%d)\n" % (what, len(c)))
            continue
        print("Per-item %s: %d changed, %d only in baseline, %d only in current\n"
              % (what, len(changed), len(only_b), len(only_c)))
        for k in changed:
            print("- `%s`: %s -> %s" % (k, " ".join(b[k]), " ".join(c[k])))
        for k in only_b:
            print("- only in baseline: `%s` %s" % (k, " ".join(b[k])))
        for k in only_c:
            print("- only in current: `%s` %s" % (k, " ".join(c[k])))
        print()


def diff_rewrites(base, cur):
    if base is None or cur is None:
        return
    sep = re.compile(r"\|-1\|-1\|-1\|-1\|")
    b = set(l for l in base if not sep.search(l))
    c = set(l for l in cur if not sep.search(l))
    if b == c:
        print("Rewrite log: identical (%d edits)\n" % len(c))
        return
    print("Rewrite log: %d edits only in baseline, %d only in current\n"
          % (len(b - c), len(c - b)))
    for l in sorted(b - c):
        print("- only in baseline: `%s`" % l)
    for l in sorted(c - b):
        print("- only in current: `%s`" % l)
    print()


def compile_result(check):
    if not check:
        return
    print("Rewrite then compile: %s (%d javac errors in the original sources, %d new)\n" % (
        "PASS" if not check["newErrors"] else "FAIL",
        len(check["originalErrors"]), len(check["newErrors"])))
    for e in check["newErrors"]:
        print("- new error: `%s`" % e)


def main():
    parser = argparse.ArgumentParser(description=__doc__,
                                     formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = parser.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("run", help="run VarJ on the libraries")
    r.add_argument("--lib", nargs="*", help="library names (default: all available)")
    r.add_argument("--mode", nargs="*", default=["sig", "bodies", "rewrite"],
                   choices=["sig", "bodies", "rewrite"])
    r.add_argument("--out", default=os.path.join(ROOT, "build", "experiments", "current"))
    r.add_argument("--keep-sources", action="store_true", help="keep the rewritten sources")
    k = sub.add_parser("check", help="run libraries and fail on any difference from the baseline")
    k.add_argument("--lib", nargs="*", default=["JPaul"])
    k.add_argument("--baseline", default=os.path.join(ROOT, "experiments", "baseline-extendj"))
    s = sub.add_parser("save-reference", help="copy a run's results into the reference run")
    s.add_argument("--run", required=True, help="the run directory")
    s.add_argument("--lib", nargs="*", help="library names (default: all in the run)")
    for p in (r, k):
        p.add_argument("--no-build", action="store_true", help="don't run ./gradlew installDist")
        p.add_argument("--classpath", help="VarJ's classpath (default: build/install/varj/lib/*)")
    c = sub.add_parser("compare", help="compare paper, baseline and current results")
    c.add_argument("--current", default=os.path.join(ROOT, "build", "experiments", "current"))
    c.add_argument("--baseline", default=os.path.join(ROOT, "experiments", "baseline-extendj"))
    c.add_argument("--paper", default=PAPER)
    c.add_argument("--lib", nargs="*")
    args = parser.parse_args()
    {"run": run, "compare": compare, "check": check, "save-reference": save_reference}[args.cmd](args)


if __name__ == "__main__":
    main()
