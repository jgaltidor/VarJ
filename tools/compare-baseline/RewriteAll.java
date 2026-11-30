import java.io.File;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;

import org.extendj.ast.ASTNode;
import org.extendj.ast.AnalysisSettings;
import org.extendj.ast.Program;

/**
 * Temporary (Phase 3): the same steps as ui.RewriteAllSources (Scala), with
 * the CLI defaults from BaseCLParser (verbosity 1, no --allprivate).
 * Usage: RewriteAll [--bodies] -m modfile -d outdir [-j arg]... paths...
 */
public class RewriteAll {
  public static void main(String[] args) throws Exception {
    boolean bodies = false;
    String modfile = null, outdir = null;
    List<String> jargs = new ArrayList<String>();
    List<String> paths = new ArrayList<String>();
    for (int i = 0; i < args.length; i++) {
      String a = args[i];
      if (a.equals("--bodies")) bodies = true;
      else if (a.equals("-m")) modfile = args[++i];
      else if (a.equals("-d")) outdir = args[++i];
      else if (a.equals("-j")) jargs.add(args[++i]);
      else paths.add(a);
    }
    PrintStream rewriteOut = new PrintStream(modfile);
    Program program = new AnalysisSettings.Builder(paths)
        .rewriteOut(rewriteOut)
        .jastAddOptions(jargs)
        .analyzeMethodBodies(bodies)
        .analyzeAllPrivateMembers(false)
        .logVerbosityLevel(1)
        .colorLogMessages(false)
        .build()
        .compile()
        .getProgram();
    program.rewriteTypesInSig();
    ASTNode.settings().rewriteOut.close();
    File dir = new File(outdir);
    dir.mkdirs();
    backend.txtreplace.ReplaceText.rewriteFiles(new File(modfile), dir);
  }
}
