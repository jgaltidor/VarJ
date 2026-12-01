package ui;

import com.beust.jcommander.Parameter;

import org.extendj.ast.ASTNode;
import org.extendj.ast.AnalysisSettings;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.PrintStream;
import java.util.List;

/**
 * Options and steps shared by the tools that rewrite sources: write the
 * list of rewrites to the -m file, then apply them to copies of the
 * sources in the -d directory. (Duplicated in each Scala tool before.)
 */
public abstract class RewriteCLParser extends FilesCLParser
{
	@Parameter(names = {"-m", "--modfile"}, required = true,
	           description = "File to write modification (list of rewrites) specification")
	protected String modificationSpec = null;

	@Parameter(names = {"-d", "--outdir"}, required = true,
	           description = "Directory containing rewritten files")
	protected String newSourcesDirName = null;

	@Override
	protected boolean optionsAreOK() {
		if (!super.optionsAreOK())
			return false;
		if (new File(newSourcesDirName).isFile()) {
			System.err.printf("%s is an existing file%n", newSourcesDirName);
			return false;
		}
		return true;
	}

	@Override
	public AnalysisSettings.Builder createSettingsBuilder(List<String> sourcePaths) {
		PrintStream rewriteOut;
		File parent = new File(modificationSpec).getAbsoluteFile().getParentFile();
		if (parent != null) {
			parent.mkdirs();  // like -d, create the -m file's directory if needed
		}
		try {
			rewriteOut = new PrintStream(modificationSpec);
		} catch (FileNotFoundException e) {
			throw new RuntimeException("Cannot write " + modificationSpec, e);
		}
		return super.createSettingsBuilder(sourcePaths).rewriteOut(rewriteOut);
	}

	/** Closes the -m file and applies its rewrites to copies in the -d directory. */
	protected void applyRewrites() throws IOException {
		// all writes to the modification spec are done
		ASTNode.settings().rewriteOut.close();
		File newSourcesDir = new File(newSourcesDirName);
		if (!newSourcesDir.isDirectory()) {
			System.out.println("Creating directory: " + newSourcesDir);
			newSourcesDir.mkdirs();
		}
		File modificationSpecFile = new File(modificationSpec);
		System.out.println("Performing rewrites specified in: " + modificationSpecFile);
		backend.txtreplace.ReplaceText.rewriteFiles(modificationSpecFile, newSourcesDir);
	}
}
