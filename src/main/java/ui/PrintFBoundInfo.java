package ui;

public class PrintFBoundInfo
{
	public static void main(String[] args) {
		org.extendj.ast.Program program = FilesCLParser.typicalCompile(
		  args, PrintFBoundInfo.class.getName());
		program.logFBoundInfo();
	}
}
