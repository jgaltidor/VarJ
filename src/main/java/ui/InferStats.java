package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.ParameterException;

import org.extendj.ast.ASTUtils;
import org.extendj.ast.DVar;
import org.extendj.ast.Program;
import org.extendj.ast.TypeDecl;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Infers variances for each library and writes the stats as LaTeX tables and JSON. */
public class InferStats extends BaseCLParser
{
	@Parameter(description = "<dir1:name1> ... <dirN:nameN>")
	List<String> pathNameArgs = new ArrayList<String>();

	@Parameter(names = {"-t", "--texout"}, required = true,
	           description = "Name of tex file to generate")
	String outTexFileName = null;

	@Parameter(names = {"--json"}, required = false,
	           description = "Name of JSON file to generate")
	String jsonFileName = null;

	@Parameter(names = {"--details"}, required = false,
	           description = "File to write per-item results to: the variance of "
	                       + "each type parameter and the new type of each declaration "
	                       + "(sorted, tab-separated)")
	String detailsFileName = null;

	/** Lines for --details, across all libraries. */
	final List<String> details = new ArrayList<String>();

	LibStats processLib(String libpath, String libname) {
		Program program = buildAnalysisSettings(Collections.singletonList(libpath))
			.compile()
			.getProgram();
		System.out.printf("Analyzing library %s in path %s%n", libname, libpath);
		List<TypeDecl> typeDecls = ASTUtils.getDefaultProgramQuery().getTypes(program);
		LibStats libstats = ComputeStats.computeStats(typeDecls);
		if (detailsFileName != null) {
			for (TypeDecl typ : typeDecls) {
				if (!typ.isClassDecl() && !typ.isInterfaceDecl()) continue;
				for (DVar dvar : typ.typeParamDVars()) {
					details.add("variance\t" + dvar.paramId() + "\t" + dvar.varianceSymbol());
				}
				typ.collectDeclDetails(details);
			}
		}
		libstats.name = libname;
		System.out.println("Completed analysis of: " + libname);
		return libstats;
	}

	/** Splits each "path:name" at its last ':'. */
	static List<String[]> getPathNamePairs(List<String> pathNames) {
		List<String[]> pairs = new ArrayList<String[]>();
		for (String pathName : pathNames) {
			int i = pathName.lastIndexOf(':');
			if (i < 0) {
				throw new ParameterException(
					"Error while parsing path-name pairs: no ':' in " + pathName);
			}
			pairs.add(new String[] { pathName.substring(0, i), pathName.substring(i + 1) });
		}
		return pairs;
	}

	public static void main(String[] args) throws IOException {
		InferStats cli = new InferStats();
		JCommander jc = new JCommander(cli);
		jc.setProgramName(InferStats.class.getName());
		cli.setJCommander(jc).parseArgs(args);
		List<LibStats> allLibStats = new ArrayList<LibStats>();
		for (String[] pair : getPathNamePairs(cli.pathNameArgs)) {
			allLibStats.add(cli.processLib(pair[0], pair[1]));
			// free up memory from last run
			Runtime.getRuntime().gc();
		}
		AllStats allstats = new AllStats(allLibStats);
		System.out.println("Writing out Tex Table to file: " + cli.outTexFileName);
		Utils.writeToFile(TexTable.TYPE_DEFS_AND_WILDCARDS.texTable(allstats), cli.outTexFileName);
		Utils.appendToFile(TexTable.PARAMETERIZED_DECLS.texTable(allstats), cli.outTexFileName);
		if (cli.jsonFileName != null) {
			System.out.println("Writing out to JSON file: " + cli.jsonFileName);
			Utils.writeToFile(allstats.toJSON().toString(), cli.jsonFileName);
		}
		if (cli.detailsFileName != null) {
			System.out.println("Writing out per-item results to: " + cli.detailsFileName);
			Collections.sort(cli.details);
			Utils.writeToFile(String.join("\n", cli.details), cli.detailsFileName);
		}
		System.out.println("Successful completion");
	}
}
