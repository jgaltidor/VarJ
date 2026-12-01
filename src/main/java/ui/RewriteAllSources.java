package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameters;

import org.extendj.ast.Program;

import java.io.IOException;

/** Adds wildcards to all declarations in the given sources that can take them
 *  (`varj rewrite`, or `varj` with paths; see ui.Varj). */
@Parameters(commandDescription = "Write copies of Java sources with wildcards added "
	+ "where that makes declarations more general (the default command)")
public class RewriteAllSources extends RewriteCLParser
{
	/** Runs the rewrite, after the arguments were parsed and checked. */
	public void run() throws IOException {
		runExplainingFailures(() -> {
			Program program = buildAnalysisSettings().compile().getProgram();
			// Generate modificationSpec
			program.rewriteTypesInSig();
			applyRewrites();
		});
	}

	public static void main(String[] args) throws IOException {
		RewriteAllSources cli = new RewriteAllSources();
		JCommander jc = new JCommander(cli);
		jc.setProgramName("varj rewrite");
		cli.setJCommander(jc).parseArgs(args);
		cli.run();
	}
}
