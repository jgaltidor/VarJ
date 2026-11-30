package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.Parameter;
import com.beust.jcommander.ParameterException;

import org.extendj.ast.Program;
import org.extendj.ast.ProgramQuery;
import org.extendj.ast.TypeDecl;

public class LookupVar extends FilesCLParser
{
	@Parameter(names = {"-g", "--generic"}, required = true,
						 description = "Name of generic to look up dvars")
	String genericName;
	
	public static TypeDecl
		lookupGeneric(Program program, String genericName)
	{
		ProgramQuery query = org.extendj.ast.ASTUtils.getDefaultProgramQuery();
		TypeDecl type = query.getType(program, genericName);
		return type != null && type.isGenericType() ? type : null;
	}
	
	public static void printGenericInfo(Program program, String genericName)
	{
		TypeDecl gtd = lookupGeneric(program, genericName);
		if(gtd != null) {
			gtd.printGenericInfo();
		}
		else {
			System.err.printf("No generic named %s found", genericName);
			System.err.println();
		}
	}
	
	public static void main(String[] args) {
  	LookupVar parser = new LookupVar();
  	JCommander jc = new JCommander(parser);
  	jc.setProgramName(LookupVar.class.getName());
  	Program program =
  		parser
  		  .setJCommander(jc)
  		  .parseArgs(args)
  		  .buildAnalysisSettings()
  		  .compile()
  		  .getProgram();
  	System.out.println("Looking up variance info for generic: " +
  		parser.genericName);
  	printGenericInfo(program, parser.genericName);
	}
}
