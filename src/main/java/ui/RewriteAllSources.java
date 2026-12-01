package ui;

import com.beust.jcommander.JCommander;

import org.extendj.ast.Program;

import java.io.IOException;

/** Adds wildcards to all declarations in the given sources that can take them. */
public class RewriteAllSources extends RewriteCLParser
{
	public static void main(String[] args) throws IOException {
		RewriteAllSources cli = new RewriteAllSources();
		JCommander jc = new JCommander(cli);
		jc.setProgramName("varj");  // the launcher, build/install/varj/bin/varj
		cli.setJCommander(jc).parseArgs(args);
		cli.runExplainingFailures(() -> {
			Program program = cli.buildAnalysisSettings().compile().getProgram();
			// Generate modificationSpec
			program.rewriteTypesInSig();
			cli.applyRewrites();
		});
	}
}
