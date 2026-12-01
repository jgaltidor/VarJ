package ui;

import com.beust.jcommander.JCommander;
import com.beust.jcommander.ParameterException;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The varj launcher (build/install/varj/bin/varj): JCommander commands, one
 * per tool.
 *
 * <pre>
 * varj rewrite [options] PATH...     ui.RewriteAllSources
 * varj variance [options] TYPE... [PATH...]   ui.ShowVariance
 * varj [options] PATH...             the same as varj rewrite
 * varj --help                        the commands; varj COMMAND --help for its options
 * </pre>
 *
 * JCommander has no default command, so if the first argument isn't a command
 * (or --help), "rewrite" is put in front of the arguments.
 */
public class Varj
{
	static final String DEFAULT_COMMAND = "rewrite";

	public static void main(String[] argv) throws IOException {
		Map<String, BaseCLParser> commands = new LinkedHashMap<>();
		RewriteAllSources rewrite = new RewriteAllSources();
		ShowVariance variance = new ShowVariance();
		commands.put("rewrite", rewrite);
		commands.put("variance", variance);

		if (argv.length == 0 || Arrays.asList("-h", "--help").contains(argv[0])) {
			printCommands();
			System.exit(argv.length == 0 ? 1 : 0);
		}
		List<String> args = new ArrayList<>(Arrays.asList(argv));
		if (!commands.containsKey(args.get(0))) {
			// An option before the command name would go to no command.
			for (String arg : args) {
				if (commands.containsKey(arg) && !new File(arg).exists()) {
					System.err.println("Put the command first, then its options: varj " + arg + " [options] ...");
					System.exit(1);
				}
			}
			args.add(0, DEFAULT_COMMAND);
		}

		JCommander.Builder builder = JCommander.newBuilder().programName("varj");
		commands.forEach(builder::addCommand);
		JCommander jc = builder.build();
		String name = args.get(0);
		JCommander commandJc = jc.getCommands().get(name);
		commandJc.setProgramName("varj " + name);
		BaseCLParser command = commands.get(name).setJCommander(commandJc);
		try {
			jc.parse(args.toArray(new String[0]));
		} catch (ParameterException e) {
			System.err.println(e.getMessage());
			command.exitWithUsageHint();
		}
		command.checkParsedArgs();
		if (command == rewrite) {
			rewrite.run();
		} else {
			variance.run();
		}
	}

	private static void printCommands() {
		System.out.println("Usage: varj COMMAND [options] ARGS...");
		System.out.println();
		System.out.println("Commands:");
		System.out.println("  rewrite PATH...     Write copies of Java sources (files or directories) with");
		System.out.println("                      wildcards added where that makes declarations more general.");
		System.out.println("                      The default: varj PATH... is varj rewrite PATH...");
		System.out.println("  variance TYPE...    Print the inferred variance of each type parameter of the");
		System.out.println("                      given types, e.g. varj variance java.util.Iterator. Types in");
		System.out.println("                      your code: also give the sources (varj variance com.example.Box src/).");
		System.out.println();
		System.out.println("Run varj COMMAND --help to see a command's options.");
	}
}
