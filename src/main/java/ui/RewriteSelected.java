package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import org.extendj.ast.AnalysisSettings;
import org.extendj.ast.Program;
import org.extendj.ast.SelectedRewriteStrategy;
import org.extendj.ast.VarAnalysisException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/** Adds wildcards to the declarations a JSON file includes and doesn't exclude. */
public class RewriteSelected extends RewriteCLParser
{
	@Parameter(names = {"--declsfile"}, required = true,
	           description = "JSON file specifying which declarations to " +
	                         "include/exclude for rewriting with wildcards")
	String includesExcludesFileName = null;

	/** Reads {"includes": [...], "excludes": [...]}. */
	static List<List<String>> getIncludesExcludes(String jsonStr) {
		try {
			JsonObject map = new JsonParser().parse(jsonStr).getAsJsonObject();
			List<List<String>> result = new ArrayList<List<String>>();
			for (String key : new String[] { "includes", "excludes" }) {
				List<String> names = new ArrayList<String>();
				for (JsonElement e : map.getAsJsonArray(key)) names.add(e.getAsString());
				result.add(names);
			}
			return result;
		} catch (JsonParseException | IllegalStateException | NullPointerException e) {
			throw new VarAnalysisException("JSON string could not be parsed:\n" + jsonStr);
		}
	}

	@Override
	public AnalysisSettings.Builder createSettingsBuilder(List<String> sourcePaths) {
		List<List<String>> includesExcludes;
		try {
			includesExcludes = getIncludesExcludes(Utils.readFile(includesExcludesFileName));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return super.createSettingsBuilder(sourcePaths).rewriteStrategy(
			new SelectedRewriteStrategy(includesExcludes.get(0), includesExcludes.get(1)));
	}

	public static void main(String[] args) throws IOException {
		RewriteSelected cli = new RewriteSelected();
		JCommander jc = new JCommander(cli);
		jc.setProgramName(RewriteSelected.class.getName());
		cli.setJCommander(jc).parseArgs(args);
		cli.runExplainingFailures(() -> {
			Program program = cli.buildAnalysisSettings().compile().getProgram();
			// Generate modificationSpec
			program.rewriteTypesInSig();
			cli.applyRewrites();
		});
	}
}
