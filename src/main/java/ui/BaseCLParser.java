package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.ParameterException;

import org.extendj.ast.AnalysisSettings;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Base class specifying shared command-line options parameters
  * used for frontends of the compiler/program analysis tool
  * Since there can be only one main parameter for each frontend,
  * this base class does not define a main parameter, as defined
  * in JCommander, which would be fixed for all subclasses.
  *
  */
public class BaseCLParser
{
	@Parameter(names = {"-h", "--help"}, help = true,
	           description = "Print this help message and exit")
	protected boolean help;

	@Parameter(names = {"-v", "--verbose"}, description = "Level of verbosity (1-3)")
  protected int verbosity = 1;

	@Parameter(names = "--nologcolor", description = "No colored output in log messages")
  protected boolean nologcolor = false;

	@Parameter(names = "--allprivate",
	           description = "Analyze all private instance members")
  protected boolean analyzeAllPrivate = false;

	@Parameter(names = "--bodies", description = "Analyze method bodies")
  protected boolean analyzeBodies = false;
  
  @Parameter(names = {"-cp", "--classpath"},
             description = "Jars or class directories your code depends on, separated by ':' "
                 + "(';' on Windows); can be repeated")
  protected List<String> classpath = new ArrayList<>();

  @Parameter(names = "--bootclasspath",
             description = "The Java class library to analyze against, e.g. JDK 7's rt.jar "
                 + "(default: the classes of the JDK running VarJ)")
  protected String bootclasspath = null;

  @Parameter(names = {"-j", "--jastaddj"},
             description = "An argument to pass to the ExtendJ compiler (can be repeated)")
  protected List<String> jastaddjArgs = new java.util.ArrayList<>();

  private JCommander jcommander;
  
  public BaseCLParser setJCommander(JCommander jcommander) {
  	this.jcommander = jcommander;
  	return this;
  }
  
  public JCommander getJCommander() { return jcommander; }

  public BaseCLParser parseArgs(String[] args)
  {
		try {
			getJCommander().parse(args);
		}
		catch(ParameterException e) {
			System.err.println(e.getMessage());
			exitWithUsageHint();
		}
		return checkParsedArgs();
  }

  /** After the JCommander parsed the arguments (parseArgs, or ui.Varj for a
   *  command): prints the usage and exits for --help, or exits after an
   *  error message if the options aren't OK. */
  public BaseCLParser checkParsedArgs()
  {
		if(helpOptionSpecified()) {
			printUsage();
			System.exit(0);
		}
		if(!optionsAreOK()) {
			exitWithUsageHint();
		}
		return this;
  }

  /** After an error message: point to --help rather than print all options. */
  protected void exitWithUsageHint() {
		String program = getJCommander() == null ? null : getJCommander().getProgramName();
		System.err.println(program == null
			? "Run with --help to see the options."
			: "Run " + program + " --help to see the options.");
		System.exit(1);
  }

  /** The arguments for ExtendJ: --classpath and --bootclasspath, then -j's. */
  protected List<String> compilerArgs() {
		List<String> args = new ArrayList<>();
		if (!classpath.isEmpty()) {
			args.add("-classpath");
			args.add(String.join(File.pathSeparator, classpath));
		}
		if (bootclasspath != null) {
			args.add("-bootclasspath");
			args.add(bootclasspath);
		}
		args.addAll(jastaddjArgs);
		return args;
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

  protected boolean optionsAreOK() {
  	return true;
  }
  
  protected boolean helpOptionSpecified() { return help; }
  
  protected void printUsage() {
  	getJCommander().usage();
  	org.extendj.ast.VarFrontend.printJastAddUsage();
  }
  
  public AnalysisSettings buildAnalysisSettings(List<String> sourcePaths)
  {
  	AnalysisSettings settings = null;
  	try {
  	  settings =
  	    createSettingsBuilder(sourcePaths)
  	     .jastAddOptions(compilerArgs())
		     .analyzeMethodBodies(analyzeBodies)
		     .analyzeAllPrivateMembers(analyzeAllPrivate)
		     .logVerbosityLevel(verbosity)
		     .colorLogMessages(!nologcolor)
		     .build();
		}
  	catch(org.extendj.ast.VarAnalysisException e) {
  		System.err.println(e.getMessage());
  		printUsage();
  		System.exit(1);
  	}
  	return settings;
  }
  
  /** This method enables setting more options in the
    * builder before actually building the Analysis settings
    */
  public AnalysisSettings.Builder
  	createSettingsBuilder(List<String> sourcePaths)
  {
  	return new AnalysisSettings.Builder(sourcePaths);
  }
}
