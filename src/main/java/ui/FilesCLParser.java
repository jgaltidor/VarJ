package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.ParameterException;

import java.util.List;

import org.extendj.ast.Program;

public class FilesCLParser extends BaseCLParser
{
	/** Main Parameter */
  @Parameter(description = "Java source files or directories (searched for .java files)")
  protected List<String> sourcePaths = new java.util.ArrayList<>();

  public List<String> getSourcePaths() { return sourcePaths; }
  
	@Override
	protected boolean optionsAreOK() {
		if(!super.optionsAreOK())
			return false;
		if(noSourcePathsSpecified()) {
			System.err.println("No source files/directories are given");
			return false;
		}
		for (String path : getSourcePaths()) {
			if (!new java.io.File(path).exists()) {
				System.err.println(path.startsWith("-")
					? "Unknown option: " + path
					: "No such file or directory: " + path);
				return false;
			}
		}
		return true;
	}

	@Override
	public FilesCLParser setJCommander(JCommander jcommander) {
		super.setJCommander(jcommander);
		return this;
	}
	
	@Override
	public FilesCLParser parseArgs(String[] args) {
		super.parseArgs(args);
		return this;
	}
  
  protected boolean noSourcePathsSpecified() {
  	return getSourcePaths().isEmpty();
  }
  
  public org.extendj.ast.AnalysisSettings buildAnalysisSettings() {
  	return buildAnalysisSettings(getSourcePaths());
  }
  
  public static Program typicalCompile(String[] args, String programName)
  {
  	FilesCLParser parser = new FilesCLParser();
  	JCommander jc = new JCommander(parser);
  	jc.setProgramName(programName);
  	return
  		parser
  		  .setJCommander(jc)
  		  .parseArgs(args)
  		  .buildAnalysisSettings()
  		  .compile()
  		  .getProgram();
  }
  
  public static void main(String[] args) throws java.io.IOException {
		Program program =
		  typicalCompile(args, FilesCLParser.class.getName());
		org.extendj.ast.VarFrontend.printGenericsInfo(program);
  }
}
	