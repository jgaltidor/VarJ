package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;

import org.extendj.ast.ASTUtils;
import org.extendj.ast.Program;
import org.extendj.ast.ProgramQuery;
import org.extendj.ast.TypeDecl;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Adds wildcards to the declarations in the given classes/interfaces. */
public class RewriteClasses extends RewriteCLParser
{
	@Parameter(names = {"-t", "--type"}, required = true,
	           description = "Classes/interfaces to rewrite")
	List<String> typesToRewriteNames = new ArrayList<String>();

	@Override
	protected boolean optionsAreOK() {
		if (!super.optionsAreOK())
			return false;
		if (typesToRewriteNames.isEmpty()) {
			System.err.println("No types specified for rewrite");
			return false;
		}
		return true;
	}

	public static void main(String[] args) throws IOException {
		RewriteClasses cli = new RewriteClasses();
		JCommander jc = new JCommander(cli);
		jc.setProgramName(RewriteClasses.class.getName());
		cli.setJCommander(jc).parseArgs(args);
		cli.runExplainingFailures(() -> {
			Program program = cli.buildAnalysisSettings().compile().getProgram();
			List<TypeDecl> typesToRewrite = new ArrayList<TypeDecl>();
			ProgramQuery query = ASTUtils.getDefaultProgramQuery();
			for (String typeName : cli.typesToRewriteNames) {
				TypeDecl typeDecl = query.getType(program, typeName);
				if (typeDecl != null)
					typesToRewrite.add(typeDecl);
				else
					System.err.println("Class/Interface not found: " + typeName);
			}
			System.out.println("Computing rewrites to perform");
			for (TypeDecl typdecl : typesToRewrite) {
				System.out.println("Computing rewrites for: " + typdecl.fullName());
				typdecl.rewriteTypesInSig();
			}
			// write fake replacement info so that all input source files
			// are copied to the target directory (newSourcesDir) even if
			// some source files did not require any rewrites
			program.writeFakeReplaceInfo();
			cli.applyRewrites();
		});
	}
}
