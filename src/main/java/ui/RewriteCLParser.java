package ui;

import com.beust.jcommander.Parameter;

import backend.txtreplace.FileModification;
import backend.txtreplace.ReplaceInfo;
import backend.txtreplace.ReplaceText;

import org.extendj.ast.ASTNode;
import org.extendj.ast.AnalysisSettings;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Options and steps shared by the tools that rewrite sources: write the list
 * of rewrites (the -m file), then write a copy of every source file, with its
 * rewrites applied, to the output directory. The sources are never modified.
 *
 * Each copy's path is relative to the input it came from: for `varj src`,
 * src/p/A.java is written to varj-out/p/A.java; for `varj src/p/A.java`, to
 * varj-out/A.java.
 */
public abstract class RewriteCLParser extends FilesCLParser
{
	static final String DEFAULT_OUTDIR = "varj-out";
	static final String DEFAULT_MODFILE = "varj-edits.txt";

	@Parameter(names = {"-d", "--outdir"},
	           description = "Directory for the rewritten copies of the sources")
	protected String newSourcesDirName = DEFAULT_OUTDIR;

	@Parameter(names = {"-m", "--modfile"},
	           description = "File for the list of rewrites (default: <outdir>/" + DEFAULT_MODFILE + ")")
	protected String modificationSpec = null;

	@Parameter(names = "--force",
	           description = "Write into the output directory even if it isn't empty")
	protected boolean force = false;

	@Parameter(names = {"-n", "--dry-run"},
	           description = "List the rewrites without writing any files")
	protected boolean dryRun = false;

	@Override
	protected boolean optionsAreOK() {
		if (!super.optionsAreOK())
			return false;
		File outdir = new File(newSourcesDirName);
		if (outdir.isFile()) {
			System.err.printf("The output directory %s is an existing file%n", outdir);
			return false;
		}
		for (String input : getSourcePaths()) {
			if (normalized(input).startsWith(normalized(newSourcesDirName))) {
				System.err.printf("The output directory %s contains the input %s; choose another with -d%n",
					outdir, input);
				return false;
			}
		}
		if (!dryRun && !force) {
			String[] contents = outdir.list();
			if (contents != null && contents.length > 0) {
				System.err.printf("The output directory %s isn't empty; choose another with -d, "
					+ "or pass --force to write into it%n", outdir);
				return false;
			}
		}
		return true;
	}

	@Override
	public AnalysisSettings.Builder createSettingsBuilder(List<String> sourcePaths) {
		File modfile = modificationSpecFile();
		File parent = modfile.getAbsoluteFile().getParentFile();
		if (parent != null) {
			parent.mkdirs();
		}
		PrintStream rewriteOut;
		try {
			rewriteOut = new PrintStream(modfile);
		} catch (FileNotFoundException e) {
			throw new RuntimeException("Cannot write " + modfile, e);
		}
		return super.createSettingsBuilder(sourceFilesOutsideOutdir(sourcePaths)).rewriteOut(rewriteOut);
	}

	/** The -m file. For a dry run without -m, a temporary file. */
	private File modificationSpecFile() {
		if (modificationSpec == null) {
			if (dryRun) {
				try {
					File tmp = File.createTempFile("varj-edits", ".txt");
					tmp.deleteOnExit();
					modificationSpec = tmp.getPath();
				} catch (IOException e) {
					throw new RuntimeException("Cannot create a temporary file", e);
				}
			} else {
				modificationSpec = new File(newSourcesDirName, DEFAULT_MODFILE).getPath();
			}
		}
		return new File(modificationSpec);
	}

	/** The .java files in the inputs, except those in the output directory
	 *  (which may be inside an input directory, as with `varj .`). */
	private List<String> sourceFilesOutsideOutdir(List<String> sourcePaths) {
		Path outdir = normalized(newSourcesDirName);
		List<String> files = new ArrayList<>();
		for (String file : AnalysisSettings.collectSourceFiles(sourcePaths)) {
			if (!normalized(file).startsWith(outdir)) {
				files.add(file);
			}
		}
		return files;
	}

	private static Path normalized(String path) {
		return Paths.get(path).toAbsolutePath().normalize();
	}

	/** The path of a source file's copy in the output directory: relative to
	 *  the innermost input directory that contains it, or its name if it was
	 *  given as a file. */
	String outputPath(String sourceFile) {
		Path source = normalized(sourceFile);
		Path best = null;
		for (String input : getSourcePaths()) {
			Path in = normalized(input);
			if (source.equals(in)) {
				return source.getFileName().toString();
			}
			if (new File(input).isDirectory() && source.startsWith(in)
					&& (best == null || in.getNameCount() > best.getNameCount())) {
				best = in;
			}
		}
		return best != null ? best.relativize(source).toString()
			: ReplaceText.pathWithOnlyNames(new File(sourceFile));
	}

	/** A tool's steps, which may throw an IOException. */
	protected interface Steps {
		void run() throws IOException;
	}

	/** Runs the tool's steps. If the analysis fails, which usually happens on
	 *  code that doesn't compile, explains that instead of only printing a
	 *  stack trace, and exits with status 2. */
	protected void runExplainingFailures(Steps steps) throws IOException {
		try {
			steps.run();
		} catch (RuntimeException | AssertionError e) {
			System.err.println();
			System.err.println("VarJ failed: " + e);
			System.err.println("This usually means the code doesn't compile (see the errors above), "
				+ "for example because of missing dependencies: pass them with -cp.");
			if (verbosity >= 3) {
				e.printStackTrace();
			} else {
				System.err.println("Run with -v 3 to see the stack trace.");
			}
			System.exit(2);
		}
	}

	/** Closes the -m file, then writes the rewritten copies (or, for a dry
	 *  run, lists the rewrites) and prints a summary. */
	protected void applyRewrites() throws IOException {
		ASTNode.settings().rewriteOut.close();
		File modfile = new File(modificationSpec);
		File outdir = new File(newSourcesDirName);
		List<FileModification> fileMods;
		if (dryRun) {
			fileMods = ReplaceText.sortedFileModifications(modfile);
		} else {
			try {
				fileMods = ReplaceText.rewriteFiles(modfile, outdir, this::outputPath);
			} catch (IOException e) {
				System.err.println(e.getMessage());
				System.exit(1);
				return;
			}
		}
		int changes = 0, changedFiles = 0;
		System.out.println();
		for (FileModification fileMod : fileMods) {
			List<ReplaceInfo> fileChanges = fileMod.changes();
			if (fileChanges.isEmpty()) {
				continue;
			}
			changes += fileChanges.size();
			changedFiles++;
			if (dryRun) {
				for (ReplaceInfo change : fileChanges) {
					System.out.printf("%s:%d: %s -> %s%n", fileMod.filename, change.startLine(),
						change.oldText(), change.newText());
				}
			} else {
				System.out.printf("  %s: %d %s%n", outputPath(fileMod.filename), fileChanges.size(),
					fileChanges.size() == 1 ? "change" : "changes");
			}
		}
		if (dryRun) {
			System.out.printf("%n%d %s in %d of %d files (dry run: no files written)%n",
				changes, changes == 1 ? "change" : "changes", changedFiles, fileMods.size());
			warnAboutCompileErrors();
			return;
		}
		System.out.printf("%n%d %s in %d of %d files. Copies of all %d files are in %s%n",
			changes, changes == 1 ? "change" : "changes", changedFiles, fileMods.size(),
			fileMods.size(), outdir);
		System.out.println("The list of rewrites is in " + modfile);
		if (getSourcePaths().size() == 1 && changes > 0) {
			String input = getSourcePaths().get(0);
			System.out.println("To see the changes: " + (new File(input).isDirectory()
				? "diff -r -x " + modfile.getName() + " " + input + " " + outdir
				: "diff " + input + " " + new File(outdir, outputPath(input))));
		}
		warnAboutCompileErrors();
	}

	private static void warnAboutCompileErrors() {
		if (ASTNode.settings().hadCompileErrors()) {
			System.out.println("Warning: the compiler reported errors (above), so some declarations "
				+ "may not have been analyzed. If types are missing, pass your dependencies with -cp.");
		}
	}
}
